package app.gaslk.core.network

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Pure request builder for the recovered public readings contract. */
class GuestReadingsPayloadFactory {
    fun meters(
        accountNumber: String,
        branch: GuestBranchOption,
        fields: GuestReadingsFieldNames,
    ): JsonObject = buildJsonObject {
        put("listMeters", 1)
        put(fields.account, accountNumber)
        put(fields.base, branch.base)
    }

    fun verify(
        branch: GuestBranchOption,
        management: GuestManagementOption,
        accountNumber: String,
        newValue: String,
        meter: GuestMeter,
        captchaCode: String,
        captchaWord: String,
        fields: GuestReadingsFieldNames,
    ): JsonObject = buildJsonObject {
        put(fields.branch, branch.value)
        put(fields.management, management.value)
        put(fields.account, accountNumber)
        put(fields.reading, newValue)
        put(fields.meter, meter.uuid)
        put(fields.captchaCode, captchaCode)
        put(fields.captchaWord, captchaWord)
        put(fields.consent, fields.consentValue)
        put(fields.base, branch.base)
    }

    fun submit(verification: GuestReadingVerification): JsonObject = buildJsonObject {
        put("meter-before", verification.beforeValue)
        put("meter-new", verification.newValue)
        put("date", verification.date)
        put("abonentUuid", verification.abonentUuid)
        put("equipmUuid", verification.equipmUuid)
        put("sendEquipments", 1)
        put("base", verification.base)
    }
}
