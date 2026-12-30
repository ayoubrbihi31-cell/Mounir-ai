package ai.mounir

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.view.accessibility.AccessibilityEvent

// Taps the screen only after the user agreed
class Clicker : AccessibilityService() {
    companion object { var me: Clicker? = null }

    override fun onServiceConnected() { me = this }
    override fun onUnbind(intent: Intent?): Boolean { me = null; return false }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    // up = next video
    fun swipe(up: Boolean) {
        val m = resources.displayMetrics
        val x = m.widthPixels / 2f
        val low = m.heightPixels * 0.75f
        val high = m.heightPixels * 0.25f
        val path = Path().apply {
            moveTo(x, if (up) low else high)
            lineTo(x, if (up) high else low)
        }
        dispatchGesture(
            GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, 250)).build(),
            null, null
        )
    }

    fun tap(x: Float, y: Float) {
        val path = Path().apply { moveTo(x, y) }
        dispatchGesture(
            GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, 80)).build(),
            null, null
        )
    }
}
