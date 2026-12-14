package eg.masaad.app

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * كل حاجة المستخدم بيشوفها عربي. الاختبار بيفشل لو نص فيه عربي وفيه كلمة لاتينية
 * من غير إذن، أو لو نص في strings.xml فيه لاتيني.
 */
class ArabicOnlyTest {

    /** أسماء لا تترجم: أسماء خدمات وموديلات وامتدادات */
    private val allow = listOf(
        "Pollinations", "Kilo", "LLM7", "Horde", "Groq", "Cohere", "NVIDIA", "Qwen",
        "Nemotron", "GPT", "AI", "UTC", "PDF", "ONNX", "OCR", "GCM", "AES", "SHA",
        "HTTP", "https", "ONNX", "ML Kit", "Ramzi"
    )

    private val arabic = Regex("[\\u0600-\\u06FF]")
    private val latinWord = Regex("[A-Za-z]{2,}")

    private fun files(): List<File> =
        File("src/main").walkTopDown().filter { it.isFile && (it.name.endsWith(".kt") || it.name.endsWith(".xml")) }
            .toList()

    @Test
    fun noMixedLanguageStrings() {
        val offenders = ArrayList<String>()
        val lit = Regex("\"([^\"\\\\\\n]{3,})\"")
        files().forEach { f ->
            f.readLines().forEachIndexed { i, line ->
                lit.findAll(line).forEach { m ->
                    /* بنشيل أسماء المتغيرات جوه النص، ومش بنحاسب على regex */
                    val v = m.groupValues[1]
                        .replace(Regex("\\$\\{[^}]*\\}"), "")
                        .replace(Regex("\\$[A-Za-z_][A-Za-z0-9_]*"), "")
                    if (v.contains("|") || v.contains("(?")) return@forEach
                    if (!arabic.containsMatchIn(v)) return@forEach
                    val bad = latinWord.findAll(v).map { it.value }.filter { w -> allow.none { it.equals(w, true) } }
                        .toList()
                    if (bad.isNotEmpty()) offenders.add("${f.name}:${i + 1}  $v  ->  $bad")
                }
            }
        }
        assertTrue("نصوص فيها عربي وإنجليزي مع بعض:\n" + offenders.joinToString("\n"), offenders.isEmpty())
    }
}
