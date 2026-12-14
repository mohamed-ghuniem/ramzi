package eg.masaad.app.papers.engine

import eg.masaad.app.papers.app.AppText
import eg.masaad.app.papers.app.PapersText
import eg.masaad.app.papers.app.PrayerSenseFacts
import eg.masaad.app.papers.extract.AmountReader
import eg.masaad.app.papers.extract.DateReader
import eg.masaad.app.papers.extract.KindReader
import eg.masaad.app.papers.extract.PageText
import eg.masaad.app.papers.extract.PaperKind
import eg.masaad.app.papers.model.Currency
import eg.masaad.app.papers.model.FieldStatus
import eg.masaad.app.papers.ocr.OcrPage
import eg.masaad.app.papers.search.PaperHit
import eg.masaad.app.papers.search.PaperSearch
import eg.masaad.app.papers.store.PaperDao
import eg.masaad.app.papers.store.PaperEntity
import eg.masaad.app.papers.text.ArabicText
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/** One paper that belongs to a particular day of the prayer-shaped day. */
data class DayItem(
    val paperId: String,
    val title: String,
    val kind: PaperKind,
    val day: LocalDate,
    /** "النهاردة", "بكرة", or the date itself, from the app's day. */
    val label: String,
    val amountMinor: Long?,
    val currency: Currency,
    /** True when this is a deadline rather than the paper's own date. */
    val isDue: Boolean,
)

/** What the filed screen shows after a save. */
data class SavedPaper(
    val paper: PaperEntity,
    val where: String,
    val dayNote: String,
    val needsReview: Boolean,
)

/**
 * The whole subsystem behind one object.
 *
 * Call order for the app:
 *  1. [read] with the page your PP-OCRv5 binding produced,
 *  2. [confirm] to get the single confirm screen's state,
 *  3. [save] when he taps احفظ,
 *  4. [search] / [dayItems] / [recent] afterwards.
 *
 * No network, no model call, no audio, no second database: OCR text in, one Room
 * row out.
 */
class PaperCaptureEngine(
    private val dao: PaperDao,
    private val text: AppText,
    private val sense: PrayerSenseFacts,
    private val newId: () -> String = { UUID.randomUUID().toString() },
    private val clock: () -> Instant = { Instant.now() },
) {

    /** Everything the page yielded, with the doubt attached to each field. */
    fun read(page: OcrPage, imagePath: String, capturedAt: Instant = clock()): CaptureDraft {
        val pageText = PageText.of(page)
        val kind = KindReader.read(pageText)
        val title = TitleReader.read(pageText, kind.value ?: PaperKind.OTHER)
        val dates = DateReader.read(pageText, sense.today())
        val amount = AmountReader.read(pageText)
        val unreadable = page.lines.isEmpty() || page.meanConfidence < 0.55f
        val confidence = if (page.lines.isEmpty()) 0.0 else {
            val values = listOf(dates.issue.confidence, dates.due.confidence, amount.confidence, kind.confidence, title.confidence)
                .filter { it > 0.0 }
            if (values.isEmpty()) page.meanConfidence.toDouble() else values.average()
        }
        return CaptureDraft(
            id = newId(),
            capturedAt = capturedAt,
            imagePath = imagePath,
            page = page,
            text = pageText.text,
            kind = kind,
            title = title,
            date = dates.issue,
            due = dates.due,
            amount = amount,
            confidence = confidence,
            unreadable = unreadable,
        )
    }

    fun confirm(draft: CaptureDraft): PaperConfirmState =
        PaperConfirmState(draft = draft, decisions = emptyMap(), text = text, today = sense.today())

    /** Writes the one row. Uncertain values that were never accepted stay null. */
    suspend fun save(state: PaperConfirmState): SavedPaper {
        val draft = state.draft
        val kind = state.resolvedKind()
        val title = state.resolvedTitle()
        val date = state.resolvedDate(PaperField.DATE)
        val due = state.resolvedDate(PaperField.DUE)
        val amount = state.resolvedAmount()
        val unsettled = state.leftUnsettled()

        val base = PaperEntity(
            id = draft.id,
            kind = kind.name,
            title = title,
            folder = PapersText.folder(kind),
            bodyText = draft.text,
            searchText = "",
            imagePath = draft.imagePath,
            capturedAt = draft.capturedAt.toEpochMilli(),
            issuedOn = date?.toString(),
            issuedUncertain = draft.date.status != FieldStatus.CERTAIN,
            dueOn = due?.toString(),
            dueUncertain = draft.due.status != FieldStatus.CERTAIN,
            amountMinor = amount?.minor,
            amountUncertain = draft.amount.status != FieldStatus.CERTAIN,
            currency = (amount?.currency ?: Currency.EGP).code,
            ocrConfidence = draft.confidence.toFloat(),
            needsReview = unsettled.isNotEmpty(),
            tags = tagsOf(kind, title),
        )
        val saved = base.copy(searchText = PaperSearch.indexOf(base))
        dao.insert(saved)

        val dayNote = if (date != null || due != null) PapersText.filedDayHint else PapersText.filedNoDateHint
        return SavedPaper(saved, PapersText.folder(kind), dayNote, saved.needsReview)
    }

    suspend fun byId(id: String): PaperEntity? = dao.byId(id)

    suspend fun recent(limit: Int = 50): List<PaperEntity> = dao.recent(limit)

    suspend fun count(): Int = dao.count()

    suspend fun delete(id: String) {
        dao.byId(id)?.let { dao.delete(it) }
    }

    /** Private search: local table only. */
    suspend fun search(query: String, limit: Int = 20): List<PaperHit> {
        val norm = ArabicText.normalizeForMatch(query).trim()
        if (norm.isEmpty()) return emptyList()
        val pool = LinkedHashMap<String, PaperEntity>()
        if (norm.length >= 3) dao.searchLike(norm, limit * 5).forEach { pool[it.id] = it }
        if (pool.size < limit) dao.recent(300).forEach { pool.putIfAbsent(it.id, it) }
        return PaperSearch.rank(pool.values.toList(), query, limit)
    }

    /** What the day screen asks for: papers whose own date or deadline lands on [day]. */
    suspend fun dayItems(day: LocalDate): List<DayItem> =
        dao.forDay(day.toString()).map { entity ->
            val kind = PaperKind.entries.firstOrNull { it.name == entity.kind } ?: PaperKind.OTHER
            DayItem(
                paperId = entity.id,
                title = entity.title,
                kind = kind,
                day = day,
                label = dayLabel(day),
                amountMinor = entity.amountMinor,
                currency = Currency.entries.firstOrNull { it.code == entity.currency } ?: Currency.EGP,
                isDue = entity.dueOn != null,
            )
        }

    fun dayLabel(day: LocalDate): String {
        val today = sense.today()
        return when (day) {
            today -> PapersText.dayToday
            today.plusDays(1) -> PapersText.dayTomorrow
            today.minusDays(1) -> PapersText.dayYesterday
            else -> text.date(day)
        }
    }

    private fun tagsOf(kind: PaperKind, title: String): String {
        val words = ArabicText.tokens(ArabicText.normalizeForMatch(title)).take(6)
        return (listOf(ArabicText.normalizeForMatch(PapersText.kind(kind)), ArabicText.normalizeForMatch(PapersText.folder(kind))) + words)
            .joinToString(" ")
    }
}
