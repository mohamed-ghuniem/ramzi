package eg.masaad.app.prayday.engine

import eg.masaad.app.prayday.model.SlotKind
import eg.masaad.app.prayday.port.ArabicPort
import eg.masaad.app.prayday.port.Prayer

/**
 * Every user-facing string this module can produce. All Egyptian Arabic, all digits through
 * ArabicPort. The Arabic-only guard test walks this object's output.
 */
object Copy {

    fun duration(minutes: Int, ar: ArabicPort): String {
        if (minutes < 1) return "أقل من دقيقة"
        if (minutes == 1) return "دقيقة"
        if (minutes == 2) return "دقيقتين"
        if (minutes < 11) return "${ar.digits(minutes)} دقايق"
        if (minutes < 60) return "${ar.digits(minutes)} دقيقة"
        if (minutes == 60) return "ساعة"
        if (minutes < 120) return "ساعة و${duration(minutes - 60, ar)}"
        if (minutes == 120) return "ساعتين"
        val hours = minutes / 60
        val rest = minutes % 60
        val hoursText = if (hours < 11) "${ar.digits(hours)} ساعات" else "${ar.digits(hours)} ساعة"
        return if (rest == 0) hoursText else "$hoursText و${duration(rest, ar)}"
    }

    fun count(n: Int, ar: ArabicPort): String = when {
        n == 1 -> "حاجة واحدة"
        n == 2 -> "حاجتين"
        n in 3..10 -> "${ar.digits(n)} حاجات"
        else -> "${ar.digits(n)} حاجة"
    }

    fun prayerNow(prayer: Prayer) = "${prayer.ar} دلوقتي"
    fun beforeFajrHeadline() = "قبل الفجر"
    fun afterIshaHeadline() = "بعد العشاء"
    fun prayerSoon(prayer: Prayer, minutes: Int, ar: ArabicPort) = "${prayer.ar} بعد ${duration(minutes, ar)}"
    fun slotHeadline(slot: SlotKind) = slot.ar
    fun leftUntil(prayer: Prayer, minutes: Int, ar: ArabicPort) = "فاضل ${duration(minutes, ar)} على ${prayer.ar}"

    fun sublinePrayerNow() = "اقضي الصلاة الأول، وبعدها نشوف اللي بعدها"
    fun sublineSoon() = "الوقت اللي فاضل مش كفاية غير لحاجة صغيرة"
    fun sublineBeforeFajr() = "الدنيا لسه هادية واليوم ما بدأش، خد وقتك"
    fun sublineAfterIsha() = "خلاص النهاردة، اللي فاضل هو الليل بس"
    fun sublineInSlot(slot: SlotKind) = "كل حاجة ليها وقتها ${slot.ar}"

    fun emptySlot() = "مفيش حاجة في الوقت ده"
    fun nothingInSlot() = "مفيش حاجة"
    fun nextSlotTitle() = "بعده"
    fun wontMakeItTitle() = "مش هتلحق تخلصه"
    fun wontMakeItBody(title: String, need: Int, have: Int, ar: ArabicPort) =
        "«$title» محتاج ${duration(need, ar)} وفاضل ${duration(have, ar)}"
    fun slotRange(start: String, end: String) = "$start إلى $end"
    fun wontMakeIt() = "مش هتلحق"
    fun done() = "خلصت"
    fun leftInDay(n: Int, ar: ArabicPort) = "فاضل ${count(n, ar)} على اليوم كله"
    fun carryOver(n: Int, ar: ArabicPort) = "فات من النهار ${count(n, ar)}"
    fun fajrTomorrow(clock: String) = "فجر بكرة $clock"

    fun shortTitle() = "الوقت مش كفاية"
    fun shortBody(need: Int, have: Int, ar: ArabicPort) =
        "محتاج ${duration(need, ar)} وفاضل ${duration(have, ar)}"

    fun offerToSlot(itemTitle: String, target: SlotKind) = "انقل «$itemTitle» لـ${target.shortAr}"
    fun offerToTomorrow(itemTitle: String) = "انقل «$itemTitle» لبعد الفجر"
    fun moveButton(target: SlotKind) = "انقل لـ${target.shortAr}"
    fun moveButtonTomorrow() = "انقل لبعد الفجر"
    fun movedToSlot(itemTitle: String, target: SlotKind) = "نقلت «$itemTitle» لـ${target.shortAr}"
    fun movedToTomorrow(itemTitle: String) = "نقلت «$itemTitle» لبعد الفجر"

    fun shiftLine(prayer: Prayer, minutes: Int, ar: ArabicPort): String {
        val verb = if (minutes > 0) "اتأخر" else "اتقدم"
        val size = kotlin.math.abs(minutes)
        val amount = when (size) {
            1 -> "دقيقة"
            2 -> "دقيقتين"
            else -> "${ar.digits(size)} دقايق"
        }
        return "${prayer.ar} $verb $amount عن إمبارح"
    }
}
