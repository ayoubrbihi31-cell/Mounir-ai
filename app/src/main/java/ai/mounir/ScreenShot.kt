package ai.mounir

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.view.WindowManager
import java.nio.ByteBuffer

// Takes one picture of the screen only when asked
class ScreenShot(private val ctx: Context, private val onEnd: () -> Unit) {
    private val handler = Handler(Looper.getMainLooper())
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var w = 0
    private var h = 0

    val ready: Boolean get() = display != null

    fun start(code: Int, data: Intent) {
        stop()
        val mpm = ctx.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val p = mpm.getMediaProjection(code, data) ?: return
        p.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                if (projection === p) {
                    release()
                    onEnd()
                }
            }
        }, handler)
        val m = DisplayMetrics()
        @Suppress("DEPRECATION")
        (ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(m)
        w = 720
        h = m.heightPixels * w / m.widthPixels
        projection = p
        display = p.createVirtualDisplay(
            "mounir", w, h, m.densityDpi * w / m.widthPixels,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, null, null, handler
        )
    }

    fun capture(done: (Bitmap?) -> Unit) {
        val vd = display
        if (vd == null) {
            done(null)
            return
        }
        val reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
        var finished = false
        fun finish(b: Bitmap?) {
            if (finished) return
            finished = true
            vd.setSurface(null)
            reader.setOnImageAvailableListener(null, null)
            reader.close()
            done(b)
        }
        reader.setOnImageAvailableListener({ r ->
            if (!finished) {
                val image = r.acquireLatestImage()
                if (image != null) {
                    val bitmap = try { toBitmap(image) } catch (e: Exception) { null }
                    image.close()
                    finish(bitmap)
                }
            }
        }, handler)
        vd.surface = reader.surface
        handler.postDelayed({ finish(null) }, 4000)
    }

    private fun toBitmap(image: Image): Bitmap {
        val plane = image.planes[0]
        val buffer = ByteBuffer.allocate(plane.rowStride * image.height)
        buffer.put(plane.buffer)
        buffer.rewind()
        val full = Bitmap.createBitmap(plane.rowStride / plane.pixelStride, image.height, Bitmap.Config.ARGB_8888)
        full.copyPixelsFromBuffer(buffer)
        return Bitmap.createBitmap(full, 0, 0, image.width, image.height)
    }

    private fun release() {
        handler.removeCallbacksAndMessages(null)
        display?.release()
        display = null
        projection = null
    }

    fun stop() {
        val p = projection
        release()
        p?.stop()
    }
}
