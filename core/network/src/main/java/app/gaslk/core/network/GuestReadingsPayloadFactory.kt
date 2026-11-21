package app.gaslk.core.network

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** JSON bodies identical to the ones send-form.js builds from the site's forms. */
class GuestReadingsPayloadFactory {
    fun meters(accountNumber: String, branch: GuestBranch): JsonObject = buildJsonObject {
        put("listMeters", 1)
        put("account-number", accountNumber)
        put("base", branch.base)
    }

    /** First step: `Object.fromEntries(new FormData(sendForm))` + `base`. */
    fun verify(request: GuestReadingRequest): JsonObject = buildJsonObject {
        put("branch", request.branch.label)
        put("uch", if (request.branch.requiresManagement) request.management?.label.orEmpty() else "")
        put("account-number", request.accountNumber)
        put("meter-reading", request.reading)
        put("equipmUuid", request.meter?.uuid.orEmpty())
        put("captcha_code", request.captchaCode)
        put("captcha_word", request.captchaWord)
        put("consent", "1")
        put("base", request.branch.base)
    }

    /** Second step: the hidden "Проверьте данные" form. */
    fun submit(verification: GuestVerification): JsonObject = buildJsonObject {
        val request = verification.request
        put("branch", request.branch.label)
        put("uch", if (request.branch.requiresManagement) request.management?.label.orEmpty() else "")
        put("account-number", request.accountNumber)
        put("meter-old", verification.beforeValue)
        put("meter-new", request.reading)
        put("data", verification.date)
        put("equipmUuid", verification.equipmUuid)
        put("abonentUuid", verification.abonentUuid)
        put("sendEquipments", "1")
        put("base", request.branch.base)
    }
}
