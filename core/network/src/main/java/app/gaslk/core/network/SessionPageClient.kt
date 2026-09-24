package app.gaslk.core.network

import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Follow the server's cookie-renewal redirects for safe page reads only. */
internal class SessionPageClient(client: OkHttpClient) {
    private val client = client.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    suspend fun get(initial: Request): Response {
        require(initial.method == "GET") { "Session page navigation only supports GET" }
        var request = initial
        repeat(MAX_REDIRECTS) {
            val response = client.newCall(request).await()
            if (response.code !in setOf(301, 302, 303, 307, 308)) return response
            val target = response.header("Location")?.let(request.url::resolve)
            response.close()
            if (target == null || !sameOrigin(initial.url, target) ||
                target.username.isNotEmpty() || target.password.isNotEmpty()
            ) {
                throw BackendCompatibilityException("Unsupported session redirect")
            }
            request = request.newBuilder().url(target).get().build()
        }
        throw BackendCompatibilityException("Too many session redirects")
    }

    companion object {
        private const val MAX_REDIRECTS = 4
        fun sameOrigin(first: HttpUrl, second: HttpUrl): Boolean =
            first.scheme == "https" && second.scheme == "https" &&
                first.host == second.host && first.port == second.port
    }
}

/** Cancels the underlying socket as soon as its coroutine is cancelled. */
private suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (continuation.isActive) continuation.resumeWithException(e)
        }

        override fun onResponse(call: Call, response: Response) {
            if (continuation.isActive) continuation.resume(response)
            else response.close()
        }
    })
    continuation.invokeOnCancellation { cancel() }
}
