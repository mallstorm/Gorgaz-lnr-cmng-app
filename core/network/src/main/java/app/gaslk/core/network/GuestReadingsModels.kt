package app.gaslk.core.network

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.math.BigDecimal

/**
 * Public meter-reading service https://www.chmng.ru/pokazania/ (no cabinet login).
 *
 * Contract captured from the live page and its `assets/scripts/send-form.js`:
 *  1. GET /pokazania/ — branch list (`li[data-id]`), management list for Luganskgaz
 *     (`li[data-value]` with an account-prefix hint), Bitrix `captcha_code` + image.
 *  2. POST response.php `{listMeters:1, account-number, base}` → `{meters:[{uuid,name,serial}]}`.
 *  3. POST response.php with the form fields → `{result:"success", abonentUuid, equipmUuid,
 *     beforeValue, pay}` or HTTP 4xx `{error, captcha_code, link}` with a fresh CAPTCHA.
 *  4. POST response.php with the confirmation fields and `sendEquipments:"1"` → accepted.
 */
object GuestReadingsConfig {
    val formUrl: HttpUrl = "https://www.chmng.ru/pokazania/".toHttpUrl()
    val responseUrl: HttpUrl = "https://www.chmng.ru/pokazania/response.php".toHttpUrl()
    const val officialUrl: String = "https://www.chmng.ru/pokazania/"
    const val paymentUrl: String = "https://www.chmng.ru/oplata/"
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

data class GuestBranch(
    /** `data-id` of the branch option (luganskgaz, hersongaz, …). */
    val id: String,
    /** Full branch name exactly as the site submits it. */
    val label: String,
    /** `base` value computed the same way as the site script. */
    val base: String,
) {
    /** Only Luganskgaz asks for a management and a 12-digit account. */
    val requiresManagement: Boolean get() = id == LUGANSKGAZ
    val accountLength: Int? get() = if (id == LUGANSKGAZ) 12 else null

    val shortLabel: String get() = Regex("«([^»]+)»").find(label)?.groupValues?.get(1) ?: label

    companion object { const val LUGANSKGAZ = "luganskgaz" }
}

data class GuestManagement(
    val label: String,
    /** Leading digits of account numbers served by this management, e.g. "81010". */
    val accountPrefix: String? = null,
)

data class GuestCaptcha(val code: String, val imageUrl: HttpUrl)

class GuestCaptchaImage(val code: String, val bytes: ByteArray, val mimeType: String)

data class GuestForm(
    val branches: List<GuestBranch>,
    val managements: List<GuestManagement>,
    val captcha: GuestCaptchaImage,
)

data class GuestMeter(val uuid: String, val name: String, val serial: String) {
    val displayName: String
        get() = buildString {
            append(name.ifBlank { "Счётчик" })
            if (serial.isNotBlank()) append(" · № ").append(serial)
        }
}

data class GuestReadingRequest(
    val branch: GuestBranch,
    val management: GuestManagement?,
    val accountNumber: String,
    val reading: String,
    val meter: GuestMeter?,
    val captchaCode: String,
    val captchaWord: String,
)

data class GuestVerification(
    val request: GuestReadingRequest,
    val abonentUuid: String,
    val equipmUuid: String,
    /** Previous reading registered by the service. */
    val beforeValue: String,
    /** `dd.MM.yyyy`, the date the site shows and submits. */
    val date: String,
    /** Balance at the start of the month: positive = debt, negative = overpayment. */
    val pay: BigDecimal?,
) {
    val consumption: Double?
        get() {
            val before = beforeValue.replace(',', '.').toDoubleOrNull() ?: return null
            val now = request.reading.replace(',', '.').toDoubleOrNull() ?: return null
            return (BigDecimal.valueOf(now) - BigDecimal.valueOf(before)).toDouble()
        }
}

data class GuestSubmissionResult(val message: String, val pay: BigDecimal?)

/** The service rejected the form (wrong CAPTCHA, unknown account…) and issued a new CAPTCHA. */
class GuestFormRejectedException(
    message: String,
    val newCaptcha: GuestCaptcha?,
) : RuntimeException(message)
