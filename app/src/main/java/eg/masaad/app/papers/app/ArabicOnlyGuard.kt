package eg.masaad.app.papers.app

import eg.masaad.app.papers.text.ArabicText

/**
 * The app's Arabic-only rule, as a check the tests can run: no Latin letters in
 * anything the user reads. Digits, punctuation and Arabic letters are fine.
 */
object ArabicOnlyGuard {

    /** Latin letter runs found in [text], empty when the text passes. */
    fun violations(text: String): List<String> {
        val out = ArrayList<String>()
        val sb = StringBuilder()
        for (c in text) {
            if (c in 'a'..'z' || c in 'A'..'Z') {
                sb.append(c)
            } else {
                if (sb.isNotEmpty()) { out += sb.toString(); sb.clear() }
            }
        }
        if (sb.isNotEmpty()) out += sb.toString()
        return out
    }

    fun passes(text: String): Boolean = violations(text).isEmpty()

    /** Every string that fails, with the Latin runs that caused it. */
    fun scan(strings: List<String>): List<Pair<String, List<String>>> =
        strings.mapNotNull { s ->
            val v = violations(s)
            if (v.isEmpty()) null else s to v
        }

    /** True when the text carries no Latin letters at all. */
    fun isArabicOrNeutral(text: String): Boolean = passes(text)
}
