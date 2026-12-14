package eg.masaad.app.ui

import android.content.Context
import android.graphics.Color
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import eg.masaad.app.MasaadApp
import eg.masaad.app.R
import eg.masaad.app.data.Settings
import eg.masaad.app.data.VoiceGender
import eg.masaad.app.prayer.PrayerMethod
import eg.masaad.app.widget.PrayerWidget
import kotlinx.coroutines.launch

/**
 * الإعدادات كصفوف مجمّعة على سطح شبه شفاف: عنوان صغير لكل قسم، وصفوف مفصولة بخط رفيع،
 * والقيمة على الشمال والاسم على اليمين. مفيش أدوات Material ظاهرة.
 */
class SettingsFragment : Fragment(R.layout.fragment_settings) {

    private val app by lazy { requireActivity().application as MasaadApp }

    private val cities get() = eg.masaad.app.data.Cities.all
    private val themes = listOf("dark" to "غامق", "light" to "فاتح")
    private val modes = listOf("speed" to "سرعة", "quality" to "جودة")
    private val scales = listOf(0.9f, 1.0f, 1.15f, 1.3f)

    private lateinit var content: LinearLayout
    private var s: Settings = Settings()

    override fun onViewCreated(view: View, savedInstanceState: android.os.Bundle?) {
        content = view.findViewById(R.id.content)
        palette = com.ramzi.design.android.RamziSkyClock.now()
        view.findViewById<View>(R.id.root_settings).background =
            com.ramzi.design.android.SkyDrawable(palette)
        view.findViewById<com.ramzi.design.android.RamziChromeView>(R.id.chrome).apply {
            this.palette = palette
            clock = eg.masaad.app.util.Arabic.clock(
                java.time.LocalTime.now().hour, java.time.LocalTime.now().minute,
            )
        }
        view.findViewById<com.ramzi.design.android.MomentBlockView>(R.id.title).apply {
            this.palette = palette
            contextLine = ""
            displayLine = "الإعدادات"
        }
        /* أول رسم فوري من القيمة المخزّنة، وبعدها تحديث من التخزين الحقيقي */
        s = app.settings.cached
        build()
        viewLifecycleOwner.lifecycleScope.launch {
            s = app.settings.load()
            build()
        }
    }

    private var palette: com.ramzi.design.android.RamziPalette =
        com.ramzi.design.android.RamziSkyClock.now()

    private fun dialogBuilder(): AlertDialog.Builder =
        AlertDialog.Builder(requireContext(), R.style.RamziDialog)

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun build() {
        content.removeAllViews()

        section("المكان والمواقيت")
        group {
            row("المدينة", s.city) { pickCity() }
            row("طريقة الحساب", PrayerMethod.byId(s.method).label) { pickMethod() }
            row("فروق الصلوات", offsetsSummary()) { pickOffsets() }
            row("توقيت الساعة", clockLabel()) { pickClockShift() }
            row("التاريخ الهجري", hijriLabel()) { pickHijriShift() }
        }

        section("الشكل")
        group {
            row("الثيم", themes.firstOrNull { it.first == s.theme }?.second ?: "غامق") { pickTheme() }
            slider("حجم الخط")
        }

        section("الصوت والأذان")
        group {
            toggle("الأذان وقت الصلاة", s.adhanOn) { on ->
                s = s.copy(adhanOn = on)
                commit(silent = true)
            }
            row("اسمع الأذان", if (eg.masaad.app.voice.AdhanPlayer.isPlaying()) "شغال" else "دوس تسمعه") {
                val msg = eg.masaad.app.voice.AdhanPlayer.play(requireContext())
                view?.findViewById<TextView>(R.id.status)?.text = msg
            }
            note("أذان واحد بس، اللي إنت بعته. بيشتغل على صوت الميديا وبينزّل صوت أي حاجة تانية شغالة.")
        }

        section("الإشعارات")
        group {
            toggle("الصوت", s.voice) { s = s.copy(voice = it); commit(silent = true) }
            row("نوع الصوت", VoiceGender.byId(s.voiceGender).label) { pickVoiceGender() }
            toggle("الإشعارات", s.notifications) { s = s.copy(notifications = it); commit(silent = true) }
        }

        section("الخدمة")
        group {
            row("الخدمة", providerLabel()) { pickProvider() }
            row("حالة الخدمات", servicesStatus()) { showServices() }
            row("سرعة ولا جودة", modes.firstOrNull { it.first == s.mode }?.second ?: "سرعة") { pickMode() }
        }

        section("المفاتيح")
        group {
            keyRow("Groq", s.keyGroq) { s = s.copy(keyGroq = it) }
            keyRow("Cohere", s.keyCohere) { s = s.copy(keyCohere = it) }
            keyRow("NVIDIA", s.keyNvidia) { s = s.copy(keyNvidia = it) }
        }

        section("نماذج من كلامك")
        group { samplesArea() }

        /* زر الحفظ: بياخد عرض الشاشة، مش زرار Material */
        val save = TextView(requireContext()).apply {
            id = R.id.save
            text = "احفظ"
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#201A0B"))
            textSize = 16f
            setBackgroundColor(Color.parseColor("#E3B04B"))
            setPadding(0, dp(15), 0, dp(15))
            setOnClickListener { commit(silent = false) }
        }
        content.addView(save, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(22) })

