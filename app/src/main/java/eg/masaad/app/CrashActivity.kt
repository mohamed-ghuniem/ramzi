package eg.masaad.app

import android.os.Bundle
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class CrashActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (20 * resources.displayMetrics.density).toInt()

        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(pad, pad, pad, pad)
        box.setBackgroundColor(0xFF12100C.toInt())

        val title = TextView(this)
        title.text = "حصلت مشكلة والتطبيق وقف"
        title.textSize = 20f
        title.setTextColor(0xFFE3B04B.toInt())
        box.addView(title)

        val body = TextView(this)
        body.text = "كلامك ومحادثاتك محفوظة على التليفون ومش اتأثرت.\n\n" +
            "افتح التطبيق تاني، ولو وقف تاني ابعتلي الصورة دي.\n\n"
        body.textSize = 15f
        body.setTextColor(0xFFEDE6D6.toInt())
        box.addView(body)

        val detail = TextView(this)
        detail.text = intent.getStringExtra("detail") ?: ""
        detail.textSize = 11f
        detail.setTextColor(0xFF9A9284.toInt())
        box.addView(detail)

        val again = Button(this)
        again.text = "افتح تاني"
        again.setOnClickListener {
            val i = packageManager.getLaunchIntentForPackage(packageName)
            startActivity(i)
            finish()
        }
        box.addView(again, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val scroll = ScrollView(this)
        scroll.addView(box)
        setContentView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }
}
