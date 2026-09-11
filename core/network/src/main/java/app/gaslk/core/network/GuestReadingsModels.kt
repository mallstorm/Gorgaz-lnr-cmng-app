package app.gaslk.core.network

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

object GuestReadingsConfig {
    val formUrl: HttpUrl = "https://www.chmng.ru/pokazania/".toHttpUrl()
    val responseUrl: HttpUrl = "https://www.chmng.ru/pokazania/response.php".toHttpUrl()
    const val officialUrl: String = "https://www.chmng.ru/pokazania/"
}

object GuestReadingsEndpointPolicy {
    fun isAllowed(url: HttpUrl): Boolean {
        if (!url.isHttps) return false
        val host = url.host.lowercase().trimEnd('.')
        return host == "chmng.ru" || host.endsWith(".chmng.ru")
    }

    fun requireAllowed(url: HttpUrl): HttpUrl {
        if (!isAllowed(url)) {
            throw BackendCompatibilityException("Guest readings endpoint is outside the CHMNG HTTPS allowlist")
        }
        return url
    }
}

data class GuestBranchOption(
    val value: String,
    val label: String,
    val base: String,
)

data class GuestManagementOption(
    val value: String,
    val label: String,
    val branchScope: String? = null,
)

data class GuestMeter(
    val uuid: String,
    val name: String,
    val serial: String,
) {
    val displayName: String
        get() = buildString {
            append(name.ifBlank { "Счётчик" })
            if (serial.isNotBlank()) append(" · № ").append(serial)
        }
}

data class GuestReadingsFieldNames(
    val branch: String,
    val management: String,
    val account: String,
    val reading: String,
    val meter: String,
    val captchaCode: String,
    val captchaWord: String,
    val consent: String,
    val consentValue: String,
    val base: String = "base",
)

data class GuestCaptchaDescriptor(
    val code: String,
    val imageUrl: HttpUrl,
)

data class GuestCaptchaChallenge(
    val code: String,
    val imageBytes: ByteArray,
    val mimeType: String,
)

data class GuestReadingsBootstrap(
    val branches: List<GuestBranchOption>,
    val managements: List<GuestManagementOption>,
    val fields: GuestReadingsFieldNames,
    val captcha: GuestCaptchaChallenge,
    val accountMaxLength: Int = 12,
) {
    fun managementsFor(branch: GuestBranchOption?): List<GuestManagementOption> {
        branch ?: return managements
        val scoped = managements.filter { option ->
            val scope = option.branchScope?.trim()?.lowercase().orEmpty()
            scope.isNotBlank() && (
                scope == branch.value.trim().lowercase() ||
                    scope == branch.base.trim().lowercase() ||
                    scope == branch.label.trim().lowercase()
                )
        }
        return scoped.ifEmpty { managements }
    }
}

data class GuestReadingVerification(
    val branchLabel: String,
    val managementLabel: String,
    val accountNumber: String,
    val beforeValue: String,
    val newValue: String,
    val date: String,
    val abonentUuid: String,
    val equipmUuid: String,
    val pay: String,
    val base: String,
)

data class GuestReadingSubmissionResult(
    val message: String,
)
