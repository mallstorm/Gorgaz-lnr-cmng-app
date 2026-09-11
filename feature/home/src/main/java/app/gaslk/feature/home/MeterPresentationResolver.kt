package app.gaslk.feature.home

import app.gaslk.core.model.GasEquipment
import app.gaslk.core.model.GasMeter
import app.gaslk.core.model.MeterReading
import java.time.LocalDate

/**
 * Presentation resolver for the currently loaded account snapshot.
 *
 * Dedicated meter cards keep their real operationKey, so submission flows remain unchanged.
 * Equipment/history data are used only to enrich presentation (model, serial, verification date,
 * last reading) or as a read-only fallback when the backend omits the dedicated meter card.
 */
object MeterPresentationResolver {
    fun resolve(
        meters: List<GasMeter>,
        equipment: List<GasEquipment>,
        readings: List<MeterReading>,
    ): List<GasMeter> {
        val equipmentMeters = equipment
            .filter(::looksLikeMeter)
            .mapIndexed { index, item -> item.toPresentationMeter(index, readings) }
            .distinctBy(::identityKey)

        if (meters.isNotEmpty()) {
            val usedEquipment = mutableSetOf<Int>()
            val enriched = meters.map { meter ->
                val matchIndex = bestEquipmentMatch(meter, equipmentMeters, usedEquipment)
                val match = matchIndex?.let(equipmentMeters::get)
                if (matchIndex != null) usedEquipment += matchIndex
                enrichDirectMeter(meter, match, readings)
            }

            val additional = equipmentMeters.filterIndexed { index, _ -> index !in usedEquipment }
            return (enriched + additional).distinctBy(::identityKey)
        }

        if (equipmentMeters.isNotEmpty()) return equipmentMeters

        return readings
            .map { it.meterName.trim() }
            .filter { it.isNotBlank() }
            .distinctBy(::normalize)
            .mapIndexed { index, meterName ->
                val latest = latestReading(readings, meterName)
                GasMeter(
                    operationKey = "display-history-$index",
                    name = meterName,
                    lastReading = latest?.value,
                )
            }
    }

    private fun GasEquipment.toPresentationMeter(index: Int, readings: List<MeterReading>): GasMeter {
        val model = displayName(this)
        val latest = readings
            .filter { readingMatches(it.meterName, model, name, type.orEmpty()) }
            .maxByOrNull { it.date ?: LocalDate.MIN }

        return GasMeter(
            operationKey = "display-equipment-$index",
            name = model,
            serialNumber = serialNumber ?: extractSerial(name, type),
            nextVerificationDate = if (verificationTrackingEnabled) verificationDate else null,
            lastReading = latest?.value,
            verificationTrackingEnabled = verificationTrackingEnabled,
        )
    }

    private fun enrichDirectMeter(
        meter: GasMeter,
        equipment: GasMeter?,
        readings: List<MeterReading>,
    ): GasMeter {
        val betterName = when {
            isGenericMeterName(meter.name) && equipment != null -> equipment.name
            else -> meter.name
        }
        val latest = meter.lastReading ?: latestReading(readings, betterName)?.value
        val trackingEnabled = equipment?.verificationTrackingEnabled ?: meter.verificationTrackingEnabled
        return meter.copy(
            name = betterName,
            serialNumber = meter.serialNumber ?: equipment?.serialNumber,
            nextVerificationDate = if (trackingEnabled) {
                meter.nextVerificationDate ?: equipment?.nextVerificationDate
            } else {
                null
            },
            lastReading = latest,
            verificationTrackingEnabled = trackingEnabled,
        )
    }

    private fun bestEquipmentMatch(
        meter: GasMeter,
        candidates: List<GasMeter>,
        used: Set<Int>,
    ): Int? {
        val available = candidates.indices.filterNot(used::contains)
        meter.serialNumber?.let { directSerial ->
            available.firstOrNull { candidates[it].serialNumber.equals(directSerial, ignoreCase = true) }
                ?.let { return it }
        }
        val normalizedMeter = normalize(meter.name)
        available.firstOrNull { normalize(candidates[it].name) == normalizedMeter }?.let { return it }
        available.firstOrNull {
            val candidate = normalize(candidates[it].name)
            candidate.contains(normalizedMeter) || normalizedMeter.contains(candidate)
        }?.let { return it }
        return if (available.size == 1) available.single() else null
    }

    private fun latestReading(readings: List<MeterReading>, meterName: String): MeterReading? = readings
        .filter { readingMatches(it.meterName, meterName) }
        .maxByOrNull { it.date ?: LocalDate.MIN }

    private fun readingMatches(value: String, vararg aliases: String): Boolean {
        val normalized = normalize(value)
        return aliases
            .map(::normalize)
            .filter { it.isNotBlank() }
            .any { alias -> normalized == alias || normalized.contains(alias) || alias.contains(normalized) }
    }

    private fun looksLikeMeter(item: GasEquipment): Boolean {
        val text = "${item.name} ${item.type.orEmpty()}".lowercase()
        return listOf(
            "счётчик",
            "счетчик",
            "газомер",
            "meter",
            "vizar",
            "визар",
            "сгб",
            "сгк",
            "npm",
            "gallus",
        ).any(text::contains)
    }

    private fun displayName(item: GasEquipment): String {
        val name = item.name.trim()
        val type = item.type.orEmpty().trim()
        val genericName = isGenericMeterName(name)
        val typeLooksLikeModel = type.isNotBlank() &&
            !isGenericMeterName(type) &&
            type.length <= 64
        return when {
            genericName && typeLooksLikeModel -> type
            name.isNotBlank() -> name
            type.isNotBlank() -> type
            else -> "Счётчик газа"
        }
    }

    private fun isGenericMeterName(value: String): Boolean {
        val normalized = normalize(value)
        return normalized == "счётчик" ||
            normalized == "счетчик" ||
            normalized == "счётчик газа" ||
            normalized == "счетчик газа" ||
            normalized == "прибор учета" ||
            normalized == "прибор учёта"
    }

    private fun extractSerial(name: String, type: String?): String? {
        val text = "$name ${type.orEmpty()}"
        val patterns = listOf(
            Regex("(?i)(?:№\\s*(?:сч[её]тчика)?|серийн(?:ый|ого)\\s*(?:№|номер)?|заводск(?:ой|ого)\\s*(?:№|номер)?|N)[\\s:#-]*([A-ZА-ЯЁ0-9-]{4,})"),
            Regex("(?i)\\b(?:SN|S/N)[\\s:#-]*([A-Z0-9-]{4,})"),
        )
        return patterns.firstNotNullOfOrNull { pattern ->
            pattern.find(text)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
        }
    }

    private fun identityKey(meter: GasMeter): String =
        meter.serialNumber?.takeIf { it.isNotBlank() }?.let { "serial:${normalize(it)}" }
            ?: "model:${normalize(meter.name)}"

    private fun normalize(value: String): String = value
        .trim()
        .lowercase()
        .replace('ё', 'е')
        .replace(Regex("[^a-zа-я0-9]+"), " ")
        .trim()
}