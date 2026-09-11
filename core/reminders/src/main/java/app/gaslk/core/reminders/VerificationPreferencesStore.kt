package app.gaslk.core.reminders

import android.content.Context
import android.util.Base64
import app.gaslk.core.model.GasEquipment
import app.gaslk.core.security.EncryptedStringStore
import java.security.MessageDigest
import java.time.LocalDate

enum class VerificationDateSource { SERVER, MANUAL, DISABLED, UNKNOWN }

data class VerificationEquipmentEntry(
    val id: String,
    val name: String,
    val type: String?,
    val serialNumber: String?,
    val serverDate: LocalDate?,
    val manualDate: LocalDate?,
    val verificationEnabled: Boolean = true,
) {
    val effectiveDate: LocalDate? get() = if (verificationEnabled) manualDate ?: serverDate else null
    val source: VerificationDateSource get() = when {
        !verificationEnabled -> VerificationDateSource.DISABLED
        manualDate != null -> VerificationDateSource.MANUAL
        serverDate != null -> VerificationDateSource.SERVER
        else -> VerificationDateSource.UNKNOWN
    }
}

/**
 * Local verification preferences are intentionally separate from the backend snapshot.
 * Server dates are never overwritten. A manual date is an explicit local override and can be
 * cleared at any time to return to the server value.
 *
 * Equipment metadata is encrypted with the same Android Keystore-backed primitive used by the
 * dashboard cache; SharedPreferences only stores non-sensitive switches/fingerprints.
 */
class VerificationPreferencesStore(
    context: Context,
    private val secureStore: EncryptedStringStore = EncryptedStringStore(context),
) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun notificationsEnabled(): Boolean = prefs.getBoolean(KEY_NOTIFICATIONS, false)

    fun setNotificationsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFICATIONS, enabled).apply()
    }

    fun syncCurrentEquipment(accountNumber: String?, equipment: List<GasEquipment>) {
        val accountFp = fingerprint(accountNumber)
        prefs.edit().putString(KEY_CURRENT_ACCOUNT_FP, accountFp).apply()
        val encoded = equipment.joinToString("\n") { item ->
            val id = equipmentId(accountFp, item)
            listOf(
                id,
                b64(item.name),
                b64(item.type.orEmpty()),
                b64(item.serialNumber.orEmpty()),
                item.verificationDate?.toString().orEmpty(),
            ).joinToString("|")
        }
        secureStore.put(snapshotKey(accountFp), encoded)
    }

    fun currentEntries(): List<VerificationEquipmentEntry> {
        val accountFp = currentAccountFingerprint()
        val payload = secureStore.get(snapshotKey(accountFp)).orEmpty()
        if (payload.isBlank()) return emptyList()
        return payload.lineSequence().mapNotNull { line ->
            val parts = line.split('|')
            if (parts.size < 5) return@mapNotNull null
            val id = parts[0].takeIf { it.isNotBlank() } ?: return@mapNotNull null
            VerificationEquipmentEntry(
                id = id,
                name = unb64(parts[1]).ifBlank { "Оборудование" },
                type = unb64(parts[2]).takeIf { it.isNotBlank() },
                serialNumber = unb64(parts[3]).takeIf { it.isNotBlank() },
                serverDate = parseDate(parts[4]),
                manualDate = secureStore.get(manualKey(id))?.let(::parseDate),
                verificationEnabled = prefs.getBoolean(enabledKey(id), true),
            )
        }.toList()
    }

    fun setManualDate(equipmentId: String, date: LocalDate?) {
        if (date == null) secureStore.remove(manualKey(equipmentId))
        else secureStore.put(manualKey(equipmentId), date.toString())
    }

    fun setEquipmentVerificationEnabled(equipmentId: String, enabled: Boolean) {
        prefs.edit().putBoolean(enabledKey(equipmentId), enabled).apply()
    }

    fun resolvedEquipment(accountNumber: String?, equipment: List<GasEquipment>): List<GasEquipment> {
        val accountFp = fingerprint(accountNumber)
        return equipment.map { item ->
            val id = equipmentId(accountFp, item)
            val enabled = prefs.getBoolean(enabledKey(id), true)
            val manual = secureStore.get(manualKey(id))?.let(::parseDate)
            item.copy(
                verificationDate = if (enabled) manual ?: item.verificationDate else null,
                verificationTrackingEnabled = enabled,
            )
        }
    }

    fun sourceFor(accountNumber: String?, equipment: GasEquipment): VerificationDateSource {
        val accountFp = fingerprint(accountNumber)
        val id = equipmentId(accountFp, equipment)
        val enabled = prefs.getBoolean(enabledKey(id), true)
        val manual = secureStore.get(manualKey(id))?.let(::parseDate)
        return when {
            !enabled -> VerificationDateSource.DISABLED
            manual != null -> VerificationDateSource.MANUAL
            equipment.verificationDate != null -> VerificationDateSource.SERVER
            else -> VerificationDateSource.UNKNOWN
        }
    }

    fun wasVerificationNoticeSent(equipmentId: String, date: LocalDate, bucket: String): Boolean =
        prefs.getString(noticeKey(equipmentId, bucket), null) == date.toString()

    fun markVerificationNoticeSent(equipmentId: String, date: LocalDate, bucket: String) {
        prefs.edit().putString(noticeKey(equipmentId, bucket), date.toString()).apply()
    }

    private fun equipmentId(accountFp: String, item: GasEquipment): String = fingerprint(
        listOf(accountFp, item.name, item.type.orEmpty(), item.serialNumber.orEmpty()).joinToString("|"),
    )

    private fun currentAccountFingerprint(): String =
        prefs.getString(KEY_CURRENT_ACCOUNT_FP, null)?.takeIf { it.isNotBlank() } ?: DEFAULT_FP

    private fun snapshotKey(accountFp: String) = "verification_equipment_snapshot_$accountFp"
    private fun manualKey(id: String) = "verification_manual_$id"
    private fun enabledKey(id: String) = "verification_enabled_$id"
    private fun noticeKey(id: String, bucket: String) = "verification_notice_${bucket}_$id"

    private fun parseDate(raw: String?): LocalDate? = raw
        ?.trim()
        ?.takeIf { it.isNotBlank() }
        ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    private fun fingerprint(value: String?): String {
        if (value.isNullOrBlank()) return DEFAULT_FP
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.take(12).joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    private fun b64(value: String): String = Base64.encodeToString(
        value.toByteArray(Charsets.UTF_8),
        Base64.NO_WRAP or Base64.URL_SAFE,
    )

    private fun unb64(value: String): String = runCatching {
        Base64.decode(value, Base64.NO_WRAP or Base64.URL_SAFE).toString(Charsets.UTF_8)
    }.getOrDefault("")

    private companion object {
        const val PREFS = "gaslk_verification_v1"
        const val KEY_NOTIFICATIONS = "notifications_enabled"
        const val KEY_CURRENT_ACCOUNT_FP = "current_account_fp"
        const val DEFAULT_FP = "default"
    }
}