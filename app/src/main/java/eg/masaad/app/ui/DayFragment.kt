package eg.masaad.app.ui

import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import eg.masaad.app.MasaadApp
import eg.masaad.app.R
import eg.masaad.app.prayday.AppDayPorts
import eg.masaad.app.prayday.data.toAgendaItem
import eg.masaad.app.prayday.engine.Copy
import eg.masaad.app.prayday.engine.DayEngine
import eg.masaad.app.prayday.model.NowView
import eg.masaad.app.prayday.model.SlotKind
import com.ramzi.design.android.ActionWordView
import com.ramzi.design.android.MomentBlockView
import com.ramzi.design.android.PrayerAnchor
import com.ramzi.design.android.VerticalPrayerAxisView
import com.ramzi.design.android.RamziChromeView
import com.ramzi.design.android.RamziRowView
import com.ramzi.design.android.RamziPalette
import com.ramzi.design.android.RamziSkyClock
import com.ramzi.design.android.SkyDrawable
import eg.masaad.app.prayday.port.Prayer
import eg.masaad.app.util.Arabic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId

/**
 * اليوم بشكل صلاة: ست فراغات بين الصلوات، والوحدة هي اللي بتحسب وترتب.
 * الشاشة دي بترسم اللي المحرّك رجّعه، ومبتحسبش ولا بترتب حاجة بنفسها.
 */
class DayFragment : Fragment() {

    private val app by lazy { requireActivity().application as MasaadApp }
    private var job: Job? = null
    private var fixtureMode = false
    private var lastView: NowView? = null

