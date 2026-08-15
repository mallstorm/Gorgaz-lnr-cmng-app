package app.gaslk.feature.home

import app.gaslk.core.model.GasEquipment
import app.gaslk.core.model.GasMeter
import app.gaslk.core.model.MeterReading

/**
 * Presentation-only fallback for pages where the backend exposes a meter through
 * "Установленное оборудование" but omits the dedicated meter card.
 *
 * This never creates operation context and therefore must not be used for
 * mutating meter requests. It only restores display of the current object's
 * metering devices on home/equipment screens.
 */
object MeterPresentationResolver {
    fun resolve(
        meters: List<GasMeter>,
        equipment: List<GasEquipment>,
        readings: List<MeterReading>,
    ): List<GasMeter> {
        if (meters.isNotEmpty()) return meters

        val equipmentMeters = equipment
            .filter(::looksLikeMeter)
            .mapIndexed { index, item ->
                val latest = readings
                    .filter { it.meterName.equals(item.name, ignoreCase = true) }
                    .maxByOrNull { it.date ?: java.time.LocalDate.MIN }

                GasMeter(
                    operationKey = "display-equipment-$index",
                    name = item.name.ifBlank { "Счётчик газа" },
                    serialNumber = extractSerial(item.name, item.type),
                    nextVerificationDate = item.verificationDate,
                    lastReading = latest?.value,
                )
            }
            .distinctBy { normalize(it.name) + "|" + (it.serialNumber ?: "") }

        if (equipmentMeters.isNotEmpty()) return equipmentMeters

        return readings
            .map { it.meterName.trim() }
            .filter { it.isNotBlank() }
            .distinctBy(::normalize)
            .mapIndexed { index, meterName ->
                val latest = readings
                    .filter { it.meterName.equals(meterName, ignoreCase = true) }
                    .maxByOrNull { it.date ?: java.time.LocalDate.MIN }
                GasMeter(
                    operationKey = "display-history-$index",
                    name = meterName,
                    lastReading = latest?.value,
                )
            }
    }

    private fun looksLikeMeter(item: GasEquipment): Boolean {
        val text = "${item.name} ${item.type.orEmpty()}".lowercase()
        return listOf(
            "счётчик",
            "счетчик",
            "газомер",
            "meter",
            "vizar",
        ).any(text::contains)
    }

    private fun extractSerial(name: String, type: String?): String? {
        val text = "$name ${type.orEmpty()}"
        return Regex("(?i)(?:№|N|заводск(?:ой|ий)\\s*(?:№|номер)?)[\\s:#-]*([A-ZА-ЯЁ0-9-]{4,})")
            .find(text)
            ?.groupValues
            ?.getOrNull(1)
            ?.takeIf { it.isNotBlank() }
    }

    private fun normalize(value: String): String = value
        .trim()
        .lowercase()
        .replace(Regex("\\s+"), " ")
}
