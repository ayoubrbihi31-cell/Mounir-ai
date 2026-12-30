package ai.mounir

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.cos
import kotlin.math.sin

class RobotView(ctx: Context) : View(ctx) {
    var walking = false
    var waving = false
    private var phase = 0f
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val anim = ValueAnimator.ofFloat(0f, 6.2831855f).apply {
        duration = 700
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            phase = it.animatedValue as Float
            invalidate()
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(dp(110), dp(150))
    override fun onAttachedToWindow() { super.onAttachedToWindow(); anim.start() }
    override fun onDetachedFromWindow() { anim.cancel(); super.onDetachedFromWindow() }

    private fun limb(c: Canvas, u: Float, sx: Float, sy: Float, len: Float, a: Float, hand: Int) {
        val ex = sx + len * sin(a)
        val ey = sy + len * cos(a)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 6 * u
        p.strokeCap = Paint.Cap.ROUND
        p.color = Color.parseColor("#8B5CF6")
        c.drawLine(sx * u, sy * u, ex * u, ey * u, p)
        p.style = Paint.Style.FILL
        p.color = hand
        c.drawCircle(ex * u, ey * u, 4.5f * u, p)
    }

    override fun onDraw(c: Canvas) {
        val u = width / 110f
        val sw = if (walking) sin(phase) * 0.6f else 0f
        val sky = Color.parseColor("#38BDF8")
        // legs
        val ls = if (walking) sin(phase) * 0.5f else 0f
        limb(c, u, 45f, 106f, 30f, ls, sky)
        limb(c, u, 65f, 106f, 30f, -ls, sky)
        // arms
        limb(c, u, 35f, 70f, 26f, -0.3f + sw, sky)
        val ra = if (waving) 2.4f + sin(phase * 3) * 0.35f else 0.3f - sw
        limb(c, u, 75f, 70f, 26f, ra, sky)
        // body
        p.style = Paint.Style.FILL
        p.color = Color.parseColor("#101827")
        rect.set(35 * u, 62 * u, 75 * u, 106 * u)
        c.drawRoundRect(rect, 10 * u, 10 * u, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2 * u
        p.color = sky
        c.drawRoundRect(rect, 10 * u, 10 * u, p)
        p.style = Paint.Style.FILL
        c.drawCircle(55 * u, 84 * u, 5 * u, p)
        // antenna
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2 * u
        c.drawLine(55 * u, 18 * u, 55 * u, 8 * u, p)
        p.style = Paint.Style.FILL
        c.drawCircle(55 * u, 6 * u, 4 * u, p)
        // head
        p.color = Color.parseColor("#8B5CF6")
        rect.set(30 * u, 18 * u, 80 * u, 58 * u)
        c.drawRoundRect(rect, 12 * u, 12 * u, p)
        // eyes
        p.color = Color.WHITE
        c.drawCircle(43 * u, 36 * u, 6 * u, p)
        c.drawCircle(67 * u, 36 * u, 6 * u, p)
        p.color = Color.parseColor("#080B12")
        c.drawCircle(43 * u, 37 * u, 3 * u, p)
        c.drawCircle(67 * u, 37 * u, 3 * u, p)
        // mouth
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2 * u
        p.strokeCap = Paint.Cap.ROUND
        p.color = Color.WHITE
        rect.set(46 * u, 40 * u, 64 * u, 52 * u)
        c.drawArc(rect, 20f, 140f, false, p)
    }
}
