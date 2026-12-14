package eg.masaad.app

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import org.json.JSONObject

/**
 * نسخ احتياطية داخل مجلد بيختاره محمد مرة واحدة (ACTION_OPEN_DOCUMENT_TREE).
 * الكتابة بملف مؤقت بعدين إعادة تسمية، وعشرة نسخ بس بيلفّوا.
 * مفيش قراءة لملفات الويب مباشرة: كل حاجة بتيجي من الجسر (snapshot/restore).
 */
class BackupStore(private val ctx: Context) {

    private val prefs: SharedPreferences = ctx.getSharedPreferences("masaad_backup", Context.MODE_PRIVATE)
    private val maxKeep = 10

    fun treeUri(): Uri? = prefs.getString("tree", null)?.let { Uri.parse(it) }

    fun setTree(uri: Uri) {
        ctx.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        prefs.edit().putString("tree", uri.toString()).apply()
    }

    fun lastInfo(): String {
        val dir = folder() ?: return "مفيش مجلد نسخ متحدد"
        val files = dir.listFiles().filter { it.name?.startsWith("masaad-") == true }.sortedByDescending { it.name }
        if (files.isEmpty()) return "مفيش نسخة لسه"
        val f = files.first()
        return "آخر نسخة: " + (f.name ?: "") + "، " +
            eg.masaad.app.util.Arabic.digits((f.length() / 1024).toString()) + " كيلو، " +
            eg.masaad.app.util.Arabic.digits(files.size.toString()) + " نسخة محفوظة"
    }

    private fun folder(): DocumentFile? {
        val uri = treeUri() ?: return null
        val dir = DocumentFile.fromTreeUri(ctx, uri) ?: return null
        if (!dir.canWrite()) return null
        return dir
    }

    fun validate(json: String): Boolean {
        return try {
            val o = JSONObject(json)
            val chats = o.optJSONArray("chats") ?: return false
            if (chats.length() < 1) return false
            val first = chats.optJSONObject(0) ?: return false
            first.has("id") && first.has("messages")
        } catch (e: Throwable) {
            false
        }
    }

    /** بيرجع رسالة قصيرة للعرض، أو null لو اتحفظت */
    fun save(json: String, reason: String): String? {
        if (!validate(json)) return "النسخة مش سليمة، مش هحفظها"
        val dir = folder() ?: return "اختار مجلد النسخ الأول"
        val stamp = System.currentTimeMillis()
        return try {
            val tmp = dir.createFile("application/json", "masaad-tmp.json") ?: return "مقدرتش أعمل الملف"
            ctx.contentResolver.openOutputStream(tmp.uri)?.use { it.write(json.toByteArray()) }
                ?: return "مقدرتش أكتب الملف"
            val name = "masaad-" + stamp + "-" + reason + ".json"
            if (!tmp.renameTo(name)) {
                tmp.delete()
                return "مقدرتش أسمّي الملف"
            }
            rotate(dir)
            null
        } catch (e: Throwable) {
            "النسخة فشلت: " + (e.message ?: "")
        }
    }

    private fun rotate(dir: DocumentFile) {
        val files = dir.listFiles().filter { it.name?.startsWith("masaad-") == true && it.name?.endsWith(".json") == true }
            .sortedByDescending { it.name ?: "" }
        if (files.size > maxKeep) files.drop(maxKeep).forEach { it.delete() }
    }

    fun newestValid(): String? {
        val dir = folder() ?: return null
        val files = dir.listFiles().filter { it.name?.startsWith("masaad-") == true && it.name?.endsWith(".json") == true }
            .sortedByDescending { it.name ?: "" }
        for (f in files) {
            val text = try {
                ctx.contentResolver.openInputStream(f.uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
            } catch (e: Throwable) { null } ?: continue
            if (validate(text)) return text
        }
        return null
    }
}
