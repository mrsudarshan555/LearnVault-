package android.print

import android.content.Context
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.webkit.WebView
import android.webkit.WebViewClient
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Makes a PDF with the phone's own Chrome engine (the WebView), the same engine and the same Skia PDF writer as Chrome's "Save as PDF".
 * It lives in the package android.print because the print callbacks have package-private constructors.
 * Call it from a background thread. Returns false if anything fails, so the caller can fall back to the old writer.
 */
object LvPdfPrint {
    fun render(ctx: Context, html: String, out: File, marginMils: Int = 396, timeoutMs: Long = 30000): Boolean {
        if (Looper.myLooper() == Looper.getMainLooper()) return false
        val latch = CountDownLatch(1)
        val ok = BooleanArray(1)
        val main = Handler(Looper.getMainLooper())
        main.post {
            var wv: WebView? = null
            try {
                val v = WebView(ctx.applicationContext)
                wv = v
                v.settings.javaScriptEnabled = false
                v.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String?) {
                        main.postDelayed({
                            try { print(view, out, marginMils) { r -> ok[0] = r; latch.countDown(); try { view.destroy() } catch (e: Throwable) { } } }
                            catch (e: Throwable) { latch.countDown(); try { view.destroy() } catch (x: Throwable) { } }
                        }, 350)
                    }
                }
                v.loadDataWithBaseURL("file:///android_asset/", html, "text/html", "utf-8", null)
            } catch (e: Throwable) { latch.countDown(); try { wv?.destroy() } catch (x: Throwable) { } }
        }
        latch.await(timeoutMs, TimeUnit.MILLISECONDS)
        return ok[0] && out.exists() && out.length() > 800
    }

    private fun print(v: WebView, out: File, mm: Int, done: (Boolean) -> Unit) {
        val attrs = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.NA_LETTER)
            .setResolution(PrintAttributes.Resolution("pdf", "pdf", 600, 600))
            .setMinMargins(PrintAttributes.Margins(mm, mm, mm, mm))
            .build()
        val ad = v.createPrintDocumentAdapter("LearnVault")
        ad.onLayout(null, attrs, null, object : PrintDocumentAdapter.LayoutResultCallback() {
            override fun onLayoutFinished(info: PrintDocumentInfo?, changed: Boolean) {
                try {
                    val pfd = ParcelFileDescriptor.open(out, ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_TRUNCATE)
                    ad.onWrite(arrayOf(PageRange.ALL_PAGES), pfd, CancellationSignal(), object : PrintDocumentAdapter.WriteResultCallback() {
                        override fun onWriteFinished(pages: Array<PageRange>?) { try { pfd.close() } catch (e: Throwable) { }; done(true) }
                        override fun onWriteFailed(error: CharSequence?) { try { pfd.close() } catch (e: Throwable) { }; done(false) }
                    })
                } catch (e: Throwable) { done(false) }
            }
            override fun onLayoutFailed(error: CharSequence?) { done(false) }
        }, null)
    }
}
