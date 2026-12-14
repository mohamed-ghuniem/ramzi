package eg.masaad.app.util

import android.graphics.Color
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan

/**
 * ماركداون خفيف للرسايل: كود بين ``` بيتعرض بخط ثابت على خلفية،
 * و`كود سطري` و**عريض** كمان. الجداول بتتعرض كبلوك ثابت مقروء.
 */
object Markdown {

    private val fence = Regex("```([\\s\\S]*?)```")
    private val inline = Regex("`([^`\\n]+)`")
    private val bold = Regex("\\*\\*([^*\\n]+)\\*\\*")

    fun hasCode(text: String): Boolean = fence.containsMatchIn(text)

    fun codeOf(text: String): String =
        fence.findAll(text).joinToString("\n\n") { it.groupValues[1].trim() }

    fun toSpanned(text: String): CharSequence {
        val sb = SpannableStringBuilder()
        var last = 0
        fence.findAll(text).forEach { m ->
            sb.append(render(text.substring(last, m.range.first)))
            val start = sb.length
            sb.append(m.groupValues[1].trim('\n'))
            sb.setSpan(TypefaceSpan("monospace"), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            sb.setSpan(BackgroundColorSpan(0x22FFFFFF), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            sb.setSpan(RelativeSizeSpan(0.92f), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            last = m.range.last + 1
        }
        sb.append(render(text.substring(last)))
        return sb
    }

    /** بنشيل علامات الماركداون من النص وبنسيب التنسيق بس */
    private fun render(part: String): CharSequence {
        val marks = ArrayList<Triple<Int, Int, Int>>() // نوع، بداية، نهاية
        val out = StringBuilder(part.length)
        var i = 0
        while (i < part.length) {
            val rest = part.substring(i)
            val b = Regex("^\\*\\*([^*\\n]+)\\*\\*").find(rest)
            val c = Regex("^`([^`\\n]+)`").find(rest)
            when {
                b != null -> {
                    val t = b.groupValues[1]
                    marks.add(Triple(1, out.length, out.length + t.length))
                    out.append(t); i += b.value.length
                }
                c != null -> {
                    val t = c.groupValues[1]
                    marks.add(Triple(2, out.length, out.length + t.length))
                    out.append(t); i += c.value.length
                }
                else -> { out.append(part[i]); i++ }
            }
        }
        val sb = SpannableStringBuilder(out)
        marks.forEach { (kind, st, en) ->
            if (kind == 1) sb.setSpan(StyleSpan(Typeface.BOLD), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            else {
                sb.setSpan(TypefaceSpan("monospace"), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                sb.setSpan(BackgroundColorSpan(0x1AFFFFFF), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        return sb
    }
}
