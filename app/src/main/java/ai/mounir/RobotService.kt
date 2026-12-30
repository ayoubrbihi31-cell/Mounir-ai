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
    private var arrow: TextView? = null
    private lateinit var params: WindowManager.LayoutParams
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
                handler.postDelayed({ greet() }, 900)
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
        params = lp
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
    }

    private fun greet() {
        val d = getSharedPreferences("mounir", MODE_PRIVATE).getInt("dialect", 0)
        reply(when (d) {
            5 -> "Salut ! Je suis Mounir. Que veux-tu ?"
            6 -> "Hi! I am Mounir. What do you need?"
            else -> "سلام! أنا منير. شنو بغيتي؟"
        }, true)
    }

    private fun tap() {
        if (busy) return
        if (talking) {
            talking = false
            voice.stop()
            hideBubble()
            return
        }
        talking = true
        listen("")
    }

    private fun point(x: Float, y: Float) {
        val d = resources.displayMetrics.density
        val size = (60 * d).toInt()
        val below = y < size * 2
        val a = TextView(this).apply {
            text = if (below) "👆" else "👇"
            textSize = 36f
            gravity = Gravity.CENTER
        }
        val lp = WindowManager.LayoutParams(
            size, size, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        lp.alpha = 0.8f
        if (Build.VERSION.SDK_INT >= 28) lp.layoutInDisplayCutoutMode =
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        lp.x = x.toInt() - size / 2
        lp.y = if (below) y.toInt() else y.toInt() - size
        wm.addView(a, lp)
        arrow = a
        // the robot walks next to the target
        params.x = (x.toInt() - (55 * d).toInt()).coerceAtLeast(0)
        val screen = resources.displayMetrics.heightPixels
        params.y = if (y < screen / 2) (y + 80 * d).toInt() else (y - 340 * d).toInt().coerceAtLeast(0)
        root?.let { wm.updateViewLayout(it, params) }
    }

    private fun unpoint() {
        arrow?.let { wm.removeView(it) }
        arrow = null
    }

    private fun act(job: (Clicker) -> Unit, wait: Long) {
        val c = Clicker.me
        if (c == null) {
            reply("خاصك تفعل منير فإمكانية الوصول من الإعدادات.", false)
            return
        }
        busy = true
        say("✅", 0)
        handler.postDelayed({
            unpoint()
            root?.visibility = android.view.View.GONE
            handler.postDelayed({
                job(c)
                handler.postDelayed({
                    root?.visibility = android.view.View.VISIBLE
                    busy = false
                    talking = true
                    listen("")
                }, 500)
            }, 100)
        }, wait)
    }

    // simple commands run at once, without asking Gemini
    private fun heard(text: String) {
        val next = Regex("(بدل|دوز).*(فيديو|ريلز)|(فيديو|ريلز).*(الجاي|التالي)|هبط|next video")
        val back = Regex("(فيديو|ريلز).*(اللي فات|السابق)|طلع الفوق|previous video")
        when {
            Regex("^(سكت|صافي|stop)").containsMatchIn(text) -> { voice.stop(); talking = false; hideBubble() }
            back.containsMatchIn(text) -> act({ it.swipe(false) }, 0)
            next.containsMatchIn(text) -> act({ it.swipe(true) }, 0)
            else -> ask(text)
        }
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
        unpoint()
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
                        val r = try {
                            var a = Gemini.explain(key, model, picture, said, past, dialect)
                            if (!a.ok && a.say.contains("503")) {
                                Thread.sleep(1000)
                                a = Gemini.explain(key, model, picture, said, past, dialect)
                            }
                            a
                        } catch (e: Exception) {
                            Gemini.Reply("سمح ليا، ما قدرتش نتصل. شوف الأنترنيت.", ok = false)
                        }
                        handler.post {
                            busy = false
                            if (root != null) handle(said, r)
                        }
                    }
                }
            }
        }, 150)
    }

    private fun handle(said: String, r: Gemini.Reply) {
        if (r.lang in Gemini.DIALECTS.indices) {
            getSharedPreferences("mounir", MODE_PRIVATE).edit().putInt("dialect", r.lang).apply()
        }
        if (r.ok) {
            history.add(said to r.say)
            while (history.size > 6) history.removeAt(0)
        }
        val found = r.ok && r.x in 0..1000 && r.y in 0..1000
        val m = android.util.DisplayMetrics()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealMetrics(m)
        val x = r.x * m.widthPixels / 1000f
        val y = r.y * m.heightPixels / 1000f
        if (found && r.tap) {
            point(x, y)
            act({ it.tap(x, y) }, 350)
        } else {
            reply(r.say, r.ok)
            if (found) point(x, y)
        }
    }

    private fun reply(answer: String, ok: Boolean) {
        say(answer, 0)
        talking = true
        voice.speak(answer) { if (ok) listen(answer) else talking = false }
    }

    private fun listen(answer: String) {
        say("$answer\n\n🎤 كنسمعك...", 0)
        voice.listen({ text -> talking = false; heard(text) }) { error ->
            // silence or a busy recognizer: keep listening
            if (error in 5..8) {
                handler.postDelayed({ listen(answer) }, 300)
                return@listen
            }
            talking = false
            say("$answer\n\n🎤 سمح ليا، ما سمعتكش (خطأ $error). كليكي عليا.", 0)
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
        unpoint()
        if (::voice.isInitialized) voice.close()
        if (::shot.isInitialized) shot.stop()
        root?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        root = null
        super.onDestroy()
    }
}
