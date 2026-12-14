package eg.masaad.app.papers.app

import eg.masaad.app.papers.extract.PaperKind
import eg.masaad.app.papers.model.FieldStatus
import eg.masaad.app.papers.model.Uncertainty

/**
 * Every user-facing string the module can produce, in Egyptian Arabic.
 * No English anywhere: [ArabicOnlyGuard] checks this list in the tests.
 */
object PapersText {

    // capture screen
    const val captureTitle = "صوّر ورقة"
    const val captureHint = "خلّي الورقة مفردة على المكتب والنور عليها، وصوّرها من فوق"
    const val captureShutter = "صوّر"
    const val captureFromGallery = "من الصور"
    const val reading = "بقرا الورقة..."
    const val readDone = "قرأت الورقة"
    const val readFailed = "مقدرتش أقرا الورقة"
    const val reviewCta = "راجع قبل ما أحفظ"
    const val retake = "صوّرها تاني"
    const val typeItMyself = "أكتبها بنفسي"

    // confirm screen
    const val confirmTitle = "راجع قبل ما أحفظ"
    const val confirmSubtitle = "اللي عليه علامة «مش متأكد» مش هيتحفظ غير لما توافق عليه"
    const val save = "احفظ"
    const val cancel = "إلغاء"
    const val acceptSuggestion = "أيوه، كده صح"
    const val clearField = "سيبه فاضي"
    const val editField = "اكتبه بنفسك"
    const val markedBadge = "مش متأكد"
    const val otherReading = "أو"
    const val nothingFound = "ملقيتش"

    // field labels
    const val labelKind = "نوع الورقة"
    const val labelTitle = "اسمها"
    const val labelDate = "التاريخ"
    const val labelDue = "آخر ميعاد"
    const val labelAmount = "المبلغ"

    // placeholders
    const val placeholderDate = "اكتب التاريخ، مثال 12/3/2026"
    const val placeholderDue = "اكتب آخر ميعاد"
    const val placeholderAmount = "اكتب المبلغ"
    const val placeholderTitle = "اكتب اسمها"

    // filed screen
    const val filedTitle = "اتحفظت"
    const val filedWhere = "اتحفظت في"
    const val filedSearchHint = "تلاقيها في البحث بكلمة من الورقة"
    const val filedDayHint = "التاريخ دخل في يومك"
    const val filedNoDateHint = "من غير تاريخ، عشان ماكنش واضح"
    const val filedNeedsReview = "فيها حاجة محتاجة تراجعها"
    const val openPaper = "افتح الورقة"
    const val done = "تمام"

    // search screen
    const val searchTitle = "دوّر في الأوراق"
    const val searchPlaceholder = "اكتب كلمة، أو مبلغ، أو شهر"
    const val searchEmpty = "مفيش حاجة بالكلمة دي"
    const val searchCount = "لقيت"

    // day labels
    const val dayToday = "النهاردة"
    const val dayTomorrow = "بكرة"
    const val dayYesterday = "امس"

    // kinds
    fun kind(kind: PaperKind): String = when (kind) {
        PaperKind.RECEIPT -> "فاتورة"
        PaperKind.PRESCRIPTION -> "روشتة"
        PaperKind.CONTRACT -> "عقد"
        PaperKind.SCHOOL_FORM -> "ورقة مدرسة"
        PaperKind.NOTE -> "ملاحظة"
        PaperKind.OTHER -> "ورقة"
    }

    fun folder(kind: PaperKind): String = when (kind) {
        PaperKind.RECEIPT -> "فواتير وإيصالات"
        PaperKind.PRESCRIPTION -> "روشتات"
        PaperKind.CONTRACT -> "عقود"
        PaperKind.SCHOOL_FORM -> "أوراق المدرسة"
        PaperKind.NOTE -> "ملاحظات"
        PaperKind.OTHER -> "أوراق تانية"
    }

