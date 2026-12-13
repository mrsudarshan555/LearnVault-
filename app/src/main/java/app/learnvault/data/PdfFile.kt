package app.learnvault.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File

/**
 * Opens a PDF and renders the first pages for the reader. Step 3 reads exported/generated PDFs;
 * Step 4 adds the SAF picker and the AI ask bar.
 */
object PdfFile {
    var name: String = ""
        private set
    var total: Int = 0
        private set
    var pages: List<Bitmap> = emptyList()
        private set
    var error: String = ""
        private set

    /** Bumped on the main thread after pages/name/total change. */
    val version = MutableStateFlow(0)

    private val main = Handler(Looper.getMainLooper())
    private var file: File? = null

    fun open(ctx: Context, uri: Uri, displayName: String, maxPages: Int = 5) {
        val app = ctx.applicationContext
        name = displayName.ifBlank { "PDF" }
        total = 0
        pages = emptyList()
        error = ""
        bump()
        Thread {
            try {
                val f = copyToCache(app, uri)
                file = f
                render(f, maxPages)
            } catch (e: Throwable) {
                fail(e.message ?: "Could not open this PDF")
            }
        }.start()
    }

    fun openFile(ctx: Context, f: File, displayName: String, maxPages: Int = 5) {
        name = displayName.ifBlank { f.name }
        total = 0
        pages = emptyList()
        error = ""
        file = f
        bump()
        Thread { render(f, maxPages) }.start()
    }

    private fun copyToCache(ctx: Context, uri: Uri): File {
        if (uri.scheme == "file") return File(uri.path ?: throw IllegalArgumentException("bad file"))
        val out = File(ctx.cacheDir, "pdf_view.pdf")
        ctx.contentResolver.openInputStream(uri)?.use { input ->
            out.outputStream().use { o -> input.copyTo(o) }
        } ?: throw IllegalStateException("Could not read the file")
        return out
    }

    /** The whole PDF as base64 (what Ai.askPdf / Ai.notePdf send to Gemini). "" when no PDF is open. */
    fun base64(): String = try {
        val f = file
        if (f == null || !f.exists()) "" else android.util.Base64.encodeToString(f.readBytes(), android.util.Base64.NO_WRAP)
    } catch (e: Throwable) { "" }

    private fun render(f: File, maxPages: Int) {
        var pfd: ParcelFileDescriptor? = null
        var r: PdfRenderer? = null
        try {
            pfd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
            r = PdfRenderer(pfd)
            val n = r.pageCount
            val out = ArrayList<Bitmap>()
            val count = minOf(n, maxPages)
            for (i in 0 until count) {
                val page = r.openPage(i)
                try {
                    val w = 760
                    val h = (w.toFloat() * page.height / page.width).toInt().coerceAtLeast(1)
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    out.add(bmp)
                } finally {
                    page.close()
                }
            }
            main.post {
                pages = out
                total = n
                error = ""
                bump()
            }
        } catch (e: Throwable) {
            fail(e.message ?: "Could not open this PDF")
        } finally {
            try { r?.close() } catch (e: Exception) { }
            try { pfd?.close() } catch (e: Exception) { }
        }
    }

    private fun fail(msg: String) {
        main.post {
            error = msg
            bump()
        }
    }

    private fun bump() {
        version.value = version.value + 1
    }

    fun clear() {
        name = ""
        total = 0
        pages = emptyList()
        error = ""
        file = null
        bump()
    }
}
