package app.gaslk.core.network

import okhttp3.Interceptor
import okhttp3.Response

class BackendHeadersInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request().newBuilder()
            .header("Accept-Language", "ru-RU,ru;q=0.9")
            .header("Accept", "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.8")
            .header("Cache-Control", "no-cache")
            .build()
        return chain.proceed(request)
    }
}
