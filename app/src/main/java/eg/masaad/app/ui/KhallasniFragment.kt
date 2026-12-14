package eg.masaad.app.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import eg.masaad.app.MasaadApp
import eg.masaad.app.R
import eg.masaad.app.khallasni.ActionLedger
import eg.masaad.app.khallasni.Khallasni
import eg.masaad.app.khallasni.DoneLine
import eg.masaad.app.khallasni.KhallasniPage
import eg.masaad.app.khallasni.MustDoLine
import eg.masaad.app.khallasni.Urgency
import eg.masaad.app.khallasni.PagePolicy
import eg.masaad.app.khallasni.PendingCollector
import eg.masaad.app.khallasni.PrayerDaySense
import eg.masaad.app.khallasni.RankPolicy
import eg.masaad.app.khallasni.RemindersSource
import eg.masaad.app.khallasni.UrgencyRanker
import eg.masaad.app.khallasni.store.KhallasniRoomStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant

/**
 * خلصني من النهاردة: الصفحة اللي بتقرا المحرّك بتاع الوحدة وبتعرضها بواجهة التطبيق.
 * المحرّك هو اللي بيرتب ويقرر، والشاشة دي مبتحسبش ولا بترتب حاجة بنفسها.
 */
class KhallasniFragment : Fragment() {

