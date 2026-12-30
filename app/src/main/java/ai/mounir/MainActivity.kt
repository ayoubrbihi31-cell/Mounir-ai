package ai.mounir

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.text.InputType
import android.widget.EditText
import android.widget.ScrollView
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.Spinner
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
        val main = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val set = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        status = TextView(this).apply {
            textSize = 16f
            setTextColor(Color.parseColor("#38BDF8"))
            setPadding(0, pad / 2, 0, pad / 2)
        }
        col.addView(status)
        col.addView(main)
        col.addView(set)

        val prefs = getSharedPreferences("mounir", MODE_PRIVATE)
        fun field(h: String, type: Int): EditText {
            val e = EditText(this).apply {
                hint = h
                inputType = type
                setTextColor(Color.WHITE)
                setHintTextColor(Color.GRAY)
            }
            set.addView(e)
            return e
        }
        val key = field(
            if (prefs.getString("key", "").isNullOrEmpty()) "لصق مفتاح Gemini هنا" else "المفتاح محفوظ ✅",
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        )
        val model = field("الموديل", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)
        model.setText(prefs.getString("model", Gemini.DEFAULT_MODEL))

        fun choice(title: String, names: List<String>, selected: Int): Spinner {
            set.addView(TextView(this).apply {
                text = title
                setTextColor(Color.parseColor("#38BDF8"))
            })
            val adapter = object : ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, names) {
                override fun getView(position: Int, convertView: View?, parent: ViewGroup): View =
                    super.getView(position, convertView, parent).also {
                        (it as TextView).setTextColor(Color.WHITE)
                    }
            }
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            val s = Spinner(this)
            s.adapter = adapter
            s.setSelection(selected.coerceIn(0, names.size - 1))
            set.addView(s)
            return s
        }
        val voice = choice("الصوت", Gemini.VOICES.map { it.first }, prefs.getInt("voice", 0))
        val dialect = choice("اللهجة", Gemini.DIALECTS.map { it.first }, prefs.getInt("dialect", 0))

        val fast = android.widget.CheckBox(this).apply {
            text = "جواب سريع (صوت التيليفون)"
            setTextColor(Color.WHITE)
            isChecked = prefs.getBoolean("fast", true)
        }
        set.addView(fast)

        // the dialect may have been changed by voice
        fun open(show: Boolean) {
            dialect.setSelection(prefs.getInt("dialect", 0))
            set.visibility = if (show) View.VISIBLE else View.GONE
            main.visibility = if (show) View.GONE else View.VISIBLE
        }

        fun btn(box: LinearLayout, t: String, f: () -> Unit) {
            box.addView(Button(this).apply {
                text = t
                setOnClickListener { f() }
            })
        }
        btn(set, "احفظ ورجع") {
            val f = fast.isChecked
            val edit = prefs.edit()
            val k = key.text.toString().trim()
            if (k.isNotEmpty()) {
                edit.putString("key", k)
                key.setText("")
                key.hint = "المفتاح محفوظ ✅"
            }
            edit.putString("model", model.text.toString().trim().ifEmpty { Gemini.DEFAULT_MODEL })
            edit.putInt("voice", voice.selectedItemPosition)
            edit.putInt("dialect", dialect.selectedItemPosition)
            edit.putBoolean("fast", f)
            edit.apply()
            open(false)
            Toast.makeText(this, "تحفظ", Toast.LENGTH_SHORT).show()
        }
        btn(set, "إذن الكليك (إمكانية الوصول)") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        btn(set, "إذن الظهور فوق التطبيقات") {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        btn(main, "▶️ شغل منير") {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "عطي الإذن الأول", Toast.LENGTH_LONG).show()
            } else {
                val mpm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                val ask = if (Build.VERSION.SDK_INT >= 34) {
                    mpm.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
                } else {
                    mpm.createScreenCaptureIntent()
                }
                @Suppress("DEPRECATION")
                startActivityForResult(ask, 2)
            }
        }
        btn(main, "⏹️ وقف منير") { stopService(Intent(this, RobotService::class.java)) }
        btn(main, "⚙️ الإعدادات") { open(true) }
        setContentView(ScrollView(this).apply {
            isFillViewport = true
            addView(col)
        })

        requestPermissions(arrayOf("android.permission.RECORD_AUDIO", "android.permission.POST_NOTIFICATIONS"), 1)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != 2) return
        val i = Intent(this, RobotService::class.java)
        if (resultCode == RESULT_OK && data != null) {
            i.putExtra("code", resultCode).putExtra("data", data)
        } else {
            Toast.makeText(this, "بلا إذن، منير ما غيشوفش الشاشة", Toast.LENGTH_LONG).show()
        }
        startForegroundService(i)
        if (data != null && resultCode == RESULT_OK) moveTaskToBack(true)
    }

    override fun onResume() {
        super.onResume()
        status.text = if (Settings.canDrawOverlays(this)) "✅ الإذن معطى، تقدر تشغل منير" else "⚠️ خاصك تعطي إذن الظهور فوق التطبيقات"
    }
}
