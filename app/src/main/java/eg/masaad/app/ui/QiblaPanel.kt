package eg.masaad.app.ui

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import eg.masaad.app.util.Qibla

/**
 * بوصلة القبلة: الحساس بيتقرأ هنا بس، والقراءة بتتنعّم قبل ما تتحرك الإبرة.
 * الدقة بتتقال للمستخدم، ولو الحساس مش موجود بنشرح إن اللي شايفه اتجاه مش بوصلة.
 */
class QiblaPanel(
    private val ctx: Context,
    lat: Double,
    lon: Double
) : SensorEventListener {

    private val compass = CompassView(ctx)
    private val status = TextView(ctx)
    private val calibrate = Button(ctx)

    private val bearing = Qibla.bearing(lat, lon)
    private val declination: Float = runCatching {
        GeomagneticField(lat.toFloat(), lon.toFloat(), 0f, System.currentTimeMillis()).declination
    }.getOrDefault(0f)

    private val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val rotation: Sensor? = sm?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)

    private var smoothed = Float.NaN
    private var accuracy = SensorManager.SENSOR_STATUS_UNRELIABLE
    private val matrix = FloatArray(9)
    private val orientation = FloatArray(3)

    val view: View
        get() {
            val box = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                val p = (20 * ctx.resources.displayMetrics.density).toInt()
                setPadding(p, p, p, p)
            }
            compass.layoutParams = LinearLayout.LayoutParams(
                (240 * ctx.resources.displayMetrics.density).toInt(),
                (240 * ctx.resources.displayMetrics.density).toInt()
            )
            compass.qibla = bearing.toFloat()
            compass.fallback = rotation == null

            status.apply {
                textSize = 13f
                setTextColor(0xFF9C8F78.toInt())
                gravity = Gravity.CENTER
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                )
                lp.topMargin = (12 * ctx.resources.displayMetrics.density).toInt()
                layoutParams = lp
            }

            calibrate.apply {
                text = "اظبط البوصلة"
                setTextColor(0xFFE3B04B.toInt())
                setBackgroundColor(0x00000000)
                setOnClickListener {
                    smoothed = Float.NaN
                    say("حرّك التليفون على شكل 8 كام مرة، وبعدها الإبرة هتستقر")
                }
            }

            box.addView(compass)
            box.addView(status)
            box.addView(calibrate)

            status.text = if (rotation == null) {
                "مفيش حساس اتجاه في التليفون. القبلة من هنا ${bearing.toInt()} درجة من الشمال، " +
                    "ودي زاوية مش بوصلة حيّة."
            } else {
                "القبلة ${bearing.toInt()} درجة من الشمال: ${Qibla.directionName(bearing)}"
            }
            return box
        }

    private fun say(t: String) {
        status.text = t
    }

    fun start() {
        val s = rotation ?: return
        sm?.registerListener(this, s, SensorManager.SENSOR_DELAY_UI)
    }

    fun stop() {
        sm?.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_ROTATION_VECTOR) return
        SensorManager.getRotationMatrixFromVector(matrix, event.values)
        SensorManager.getOrientation(matrix, orientation)
        var az = Math.toDegrees(orientation[0].toDouble()).toFloat()
        if (az < 0) az += 360f
        /* الميل المغناطيسي: الشمال اللي الحساس بيقيسه مش الشمال الحقيقي */
        val trueHeading = (az + declination + 360f) % 360f

        smoothed = if (smoothed.isNaN()) {
            trueHeading
        } else {
            var d = trueHeading - smoothed
            if (d > 180f) d -= 360f
            if (d < -180f) d += 360f
            (smoothed + d * 0.15f + 360f) % 360f
        }
        compass.heading = smoothed
    }

    override fun onAccuracyChanged(sensor: Sensor?, acc: Int) {
        accuracy = acc
        if (acc == SensorManager.SENSOR_STATUS_UNRELIABLE || acc == SensorManager.SENSOR_STATUS_ACCURACY_LOW) {
            say("دقة البوصلة ضعيفة دلوقتي. حرّك التليفون على شكل 8، أو ابعد عن حديد وكهربا. الاتجاه الصح ${bearing.toInt()} درجة")
        } else {
            say("القبلة ${bearing.toInt()} درجة من الشمال: ${Qibla.directionName(bearing)}")
        }
    }
}