    private val app by lazy { requireActivity().application as MasaadApp }
    private var job: Job? = null
    private var fixtureMode = false

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, saved: Bundle?): View =
        inflater.inflate(R.layout.fragment_khallasni, container, false)

    private var palette: com.ramzi.design.android.RamziPalette =
        com.ramzi.design.android.RamziSkyClock.now()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        palette = com.ramzi.design.android.RamziSkyClock.now()
        view.findViewById<View>(R.id.root_khallasni).background =
            com.ramzi.design.android.SkyDrawable(palette)
        val now = java.time.LocalTime.now()
        view.findViewById<com.ramzi.design.android.RamziChromeView>(R.id.chrome).apply {
            this.palette = palette
            clock = eg.masaad.app.util.Arabic.clock(now.hour, now.minute)
        }
        view.findViewById<com.ramzi.design.android.MomentBlockView>(R.id.title).apply {
            this.palette = palette
            contextBelow = true
            contextLine = "بص على اللي محتاجك، والباقي أنا عملته"
            displayLine = "خلصني من النهاردة"
        }
        refresh()
    }

    override fun onDestroyView() {
        job?.cancel()
        super.onDestroyView()
    }

    private fun engine(): Khallasni {
        val day = PrayerDaySense { app.settings.cached }
        return Khallasni(
            collector = PendingCollector(
                listOf(
                    RemindersSource(app.db.reminders()),
                    eg.masaad.app.papers.PaperLinks.Source(app.db.papers(), day.zone)
                )
            ),
            ledger = ActionLedger(KhallasniRoomStore(app.db.khallasniReceipts())),
            ranker = UrgencyRanker(RankPolicy(zone = day.zone), day),
            day = day,
            policy = PagePolicy(maxLines = 8, maxAutoActions = 12)
        )
    }

    private fun refresh() {
        val v = view ?: return
        job?.cancel()
        job = viewLifecycleOwner.lifecycleScope.launch {
            val page = withContext(Dispatchers.IO) {
                runCatching { engine().run(Instant.now()) }
            }
            if (view != null && !fixtureMode) {
                page.onSuccess { render(v, it) }
                page.onFailure { render(v, null) }
            }
        }
    }

    /** للتصوير: صفحة ثابتة بنفس شكل الصفحة الحقيقية، عشان الشاشة تتراجع بالعين */
    internal fun renderFixturePage() = renderFixtureAt(Instant.parse("2026-12-14T14:04:00Z").toEpochMilli())

    /** Same screen, a given instant: the palette, the chrome and the moment all move with it. */
    internal fun renderFixtureAt(epochMillis: Long) {
        val v = view ?: return
        fixtureMode = true
        job?.cancel()
        palette = com.ramzi.design.android.skyAt(epochMillis, 0)
        v.findViewById<View>(R.id.root_khallasni).background =
            com.ramzi.design.android.SkyDrawable(palette)
        val local = java.time.Instant.ofEpochMilli(epochMillis).atZone(java.time.ZoneId.systemDefault())
        v.findViewById<com.ramzi.design.android.RamziChromeView>(R.id.chrome).apply {
            this.palette = palette
            clock = eg.masaad.app.util.Arabic.clock(local.hour, local.minute)
        }
        v.findViewById<com.ramzi.design.android.MomentBlockView>(R.id.title).apply {
            this.palette = palette
        }
        val now = Instant.ofEpochMilli(epochMillis)
        render(
            v,
            KhallasniPage(
                generatedAt = now,
                headlineAr = "خلصتلك 2، وفاضل 3 محتاجينك",
                sublineAr = "النهاردة، الساعة " + eg.masaad.app.util.Arabic.clock(local.hour, local.minute),
                prayerLineAr = "",
                done = listOf(
                    DoneLine("papers-1", "نزّلت كشف نوفمبر من البنك وحفظته في الورق", "كشف حساب نوفمبر للمحاسب"),
                    DoneLine("money-1", "سجلت 180 جنيه غاز في مصاريف نوفمبر", "فاتورة الغاز اتسجلت")
                ),
                mustDo = listOf(
                    MustDoLine(
                        1, "reminder-3", "رخصة العربية بتخلص النهاردة", null,
                        "محتاج تروح بنفسك", "آخر ميعاد النهاردة", "النهاردة 18:00", Urgency.TODAY
                    ),
                    MustDoLine(
                        2, "reminder-7", "أدفع فاتورة النت", null,
                        "محتاجك انت", "متأخر 4 يوم", "640 جنيه، بياخد 5 دقايق", Urgency.OVERDUE
                    ),
                    MustDoLine(
                        3, "reminder-9", "أكلم مها عن فواتير الشهر", null,
                        "حد مستني منك حاجة", "ميعاده بكرة", "بكرة 13:00", Urgency.TOMORROW
                    )
                ),
                tailAr = "وفاضل 2 حاجات مش مستعجلة، هعرضهم لما تطلب",
                hiddenCount = 2,
                unreadable = emptyList(),
                allClear = false
            )
        )
    }

    /** نفس الصفحة في وقت مفيش فيه حاجة: الفراغ هو اللي بيتصوّر. */
    internal fun renderEmptyFixtureAt(epochMillis: Long) {
        val v = view ?: return
        fixtureMode = true
        job?.cancel()
        palette = com.ramzi.design.android.skyAt(epochMillis, 0)
        v.findViewById<View>(R.id.root_khallasni).background =
            com.ramzi.design.android.SkyDrawable(palette)
        val local = java.time.Instant.ofEpochMilli(epochMillis).atZone(java.time.ZoneId.systemDefault())
        v.findViewById<com.ramzi.design.android.RamziChromeView>(R.id.chrome).apply {
            this.palette = palette
            clock = eg.masaad.app.util.Arabic.clock(local.hour, local.minute)
        }
        v.findViewById<com.ramzi.design.android.MomentBlockView>(R.id.title).apply {
            this.palette = palette
            contextLine = "مفيش حاجة معلقة ولا حاجة مستنية"
            displayLine = "خلصت النهاردة"
        }
        render(
            v,
            KhallasniPage(
                generatedAt = Instant.ofEpochMilli(epochMillis),
                headlineAr = "خلصت النهاردة",
                sublineAr = "مفيش حاجة معلقة ولا حاجة مستنية",
                prayerLineAr = "",
                done = emptyList(),
                mustDo = emptyList(),
                tailAr = "",
                hiddenCount = 0,
                unreadable = emptyList(),
                allClear = true
            )
        )
    }

    private fun render(v: View, page: KhallasniPage?) {
        val moment = v.findViewById<com.ramzi.design.android.MomentBlockView>(R.id.title)
        val prayer = v.findViewById<TextView>(R.id.prayer_line)
        val content = v.findViewById<LinearLayout>(R.id.content)
        val tail = v.findViewById<TextView>(R.id.tail)
        content.removeAllViews()

        if (page == null) {
            moment.contextLine = "جرّب تحدّث تاني بعد شوية"
            moment.displayLine = "مش عارف أجمّع اللي محتاجك دلوقتي"
            prayer.visibility = View.GONE
            tail.visibility = View.GONE
            return
        }

        moment.contextLine = page.sublineAr
        moment.displayLine = page.headlineAr
        prayer.setTextColor(palette.metaInk.argb)
        prayer.text = page.prayerLineAr
        prayer.visibility = if (page.prayerLineAr.isNullOrBlank()) View.GONE else View.VISIBLE

        val nothingAtAll = page.done.isEmpty() && page.mustDo.isEmpty() && page.unreadable.isEmpty()

        if (page.done.isNotEmpty()) {
            content.addView(section(content, "خلصتهالك"))
            page.done.forEach { line ->
                val row = LayoutInflater.from(requireContext())
                    .inflate(R.layout.item_khallasni_done, content, false)
                row.findViewById<TextView>(R.id.done_line).text = line.titleAr
                row.findViewById<TextView>(R.id.done_receipt).text = line.receiptAr
                content.addView(row)
            }
        }

        if (page.mustDo.isNotEmpty()) {
            content.addView(section(content, "اللي محتاجك انت"))
            page.mustDo.forEach { line ->
                val row = LayoutInflater.from(requireContext())
                    .inflate(R.layout.item_khallasni, content, false)
                row.findViewById<TextView>(R.id.title).apply {
                    text = line.titleAr
                    setTextColor(palette.ink.argb)
                }
                val why = row.findViewById<TextView>(R.id.why)
                why.text = line.whyYouAr
                why.visibility = if (line.whyYouAr.isBlank()) View.GONE else View.VISIBLE
                val reason = row.findViewById<TextView>(R.id.reason)
                reason.text = line.reasonAr
                reason.visibility = if (line.reasonAr.isBlank()) View.GONE else View.VISIBLE
                val meta = row.findViewById<TextView>(R.id.meta)
                meta.text = line.metaAr.orEmpty()
                meta.visibility = if (line.metaAr.isNullOrBlank()) View.GONE else View.VISIBLE
                content.addView(row)
            }
        }

        if (page.unreadable.isNotEmpty()) {
            content.addView(section(content, "حاجات معرفتش أوصلها"))
            page.unreadable.forEach { line ->
                val tv = TextView(requireContext())
                tv.text = line
                tv.setTextColor(0xFFE38B4B.toInt())
                tv.textSize = 13f
                tv.setPadding(0, 6, 0, 6)
                content.addView(tv)
            }
        }

        tail.text = page.tailAr
        tail.visibility = if (page.tailAr.isNullOrBlank()) View.GONE else View.VISIBLE

        /* الفراغ مش فاضي: لما مفيش حاجة، الجملة بتقعد في نص الفراغ نفسه، بجمله كاملة
           فيها فعل، وبنفس حبر الكلام مش بلون الميتا. الشاشة اللي تحت النص فاضية
           بتبان غلط، مهما كان النص اللي فوقها صح. */
        if (nothingAtAll || page.allClear) {
            val sentence = TextView(requireContext())
            sentence.text = if (nothingAtAll) {
                "مفيش حاجة محتاجة منك النهاردة. ارتاح، وأنا هقولك أول ما يبقى فيه حاجة."
            } else {
                "خلصت كل اللي كان معلّق. ارتاح، وأنا هقولك أول ما يبقى فيه حاجة."
            }
            sentence.setTextColor(palette.ink.argb)
            sentence.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 20f)
            sentence.gravity = android.view.Gravity.CENTER
            sentence.setLineSpacing(0f, 1.35f)
            val side = (resources.displayMetrics.density * 8f).toInt()
            sentence.setPadding(side, 0, side, 0)
            // الفراغ كله بيتقفل: الجملة بتاخد ارتفاع المحتوى كله وتقعد في نصه،
            // بدل ما تفضل ملزوقة تحت العنوان و 1500 بكسل تحتها فاضية.
            content.addView(sentence, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT
            ))
        }
    }

    private fun section(parent: LinearLayout, label: String): TextView {
        val tv = TextView(requireContext())
        tv.text = label
        tv.setTextColor(0xFF9C8F78.toInt())
        tv.textSize = 11f
        tv.letterSpacing = 0f
        tv.setPadding(2, 20, 2, 10)
        return tv
    }
}
