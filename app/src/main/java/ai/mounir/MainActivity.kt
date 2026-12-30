package ai.mounir

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (24 * resources.displayMetrics.density).toInt()
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 2, pad, pad)
            setBackgroundColor(Color.parseColor("#080B12"))
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        col.addView(TextView(this).apply {
            text = "منير 🤖"
            textSize = 32f
            setTextColor(Color.parseColor("#8B5CF6"))
        })
        status = TextView(this).apply {
            textSize = 16f
            setTextColor(Color.parseColor("#38BDF8"))
            setPadding(0, pad / 2, 0, pad / 2)
        }
        col.addView(status)

        fun btn(t: String, f: () -> Unit) {
            col.addView(Button(this).apply {
                text = t
                setOnClickListener { f() }
            })
        }
        btn("1. عطي إذن الظهور فوق التطبيقات") {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        btn("2. شغل منير") {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "عطي الإذن الأول", Toast.LENGTH_LONG).show()
            } else {
                startForegroundService(Intent(this, RobotService::class.java))
            }
        }
        btn("وقف منير") { stopService(Intent(this, RobotService::class.java)) }
        setContentView(col)

        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
        }
    }

    override fun onResume() {
        super.onResume()
        status.text = if (Settings.canDrawOverlays(this)) "✅ الإذن معطى، تقدر تشغل منير" else "⚠️ خاصك تعطي إذن الظهور فوق التطبيقات"
    }
}