    /** Why a field is doubtful, said plainly, with what to do about it. */
    fun reason(uncertainty: Uncertainty): String = when (uncertainty) {
        Uncertainty.LOW_OCR -> "الصورة مش واضحة في الحتة دي"
        Uncertainty.DIGITS_UNCLEAR -> "الأرقام مش واضحة"
        Uncertainty.SEPARATORS_LOST -> "الفواصل بين الأرقام ضاعت، فممكن تكون الأرقام مقروءة غلط"
        Uncertainty.SHORT_YEAR -> "السنة مش مكتوبة كاملة"
        Uncertainty.DAY_MONTH_ORDER -> "مش عارف اليوم قبل الشهر ولا العكس"
        Uncertainty.HIJRI_CALENDAR -> "التاريخ هجري، ومعرفتش أحوّله من غير ما أغش"
        Uncertainty.PARTIAL_DATE -> "فيه شهر وسنة بس، مفيش يوم"
        Uncertainty.RELATIVE_WORD -> "مكتوب بكلمة زي النهاردة أو بكرة، مش بتاريخ"
        Uncertainty.TWO_VALUES -> "فيه أكتر من رقم ومش عارف أنهي الصح"
        Uncertainty.NO_LABEL -> "الرقم ده مش مكتوب جنبه إنه الإجمالي"
        Uncertainty.SUBTOTAL_ONLY -> "لقيت المجموع بس، مش الإجمالي"
        Uncertainty.IMPOSSIBLE -> "التاريخ اللي مكتوب مش موجود في التقويم"
        Uncertainty.UNKNOWN_KIND -> "مش عارف نوع الورقة"
        Uncertainty.NOTHING_FOUND -> "ملقيتش حاجة واضحة"
    }

    /** The order reasons are shown in: the specific doubt first, blurriness last. */
    private val reasonPriority = listOf(
        Uncertainty.TWO_VALUES, Uncertainty.SEPARATORS_LOST, Uncertainty.SHORT_YEAR,
        Uncertainty.HIJRI_CALENDAR, Uncertainty.PARTIAL_DATE, Uncertainty.IMPOSSIBLE,
        Uncertainty.DAY_MONTH_ORDER, Uncertainty.SUBTOTAL_ONLY, Uncertainty.NO_LABEL,
        Uncertainty.RELATIVE_WORD, Uncertainty.UNKNOWN_KIND, Uncertainty.DIGITS_UNCLEAR,
        Uncertainty.LOW_OCR, Uncertainty.NOTHING_FOUND,
    )

    /** The one sentence worth showing on a row. */
    fun mainReason(reasons: List<Uncertainty>): String? =
        reasons.minByOrNull { reasonPriority.indexOf(it).let { i -> if (i < 0) 99 else i } }?.let { reason(it) }

    fun status(status: FieldStatus): String = when (status) {
        FieldStatus.CERTAIN -> "واضح"
        FieldStatus.UNCERTAIN -> markedBadge
        FieldStatus.MISSING -> nothingFound
    }

    /** Every constant in this object, for the Arabic-only guard and for the integrator. */
    fun allStrings(): List<String> = listOf(
        captureTitle, captureHint, captureShutter, captureFromGallery, reading, readDone,
        readFailed, reviewCta, retake, typeItMyself, confirmTitle, confirmSubtitle, save,
        cancel, acceptSuggestion, clearField, editField, markedBadge, otherReading,
        nothingFound, labelKind, labelTitle, labelDate, labelDue, labelAmount,
        placeholderDate, placeholderDue, placeholderAmount, placeholderTitle, filedTitle,
        filedWhere, filedSearchHint, filedDayHint, filedNoDateHint, filedNeedsReview,
        openPaper, done, searchTitle, searchPlaceholder, searchEmpty, searchCount,
        dayToday, dayTomorrow, dayYesterday,
    ) + PaperKind.entries.flatMap { listOf(kind(it), folder(it)) } +
        Uncertainty.entries.map { reason(it) } +
        FieldStatus.entries.map { status(it) }
}
