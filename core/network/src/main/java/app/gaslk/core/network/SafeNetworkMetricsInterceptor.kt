package app.gaslk.core.network

import android.util.Log
import okhttp3.Interceptor
import okhttp3.Response
import java.util.concurrent.TimeUnit

/** Debug-only interceptor. Never logs query strings, headers, bodies or cookies. */
class SafeNetworkMetricsInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val start = System.nanoTime()
        return try {
            chain.proceed(request).also { response ->
                val ms = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start)
                Log.d("GasLK.Network", "${request.method} ${request.url.encodedPath} -> ${response.code} (${ms}ms)")
            }
        } catch (t: Throwable) {
            val ms = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start)
            Log.d("GasLK.Network", "${request.method} ${request.url.encodedPath} -> network error (${ms}ms)")
            throw t
        }
    }
}
