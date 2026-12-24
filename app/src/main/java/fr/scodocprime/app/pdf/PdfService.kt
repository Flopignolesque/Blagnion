package fr.scodocprime.app.pdf

import android.app.Service
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.IBinder
import android.os.ParcelFileDescriptor
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import kotlin.concurrent.thread

class PdfService : Service() {
    private var renderer: PdfRenderer? = null
    private val lock = Any()

    private val binder = object : IPdfRenderer.Stub() {
        override fun open(pdf: ParcelFileDescriptor): IntArray = synchronized(lock) {
            renderer?.close()
            renderer = null
            val r = runCatching { PdfRenderer(pdf) }.getOrElse {
                pdf.close()
                return IntArray(0)
            }
            renderer = r
            val n = r.pageCount.coerceAtMost(MAX_PAGES)
            runCatching {
                IntArray(n * 2).also { a ->
                    for (i in 0 until n) {
                        val p = r.openPage(i)
                        try {
                            a[2 * i] = p.width
                            a[2 * i + 1] = p.height
                        } finally {
                            p.close()
                        }
                    }
                }
            }.getOrDefault(IntArray(0))
        }

        override fun render(page: Int, width: Int, sink: ParcelFileDescriptor) {
            ParcelFileDescriptor.AutoCloseOutputStream(sink).use { os ->
                val bytes = synchronized(lock) { jpeg(page, width) } ?: return
                DataOutputStream(os).apply {
                    writeInt(bytes.size)
                    write(bytes)
                    flush()
                }
            }
        }

        override fun close() {
            synchronized(lock) {
                renderer?.close()
                renderer = null
            }
        }
    }

    private fun jpeg(i: Int, width: Int): ByteArray? = runCatching {
        val r = renderer ?: return null
        if (i !in 0 until r.pageCount.coerceAtMost(MAX_PAGES)) return null
        val w = width.coerceIn(100, 2000)
        val p = r.openPage(i)
        try {
            val h = (w.toLong() * p.height / p.width.coerceAtLeast(1)).toInt().coerceIn(1, 8000)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            try {
                bmp.eraseColor(Color.WHITE)
                p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
            } finally {
                bmp.recycle()
            }
        } finally {
            p.close()
        }
    }.getOrNull()

    override fun onBind(intent: Intent): IBinder = binder

    override fun onDestroy() {
        thread { synchronized(lock) { renderer?.close() } }
        super.onDestroy()
    }

    companion object {
        const val MAX_PAGES = 2000
    }
}
