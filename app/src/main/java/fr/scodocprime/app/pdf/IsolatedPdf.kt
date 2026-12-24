package fr.scodocprime.app.pdf

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import android.os.ParcelFileDescriptor
import java.io.DataInputStream
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

class IsolatedPdf private constructor(
    private val ctx: Context,
    private val conn: ServiceConnection,
    private val remote: IPdfRenderer,
    val sizes: List<Pair<Int, Int>>,
) {
    private val closed = AtomicBoolean(false)

    @Synchronized
    fun jpeg(i: Int, width: Int): ByteArray? {
        if (closed.get() || i !in sizes.indices) return null
        val pipe = runCatching { ParcelFileDescriptor.createPipe() }.getOrNull() ?: return null
        try {
            remote.render(i, width, pipe[1])
        } catch (e: Exception) {
            pipe[0].close()
            return null
        } finally {
            pipe[1].close()
        }
        return runCatching {
            DataInputStream(ParcelFileDescriptor.AutoCloseInputStream(pipe[0])).use { d ->
                val n = d.readInt()
                if (n !in 1..MAX_JPEG) null else ByteArray(n).also { d.readFully(it) }
            }
        }.getOrNull()
    }

    fun close() {
        if (closed.getAndSet(true)) return
        runCatching { ctx.unbindService(conn) }
    }

    companion object {
        private const val MAX_JPEG = 30_000_000

        suspend fun open(context: Context, file: File): IsolatedPdf? {
            val ctx = context.applicationContext
            val ready = CompletableDeferred<IPdfRenderer?>()
            val conn = object : ServiceConnection {
                override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                    ready.complete(service?.let { IPdfRenderer.Stub.asInterface(it) })
                }

                override fun onServiceDisconnected(name: ComponentName?) {}

                override fun onBindingDied(name: ComponentName?) {
                    ready.complete(null)
                }

                override fun onNullBinding(name: ComponentName?) {
                    ready.complete(null)
                }
            }
            if (!ctx.bindService(Intent(ctx, PdfService::class.java), conn, Context.BIND_AUTO_CREATE)) return null
            val remote = withTimeoutOrNull(10_000) { ready.await() }
            val dims = remote?.let {
                withContext(Dispatchers.IO) {
                    runCatching { ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd -> it.open(fd) } }.getOrNull()
                }
            }
            if (remote == null || dims == null || dims.isEmpty() || dims.size % 2 != 0) {
                runCatching { remote?.close() }
                runCatching { ctx.unbindService(conn) }
                return null
            }
            val sizes = (0 until dims.size / 2).map { dims[2 * it].coerceAtLeast(1) to dims[2 * it + 1].coerceAtLeast(1) }
            return IsolatedPdf(ctx, conn, remote, sizes)
        }
    }
}
