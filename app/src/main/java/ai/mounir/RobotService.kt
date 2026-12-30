package ai.mounir

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.concurrent.thread
import kotlin.math.abs

class RobotService : Service() {
    private lateinit var wm: WindowManager
    private var root: LinearLayout? = null
    private lateinit var robot: RobotView
    private lateinit var bubble: TextView
    private val handler = Handler(Looper.getMainLooper())
    private var busy = false
    private var answerOpen = false
    private lateinit var shot: ScreenShot
    private lateinit var voice: Voice
    private var talking = false
    private val history = ArrayList<Pair<String, String>>()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP") {
            stopSelf()
            return START_NOT_STICKY
        }
        @Suppress("DEPRECATION")
        val data = intent?.getParcelableExtra<Intent>("data")
        if (data != null && root != null) {
            try {
                startFg(true)
                shot.start(intent!!.getIntExtra("code", 0), data)
            } catch (e: Exception) {
                say("سمح ليا، ما قدرتش نشوف الشاشة.", 0)
            }
        }
        return START_STICKY
    }

    override fun onCreate() {
        super.onCreate()
        startFg(false)
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return }
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        shot = ScreenShot(this) { say("وقفات مشاركة الشاشة. كليكي \"شغل منير\" مرة أخرى.", 0) }
        voice = Voice(this)
        show()
    }

    private fun startFg(capture: Boolean) {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel("mounir", "منير", NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getService(
            this, 0, Intent(this, RobotService::class.java).setAction("STOP"), PendingIntent.FLAG_IMMUTABLE
        )
        @Suppress("DEPRECATION")
        val notif = Notification.Builder(this, "mounir")
            .setContentTitle("منير خدام")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "وقف", stop)
            .build()
        val mic = checkSelfPermission("android.permission.RECORD_AUDIO") == PackageManager.PERMISSION_GRANTED
        if (Build.VERSION.SDK_INT >= 34) {
            var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            if (capture) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            if (capture && mic) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            startForeground(1, notif, type)
        } else if (capture && Build.VERSION.SDK_INT >= 29) {
            var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            if (mic && Build.VERSION.SDK_INT >= 30) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            startForeground(1, notif, type)
        } else {
            startForeground(1, notif)
        }
    }

    private fun show() {
        val d = resources.displayMetrics.density
        robot = RobotView(this)
        bubble = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 14f
            maxWidth = (280 * d).toInt()
            setPadding((10 * d).toInt(), (6 * d).toInt(), (10 * d).toInt(), (6 * d).toInt())
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#101827"))
                setStroke((2 * d).toInt(), Color.parseColor("#38BDF8"))
                cornerRadius = 14 * d
            }
            visibility = android.view.View.GONE
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            addView(bubble)
            addView(robot)
        }
        root = box
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (40 * d).toInt()
            y = (300 * d).toInt()
        }
        var sx = 0; var sy = 0; var tx = 0f; var ty = 0f; var moved = false
        box.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { sx = lp.x; sy = lp.y; tx = e.rawX; ty = e.rawY; moved = false; true }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - tx
                    val dy = e.rawY - ty
                    if (abs(dx) > 12 || abs(dy) > 12) { moved = true; robot.walking = true }
                    if (moved) {
                        lp.x = sx + dx.toInt()
                        lp.y = sy + dy.toInt()
                        wm.updateViewLayout(box, lp)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> { robot.walking = false; if (!moved) tap(); true }
                else -> false
            }
        }
        wm.addView(box, lp)
        say("سلام! أنا منير 👋 كليكي عليا ونشرح ليك الشاشة.", 4000)
    }

    private fun tap() {
        if (busy) return
        if (talking || answerOpen) {
            // a tap while Mounir speaks or listens ends the conversation
            talking = false
            voice.stop()
            hideBubble()
            return
        }
        history.clear()
        ask("شوف الشاشة وسولني.")
    }

    private fun ask(said: String) {
        if (!shot.ready) {
            say("باش نشوف الشاشة، حل التطبيق وكليكي \"شغل منير\".", 0)
            return
        }
        val prefs = getSharedPreferences("mounir", MODE_PRIVATE)
        val key = prefs.getString("key", "").orEmpty()
        val model = prefs.getString("model", Gemini.DEFAULT_MODEL).orEmpty()
        if (key.isEmpty()) {
            say("دخل مفتاح Gemini فالتطبيق الأول.", 0)
            return
        }
        val dialect = Gemini.DIALECTS.getOrElse(prefs.getInt("dialect", 0)) { Gemini.DIALECTS[0] }.second
        busy = true
        hideBubble()
        root?.visibility = android.view.View.INVISIBLE
        handler.postDelayed({
            shot.capture { picture ->
                root?.visibility = android.view.View.VISIBLE
                if (picture == null) {
                    busy = false
                    say("سمح ليا، ما قدرتش ناخد الصورة.", 0)
                } else {
                    say("كنفكر...", 0)
                    val past = history.toList()
                    thread {
                        var ok = true
                        val answer = try {
                            Gemini.explain(key, model, picture, said, past, dialect)
                        } catch (e: Exception) {
                            ok = false
                            "سمح ليا، ما قدرتش نتصل. شوف الأنترنيت."
                        }
                        handler.post {
                            busy = false
                            if (root != null) reply(said, answer, ok && !answer.contains("(خطأ"))
                        }
                    }
                }
            }
        }, 350)
    }

    private fun reply(said: String, answer: String, ok: Boolean) {
        say(answer, 0)
        if (ok) {
            history.add(said to answer)
            if (history.size > 4) history.removeAt(0)
        }
        talking = true
        voice.speak(answer) { if (ok) listen(answer) else talking = false }
    }

    private fun listen(answer: String) {
        say("$answer\n\n🎤 كنسمعك...", 0)
        voice.listen({ text -> talking = false; ask(text) }) { error ->
            talking = false
            say("$answer\n\n🎤 سمح ليا، ما سمعتكش (خطأ $error). كليكي عليا جوج مرات.", 0)
        }
    }

    private fun hideBubble() {
        handler.removeCallbacksAndMessages(null)
        bubble.visibility = android.view.View.GONE
        robot.waving = false
        answerOpen = false
    }

    // ms = 0: the bubble stays until the robot is tapped
    private fun say(text: String, ms: Long) {
        hideBubble()
        bubble.text = text
        bubble.visibility = android.view.View.VISIBLE
        answerOpen = ms == 0L
        if (ms > 0) {
            robot.waving = true
            handler.postDelayed({ hideBubble() }, ms)
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        if (::voice.isInitialized) voice.close()
        if (::shot.isInitialized) shot.stop()
        root?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        root = null
        super.onDestroy()
    }
}
