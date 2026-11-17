package app.learnvault

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.view.Display
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * A tiny picture of the reel that was on screen (Android 11+ only).
 * - the top, bottom and right edges are cut off (app logo, caption, like/share buttons), so mostly the video stays
 * - about 320 px wide, JPEG, usually 10-20 KB
 * - saved only inside the app's private folder (not in Gallery / Photos), never uploaded
 */
object Shots {
    private var lastAt = 0L

    fun dir(ctx: android.content.Context) = File(ctx.filesDir, "shots").apply { mkdirs() }
    fun urlOf(id: String) = "https://appassets.androidplatform.net/shots/$id.jpg"

    /** Cut-off fractions: top, bottom, left, right. */
    private const val TOP = 0.10f
    private const val BOTTOM = 0.22f
    private const val LEFT = 0.02f
    private const val RIGHT = 0.18f
    private const val WIDTH = 320
    private const val MAX_BYTES = 20_000

    fun capture(svc: AccessibilityService, id: String) {
        if (Build.VERSION.SDK_INT < 29) return                 // Android 9 and older: no picture, the note keeps only its caption
        val now = System.currentTimeMillis()
        if (now - lastAt < 1200) return                         // Android allows about one screenshot per second
        lastAt = now
        if (Build.VERSION.SDK_INT < 30) { fromProjection(svc, id); return }   // Android 10: use the tracker's own screen permission
        try {
            svc.takeScreenshot(Display.DEFAULT_DISPLAY, svc.mainExecutor, object : AccessibilityService.TakeScreenshotCallback {
                override fun onSuccess(r: AccessibilityService.ScreenshotResult) {
                    try {
                        val hb = r.hardwareBuffer
                        val full = Bitmap.wrapHardwareBuffer(hb, r.colorSpace)?.copy(Bitmap.Config.ARGB_8888, false)
                        hb.close()
                        if (full != null) save(svc, id, full)
                    } catch (e: Throwable) { }
                }
                override fun onFailure(code: Int) { }          // e.g. a protected screen: no picture, that is fine
            })
        } catch (e: Throwable) { }
    }

    /** Android 10 only: one frame from the tracker's MediaProjection (no new permission). Android 11+ uses takeScreenshot above. */
    private fun fromProjection(ctx: android.content.Context, id: String) {
        val p = CaptureService.projection ?: return
        Thread {
            var vd: android.hardware.display.VirtualDisplay? = null
            var ir: android.media.ImageReader? = null
            try {
                val dm = ctx.resources.displayMetrics
                val w = dm.widthPixels; val h = dm.heightPixels
                val reader = android.media.ImageReader.newInstance(w, h, android.graphics.PixelFormat.RGBA_8888, 2)
                ir = reader
                vd = p.createVirtualDisplay("lvshot", w, h, dm.densityDpi, android.hardware.display.DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.surface, null, null)
                Thread.sleep(300)
                var img: android.media.Image? = null
                val end = System.currentTimeMillis() + 1500
                while (img == null && System.currentTimeMillis() < end) { img = reader.acquireLatestImage(); if (img == null) Thread.sleep(60) }
                val im = img ?: return@Thread
                val pl = im.planes[0]
                val rowPad = pl.rowStride - pl.pixelStride * w
                val wide = Bitmap.createBitmap(w + rowPad / pl.pixelStride, h, Bitmap.Config.ARGB_8888)
                wide.copyPixelsFromBuffer(pl.buffer)
                im.close()
                save(ctx, id, Bitmap.createBitmap(wide, 0, 0, w, h))
            } catch (e: Throwable) {
            } finally {
                try { vd?.release() } catch (e: Throwable) { }
                try { ir?.close() } catch (e: Throwable) { }
            }
        }.start()
    }

    private fun save(svc: android.content.Context, id: String, full: Bitmap) {
        Thread {
            try {
                val w = full.width; val h = full.height
                val r = Rect((w * LEFT).toInt(), (h * TOP).toInt(), (w * (1 - RIGHT)).toInt(), (h * (1 - BOTTOM)).toInt())
                val crop = Bitmap.createBitmap(full, r.left, r.top, r.width(), r.height())
                val th = Bitmap.createScaledBitmap(crop, WIDTH, (WIDTH * crop.height / crop.width.toFloat()).toInt().coerceAtLeast(1), true)
                if (isBlack(th)) return@Thread                  // protected / DRM screen shows black: skip
                var q = 60; var bytes: ByteArray
                do {
                    val o = ByteArrayOutputStream()
                    th.compress(Bitmap.CompressFormat.JPEG, q, o)
                    bytes = o.toByteArray(); q -= 10
                } while (bytes.size > MAX_BYTES && q >= 20)
                File(dir(svc), "$id.jpg").writeBytes(bytes)
                val st = Store(svc)
                if (st.get(id) != null) {
                    st.update(id, org.json.JSONObject().put("thumb", urlOf(id)))
                    Tracker.onChange?.invoke()
                } else File(dir(svc), "$id.jpg").delete()      // the reel was removed meanwhile
            } catch (e: Throwable) { }
        }.start()
    }

    private fun isBlack(b: Bitmap): Boolean {
        var sum = 0L; var n = 0
        for (y in 0 until b.height step 12) for (x in 0 until b.width step 12) {
            val c = b.getPixel(x, y); sum += ((c shr 16) and 255) + ((c shr 8) and 255) + (c and 255); n++
        }
        return n > 0 && sum / (n * 3) < 6
    }
}
