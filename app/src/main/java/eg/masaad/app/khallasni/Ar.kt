package eg.masaad.app.khallasni

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Every word the page shows lives here, in Egyptian Arabic. Nothing else in this
 * module builds a user-facing sentence, which is what lets a test prove that the
 * screen carries no English. Digits come from [Nums], never from a local format.
 */
object Ar {

    const val TITLE = "خلصني من النهاردة"
    const val SUBTITLE = "بص على اللي محتاجك، والباقي أنا عملته"

    const val SECTION_DONE = "خلصتهالك"
    const val SECTION_MUST = "اللي محتاجك انت"
    const val SECTION_CANT = "حاجات معرفتش أوصلها"

    const val DONE_EMPTY = "مفيش حاجة خلصتها لوحدي"
    const val ALL_CLEAR = "مفيش حاجة معلقة. اقعد مرتاح."
    const val NOTHING_FOUND = "مفيش حاجة معلقة النهاردة"

    const val REASON_TODAY = "آخر ميعاد النهاردة"
    const val REASON_TOMORROW = "ميعاده بكرة"
    const val REASON_LATER = "مش مستعجل"
    const val REASON_OVERDUE = "متأخر عن ميعاده"
    const val REASON_HARD_LATER = "ميعاده بعيد ومش هينفع يتأجل"

    const val WHY_PAY = "مش هينفع أدفع من غير موافقتك"
    const val WHY_REPLY = "الرد جاهز، بس مش هبعته بدالك"
    const val WHY_GO = "مش هينفع أروح بدالك"
    const val WHY_APPROVAL = "محتاج موافقتك قبل ما أتحرك"
    const val WHY_IN_PERSON = "محتاج تروح بنفسك"
    const val WHY_WAITING = "حد مستني منك حاجة"
    const val WHY_HIM = "محتاجك انت"

    const val NO_SOURCE = "مش لاقي المصدر بتاع الحاجة دي"
    const val ACTION_BROKE = "حاولت ومش عارف أكملها"

    const val REFRESH = "حدّث"
    const val PRAYER_NONE = ""

    /** Static strings, for the test that keeps English out of the screen. */
    val staticStrings: List<String> = listOf(
        TITLE, SUBTITLE, SECTION_DONE, SECTION_MUST, SECTION_CANT, DONE_EMPTY, ALL_CLEAR,
        NOTHING_FOUND, REASON_TODAY, REASON_TOMORROW, REASON_LATER, REASON_OVERDUE,
        WHY_PAY, WHY_REPLY, WHY_GO, WHY_APPROVAL, WHY_IN_PERSON, WHY_WAITING, WHY_HIM,
        NO_SOURCE, ACTION_BROKE, REFRESH, REASON_HARD_LATER
    )

    fun headline(doneCount: Int, mustDoCount: Int): String = when {
        doneCount == 0 && mustDoCount == 0 -> NOTHING_FOUND
        mustDoCount == 0 -> "خلصتلك ${Nums.digits(doneCount)} ومفيش حاجة فاضلة عليك"
        doneCount == 0 -> "فاضل ${Nums.digits(mustDoCount)} محتاجينك"
        else -> "خلصتلك ${Nums.digits(doneCount)}، وفاضل ${Nums.digits(mustDoCount)} محتاجينك"
    }

    fun subline(now: Instant, zone: ZoneId): String {
        val zoned = now.atZone(zone)
        return "النهاردة ${Nums.fullDay(zoned.toLocalDate())}، الساعة ${Nums.clock(zoned.toLocalTime())}"
    }

    /** Where we are in the day, in prayer names, straight from PrayerSense. */
    fun prayerLine(day: DaySense, now: Instant): String? {
        val current = day.currentNameAr(now)
        val next = day.nextNameAr(now)
        val minutes = day.minutesToNext(now)
        return when {
            current != null && next != null && minutes != null ->
                "احنا في $current، وفاضل ${Nums.digits(minutes)} دقيقة على $next"
            current != null && next != null -> "احنا في $current، واللي بعده $next"
            current != null -> "احنا في $current"
            next != null -> "اللي جاي $next"
            else -> null
        }
    }

    fun tail(count: Int): String =
        "وفاضل ${Nums.digits(count)} حاجات مش مستعجلة، هعرضهم لما تطلب"

    fun sourceUnreadable(nameAr: String): String = "$nameAr مش راضية تفتح دلوقتي"

    fun reasonOverdueHard(days: Long): String = when {
        days <= 1L -> "فاته الميعاد ومش هينفع يتأجل"
        else -> "فاته بـ${Nums.digits(days)} يوم ومش هينفع يتأجل"
    }

    fun reasonOverdueMoney(days: Long): String = when {
        days <= 1L -> "متأخر وفيه فلوس"
        else -> "متأخر ${Nums.digits(days)} يوم وفيه فلوس"
    }

    fun reasonOverdueDays(days: Long): String = when {
        days <= 1L -> REASON_OVERDUE
        else -> "متأخر ${Nums.digits(days)} يوم"
    }

    fun reasonPromise(personNameAr: String): String = "وعدت $personNameAr بيها"

    fun reasonMoney(amountEgp: Long): String = "فيها ${Nums.digits(amountEgp)} جنيه"

    fun reasonWeekday(day: DayOfWeek): String = "ميعاده ${Nums.weekday(day)}"

    /** One short line for what the app already did and what is still on him. */
    fun preparedLine(receiptAr: String, remainingAr: String): String = "$receiptAr، $remainingAr"

    /** One short line for why this item is his and not the app's. */
    fun whyYou(item: PendingItem): String {
        val stated = item.blockedReasonAr
        if (stated != null) return stated
        return when {
            item.autoAction == AutoActionKind.NEEDS_APPROVAL && item.amountEgp != null -> WHY_PAY
            item.autoAction == AutoActionKind.NEEDS_APPROVAL && item.kind == SourceKind.MESSAGES -> WHY_REPLY
            item.autoAction == AutoActionKind.NEEDS_APPROVAL && item.kind == SourceKind.PROMISES -> WHY_GO
            item.autoAction == AutoActionKind.NEEDS_APPROVAL -> WHY_APPROVAL
            item.autoAction == AutoActionKind.IMPOSSIBLE -> WHY_IN_PERSON
            item.personNameAr != null -> WHY_WAITING
            else -> WHY_HIM
        }
    }

    /** Small print under a line: money, when, and how long it takes. */
    fun meta(item: PendingItem, now: Instant, zone: ZoneId): String? {
        val parts = ArrayList<String>()
        val amount = item.amountEgp
        if (amount != null && amount > 0L) parts += "${Nums.digits(amount)} جنيه"
        val due = item.dueAt
        if (due != null) parts += dueLabel(due, now, zone)
        if (item.effortMinutes in 1..5) parts += "بياخد ${Nums.digits(item.effortMinutes)} دقايق"
        return if (parts.isEmpty()) null else parts.joinToString(" · ")
    }

    fun dueLabel(dueAt: Instant, now: Instant, zone: ZoneId): String {
        val today = now.atZone(zone).toLocalDate()
        val due = dueAt.atZone(zone)
        val days = ChronoUnit.DAYS.between(today, due.toLocalDate())
        val dayPart = when (days) {
            0L -> "النهاردة"
            1L -> "بكرة"
            -1L -> "امبارح"
            else -> Nums.fullDay(due.toLocalDate())
        }
        val time = due.toLocalTime()
        return if (time.hour == 0 && time.minute == 0) dayPart else "$dayPart ${Nums.clock(time)}"
    }
}
