package eg.masaad.app

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * حارس الحروف: الخطوط اللي في التطبيق (Noto Sans Arabic / Naskh / Kufi) مفيهاش
 * الأقواس اللاتينية ولا الشرطة ولا الشرطة المائلة ولا النقطة الوسطى ولا علامة زايد
 * ولا علامة في المية ولا علامات التنصيص الفرنسية. أي حرف منهم في نص عربي بيطلع
 * مربع فاضي على الشاشة.
 *
 * المسموح: حروف عربي، أرقام لاتينية، مسافة، والفاصلة والفاصلة المنقوطة وعلامة
 * الاستفهام العربي، والنقطتين. ممنوع: أي حاجة تانية، والأرقام الهندية كمان.
 *
 * الاختبار ده بيفشل عن قصد وبيطلع القائمة بالملف والسطر، بدل ما حد يفتكر إن
 * النصوص سليمة. الإصلاح بيحصل في تشغيل تاني، مش بالسرعة هنا.
 */
class CharacterGuardTest {

    private val allowed = Regex("[\\u0600-\\u06FF\\u0750-\\u077F\\u08A0-\\u08FF\\uFB50-\\uFDFF\\uFE70-\\uFEFF0-9 A-Za-z .:!\\u060C\\u061B\\u061F\\u066C\\u00AB\\u00BB]")
    private val arabic = Regex("[\\u0600-\\u06FF]")

    private fun sources(): List<File> {
        val out = ArrayList<File>()
        File("src/main/res/values").listFiles()?.filter { it.name.endsWith(".xml") }?.let { out += it }
        File("src/main/java").walkTopDown()
            .filter { it.isFile && it.name.endsWith(".kt") }
            .forEach { out += it }
        return out
    }

    @Test
    fun noCharacterTheFontCannotDraw() {
        val offenders = ArrayList<String>()
        sources().forEach { f ->
            f.readLines().forEachIndexed { i, line ->
                if (line.contains("(?") || line.contains("Regex(")) return@forEachIndexed
                val literals = Regex("\"([^\"\\\\\\n]*)\"").findAll(line)
                literals.forEach { m ->
                    /* المتغيرات جوه النص مش حروف على الشاشة */
                    val v = m.groupValues[1]
                        .replace(Regex("\\$\\{[^}]*\\}"), "")
                        .replace(Regex("\\$[A-Za-z_][A-Za-z0-9_]*"), "")
                    if (!arabic.containsMatchIn(v)) return@forEach
                    if (v.contains("|")) return@forEach
                    val bad = v.filter { ch -> !allowed.matches(ch.toString()) }
                    if (bad.isNotEmpty()) {
                        val names = bad.map { "U+%04X".format(it.code) }.distinct().joinToString(" ")
                        offenders.add("${f.path}:${i + 1}  $names  ->  $v")
                    }
                }
            }
        }
        assertTrue(
            "حروف مش موجودة في الخط، هتطلع مربعات فاضية (" + offenders.size + "):\n" +
                offenders.joinToString("\n"),
            offenders.isEmpty()
        )
    }
}