    private val ports by lazy { AppDayPorts { app.settings.cached } }
    private val engine by lazy { DayEngine(ports, ports) }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, saved: Bundle?): View =
        inflater.inflate(R.layout.fragment_day, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        refresh()
    }

    private val ticker = object : Runnable {
        override fun run() {
            if (!fixtureMode) refresh()
            handler.postDelayed(this, 60_000L)
        }
    }
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())

    override fun onResume() {
        super.onResume()
        if (!fixtureMode) refresh()
        handler.removeCallbacks(ticker)
        handler.postDelayed(ticker, 60_000L)
    }

    override fun onPause() {
        handler.removeCallbacks(ticker)
        super.onPause()
    }

    override fun onDestroyView() {
        job?.cancel()
        super.onDestroyView()
    }

    fun refresh() {
        val v = view ?: return
        job?.cancel()
        job = viewLifecycleOwner.lifecycleScope.launch {
            val out = withContext(Dispatchers.IO) {
                runCatching {
                    val items = app.db.dayItems().pending().map { it.toAgendaItem() }
                    engine.now(Instant.now(), items)
                }
            }
            if (view != null && !fixtureMode) {
                out.onSuccess { render(v, it) }
                out.onFailure { renderError(v) }
            }
        }
    }

    private fun renderError(v: View) {
        v.findViewById<MomentBlockView>(R.id.moment).apply {
            contextLine = "جرّب تحدّث الصفحة بعد شوية"
            displayLine = "مش عارف أرتّب اليوم دلوقتي"
        }
        v.findViewById<LinearLayout>(R.id.items).removeAllViews()
        v.findViewById<View>(R.id.banner).visibility = View.GONE
        v.findViewById<TextView>(R.id.foot).text = ""
    }

    private fun render(v: View, now: NowView) {
        lastView = now
        val zone = ZoneId.systemDefault()

        // السطح هو السما، وكل حبر في الصفحة محسوب على اللون اللي بيتقرا عليه
        val palette = RamziSkyClock.now(now.now.toEpochMilli())
        v.findViewById<View>(R.id.day_root).background = SkyDrawable(palette)

        v.findViewById<RamziChromeView>(R.id.chrome).apply {
            this.palette = palette
            clock = ports.clock(now.now, zone)
            setOnClickListener {
                (activity as? eg.masaad.app.MainActivity)?.openDestinations()
            }
        }
        v.findViewById<MomentBlockView>(R.id.moment).apply {
            this.palette = palette
            // السطر الصغير تحت العنوان، مش في صف الساعة جنب «رمزي»
            contextBelow = true
            contextLine = now.subline
            displayLine = now.headline
        }
        paintAxis(v, now, palette, zone)

        val items = v.findViewById<LinearLayout>(R.id.items)
        items.removeAllViews()
        v.findViewById<TextView>(R.id.section_now).setTextColor(palette.metaInk.argb)
        v.findViewById<TextView>(R.id.foot).setTextColor(palette.metaInk.argb)
        val shown = now.itemsInSlot
        val leftCount = shown.count { !it.item.done }
        v.findViewById<TextView>(R.id.section_now).text =
            if (leftCount == 0) "مفيش حاجة فاضلة " + now.slot.name
            else "اللي " + now.slot.name + "، فاضل " + Copy.count(leftCount, ports)
        if (shown.isEmpty()) {
            val tv = TextView(requireContext())
            tv.visibility = View.GONE
            tv.text = Copy.emptySlot()
            tv.setTextColor(palette.metaInk.argb)
            tv.textSize = 14f
            tv.setPadding(2, 10, 2, 10)
            items.addView(tv)
        }
        shown.forEach { placed ->
            val row = RamziRowView(requireContext())
            row.palette = palette
            row.title = placed.item.title
            row.meta = Copy.duration(placed.item.minutes, ports)
            row.warning = if (placed.fits) null else "مش هتلحق"
            row.done = placed.item.done
            row.setOnClickListener { toggleDone(placed.item.id) }
            items.addView(row, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT,
            ))
        }

        val banner = v.findViewById<View>(R.id.banner)
        val offer = now.offer
        if (offer == null) {
            banner.visibility = View.GONE
        } else {
            banner.visibility = View.VISIBLE
            v.findViewById<TextView>(R.id.banner_title).apply {
                text = "مش هتلحق تخلصه"
                setTextColor(palette.ink.argb)
            }
            v.findViewById<TextView>(R.id.banner_body).apply {
                text = Copy.wontMakeItBody(offer.itemTitle, offer.minutes, now.minutesLeftInSlot, ports)
                setTextColor(palette.ink2.argb)
            }
            v.findViewById<ActionWordView>(R.id.banner_action).apply {
                this.palette = palette
                text = "انقل " + (offer.to?.shortAr ?: "لبكرة")
                setOnClickListener { move(offer.itemId, offer.to) }
            }
        }

        v.findViewById<TextView>(R.id.foot).apply {
            text = "فجر بكرة " + ports.clock(now.fajrTomorrow, zone)
            setTextColor(palette.metaInk.argb)
        }
    }

    /**
     * خيط اليوم: الست صلوات على دقايقها من نص الليل لنص الليل، واللي احنا فيه بلون
     * الساعة. الصلاة اللي فتحت الفراغ الحالي هي المضيئة.
     */
    private fun paintAxis(v: View, now: NowView, palette: RamziPalette, zone: ZoneId) {
        val times = now.plan.times
        val dayStart = times.day.atStartOfDay(times.zone).toInstant()
        val nowMinute = (now.now.atZone(times.zone).toLocalTime().toSecondOfDay() / 60)
        val anchors = Prayer.entries.map { prayer ->
            val at = times.at(prayer).atZone(times.zone)
            PrayerAnchor(
                name = prayer.ar,
                timeLabel = ports.clock(times.at(prayer), zone),
                minuteOfDay = at.toLocalTime().toSecondOfDay() / 60,
                threadColor = palette.thread.argb,
                isCurrent = prayer == now.slot.opensWith,
            )
        }
        val nowMinuteFloat = now.now.atZone(times.zone).toLocalTime().let {
            it.hour * 60f + it.minute + it.second / 60f
        }
        v.findViewById<VerticalPrayerAxisView>(R.id.axis).apply {
            this.palette = palette
            this.dayStartMillis = dayStart.toEpochMilli()
            this.anchors = anchors
            this.nowMinuteFloat = nowMinuteFloat
        }
    }

    private fun toggleDone(id: String) {
        viewLifecycleOwner.lifecycleScope.launch {
            val now = System.currentTimeMillis()
            val current = app.db.dayItems().pending().firstOrNull { it.id == id }
            app.db.dayItems().setDone(id, current?.done != true, now)
            refresh()
        }
    }

    private fun move(id: String, to: SlotKind?) {
        viewLifecycleOwner.lifecycleScope.launch {
            app.db.dayItems().moveToSlot(id, (to ?: SlotKind.DAWN).name, System.currentTimeMillis())
            refresh()
        }
    }

    /** للتصوير: نفس المسار، ببيانات ثابتة */
    internal fun renderFixture() {
        val v = view ?: return
        fixtureMode = true
        job?.cancel()
        val items = listOf(
            eg.masaad.app.prayday.model.AgendaItem("a", "مشتريات البيت", 40, SlotKind.AFTERNOON),
            eg.masaad.app.prayday.model.AgendaItem("b", "مراجعة عقد الشقة", 45, SlotKind.AFTERNOON)
        )
        val now = engine.now(Instant.parse("2026-12-14T13:05:00Z"), items)
        render(v, now)
    }
}
