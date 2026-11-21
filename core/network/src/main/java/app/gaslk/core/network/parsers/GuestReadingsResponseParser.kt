package app.gaslk.core.network.parsers

import app.gaslk.core.network.BackendCompatibilityException
import app.gaslk.core.network.BackendOperationException
import app.gaslk.core.network.GuestCaptcha
import app.gaslk.core.network.GuestFormRejectedException
import app.gaslk.core.network.GuestMeter
import app.gaslk.core.network.GuestReadingRequest
import app.gaslk.core.network.GuestReadingsConfig
import app.gaslk.core.network.GuestReadingsEndpointPolicy
import app.gaslk.core.network.GuestSubmissionResult
import app.gaslk.core.network.GuestVerification
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.math.BigDecimal

class GuestReadingsResponseParser {
    /** An empty list is valid: the site then submits an empty `equipmUuid`. */
    fun parseMeters(element: JsonElement?): List<GuestMeter> {
        val array = when (element) {
            is JsonArray -> element
            is JsonObject -> element["meters"] as? JsonArray
            else -> null
        } ?: return emptyList()
        return array.mapNotNull { item ->
            val obj = item as? JsonObject ?: return@mapNotNull null
            val uuid = obj.text("uuid", "equipmUuid") ?: return@mapNotNull null
            GuestMeter(uuid, obj.text("name").orEmpty(), obj.text("serial", "number").orEmpty())
        }.distinctBy { it.uuid }
    }

    fun parseVerification(
        httpCode: Int,
        element: JsonElement?,
        request: GuestReadingRequest,
        today: String,
    ): GuestVerification {
        val obj = element as? JsonObject
        if (httpCode !in 200..299 || obj?.text("result") != "success") {
            throw rejection(obj, "Сервис не принял данные формы. Проверьте лицевой счёт и код с картинки.")
        }
        return GuestVerification(
            request = request,
            abonentUuid = obj.text("abonentUuid")
                ?: throw BackendCompatibilityException("Guest verification abonentUuid is missing"),
            equipmUuid = obj.text("equipmUuid").orEmpty().ifBlank { request.meter?.uuid.orEmpty() },
            beforeValue = obj.text("beforeValue").orEmpty(),
            date = today,
            pay = obj.text("pay")?.replace(',', '.')?.toBigDecimalOrNull(),
        )
    }

    /**
     * The site shows "Ваши показания приняты!" for any JSON reply with HTTP 2xx or 400. A 400
     * carrying an explicit `error` text is reported to the user instead of being hidden.
     */
    fun parseSubmission(httpCode: Int, element: JsonElement?, pay: BigDecimal?): GuestSubmissionResult {
        val obj = element as? JsonObject
        val error = obj?.text("error")
        return when {
            httpCode in 200..299 && error == null -> GuestSubmissionResult("Ваши показания приняты!", pay)
            httpCode == 400 && error == null && element != null -> GuestSubmissionResult("Ваши показания приняты!", pay)
            error != null -> throw BackendOperationException(cleanHtml(error))
            httpCode >= 500 -> throw app.gaslk.core.network.BackendHttpException(httpCode)
            else -> throw BackendCompatibilityException("Guest readings final reply is not recognised")
        }
    }

    private fun rejection(obj: JsonObject?, fallback: String): GuestFormRejectedException {
        val message = obj?.text("error")?.let(::cleanHtml) ?: fallback
        val code = obj?.text("captcha_code")
        val link = obj?.text("link")?.let { GuestReadingsConfig.formUrl.resolve(it) }
            ?.takeIf(GuestReadingsEndpointPolicy::isAllowed)
            ?: code?.let { GuestReadingsConfig.formUrl.resolve("/bitrix/tools/captcha.php?captcha_code=$it") }
        val captcha = if (code != null && link != null) GuestCaptcha(code, link) else null
        return GuestFormRejectedException(message, captcha)
    }

    private fun cleanHtml(value: String): String = value
        .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
        .replace(Regex("<[^>]+>"), "")
        .replace("&nbsp;", " ")
        .trim()

    private fun JsonObject.text(vararg names: String): String? = names.firstNotNullOfOrNull { name ->
        val value = this[name]
        if (value == null || value is JsonNull) null
        else (value as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() && it != "null" }
    }
}
