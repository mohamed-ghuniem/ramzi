package eg.masaad.app.net

import android.content.Context
import eg.masaad.app.data.Settings
import eg.masaad.app.data.SettingsStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class ProviderError(val code: Int, val detail: String, val retryAfter: Int?) :
    IOException("HTTP $code: $detail")

data class ChatMsg(val role: String, val text: String)

data class ChatResult(
    val text: String,
    val providerId: String,
    val firstDeltaMs: Long,
    /* الرد اتقطع في النص: اللي وصل محفوظ ومعلّم، مش مترمي */
    val cut: Boolean = false
)

/**
 * طبقة الخدمات: سباق بين أول خدمتين، سلسلة بدائل، تهدئة عند 429/402، واحترام Retry-After.
 * الفوز في السباق بأول حرف بيوصل، مش بأول رد من السيرفر.
 */
class ChatEngine(
    private val ctx: Context,
    private val settings: SettingsStore,
    /* للاختبار بس: بيحوّل عنوان الخدمة لسيرفر محلي عشان نجرّب الفشل الحقيقي */
    private val urlOverride: ((String) -> String)? = null
) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    val config: ProviderConfig = Providers.load(ctx)

    private val health = ProviderHealth(ctx)
    private val cooldown = ConcurrentHashMap<String, Long>()
    private val downUntil = ConcurrentHashMap<String, Long>()
    private val calls = ConcurrentHashMap<String, Call>()

    @Volatile
    private var stopped = false

    @Volatile
    private var startedAt = 0L

    @Volatile
    private var firstDeltaMs = -1L

    fun cancel() {
        stopped = true
        calls.values.forEach { runCatching { it.cancel() } }
    }

    fun isCooling(pid: String): Boolean =
        (cooldown[pid] ?: 0L) > System.currentTimeMillis() ||
            (downUntil[pid] ?: 0L) > System.currentTimeMillis() ||
            health.isCooling(pid)

    /** عدد الخدمات القابلة للاستخدام دلوقتي، لسطر الإعدادات. */
    fun usableNow(s: Settings): Pair<Int, Int> {
        val all = chain(s)
        return health.usableCount(all) to all.size
    }

    fun cooldownUntil(pid: String): Long =
        maxOf(cooldown[pid] ?: 0L, downUntil[pid] ?: 0L, health.until(pid))

    /** آخر خدمة ردّت فعلًا، لسطر الإعدادات. */
    private val prefs = ctx.getSharedPreferences("provider_health", Context.MODE_PRIVATE)

    private fun noteAnswer(pid: String) {
        val name = config.byId(pid)?.name ?: pid
        prefs.edit().putString("last_answer", name).apply()
    }

    fun lastAnswerName(): String? = prefs.getString("last_answer", null)

    fun clearCooldowns() {
        cooldown.clear()
        downUntil.clear()
        health.clearAll()
    }

    private fun keyOf(p: Provider, s: Settings): String = when (p.keyName) {
        "groq" -> s.keyGroq
        "cohere" -> s.keyCohere
        "nvidia" -> s.keyNvidia
        else -> ""
    }

    private fun usable(p: Provider?, s: Settings): Boolean {
        if (p == null || p.dead) return false
        if (p.keyName != null) return keyOf(p, s).isNotBlank()
        return true
    }

    fun chain(s: Settings): List<String> {
        if (s.provider != "auto") {
            val p = config.byId(s.provider)
            if (usable(p, s)) {
                return listOf(s.provider) + config.autoChain.filter { it != s.provider && usable(config.byId(it), s) }
            }
        }
        val out = ArrayList<String>()
        config.keyProviders.forEach { if (usable(config.byId(it), s)) out.add(it) }
        config.autoChain.forEach { if (usable(config.byId(it), s)) out.add(it) }
        return out
    }

    private fun routeOrder(text: String): List<String> {
        val code = Regex("(كود|برمج|دالة|خطأ|error|code|function|kotlin|python|sql)", RegexOption.IGNORE_CASE)
        return when {
            code.containsMatchIn(text) -> listOf("kilo", "freeai", "pollinations", "llm7", "horde")
            text.length > 260 -> listOf("kilo", "freeai", "horde", "pollinations", "llm7")
            text.length < 90 -> listOf("freeai", "kilo", "pollinations", "llm7", "horde")
            else -> listOf("freeai", "kilo", "pollinations", "llm7", "horde")
        }
    }

    private fun chainWith(order: List<String>, base: List<String>): List<String> {
        val out = ArrayList<String>()
        order.forEach { if (base.contains(it) && !out.contains(it)) out.add(it) }
        base.forEach { if (!out.contains(it)) out.add(it) }
        return out
    }

    suspend fun stream(
        history: List<ChatMsg>,
        s: Settings,
        onDelta: (String) -> Unit,
        onProvider: (String) -> Unit
    ): ChatResult {
        stopped = false
        startedAt = System.currentTimeMillis()
        firstDeltaMs = -1L

        fun emit(pid: String, full: String) {
            if (firstDeltaMs < 0) firstDeltaMs = System.currentTimeMillis() - startedAt
            onDelta(full)
        }

        val msgs = listOf(ChatMsg("system", Prompt.system(s.samples))) + history
        val base = chain(s)
        if (base.isEmpty()) throw IllegalStateException("مفيش خدمة متاحة. ضيف مفتاح من الإعدادات أو جرّب تاني بعد شوية.")

        val lastText = history.lastOrNull { it.role == "user" }?.text.orEmpty()
        var order = chainWith(routeOrder(lastText), base)
        if (s.mode == "quality") {
            val preferred = config.keyProviders.filter { order.contains(it) }
            order = preferred + order.filter { !preferred.contains(it) }
        }

        val raceable = order.filter { pid ->
            val p = config.byId(pid)
            p != null && p.kind != "horde" && !isCooling(pid)
        }
        if (raceable.size >= 2) {
            val pa = config.byId(raceable[0])
            val pb = config.byId(raceable[1])
            if (pa != null && pb != null) {
                val won = hedge(pa, pb, msgs, s, ::emit, onProvider)
                if (won != null) {
                    noteAnswer(won.second)
                    return ChatResult(won.first, won.second, firstDeltaMs)
                }
            }
        }

        var lastErr: Throwable? = null
        for (pid in order) {
            if (stopped) break
            val p = config.byId(pid) ?: continue
            if (isCooling(pid)) continue
            val sb = StringBuilder()
            try {
                onProvider(pid)
                callProvider(p, msgs, s) { d ->
                    synchronized(sb) { sb.append(d) }
                    emit(pid, sb.toString())
                }
                val text = sb.toString().trim()
                if (text.isNotEmpty()) {
                    noteAnswer(pid)
                    return ChatResult(text, pid, firstDeltaMs)
                }
            } catch (e: Throwable) {
                lastErr = e
                if (e is ProviderError && (e.code == 429 || e.code == 402)) {
                    val secs = (e.retryAfter ?: 45).coerceIn(1, 3600)
                    cooldown[pid] = System.currentTimeMillis() + secs * 1000L
                    if (e.retryAfter != null) downUntil[pid] = System.currentTimeMillis() + secs * 1000L
                    /* بنحفظها على الجهاز: إعادة التشغيل مش سبب نحاول تاني */
                    health.cool(pid, secs)
                }
                val partial = sb.toString().trim()
                if (partial.isNotEmpty() && !stopped) {
                    return ChatResult(partial, pid, firstDeltaMs, cut = true)
                }
            }
        }
        if (stopped) throw IOException("اتوقف")
        val allCooling = order.all { isCooling(it) }
        if (allCooling && order.isNotEmpty()) {
            val soonest = order.minOf { health.until(it) }
            val mins = ((soonest - System.currentTimeMillis()) / 60000L).coerceAtLeast(1L)
            throw IOException("كل الخدمات طلبت مننا نستنى. أقرب واحدة ترجع بعد حوالي $mins دقيقة.")
        }
        throw lastErr ?: IOException("مفيش خدمة ردّت. جرّب تاني بعد شوية.")
    }

    private suspend fun hedge(
        a: Provider,
        b: Provider,
        msgs: List<ChatMsg>,
        s: Settings,
        emit: (String, String) -> Unit,
        onProvider: (String) -> Unit
    ): Pair<String, String>? = coroutineScope {
        val sbA = StringBuilder()
        val sbB = StringBuilder()
        val firstDelta = CompletableDeferred<String>()

        val jobA = launch(Dispatchers.IO) {
            try {
                var first = true
                callProvider(a, msgs, s) { d ->
                    synchronized(sbA) { sbA.append(d) }
                    if (first) {
                        first = false
                        firstDelta.complete(a.id)
                    }
                    emit(a.id, sbA.toString())
                }
            } catch (t: Throwable) {
                /* الخاسر في السباق مش غلط، بنكمّل باللي كسب */
            }
        }
        val jobB = launch(Dispatchers.IO) {
            try {
                var first = true
                callProvider(b, msgs, s) { d ->
                    synchronized(sbB) { sbB.append(d) }
                    if (first) {
                        first = false
                        firstDelta.complete(b.id)
                    }
                    emit(b.id, sbB.toString())
                }
            } catch (t: Throwable) {
            }
        }

        val winId = withTimeoutOrNull(95_000) { firstDelta.await() }
        if (winId == null) {
            runCatching { calls[a.id]?.cancel() }
            runCatching { calls[b.id]?.cancel() }
            jobA.cancel()
            jobB.cancel()
            return@coroutineScope null
        }
        val winJob = if (winId == a.id) jobA else jobB
        val loseId = if (winId == a.id) b.id else a.id
        onProvider(winId)
        runCatching { calls[loseId]?.cancel() }
        (if (winId == a.id) jobB else jobA).cancel()
        winJob.join()
        val text = (if (winId == a.id) sbA else sbB).toString().trim()
        if (text.isEmpty()) null else text to winId
    }

    private fun urlOf(p: Provider): String = urlOverride?.invoke(p.url) ?: p.url

    private fun callProvider(p: Provider, msgs: List<ChatMsg>, s: Settings, onDelta: (String) -> Unit) {
        when (p.kind) {
            "cohere" -> callCohere(p, msgs, s, onDelta)
            "horde" -> callHorde(p, msgs, s, onDelta)
            else -> callOpenAi(p, msgs, s, onDelta)
        }
    }

    private fun newCall(p: Provider, req: Request): Call {
        val c = client.newBuilder()
            .readTimeout(p.timeoutMs.toLong(), TimeUnit.MILLISECONDS)
            .build()
            .newCall(req)
        calls[p.id] = c
        return c
    }

    private fun callOpenAi(p: Provider, msgs: List<ChatMsg>, s: Settings, onDelta: (String) -> Unit) {
        val body = JSONObject()
        body.put("model", p.model)
        body.put("stream", true)
        val arr = JSONArray()
        msgs.forEach { m -> arr.put(JSONObject().put("role", m.role).put("content", m.text)) }
        body.put("messages", arr)

        val b = Request.Builder().url(urlOf(p)).post(body.toString().toRequestBody(JSON))
        val key = keyOf(p, s)
        when {
            key.isNotBlank() -> b.header("Authorization", "Bearer $key")
            p.authHeader != null -> b.header("Authorization", p.authHeader)
        }
        val call = newCall(p, b.build())
        try {
            call.execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw ProviderError(
                        resp.code,
                        resp.body?.string()?.take(300).orEmpty(),
                        resp.header("Retry-After")?.toIntOrNull()
                    )
                }
                val src = resp.body?.source() ?: throw IOException("رد فاضي من ${p.name}")
                while (!src.exhausted()) {
                    val line = src.readUtf8Line() ?: break
                    if (!line.startsWith("data:")) continue
                    val payload = line.removePrefix("data:").trim()
                    if (payload == "[DONE]") break
                    val obj = runCatching { JSONObject(payload) }.getOrNull() ?: continue
                    val choices = obj.optJSONArray("choices") ?: continue
                    val delta = choices.optJSONObject(0)?.optJSONObject("delta")?.optString("content").orEmpty()
                    if (delta.isNotEmpty()) onDelta(delta)
                }
            }
        } finally {
            calls.remove(p.id)
        }
    }

    private fun callCohere(p: Provider, msgs: List<ChatMsg>, s: Settings, onDelta: (String) -> Unit) {
        val body = JSONObject()
        body.put("model", p.model)
        body.put("stream", true)
        val arr = JSONArray()
        msgs.forEach { m -> arr.put(JSONObject().put("role", m.role).put("content", m.text)) }
        body.put("messages", arr)

        val req = Request.Builder().url(urlOf(p))
            .post(body.toString().toRequestBody(JSON))
            .header("Authorization", "Bearer " + keyOf(p, s))
            .build()
        val call = newCall(p, req)
        try {
            call.execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw ProviderError(
                        resp.code,
                        resp.body?.string()?.take(300).orEmpty(),
                        resp.header("Retry-After")?.toIntOrNull()
                    )
                }
                val src = resp.body?.source() ?: throw IOException("رد فاضي من Cohere")
                while (!src.exhausted()) {
                    val line = src.readUtf8Line() ?: break
                    if (!line.startsWith("data:")) continue
                    val payload = line.removePrefix("data:").trim()
                    if (payload.isEmpty() || payload == "[DONE]") continue
                    val obj = runCatching { JSONObject(payload) }.getOrNull() ?: continue
                    if (obj.optString("type") != "content-delta") continue
                    val text = obj.optJSONObject("delta")
                        ?.optJSONObject("message")
                        ?.optJSONObject("content")
                        ?.optString("text")
                        .orEmpty()
                    if (text.isNotEmpty()) onDelta(text)
                }
            }
        } finally {
            calls.remove(p.id)
        }
    }

    private fun callHorde(p: Provider, msgs: List<ChatMsg>, s: Settings, onDelta: (String) -> Unit) {
        val prompt = msgs.joinToString("\n\n") { m ->
            if (m.role == "system") "«تعليمات» " + m.text else m.text
        }
        val body = JSONObject()
            .put("prompt", prompt)
            .put("params", JSONObject().put("max_length", 400).put("max_context_length", 4096))

        val submit = Request.Builder().url(p.url + "/generate/text/async")
            .post(body.toString().toRequestBody(JSON))
            .header("apikey", "0000000000")
            .build()
        val id = newCall(p, submit).execute().use { resp ->
            val txt = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw ProviderError(resp.code, txt.take(300), resp.header("Retry-After")?.toIntOrNull())
            JSONObject(txt).optString("id")
        }
        if (id.isBlank()) throw IOException("Horde مش راضي يستقبل الطلب")

        val t0 = System.currentTimeMillis()
        var done = false
        while (!done && System.currentTimeMillis() - t0 < p.timeoutMs) {
            Thread.sleep(1500)
            val check = Request.Builder().url(p.url + "/generate/text/check/" + id).build()
            done = newCall(p, check).execute().use { resp ->
                val txt = resp.body?.string().orEmpty()
                runCatching { JSONObject(txt).optBoolean("done", false) }.getOrDefault(false)
            }
        }
        if (!done) throw IOException("Horde أخد وقت طويل")

        val status = Request.Builder().url(p.url + "/generate/text/status/" + id).build()
        val text = newCall(p, status).execute().use { resp ->
            val txt = resp.body?.string().orEmpty()
            val gens = runCatching { JSONObject(txt).optJSONArray("generations") }.getOrNull()
            gens?.optJSONObject(0)?.optString("text").orEmpty()
        }
        calls.remove(p.id)
        if (text.isBlank()) throw IOException("Horde رجع رد فاضي")
        onDelta(text)
    }

    private companion object {
        val JSON = "application/json; charset=utf-8".toMediaType()
    }
}
