package app.learnvault

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.SurfaceTexture
import android.graphics.YuvImage
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import android.view.TextureView
import java.io.ByteArrayOutputStream

/**
 * What Saathi can SEE while the learner talks: the live camera and the shared screen.
 * Both send one small JPEG picture about every second to the live talk (the same way Gemini Live does it).
 * Nothing is saved on the phone and nothing goes anywhere else.
 */
private const val FRAME_GAP_MS = 1000L

/** Live camera: shows a preview in [view] and hands a JPEG frame to [onJpeg] about once a second. */
class CameraFeed(private val ctx: Context, private val view: TextureView, private val onJpeg: (ByteArray) -> Unit, private val onError: (String) -> Unit) {
    private var thread: HandlerThread? = null
    private var handler: Handler? = null
    private var dev: CameraDevice? = null
    private var sess: CameraCaptureSession? = null
    private var reader: ImageReader? = null
    private var front = false
    private var sensor = 90
    private var pw = 1280; private var ph = 720
    private var lastAt = 0L
    @Volatile private var last: ByteArray? = null
    @Volatile private var closed = false

    /** The newest frame (for the round shutter button). */
    fun still(): ByteArray? = last

    fun start() {
        closed = false
        thread = HandlerThread("lv-cam").also { it.start() }
        handler = Handler(thread!!.looper)
        if (view.isAvailable) open() else view.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(s: SurfaceTexture, w: Int, h: Int) { open() }
            override fun onSurfaceTextureSizeChanged(s: SurfaceTexture, w: Int, h: Int) { fit() }
            override fun onSurfaceTextureDestroyed(s: SurfaceTexture): Boolean = true
            override fun onSurfaceTextureUpdated(s: SurfaceTexture) { }
        }
    }

    fun flip() { front = !front; closeCamera(); open() }

    @SuppressLint("MissingPermission")
    private fun open() {
        if (closed) return
        try {
            val cm = ctx.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val want = if (front) CameraCharacteristics.LENS_FACING_FRONT else CameraCharacteristics.LENS_FACING_BACK
            val id = cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == want } ?: cm.cameraIdList.firstOrNull()
                ?: run { onError("No camera found"); return }
            val ch = cm.getCameraCharacteristics(id)
            sensor = ch.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
            val map = ch.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            val prev = map?.getOutputSizes(SurfaceTexture::class.java)?.filter { it.width <= 1280 && it.width * 9 == it.height * 16 || it.width <= 1280 && it.width * 3 == it.height * 4 }?.maxByOrNull { it.width }
                ?: map?.getOutputSizes(SurfaceTexture::class.java)?.filter { it.width <= 1280 }?.maxByOrNull { it.width }
            if (prev != null) { pw = prev.width; ph = prev.height }
            val yuv = map?.getOutputSizes(ImageFormat.YUV_420_888)?.filter { it.width <= 960 && it.width * ph == it.height * pw }?.maxByOrNull { it.width }
                ?: map?.getOutputSizes(ImageFormat.YUV_420_888)?.filter { it.width <= 960 }?.maxByOrNull { it.width }
            val iw = yuv?.width ?: 640; val ih = yuv?.height ?: 480
            reader = ImageReader.newInstance(iw, ih, ImageFormat.YUV_420_888, 2).also { r ->
                r.setOnImageAvailableListener({ x -> frame(x) }, handler)
            }
            fit()
            cm.openCamera(id, object : CameraDevice.StateCallback() {
                override fun onOpened(d: CameraDevice) { if (closed) { d.close(); return }; dev = d; session(d) }
                override fun onDisconnected(d: CameraDevice) { d.close(); dev = null }
                override fun onError(d: CameraDevice, e: Int) { d.close(); dev = null; if (!closed) this@CameraFeed.onError("The camera could not start") }
            }, handler)
        } catch (e: Throwable) { onError("The camera could not start") }
    }

    /** Fills the preview view without stretching the picture (centre crop, mirrored for the front camera). */
    private fun fit() {
        view.post {
            val vw = view.width.toFloat(); val vh = view.height.toFloat()
            if (vw <= 0f || vh <= 0f) return@post
            val a = ph.toFloat() / pw.toFloat()        // upright picture: width / height
            val v = vw / vh
            val m = Matrix()
            val sx = if (a > v) a / v else 1f
            val sy = if (a > v) 1f else v / a
            m.setScale(if (front) -sx else sx, sy, vw / 2f, vh / 2f)
            view.setTransform(m)
        }
    }

    private fun session(d: CameraDevice) {
        try {
            val st = view.surfaceTexture ?: return
            st.setDefaultBufferSize(pw, ph)
            val ps = Surface(st)
            val rs = reader?.surface ?: return
            val req = d.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW)
            req.addTarget(ps); req.addTarget(rs)
            req.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
            @Suppress("DEPRECATION")
            d.createCaptureSession(listOf(ps, rs), object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(s: CameraCaptureSession) {
                    if (closed) { s.close(); return }
                    sess = s
                    try { s.setRepeatingRequest(req.build(), null, handler) } catch (e: Throwable) { onError("The camera could not start") }
                }
                override fun onConfigureFailed(s: CameraCaptureSession) { onError("The camera could not start") }
            }, handler)
        } catch (e: Throwable) { onError("The camera could not start") }
    }

    private fun frame(r: ImageReader) {
        val im = try { r.acquireLatestImage() } catch (e: Throwable) { null } ?: return
        try {
            val now = System.currentTimeMillis()
            if (now - lastAt < FRAME_GAP_MS && last != null) return
            lastAt = now
            val j = upright(yuvToJpeg(im), if (front) (360 - sensor) % 360 else sensor, front)
            last = j
            onJpeg(j)
        } catch (_: Throwable) { } finally { try { im.close() } catch (_: Throwable) { } }
    }

    private fun upright(jpeg: ByteArray, deg: Int, mirror: Boolean): ByteArray {
        if (deg == 0 && !mirror) return jpeg
        val b = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size) ?: return jpeg
        val m = Matrix(); m.postRotate(deg.toFloat()); if (mirror) m.postScale(-1f, 1f)
        val o = Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
        val out = ByteArrayOutputStream(); o.compress(Bitmap.CompressFormat.JPEG, 70, out)
        return out.toByteArray()
    }

    private fun closeCamera() {
        try { sess?.close() } catch (_: Throwable) { }; sess = null
        try { dev?.close() } catch (_: Throwable) { }; dev = null
        try { reader?.close() } catch (_: Throwable) { }; reader = null
    }

    fun stop() {
        closed = true
        closeCamera()
        try { thread?.quitSafely() } catch (_: Throwable) { }
        thread = null; handler = null
    }
}