        val status = TextView(requireContext()).apply {
            id = R.id.status
            setTextColor(Color.parseColor("#9C8F78"))
            textSize = 13f
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, 0)
        }
        content.addView(status)

        val note = TextView(requireContext()).apply {
            id = R.id.plugins_note
            setTextColor(Color.parseColor("#9C8F78"))
            textSize = 12f
            setLineSpacing(dp(4).toFloat(), 1f)
            setPadding(0, dp(22), 0, 0)
            text = "محتاج سيرفر ومش متبني هنا: واتساب وتليجرام، وصفحة الصبح اللي بتتولد من الموديل، " +
                "وجزء صندوق الوارد في الكتابة بأسلوبك. المكان جاهز، ومش بندّعي إنهم شغالين."
        }
        content.addView(note)
    }

    /* ---------- بناء الصفوف ---------- */

    private fun section(title: String) {
        val tv = TextView(requireContext()).apply {
            text = title
            setTextColor(palette.metaInk.argb)
            textSize = 13f
            letterSpacing = 0f
            setPadding(dp(48), dp(28), dp(48), dp(4))
        }
        content.addView(tv)
    }

    private fun group(build: GroupScope.() -> Unit) {
        val card = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setBackgroundResource(R.drawable.bg_card)
        }
        val scope = GroupScope(card)
        scope.build()
        content.addView(card, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
    }

    private inner class GroupScope(private val parent: LinearLayout) {

        private fun add(v: View) {
            v.layoutDirection = View.LAYOUT_DIRECTION_RTL
            if (parent.childCount > 0) {
                val line = View(requireContext())
                line.setBackgroundColor(Color.parseColor("#2E2618"))
                parent.addView(line, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1))
            }
            parent.addView(v, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ))
        }

        fun row(label: String, value: String, onClick: () -> Unit) {
            val v = layoutInflater.inflate(R.layout.item_setting_row, parent, false)
            v.findViewById<TextView>(R.id.label).apply {
                text = label
                setTextColor(palette.ink.argb)
            }
            v.findViewById<TextView>(R.id.value).apply {
                text = value
                // القيمة هي الحاجة اللي بتتغير، فهي بلون الساعة؛ العنوان بيفضل هادي
                setTextColor(palette.accent.argb)
            }
            v.setOnClickListener { onClick() }
            add(v)
        }

        fun note(text: String) {
            val tv = TextView(requireContext()).apply {
                this.text = text
                setTextColor(palette.metaInk.argb)
                textSize = 13f
                setPadding(dp(48), dp(2), dp(48), dp(12))
            }
            add(tv)
        }

        fun toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
            val v = layoutInflater.inflate(R.layout.item_setting_row, parent, false)
            v.findViewById<TextView>(R.id.label).text = label
            v.findViewById<TextView>(R.id.value).visibility = View.GONE
            v.findViewById<ImageView>(R.id.chevron).visibility = View.GONE

            val knob = RamziToggle(requireContext()).apply {
                setChecked(checked)
                onChanged = { onChange(it) }
            }
            val lp = LinearLayout.LayoutParams(dp(46), dp(26))
            (v as LinearLayout).addView(knob, lp)
            v.setOnClickListener { knob.setChecked(!knob.checked, fromUser = true) }
            add(v)
        }

        fun slider(label: String) {
            val box = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(14), dp(16), dp(12))
            }
            box.layoutDirection = View.LAYOUT_DIRECTION_RTL
            box.addView(TextView(requireContext()).apply {
                text = label
                setTextColor(Color.parseColor("#F3EBDB"))
                textSize = 16f
            })
            val bar = SeekBar(requireContext()).apply {
                id = R.id.textsize
                max = scales.size - 1
                progress = scales.indexOfFirst { it == s.textScale }.coerceAtLeast(1)
                progressDrawable = resources.getDrawable(R.drawable.slider_track, null)
                thumb = resources.getDrawable(R.drawable.slider_thumb, null)
                // الشريط خط 2dp، مش مستطيل ممتلي: SeekBar بيرسم الـdrawable بارتفاعه هو
                minHeight = dp(2)
                maxHeight = dp(2)
                splitTrack = false
                progressTintList = android.content.res.ColorStateList.valueOf(palette.accent.argb)
                progressBackgroundTintList =
                    android.content.res.ColorStateList.valueOf(palette.ink.withAlpha(0.16f))
                thumbTintList = android.content.res.ColorStateList.valueOf(palette.accent.argb)
                setPadding(0, dp(8), 0, 0)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                        if (fromUser) {
                            s = s.copy(textScale = scales[p.coerceIn(0, scales.size - 1)])
                            commit(silent = true)
                        }
                    }

                    override fun onStartTrackingTouch(sb: SeekBar?) {}
                    override fun onStopTrackingTouch(sb: SeekBar?) {}
                })
            }
            box.addView(bar)
            add(box)
        }

        fun keyRow(label: String, value: String, onChange: (String) -> Unit) {
            val v = layoutInflater.inflate(R.layout.item_setting_row, parent, false)
            v.findViewById<TextView>(R.id.label).text = label
            v.findViewById<TextView>(R.id.value).text = if (value.isBlank()) "مش مضاف" else "مضاف"
            v.setOnClickListener {
                val field = EditText(requireContext()).apply {
                    inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                    setText(value)
                    setSelection(text.length)
                }
                dialogBuilder()
                    .setTitle("مفتاح " + label)
                    .setView(field)
                    .setPositiveButton("احفظ") { _, _ ->
                        onChange(field.text.toString().trim())
                        commit(silent = false)
                    }
                    .setNegativeButton("إلغاء", null)
                    .show()
            }
            add(v)
        }

        fun samplesArea() {
            val field = EditText(requireContext()).apply {
                id = R.id.samples
                setText(s.samples)
                gravity = Gravity.TOP or Gravity.START
                minLines = 4
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                setTextColor(Color.parseColor("#F3EBDB"))
                setHintTextColor(Color.parseColor("#9C8F78"))
                hint = "الصق رسايل كتبتها إنت، وأنا أقلّد أسلوبك"
                setBackgroundColor(Color.TRANSPARENT)
                setPadding(dp(16), dp(14), dp(16), dp(14))
                addTextChangedListener(object : android.text.TextWatcher {
                    override fun afterTextChanged(t: android.text.Editable?) {
                        s = s.copy(samples = t?.toString().orEmpty())
                    }

                    override fun beforeTextChanged(t: CharSequence?, a: Int, b: Int, c: Int) {}
                    override fun onTextChanged(t: CharSequence?, a: Int, b: Int, c: Int) {}
                })
            }
            add(field)
        }
    }

    /* ---------- الاختيارات ---------- */

    private fun pickCity() {
        val names = cities.map { it.name } + "موقع التليفون"
        dialogBuilder()
            .setTitle("المدينة")
            .setItems(names.toTypedArray()) { _, i ->
                if (i < cities.size) {
                    val c = cities[i]
                    s = s.copy(
                        city = c.name, lat = c.lat, lon = c.lon,
                        citySource = "fixed", lastFixedCity = c.name
                    )
                    commit(silent = true)
                } else {
                    useDeviceLocation()
                }
            }
            .setMessage("لو اخترت موقع التليفون، بنحسب بموقعك الحقيقي. لو مفيش تحديد، بنرجع لآخر مدينة اخترتها.")
            .show()
    }

    /** تحديد الموقع مرة واحدة بس، من غير أي تتبع في الخلفية. */
    private fun useDeviceLocation() {
        val ctx = requireContext()
        val fine = android.Manifest.permission.ACCESS_COARSE_LOCATION
        if (androidx.core.content.ContextCompat.checkSelfPermission(ctx, fine) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(fine), 41)
            return
        }
        resolveLocationNow()
    }

    private fun resolveLocationNow() {
        val ctx = requireContext()
        val lm = ctx.getSystemService(android.content.Context.LOCATION_SERVICE) as android.location.LocationManager
        val last = runCatching {
            lm.getLastKnownLocation(android.location.LocationManager.NETWORK_PROVIDER)
                ?: lm.getLastKnownLocation(android.location.LocationManager.GPS_PROVIDER)
        }.getOrNull()
        if (last == null) {
            fallbackToLastCity("مفيش تحديد موقع دلوقتي")
            return
        }
        val city = eg.masaad.app.data.Cities.nearest(last.latitude, last.longitude)
        val resolved = runCatching {
            val geo = android.location.Geocoder(ctx, java.util.Locale("ar"))
            @Suppress("DEPRECATION")
            geo.getFromLocation(last.latitude, last.longitude, 1)?.firstOrNull()
                ?.locality ?: city.name
        }.getOrNull() ?: city.name

        s = s.copy(city = resolved, lat = last.latitude, lon = last.longitude, citySource = "location")
        commit(silent = false)
        view?.findViewById<TextView>(R.id.status)?.text = "بنحسب على موقعك: $resolved"
    }

    private fun fallbackToLastCity(why: String) {
        val back = eg.masaad.app.data.Cities.byName(s.lastFixedCity)
            ?: eg.masaad.app.data.Cities.all.first()
        s = s.copy(city = back.name, lat = back.lat, lon = back.lon, citySource = "fixed")
        commit(silent = true)
        view?.findViewById<TextView>(R.id.status)?.text = "$why، رجعنا لـ${back.name}"
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        if (requestCode == 41) {
            if (grantResults.firstOrNull() == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                resolveLocationNow()
            } else {
                fallbackToLastCity("من غير إذن الموقع")
            }
        }
    }

    /** الساعة الفعلية اللي التطبيق بيحسب بيها دلوقتي، مش مجرد اسم الاختيار */
    private fun clockLabel(): String {
        val zone = java.time.ZoneId.systemDefault()
        val off = java.time.ZonedDateTime.now(zone).offset
        val total = off.totalSeconds / 60
        val sign = if (total < 0) "-" else "+"
        val abs = kotlin.math.abs(total)
        val base = "UTC$sign${abs / 60}" + if (abs % 60 != 0) ":${abs % 60}" else ""
        return when (s.clockShift) {
            0 -> "تلقائي: $base"
            1 -> "ساعة زيادة: $base"
            else -> "ساعة أقل: $base"
        }
    }

    private fun hijriLabel(): String = when (s.hijriShift) {
        0 -> "زي المحسوب"
        1 -> "يوم زيادة"
        2 -> "يومين زيادة"
        -1 -> "يوم أقل"
        else -> "يومين أقل"
    }

    private fun pickHijriShift() {
        val labels = arrayOf("زي المحسوب، أم القرى", "يوم زيادة", "يومين زيادة", "يوم أقل", "يومين أقل")
        val values = intArrayOf(0, 1, 2, -1, -2)
        val today = java.time.LocalDate.now()
        dialogBuilder()
            .setTitle("التاريخ الهجري")
            .setItems(labels) { _, i ->
                s = s.copy(hijriShift = values[i])
                commit(silent = false)
            }
            .setMessage(
                "التاريخ محسوب بتقويم أم القرى، ومصر بتعتمد الرؤية، فممكن يفرق يوم أو يومين.\n" +
                    "النهاردة بالمحسوب: " + eg.masaad.app.util.Hijri.label(today, s.hijriShift) +
                    ": لو غيّرت الإزاحة هيتغيّر في كل الشاشات."
            )
            .show()
    }

    private fun pickClockShift() {
        val labels = arrayOf("تلقائي، ساعة التليفون", "ساعة زيادة", "ساعة أقل")
        val values = intArrayOf(0, 1, -1)
        dialogBuilder()
            .setTitle("توقيت الساعة")
            .setItems(labels) { _, i ->
                s = s.copy(clockShift = values[i])
                commit(silent = false)
            }
            .setMessage("التلقائي بياخد ساعة التليفون ومنطقتها، فالتوقيت الصيفي بيتغيّر لوحده. التصحيح اليدوي بيتطبّق على المواقيت والعدّاد والتذكيرات والأذان مع بعض.")
            .show()
    }

    private fun pickMethod() {
        val m = PrayerMethod.entries
        dialogBuilder()
            .setTitle("طريقة حساب المواقيت")
            .setItems(m.map { it.label }.toTypedArray()) { _, i ->
                s = s.copy(method = m[i].id)
                commit(silent = true)
            }.show()
    }

    /** للتصوير بس: بيفتح نفس منتقي الصوت ويرجّع الحوار عشان يتصوّر. */
    internal var lastVoiceDialog: androidx.appcompat.app.AlertDialog? = null
        private set

    internal fun openVoicePickerForCapture() = pickVoiceGender()

    private fun pickVoiceGender() {
        val current = VoiceGender.byId(s.voiceGender)
        val labels = VoiceGender.entries.map { it.label }.toTypedArray()
        lastVoiceDialog = dialogBuilder()
            .setTitle("نوع الصوت")
            .setSingleChoiceItems(labels, VoiceGender.entries.indexOf(current)) { dialog, which ->
                s = s.copy(voiceGender = VoiceGender.entries[which].id)
                commit(silent = true)
                dialog.dismiss()
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun pickTheme() {
        dialogBuilder()
            .setTitle("الثيم")
            .setItems(themes.map { it.second }.toTypedArray()) { _, i ->
                s = s.copy(theme = themes[i].first)
                commit(silent = false)
            }.show()
    }

    private fun pickMode() {
        dialogBuilder()
            .setTitle("سرعة ولا جودة")
            .setItems(modes.map { it.second }.toTypedArray()) { _, i ->
                s = s.copy(mode = modes[i].first)
                commit(silent = true)
            }.show()
    }

    private fun pickProvider() {
        val names = listOf("تلقائي، سباق وبدائل") +
            app.engine.config.providers.filter { !it.dead }.map { it.name }
        val ids = listOf("auto") + app.engine.config.providers.filter { !it.dead }.map { it.id }
        dialogBuilder()
            .setTitle("الخدمة")
            .setItems(names.toTypedArray()) { _, i ->
                s = s.copy(provider = ids[i])
                commit(silent = true)
            }.show()
    }

    private fun pickOffsets() {
        val labels = arrayOf("الفجر", "الظهر", "العصر", "المغرب", "العشاء")
        val current = intArrayOf(s.offFajr, s.offDhuhr, s.offAsr, s.offMaghrib, s.offIsha)
        val values = labels.mapIndexed { i, l -> "$l: ${current[i]}" }.toTypedArray()
        dialogBuilder()
            .setTitle("فروق الصلوات")
            .setItems(values) { _, i ->
                val field = EditText(requireContext()).apply {
                    inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_SIGNED
                    setText(current[i].toString())
                }
                dialogBuilder()
                    .setTitle("فرق " + labels[i] + " بالدقايق")
                    .setView(field)
                    .setPositiveButton("احفظ") { _, _ ->
                        val v = field.text.toString().trim().toIntOrNull() ?: 0
                        s = when (i) {
                            0 -> s.copy(offFajr = v)
                            1 -> s.copy(offDhuhr = v)
                            2 -> s.copy(offAsr = v)
                            3 -> s.copy(offMaghrib = v)
                            else -> s.copy(offIsha = v)
                        }
                        commit(silent = true)
                    }
                    .setNegativeButton("إلغاء", null)
                    .show()
            }.show()
    }

    private fun offsetsSummary(): String {
        val o = s.offsets()
        val any = o.values.any { it != 0 }
        return if (any) "متظبطة" else "زي الأصل"
    }

    /** سطر واحد بالمصري: كام خدمة شغالة دلوقتي، ومين اللي رد آخر مرة. */
    private fun servicesStatus(): String {
        val (up, total) = app.engine.usableNow(s)
        val last = app.engine.lastAnswerName()
        return if (last.isNullOrBlank()) "$up من $total متاحة"
        else "$up من $total متاحة، آخر رد من $last"
    }

    /** كل خدمة وحالتها بالعربي، وزرار يمسح التهدئة. */
    private fun showServices() {
        val ids = app.engine.chain(s)
        val lines = ids.map { pid ->
            val name = app.engine.config.byId(pid)?.name ?: pid
            val until = app.engine.cooldownUntil(pid)
            if (until > System.currentTimeMillis()) {
                val mins = ((until - System.currentTimeMillis()) / 60000L).coerceAtLeast(1L)
                "$name: مستنية $mins دقيقة"
            } else {
                "$name: متاحة"
            }
        }
        androidx.appcompat.app.AlertDialog.Builder(requireContext(), R.style.RamziDialog)
            .setTitle("الخدمات")
            .setMessage(
                lines.joinToString("\n") +
                    "\n\nالخدمات دي كلها مجانية ومن غير مفتاح. لو ضفت مفتاح، بتتحط قبليها في الطابور." +
                    "\nمفيش أي بيانات بتتبعت لغيرها."
            )
            .setPositiveButton("تمام", null)
            .setNeutralButton("امسح التهدئة") { _, _ ->
                app.engine.clearCooldowns()
                build()
            }
            .show()
    }

    private fun providerLabel(): String =
        if (s.provider == "auto") "تلقائي"
        else app.engine.config.byId(s.provider)?.name ?: "تلقائي"

    private fun commit(silent: Boolean) {
        viewLifecycleOwner.lifecycleScope.launch {
            app.settings.save(s)
            runCatching { PrayerWidget.refresh(requireContext()) }
            if (silent) {
                build()
            } else {
                view?.findViewById<TextView>(R.id.status)?.text = "اتحفظ"
                activity?.recreate()
            }
        }
    }
}
