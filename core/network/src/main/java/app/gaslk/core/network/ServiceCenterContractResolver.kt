package app.gaslk.core.network

import app.gaslk.core.model.DashboardSnapshot
import org.jsoup.Jsoup

/** Adds the human-readable service direction that sits above the name/phones on the CHMNG page. */
class ServiceCenterContractResolver {
    fun resolve(html: String, dashboard: DashboardSnapshot): DashboardSnapshot {
        val current = dashboard.serviceCenter ?: return dashboard
        if (!current.department.isNullOrBlank()) return dashboard

        val document = Jsoup.parse(html)
        val heading = document.getAllElements().firstOrNull {
            clean(it.ownText()).contains("ваш центр", ignoreCase = true)
        }
        val root = heading?.closest("section,article,div") ?: heading?.parent() ?: document
        val department = root.getAllElements()
            .asSequence()
            .map { clean(it.ownText()) }
            .firstOrNull { value ->
                val normalized = value.lowercase().replace('ё', 'е')
                normalized.contains("газоснабжение") &&
                    normalized.contains("учет газа") &&
                    value.length <= 140
            }
            ?: Regex(
                "(?i)(газоснабжение\\s+и\\s+уч[её]т\\s+газа[^|]{0,80})",
            ).find(clean(root.text()))?.groupValues?.getOrNull(1)?.trim()

        return if (department.isNullOrBlank()) dashboard
        else dashboard.copy(serviceCenter = current.copy(department = department))
    }

    private fun clean(value: String?): String = value.orEmpty()
        .replace('\u00A0', ' ')
        .replace(Regex("\\s+"), " ")
        .trim()
}
