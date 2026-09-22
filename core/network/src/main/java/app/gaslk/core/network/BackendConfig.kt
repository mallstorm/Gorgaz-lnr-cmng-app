package app.gaslk.core.network

import okhttp3.HttpUrl.Companion.toHttpUrl

object BackendConfig {
    val baseUrl = "https://luganskgaz.chmng.ru/".toHttpUrl()
    const val compatibilityVersion = "CHMNG_LK_2026_09_NATIVE_02"
}
