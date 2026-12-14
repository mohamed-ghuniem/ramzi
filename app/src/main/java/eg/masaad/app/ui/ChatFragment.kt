package eg.masaad.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.view.doOnLayout
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import eg.masaad.app.MainActivity
import eg.masaad.app.MasaadApp
import eg.masaad.app.R
import eg.masaad.app.data.ConversationEntity
import eg.masaad.app.data.Crypto
import eg.masaad.app.data.Drafts
import eg.masaad.app.data.MemoryEntity
import eg.masaad.app.data.MessageEntity
import eg.masaad.app.data.Secret
import eg.masaad.app.data.TemplateEntity
import eg.masaad.app.net.ChatMsg
import eg.masaad.app.util.Arabic
import eg.masaad.app.util.Errors
import eg.masaad.app.util.Markdown
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class ChatFragment : Fragment() {

    private val app by lazy { requireActivity().application as MasaadApp }
    private val adapter = MsgAdapter()
    private val main = Handler(Looper.getMainLooper())

    private lateinit var input: EditText
    private lateinit var btnSend: ImageButton
    private lateinit var providerLabel: TextView
    private lateinit var messagesRv: RecyclerView
    private lateinit var titleView: TextView
    private var streaming = false
    private var backdropPending = false
    private var fixtureMode = false

    /* المحادثة المفتوحة، والرسالة اللي مستنيين نوصلها بعد ما تتحمّل */
    private var convId = 0L
    private var pendingJump = 0L
    private var messagesJob: Job? = null
    private var listJob: Job? = null
    private val listAdapter = ChatListAdapter()

    /** المسودة بتتسجل بعد ما يبطّل يكتب شوية، مش مع كل حرف. */
    private val saveDraft = Runnable {
        val v = view ?: return@Runnable
        if (fixtureMode || convId <= 0L) return@Runnable
        Drafts.save(requireContext(), convId, input.text.toString())
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, saved: Bundle?): View =
        inflater.inflate(R.layout.fragment_chat, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        input = view.findViewById(R.id.input)
        btnSend = view.findViewById(R.id.btn_send)
        providerLabel = view.findViewById(R.id.provider_label)
        messagesRv = view.findViewById(R.id.messages)
        titleView = view.findViewById(R.id.chat_title)
        messagesRv.layoutManager = LinearLayoutManager(requireContext())
        messagesRv.adapter = adapter
        adapter.onLongPress = { messageActions(it) }

        btnSend.setOnClickListener { if (streaming) stopReply() else send() }
        titleView.setOnClickListener { openChatList() }
        view.findViewById<View>(R.id.chat_title_chevron)?.setOnClickListener { openChatList() }

        /* الخلفية المبلورة: بنصوّر المحادثة اللي ورا الكومبوزر ونبلورها، مرة واحدة
           كل ما القايمة تستقر، مش كل فريم. */
        messagesRv.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(rv: RecyclerView, newState: Int) {
                if (newState == RecyclerView.SCROLL_STATE_IDLE) scheduleBackdrop()
            }
        })
        messagesRv.doOnLayout { scheduleBackdrop() }
        view.findViewById<ComposerBackdrop>(R.id.composer)?.doOnLayout { scheduleBackdrop() }
        input.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                refreshSendState(!s.isNullOrBlank())
                main.removeCallbacks(saveDraft)
                main.postDelayed(saveDraft, 600)
            }
        })
        refreshSendState(input.text.isNotBlank())
        view.findViewById<ImageButton>(R.id.btn_search).setOnClickListener { search() }
        view.findViewById<BreathingMicView>(R.id.mic).setOnClickListener { toggleMic(view) }

        viewLifecycleOwner.lifecycleScope.launch {
            seedTemplates()
            app.db.templates().all().collectLatest { t -> renderTemplates(view, t) }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            openConversation(initialConversation())
        }

        prefillShared()
        bindVoice(view)
        offlineBanner(view)
        bindPredictiveBack(view)
        bindChatList(view)
    }

    override fun onDestroyView() {
        main.removeCallbacks(saveDraft)
        if (!fixtureMode && convId > 0L && ::input.isInitialized) {
            Drafts.save(requireContext(), convId, input.text.toString())
        }
        messagesJob?.cancel()
        listJob?.cancel()
        app.voice.onPartial = null
        app.voice.onFinal = null
        app.voice.onListeningChanged = null
        super.onDestroyView()
    }

    /* ---------- المحادثات ---------- */

    /** أول ما يفتح: آخر محادثة، ولو مفيش ولا واحدة بنعمل واحدة. */
    private suspend fun initialConversation(): Long {
        val list = runCatching { app.db.conversations().allNow() }.getOrDefault(emptyList())
        return list.firstOrNull()?.id
            ?: app.db.conversations().insert(ConversationEntity(title = Secret("")))
    }

    private fun openConversation(id: Long) {
        val v = view ?: return
        if (convId == id && messagesJob?.isActive == true) return
        if (convId > 0L && convId != id && !fixtureMode) {
            Drafts.save(requireContext(), convId, input.text.toString())
        }
        convId = id
        fixtureMode = false
        applyTitle()
        val draft = runCatching { Drafts.load(requireContext(), id) }.getOrDefault("")
        input.setText(draft)
        input.setSelection(draft.length)
        refreshSendState(draft.isNotBlank())
        observeMessages()
    }

    private fun observeMessages() {
        val v = view ?: return
        messagesJob?.cancel()
        val id = convId
        messagesJob = viewLifecycleOwner.lifecycleScope.launch {
            app.db.messages().byConversation(id).collectLatest { list ->
                if (!streaming && !fixtureMode) {
                    adapter.items = list
                    adapter.notifyDataSetChanged()
                    v.findViewById<View>(R.id.empty_state)?.visibility =
                        if (list.isEmpty()) View.VISIBLE else View.GONE
                    if (pendingJump != 0L) {
                        val idx = list.indexOfFirst { it.id == pendingJump }
                        pendingJump = 0L
                        if (idx >= 0) {
                            (messagesRv.layoutManager as? LinearLayoutManager)
                                ?.scrollToPositionWithOffset(idx, 220)
                        } else {
                            scroll()
                        }
                    } else {
                        scroll()
                    }
                    scheduleBackdrop()
                }
            }
        }
    }

    private fun applyTitle() {
        val v = view ?: return
        val id = convId
        if (id <= 0L) {
            titleView.text = "محادثة جديدة"
            return
        }
        viewLifecycleOwner.lifecycleScope.launch {
            val c = runCatching { app.db.conversations().byId(id) }.getOrNull()
            if (view != null && convId == id) {
                titleView.text = c?.title?.v?.ifBlank { "محادثة" } ?: "محادثة"
            }
        }
    }

    /** أول رسالة في المحادثة بتديها اسمها، ولو غيّره بنفسه بنسيب الاسم بتاعه. */
    private suspend fun autoTitle(firstText: String) {
        val c = runCatching { app.db.conversations().byId(convId) }.getOrNull() ?: return
        if (c.title.v.isNotBlank()) {
            app.db.conversations().touch(convId, System.currentTimeMillis())
            return
        }
        val t = firstText.replace('\n', ' ').trim().take(40)
        if (t.isBlank()) return
        app.db.conversations().update(
            c.copy(title = Secret(t), norm = Crypto.blind(t), updatedAt = System.currentTimeMillis())
        )
        main.post { applyTitle() }
    }

    private fun newConversation() {
        viewLifecycleOwner.lifecycleScope.launch {
            val id = app.db.conversations().insert(ConversationEntity(title = Secret("")))
            closeChatList()
            openConversation(id)
            main.post {
                input.requestFocus()
                val imm = requireContext().getSystemService(InputMethodManager::class.java)
                imm?.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT)
            }
        }
    }

    /* ---------- قايمة المحادثات ---------- */

    private fun bindChatList(view: View) {
        val rv = view.findViewById<RecyclerView>(R.id.chat_list)
        rv.layoutManager = LinearLayoutManager(requireContext())
        rv.adapter = listAdapter
        listAdapter.onClick = { row ->
            if (row.conv.id != convId) {
                closeChatList()
                openConversation(row.conv.id)
            } else {
                closeChatList()
            }
        }
        listAdapter.onLongClick = { row -> chatRowActions(row) }
        view.findViewById<View>(R.id.new_chat).setOnClickListener { newConversation() }
        view.findViewById<View>(R.id.chat_list_back).setOnClickListener { closeChatList() }

        val cb = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() = closeChatList()
        }
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, cb)
        chatListCallback = cb
    }

    private var chatListCallback: OnBackPressedCallback? = null

    private fun panel(view: View? = this.view): View? = view?.findViewById(R.id.chat_list_panel)

    private fun openChatList() {
        val v = view ?: return
        val p = v.findViewById<View>(R.id.chat_list_panel) ?: return
        chatListCallback?.isEnabled = true
        p.visibility = View.VISIBLE
        p.alpha = 0f
        p.translationY = 24f * resources.displayMetrics.density
        p.animate().alpha(1f).translationY(0f).setDuration(170).start()
        listJob?.cancel()
        listJob = viewLifecycleOwner.lifecycleScope.launch {
            app.db.conversations().all().collectLatest { list ->
                val lasts = runCatching { app.db.messages().lastPerConversation() }
                    .getOrDefault(emptyList()).associateBy { it.convId }
                val rows = list.map { c ->
                    val last = lasts[c.id]
                    ChatRow(
                        conv = c,
                        snippet = last?.text?.v?.replace('\n', ' ')?.trim().orEmpty(),
                        whenText = whenText(last?.ts ?: c.updatedAt),
                        active = c.id == convId
                    )
                }
                listAdapter.items = rows
                listAdapter.notifyDataSetChanged()
                v.findViewById<View>(R.id.chat_list_empty)?.visibility =
                    if (rows.isEmpty()) View.VISIBLE else View.GONE
            }
        }
    }

    private fun closeChatList() {
        val p = panel() ?: return
        if (p.visibility != View.VISIBLE) return
        chatListCallback?.isEnabled = false
        p.animate().alpha(0f).translationY(16f * resources.displayMetrics.density)
            .setDuration(140).withEndAction {
                p.visibility = View.GONE
                p.alpha = 1f
                p.translationY = 0f
            }.start()
        listJob?.cancel()
    }

    private fun chatRowActions(row: ChatRow) {
        AlertDialog.Builder(requireContext(), R.style.RamziDialog)
            .setTitle(row.conv.title.v.ifBlank { "محادثة" })
            .setItems(arrayOf("غيّر الاسم", "امسح المحادثة")) { _, i ->
                if (i == 0) renameConversation(row.conv) else confirmDelete(row.conv)
            }
            .show()
    }

    private fun renameConversation(c: ConversationEntity) {
        val field = EditText(requireContext()).apply {
            hint = "اسم المحادثة"
            inputType = InputType.TYPE_CLASS_TEXT
            setText(c.title.v)
            setSelection(text.length)
        }
        AlertDialog.Builder(requireContext(), R.style.RamziDialog)
            .setTitle("غيّر الاسم")
            .setView(field)
            .setPositiveButton("حفظ") { _, _ ->
                val t = field.text.toString().replace('\n', ' ').trim().take(60)
                viewLifecycleOwner.lifecycleScope.launch {
                    app.db.conversations().update(
                        c.copy(title = Secret(t), norm = Crypto.blind(t))
                    )
                    if (c.id == convId) applyTitle()
                }
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun confirmDelete(c: ConversationEntity) {
        AlertDialog.Builder(requireContext(), R.style.RamziDialog)
            .setTitle(c.title.v.ifBlank { "محادثة" })
            .setMessage("هتمسح المحادثة وكل اللي فيها، ومش هينفع ترجع.")
            .setPositiveButton("امسح") { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    app.db.messages().deleteIn(c.id)
                    app.db.conversations().delete(c)
                    Drafts.clear(requireContext(), c.id)
                    if (c.id == convId) {
                        val next = app.db.conversations().allNow().firstOrNull()?.id
                            ?: app.db.conversations().insert(ConversationEntity(title = Secret("")))
                        convId = 0L
                        openConversation(next)
                    }
                }
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    /** "دلوقتي"، "٣ د"، الساعة، اليوم، وبعد كده التاريخ. */
    private fun whenText(ts: Long): String {
        val now = System.currentTimeMillis()
        val diff = now - ts
        val cal = Calendar.getInstance().apply { timeInMillis = ts }
        val today = Calendar.getInstance()
        val sameDay = cal.get(Calendar.YEAR) == today.get(Calendar.YEAR) &&
            cal.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR)
        return when {
            diff < 60_000L -> "دلوقتي"
            diff < 3_600_000L -> Arabic.digits((diff / 60_000L).toString()) + " د"
            sameDay -> Arabic.clock(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
            diff < 7L * 86400_000L -> Arabic.weekdayShort(cal.get(Calendar.DAY_OF_WEEK))
            else -> Arabic.digits(SimpleDateFormat("d/M", Locale.US).format(Date(ts)))
        }
    }

    /* ---------- الهيكل ---------- */

    /** الرجوع المتوقَّع: تقدّم السحب بييجي من النظام وبيغذّي نفس الحركة. */
    private fun bindPredictiveBack(view: View) {
        val peel = view.findViewById<PeelLayout>(R.id.peel)
        val cb = object : OnBackPressedCallback(false) {
            override fun handleOnBackStarted(backEvent: androidx.activity.BackEventCompat) {
                peel.setGestureProgress(0f)
            }

            override fun handleOnBackProgressed(backEvent: androidx.activity.BackEventCompat) {
                peel.setGestureProgress(backEvent.progress)
            }

            override fun handleOnBackCancelled() {
                peel.settleGesture()
            }

            override fun handleOnBackPressed() {
                peel.close()
            }
        }
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, cb)
        peel.onOpenChanged = { open -> cb.isEnabled = open }
    }

    private fun scheduleBackdrop() {
        if (backdropPending) return
        backdropPending = true
        main.post {
            backdropPending = false
            captureBackdrop()
        }
    }

    private fun captureBackdrop() {
        val v = view ?: return
        val bd = v.findViewById<ComposerBackdrop>(R.id.composer) ?: return
        val rv = messagesRv
        if (rv.width < 8 || rv.height < 8) return
        val scale = 0.22f
        val w = (rv.width * scale).toInt().coerceAtLeast(8)
        val h = (rv.height * scale).toInt().coerceAtLeast(8)
        val small = try {
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        } catch (e: OutOfMemoryError) {
            return
        }
        val c = Canvas(small)
        c.scale(scale, scale)
        rv.draw(c)
        bd.setSource(BoxBlur.blur(small, 4, 2), scale, rv)
    }

    /** ضغطة طويلة: اسمع، ترجم، شارك، جرّب تاني، وانسخ الكود لو فيه كود */
    private fun messageActions(msg: MessageEntity) {
        val hasCode = Markdown.hasCode(msg.text.v)
        val options = if (hasCode) arrayOf("اسمعها", "ترجمها", "شارك", "جرّب تاني", "انسخ الكود")
        else arrayOf("اسمعها", "ترجمها", "شارك", "جرّب تاني")
        AlertDialog.Builder(requireContext(), R.style.RamziDialog)
            .setItems(options) { _, i ->
                when (i) {
                    0 -> app.voice.speakQueue(msg.text.v)
                    1 -> translate(msg)
                    2 -> shareText(msg.text.v)
                    3 -> retry(msg)
                    4 -> {
                        val cm = requireContext().getSystemService(ClipboardManager::class.java)
                        cm?.setPrimaryClip(ClipData.newPlainText("code", Markdown.codeOf(msg.text.v)))
                        Toast.makeText(requireContext(), "اتنسخ", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .show()
    }

    private fun shareText(text: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        runCatching { startActivity(Intent.createChooser(send, "شارك")) }
            .onFailure { Toast.makeText(requireContext(), "مفيش تطبيق يقدر يشارك", Toast.LENGTH_SHORT).show() }
    }

    private fun translate(msg: MessageEntity) {
        val progress = android.app.ProgressDialog.show(requireContext(), "", "بترجم", true)
        viewLifecycleOwner.lifecycleScope.launch {
            val out = StringBuilder()
            runCatching {
                app.engine.stream(
                    listOf(
                        ChatMsg("system", "ترجم النص التالي للإنجليزي. رجّع الترجمة بس من غير أي كلام زيادة."),
                        ChatMsg("user", msg.text.v)
                    ),
                    app.settings.cached,
                    onDelta = { out.append(it) },
                    onProvider = {}
                )
            }.onFailure {
                out.setLength(0)
                out.append(Errors.arabic(it))
            }
            progress.dismiss()
            AlertDialog.Builder(requireContext(), R.style.RamziDialog)
                .setTitle("الترجمة")
                .setMessage(out.toString().trim())
                .setPositiveButton("تمام", null)
                .setNeutralButton("انسخ") { _, _ ->
                    val cm = requireContext().getSystemService(ClipboardManager::class.java)
                    cm?.setPrimaryClip(ClipData.newPlainText("ترجمة", out.toString().trim()))
                }
                .show()
        }
    }

    /** إعادة السؤال اللي قبل الرسالة دي، من غير ما نكتبه تاني */
    private fun retry(msg: MessageEntity) {
        val list = adapter.items
        val idx = list.indexOfFirst { it.id == msg.id }
        if (idx <= 0) return
        val prompt = list.subList(0, idx).lastOrNull { it.role == "user" } ?: return
        input.setText(prompt.text.v)
        send()
    }

    private fun refreshSendState(hasText: Boolean) {
        val b = view ?: return
        val btn = b.findViewById<ImageButton>(R.id.btn_send) ?: return
        btn.setBackgroundResource(if (hasText) R.drawable.bg_send_active else R.drawable.bg_send_idle)
        btn.imageTintList = ColorStateList.valueOf(
            if (hasText) 0xFF201A0B.toInt() else ContextCompat.getColor(requireContext(), R.color.gold)
        )
        val target = if (hasText) 1f else 0.9f
        Motion.of<View>(btn, DynamicAnimation.SCALE_X, Motion.STIFF_SNAPPY, Motion.DAMP_SNAPPY)
            .animateToFinalPosition(target)
        Motion.of<View>(btn, DynamicAnimation.SCALE_Y, Motion.STIFF_SNAPPY, Motion.DAMP_SNAPPY)
            .animateToFinalPosition(target)
    }

    internal fun renderConversationFixture() {
        val v = view ?: return
        fixtureMode = true
        renderFixture()
        v.findViewById<View>(R.id.offline_banner)?.visibility = View.GONE
        v.findViewById<View>(R.id.empty_state)?.visibility = View.GONE
        v.findViewById<View>(R.id.chat_list_panel)?.visibility = View.GONE
        titleView.text = "محادثة"
        adapter.items = listOf(
            MessageEntity(role = "user", text = Secret("فكّرني أدفع فاتورة النت بكرة الصبح")),
            MessageEntity(
                role = "assistant",
                text = Secret("تمام، حطيت تذكير بكرة " + Arabic.digits("9") + " الصبح. تحب أضيف إنك تسأل عن العرض الجديد؟")
            ),
            MessageEntity(role = "user", text = Secret("آه ضيفه")),
            MessageEntity(
                role = "assistant",
                text = Secret(
                    "ده سكربت صغير بيجمع **إجمالي** الفاتورة:\n\n" +
                        "```\nfun total(xs: List<Int>) = xs.sum()\n```\n" +
                        "شغّله وقول لي النتيجة."
                )
            )
        )
        adapter.notifyDataSetChanged()
        input.setText("وكمان عايز أروح الجيم")
        refreshSendState(true)
        scheduleBackdrop()
    }

    /** للتصوير: قايمة المحادثات بمحتوى حقيقي الشكل */
    internal fun renderChatListFixture() {
        val v = view ?: return
        fixtureMode = true
        val now = System.currentTimeMillis()
        listAdapter.items = listOf(
            ChatRow(
                ConversationEntity(1, Secret("فاتورة النت"), "", now, now),
                "فكّرني أدفع فاتورة النت بكرة الصبح", "دلوقتي", true
            ),
            ChatRow(
                ConversationEntity(2, Secret("شغل المكتب"), "", now, now),
                "لخّص لي الاجتماع في نقط", Arabic.clock(10, 24), false
            ),
            ChatRow(
                ConversationEntity(3, Secret("الدوا"), "", now, now),
                "خدت الدوا الصبح؟", "الجمعة", false
            )
        )
        listAdapter.notifyDataSetChanged()
        v.findViewById<View>(R.id.chat_list_empty)?.visibility = View.GONE
        v.findViewById<View>(R.id.chat_list_panel)?.visibility = View.VISIBLE
    }

    internal fun renderFixture() {
        val v = view ?: return
        val items = listOf(
            TemplateEntity(text = Secret("اكتب لي رسالة قصيرة ومحترمة")),
            TemplateEntity(text = Secret("لخّص لي الكلام ده في نقط")),
            TemplateEntity(text = Secret("إيه أسرع طريقة أروح بيها؟")),
            TemplateEntity(text = Secret("راجع الفاتورة دي وقول لي الإجمالي"))
        )
        renderTemplates(v, items)
    }

    private fun prefillShared() {
        val shared = (activity as? MainActivity)?.shared()
        if (!shared.isNullOrBlank()) {
            input.setText(shared)
            (activity as? MainActivity)?.clearShared()
        }
    }

    private fun bindVoice(view: View) {
        app.voice.onPartial = { t -> main.post { input.setText(t) } }
        app.voice.onFinal = { t ->
            main.post {
                input.setText(t)
                send()
            }
        }
        app.voice.onListeningChanged = { on ->
            main.post {
                view.findViewById<BreathingMicView>(R.id.mic).setListening(on)
            }
        }
    }

    private fun toggleMic(view: View) {
        if (app.voice.listening) app.voice.stopListening() else app.voice.listen()
    }

    private fun send() {
        val text = input.text.toString().trim()
        if (text.isEmpty() || streaming || convId <= 0L) return
        input.setText("")
        Drafts.clear(requireContext(), convId)
        viewLifecycleOwner.lifecycleScope.launch {
            app.db.messages().insert(
                MessageEntity(role = "user", text = Secret(text), norm = Crypto.blind(text), convId = convId)
            )
            app.db.memories().insert(MemoryEntity(text = Secret(text.take(240))))
            autoTitle(text)
            streamReply()
        }
    }

    private fun stopReply() {
        app.engine.cancel()
        app.voice.stopSpeaking()
    }

    private suspend fun streamReply() {
        if (view == null) return
        val s = app.settings.load()
        val history = app.db.messages().recentIn(convId, 24).reversed().map { ChatMsg(it.role, it.text.v) }
        if (history.isEmpty()) return

        streaming = true
        btnSend.setImageResource(R.drawable.ic_ramzi_stop_24)
        adapter.temp = ""
        adapter.notifyItemInserted(adapter.items.size)

        var spoken = 0
        try {
            val res = withContext(kotlinx.coroutines.Dispatchers.IO) {
                app.engine.stream(
                    history = history,
                    s = s,
                    onDelta = { full ->
                        main.post {
                            adapter.temp = full
                            if (adapter.items.isNotEmpty() || adapter.temp != null) {
                                adapter.notifyItemChanged(adapter.items.size)
                            }
                            scroll()
                        }
                        if (s.voice && full.length - spoken > 40) {
                            val chunk = full.substring(spoken)
                            spoken = full.length
                            main.post { app.voice.speakQueue(chunk) }
                        }
                    },
                    onProvider = { pid ->
                        main.post { providerLabel.text = nameOf(pid) }
                    }
                )
            }
            /* الرد المتقطع بيتحفظ زي ما وصل، وبيتعلم إنه اتقطع بدل ما يتمسح */
            val kept = if (res.cut) res.text + "\n\n— الرد اتقطع هنا. ابعت \"كمّل\" وأنا أكمل من النقطة دي." else res.text
            app.db.messages().insert(
                MessageEntity(
                    role = "assistant", text = Secret(kept), norm = Crypto.blind(kept),
                    provider = res.providerId, convId = convId
                )
            )
            if (s.voice && !res.cut) main.post { app.voice.speakQueue(res.text.substring(spoken.coerceAtMost(res.text.length))) }
        } catch (e: Throwable) {
            /* النص الخام في اللوج، والعربي على الشاشة */
            android.util.Log.w("Ramzi", "reply failed", e)
            val msg = if (e is java.io.IOException && (e.message ?: "") == "اتوقف") "اتوقف"
            else "معلش، مقدرتش أرد عليك. " + Errors.arabic(e)
            main.post {
                adapter.temp = msg
                adapter.notifyItemChanged(adapter.items.size)
            }
        } finally {
            streaming = false
            adapter.temp = null
            main.post {
                btnSend.setImageResource(R.drawable.ic_ramzi_send_24)
                adapter.notifyDataSetChanged()
                scroll()
            }
        }
    }

    /** البحث على الفهرس الأعمى: بنقارن بصمات الكلمات، مش النص نفسه. */
    private suspend fun searchBlind(query: String): List<MessageEntity> {
        val tokens = Arabic.normalize(query).split(' ').filter { it.length > 1 }
        if (tokens.isEmpty()) return emptyList()
        var acc: List<MessageEntity>? = null
        for (t in tokens) {
            val hits = runCatching { app.db.messages().searchToken(Crypto.blindToken(t)) }.getOrDefault(emptyList())
            acc = if (acc == null) hits else acc.filter { m -> hits.any { it.id == m.id } }
        }
        return acc.orEmpty()
    }

    private fun nameOf(pid: String): String =
        app.engine.config.byId(pid)?.name ?: pid

    private fun scroll() {
        if (adapter.itemCount == 0) return
        messagesRv.post { messagesRv.scrollToPosition(adapter.itemCount - 1) }
    }

    /** البحث بيغطي كل المحادثات، والنتيجة بتفتح المحادثة اللي فيها الرسالة. */
    private fun search() {
        val field = EditText(requireContext()).apply {
            hint = "دوّر في كل المحادثات"
            inputType = InputType.TYPE_CLASS_TEXT
        }
        AlertDialog.Builder(requireContext(), R.style.RamziDialog)
            .setTitle("بحث بالعربي")
            .setView(field)
            .setPositiveButton("دوّر") { _, _ ->
                val typed = field.text.toString()
                val q = Arabic.normalize(typed)
                if (q.isBlank()) return@setPositiveButton
                viewLifecycleOwner.lifecycleScope.launch {
                    val hits = searchBlind(q)
                    val titles = runCatching { app.db.conversations().allNow() }
                        .getOrDefault(emptyList())
                        .associate { it.id to it.title.v.ifBlank { "محادثة" } }
                    if (hits.isEmpty()) {
                        AlertDialog.Builder(requireContext(), R.style.RamziDialog)
                            .setMessage("مفيش نتايج عن \"$typed\"")
                            .setPositiveButton("تمام", null)
                            .show()
                    } else {
                        val rows = hits.take(40)
                        val labels = rows.map { m ->
                            val t = titles[m.convId] ?: "محادثة"
                            t + " · " + m.text.v.replace('\n', ' ').trim().take(90)
                        }.toTypedArray()
                        AlertDialog.Builder(requireContext(), R.style.RamziDialog)
                            .setTitle("نتايج البحث «" + Arabic.digits(rows.size.toString()) + "»")
                            .setItems(labels) { _, i -> jumpTo(rows[i]) }
                            .show()
                    }
                }
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun jumpTo(m: MessageEntity) {
        if (m.convId == convId) {
            val idx = adapter.items.indexOfFirst { it.id == m.id }
            if (idx >= 0) {
                (messagesRv.layoutManager as? LinearLayoutManager)?.scrollToPositionWithOffset(idx, 220)
            }
        } else {
            pendingJump = m.id
            closeChatList()
            openConversation(m.convId)
        }
    }

    private suspend fun seedTemplates() {
        if (app.db.templates().count() > 0) return
        listOf(
            "اكتب لي رسالة قصيرة ومحترمة",
            "لخّص لي الكلام ده في نقط",
            "إيه أسرع طريقة أروح بيها المشوار ده؟",
            "راجع الفاتورة دي وقول لي الإجمالي"
        ).forEach { app.db.templates().insert(TemplateEntity(text = Secret(it))) }
    }

    private fun renderTemplates(view: View, list: List<TemplateEntity>) {
        val row = view.findViewById<LinearLayout>(R.id.templates_row)
        row.removeAllViews()
        val pad = (12 * resources.displayMetrics.density).toInt()
        list.forEach { t ->
            val tv = TextView(requireContext())
            tv.text = t.text.v
            tv.setTextColor(0xFFF2EADA.toInt())
            tv.textSize = 14f
            tv.setBackgroundColor(0xFF1C1811.toInt())
            tv.setPadding(pad, pad / 2, pad, pad / 2)
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.marginEnd = pad
            tv.layoutParams = lp
            tv.setOnClickListener { input.setText(t.text.v) }
            row.addView(tv)
        }
    }

    private fun offlineBanner(view: View) {
        val cm = requireContext().getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        val online = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        view.findViewById<TextView>(R.id.offline_banner).visibility = if (online) View.GONE else View.VISIBLE
    }

    private class MsgAdapter : RecyclerView.Adapter<MsgAdapter.VH>() {
        var items: List<MessageEntity> = emptyList()
        var temp: String? = null

        class VH(v: View) : RecyclerView.ViewHolder(v) {
            val bubble: TextView = v.findViewById(R.id.bubble)
            val meta: TextView = v.findViewById(R.id.meta)
        }

        var onLongPress: ((MessageEntity) -> Unit)? = null

        override fun getItemCount(): Int = items.size + if (temp != null) 1 else 0

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
            VH(LayoutInflater.from(parent.context).inflate(R.layout.item_message, parent, false))

        override fun onBindViewHolder(holder: VH, position: Int) {
            val isTemp = temp != null && position >= items.size
            val role = if (isTemp) "assistant" else items[position].role
            val text = if (isTemp) temp.orEmpty() else items[position].text.v
            /* الأرقام بتتظبط على الإعداد قبل الرسم: رد الموديل بيكتب هندي مهما طلبت منه */
            holder.bubble.text = Markdown.toSpanned(
                Arabic.isolateNumbers(eg.masaad.app.util.Numerals.outgoing(text))
            )
            holder.bubble.setBackgroundResource(
                if (role == "user") R.drawable.bg_bubble_me else R.drawable.bg_bubble_them
            )
            if (isTemp) {
                /* نبضة خفيفة وهو بيكتب */
                val pulse = android.animation.ObjectAnimator.ofFloat(holder.bubble, "alpha", 0.55f, 1f)
                pulse.duration = 700
                pulse.repeatCount = android.animation.ValueAnimator.INFINITE
                pulse.repeatMode = android.animation.ValueAnimator.REVERSE
                pulse.start()
            } else {
                holder.bubble.alpha = 1f
            }
            holder.bubble.setOnLongClickListener {
                if (!isTemp) onLongPress?.invoke(items[position])
                true
            }
            holder.meta.text = if (isTemp) "بيكتب" else when {
                items[position].provider.isNotBlank() -> items[position].provider
                role == "user" -> "إنت"
                else -> ""
            }
            (holder.itemView as LinearLayout).gravity =
                if (role == "user") Gravity.END else Gravity.START
        }
    }

    private data class ChatRow(
        val conv: ConversationEntity,
        val snippet: String,
        val whenText: String,
        val active: Boolean
    )

    private class ChatListAdapter : RecyclerView.Adapter<ChatListAdapter.VH>() {
        var items: List<ChatRow> = emptyList()
        var onClick: ((ChatRow) -> Unit)? = null
        var onLongClick: ((ChatRow) -> Unit)? = null

        class VH(v: View) : RecyclerView.ViewHolder(v) {
            val title: TextView = v.findViewById(R.id.conv_title)
            val whenText: TextView = v.findViewById(R.id.conv_when)
            val snippet: TextView = v.findViewById(R.id.conv_snippet)
        }

        override fun getItemCount(): Int = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
            VH(LayoutInflater.from(parent.context).inflate(R.layout.item_conversation, parent, false))

        override fun onBindViewHolder(holder: VH, position: Int) {
            val row = items[position]
            holder.title.text = row.conv.title.v.ifBlank { "محادثة جديدة" }
            holder.title.setTextColor(
                if (row.active) 0xFFE3B04B.toInt() else 0xFFF3EBDB.toInt()
            )
            holder.whenText.text = row.whenText
            holder.snippet.text = row.snippet.ifBlank { "لسه مفيش كلام" }
            holder.itemView.setOnClickListener { onClick?.invoke(row) }
            holder.itemView.setOnLongClickListener {
                onLongClick?.invoke(row)
                true
            }
        }
    }
}
