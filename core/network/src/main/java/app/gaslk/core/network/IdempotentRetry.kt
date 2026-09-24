package app.gaslk.core.network

import kotlinx.coroutines.delay
import java.io.IOException

/** Retries GET/read operations only. POST operations are intentionally never retried here. */
class IdempotentRetry {
    suspend fun <T> run(block: suspend () -> T): T {
        var last: Throwable? = null
        // One controlled retry is enough for a safe GET. Three 30-second attempts made a tab
        // appear frozen for more than a minute when the PHP backend stalled.
        val delays = longArrayOf(0L, 700L)
        for ((index, wait) in delays.withIndex()) {
            if (wait > 0) delay(wait)
            try { return block() } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                last = t
                if (!retryable(t) || index == delays.lastIndex) throw t
            }
        }
        throw last ?: IOException("Read operation failed")
    }

    private fun retryable(t: Throwable): Boolean = t is IOException ||
        (t is BackendHttpException && t.status in setOf(502, 503, 504))
}
