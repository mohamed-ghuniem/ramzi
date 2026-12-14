package eg.masaad.app.khallasni

import eg.masaad.app.data.ReminderDao
import java.time.Duration
import java.time.Instant

/**
 * مصدر التذكيرات: التذكيرات اللي عنده دلوقتي، في نافذة اليوم.
 * مفيش فعل تلقائي هنا: التذكير بيتعمل بنفسه، فالتطبيق بيقوله إنه محتاجه ومش بيعمله بداله.
 */
class RemindersSource(private val dao: ReminderDao) : PendingSource {

    override val id: String = "reminders"

    override val nameAr: String = "التذكيرات"

    override suspend fun pending(now: Instant, window: Duration): List<PendingItem> {
        val until = now.plus(window).toEpochMilli()
        return dao.pendingNow()
            .filter { it.atMillis <= until }
            .map { r ->
                PendingItem(
                    id = "reminder-" + r.id,
                    sourceId = id,
                    kind = SourceKind.REMINDERS,
                    titleAr = r.title.v,
                    dueAt = Instant.ofEpochMilli(r.atMillis),
                    hardDeadline = false,
                    consequence = Consequence.COMMITMENT,
                    effortMinutes = 5,
                    autoAction = AutoActionKind.IMPOSSIBLE,
                    evidenceRef = "reminder:" + r.id
                )
            }
    }
}