internal fun yuvToJpeg(img: Image, quality: Int = 70): ByteArray {
    val w = img.width; val h = img.height
    val y = img.planes[0]; val u = img.planes[1]; val v = img.planes[2]
    val nv = ByteArray(w * h * 3 / 2)
    var pos = 0
    val yb = y.buffer
    for (row in 0 until h) { yb.position(row * y.rowStride); yb.get(nv, pos, w); pos += w }
    val ub = u.buffer; val vb = v.buffer
    for (row in 0 until h / 2) for (col in 0 until w / 2) {
        nv[pos++] = vb.get(row * v.rowStride + col * v.pixelStride)
        nv[pos++] = ub.get(row * u.rowStride + col * u.pixelStride)
    }
    val out = ByteArrayOutputStream()
    YuvImage(nv, ImageFormat.NV21, w, h, null).compressToJpeg(Rect(0, 0, w, h), quality, out)
    return out.toByteArray()
}

/** Screen share: one small JPEG of the whole screen about once a second. [onEnd] runs when Android or the learner stops the sharing. */
class ScreenFeed(private val ctx: Context, private val proj: MediaProjection, private val onJpeg: (ByteArray) -> Unit, private val onEnd: () -> Unit) {
    private var thread: HandlerThread? = null
    private var vd: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var lastAt = 0L
    private var w = 0; private var h = 0

    fun start() {
        val dm = ctx.resources.displayMetrics
        val k = 960f / maxOf(dm.widthPixels, dm.heightPixels).coerceAtLeast(1)
        w = (dm.widthPixels * k).toInt().coerceAtLeast(2) and 1.inv(); h = (dm.heightPixels * k).toInt().coerceAtLeast(2) and 1.inv()
        thread = HandlerThread("lv-screen").also { it.start() }
        val hd = Handler(thread!!.looper)
        proj.registerCallback(object : MediaProjection.Callback() { override fun onStop() { onEnd() } }, hd)   // Android 14 needs this before the display is made
        val r = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
        reader = r
        r.setOnImageAvailableListener({ x -> grab(x) }, hd)
        vd = proj.createVirtualDisplay("lv-share", w, h, dm.densityDpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, r.surface, null, hd)
    }

    private fun grab(r: ImageReader) {
        val im = try { r.acquireLatestImage() } catch (e: Throwable) { null } ?: return
        try {
            val now = System.currentTimeMillis()
            if (now - lastAt < FRAME_GAP_MS) return
            lastAt = now
            val pl = im.planes[0]
            val pad = (pl.rowStride - pl.pixelStride * w) / pl.pixelStride
            val wide = Bitmap.createBitmap(w + pad, h, Bitmap.Config.ARGB_8888)
            wide.copyPixelsFromBuffer(pl.buffer)
            val bmp = Bitmap.createBitmap(wide, 0, 0, w, h)
            val out = ByteArrayOutputStream(); bmp.compress(Bitmap.CompressFormat.JPEG, 60, out)
            onJpeg(out.toByteArray())
        } catch (_: Throwable) { } finally { try { im.close() } catch (_: Throwable) { } }
    }

    fun stop() {
        try { vd?.release() } catch (_: Throwable) { }; vd = null
        try { reader?.close() } catch (_: Throwable) { }; reader = null
        try { proj.stop() } catch (_: Throwable) { }
        try { thread?.quitSafely() } catch (_: Throwable) { }; thread = null
    }
}
