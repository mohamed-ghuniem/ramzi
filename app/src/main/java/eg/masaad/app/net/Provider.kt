package eg.masaad.app.net

import android.content.Context
import org.json.JSONObject

data class Provider(
    val id: String,
    val name: String,
    val kind: String,
    val url: String,
    val model: String,
    val timeoutMs: Int,
    val keyName: String? = null,
    val authHeader: String? = null,
    val dead: Boolean = false,
    val good: String = ""
)

data class ProviderConfig(
    val providers: List<Provider>,
    val autoChain: List<String>,
    val keyProviders: List<String>
) {
    fun byId(id: String): Provider? = providers.firstOrNull { it.id == id }
}

/**
 * إعدادات الخدمات بتيجي من ملف assets/providers.json، فالتكوين الحقيقي بينزل مكانه
 * من غير ما الكود يتغيّر. لو الملف مش موجود بنرجع للنسخة المدمجة.
 */
object Providers {

    fun load(ctx: Context): ProviderConfig {
        val fromAssets = runCatching {
            ctx.assets.open("providers.json").bufferedReader().use { it.readText() }
        }.getOrNull()
        return fromAssets?.let { runCatching { parse(it) }.getOrNull() } ?: builtin()
    }

    fun parse(json: String): ProviderConfig {
        val root = JSONObject(json)
        val arr = root.getJSONArray("providers")
        val list = ArrayList<Provider>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            list.add(
                Provider(
                    id = o.getString("id"),
                    name = o.optString("name", o.getString("id")),
                    kind = o.optString("kind", "openai"),
                    url = o.getString("url"),
                    model = o.optString("model", ""),
                    timeoutMs = o.optInt("timeout", 14000),
                    keyName = o.optString("keyName", "").ifBlank { null },
                    authHeader = o.optString("auth", "").ifBlank { null },
                    dead = o.optBoolean("dead", false),
                    good = o.optString("good", "")
                )
            )
        }
        val chain = root.optJSONArray("autoChain")?.let { a ->
            (0 until a.length()).map { a.getString(it) }
        } ?: listOf("kilo", "freeai", "pollinations", "llm7", "horde")
        val keyProv = root.optJSONArray("keyProviders")?.let { a ->
            (0 until a.length()).map { a.getString(it) }
        } ?: listOf("groq", "cohere")
        return ProviderConfig(list, chain, keyProv)
    }

    fun builtin(): ProviderConfig = parse(EMBEDDED)

    private const val EMBEDDED = """
{"autoChain":["kilo","freeai","pollinations","llm7","horde"],"keyProviders":["groq","cohere"],
"providers":[
{"id":"kilo","name":"Kilo","kind":"openai","url":"https://api.kilo.ai/api/gateway/chat/completions","model":"nvidia/nemotron-3-ultra-550b-a55b:free","timeout":6000},
{"id":"freeai","name":"Free.ai","kind":"openai","url":"https://api.free.ai/v1/chat/completions","model":"qwen3-8b","timeout":30000},
{"id":"pollinations","name":"Pollinations","kind":"openai","url":"https://text.pollinations.ai/openai","model":"openai-fast","timeout":20000},
{"id":"llm7","name":"LLM7","kind":"openai","url":"https://api.llm7.io/v1/chat/completions","model":"gpt-oss:20b","timeout":14000,"auth":"Bearer unused"},
{"id":"horde","name":"AI Horde","kind":"horde","url":"https://aihorde.net/api/v2","model":"Qwen3.8","timeout":95000},
{"id":"groq","name":"Groq","kind":"openai","url":"https://api.groq.com/openai/v1/chat/completions","model":"allam-2-7b","timeout":14000,"keyName":"groq"},
{"id":"cohere","name":"Cohere","kind":"cohere","url":"https://api.cohere.com/v2/chat","model":"command-r-plus-08-2024","timeout":14000,"keyName":"cohere"},
{"id":"nvidia","name":"NVIDIA","kind":"openai","url":"https://integrate.api.nvidia.com/v1/chat/completions","model":"meta/llama-3.3-70b-instruct","timeout":14000,"keyName":"nvidia","dead":true}
]}
"""
}
