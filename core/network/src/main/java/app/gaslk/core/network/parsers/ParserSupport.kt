package app.gaslk.core.network.parsers

import org.jsoup.nodes.Element
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

internal object ParserSupport {
    private val ruDate = DateTimeFormatter.ofPattern("dd.MM.yyyy")

    fun clean(text: String?): String = text.orEmpty()
        .replace('\u00A0', ' ')
        .replace('\u202F', ' ')
        .replace('\u2009', ' ')
        .replace(Regex("\\s+"), " ")
        .trim()

    /**
     * Normalises typographic minus/dash signs to ASCII. The cabinet prints negative balances as
     * "− 732,44 ₽" (U+2212); stripping that character silently turned a debt into an overpayment.
     */
    fun normalizeSigns(text: String): String = text
        .replace('\u2212', '-')
        .replace('\u2013', '-')
        .replace('\u2012', '-')
        .replace('\uFE63', '-')
        .replace('\uFF0D', '-')

    fun parseDate(text: String?): LocalDate? {
        val m = Regex("(\\d{2}\\.\\d{2}\\.\\d{4})").find(clean(text)) ?: return null
        return try { LocalDate.parse(m.value, ruDate) } catch (_: DateTimeParseException) { null }
    }

    fun parseDouble(text: String?): Double? {
        val cleaned = normalizeSigns(clean(text)).replace(" ", "").replace(',', '.')
        val m = Regex("[-+]?\\d+(?:\\.\\d+)?").find(cleaned) ?: return null
        return m.value.toDoubleOrNull()
    }

    fun labelValue(root: Element, labels: List<String>): String? {
        val wanted = labels.map { it.lowercase() }
        root.getAllElements().forEach { el ->
            val own = clean(el.ownText()).lowercase()
            if (wanted.any { label -> own == label || own.startsWith("$label:") }) {
                val afterColon = clean(el.ownText()).substringAfter(':', "").trim()
                if (afterColon.isNotBlank()) return afterColon
                val sibling = el.nextElementSibling()?.let { clean(it.text()) }
                if (!sibling.isNullOrBlank()) return sibling
                val parentText = clean(el.parent()?.text())
                val label = wanted.firstOrNull { own.startsWith(it) }
                if (label != null) {
                    val stripped = parentText.replace(Regex("(?i)" + Regex.escape(label) + "\\s*:?"), "").trim()
                    if (stripped.isNotBlank()) return stripped
                }
            }
        }
        return null
    }

    fun tableByHeading(root: Element, headingContains: String): Element? {
        val h = root.getAllElements().firstOrNull { clean(it.ownText()).contains(headingContains, ignoreCase = true) }
        if (h != null) {
            var ancestor = h.parent()
            var depth = 0
            while (ancestor != null && ancestor.tagName() !in setOf("body", "html") && depth < 4) {
                ancestor.selectFirst("table")?.let { return it }
                ancestor = ancestor.parent()
                depth++
            }
            h.nextElementSiblings().asSequence()
                .mapNotNull { if (it.tagName() == "table") it else it.selectFirst("table") }
                .firstOrNull()?.let { return it }
        }
        return root.select("table").firstOrNull { clean(it.text()).contains(headingContains, ignoreCase = true) }
    }

    fun rows(table: Element?): List<List<String>> = table?.select("tr")?.map { tr ->
        tr.select("th,td").map { clean(it.text()) }
    }.orEmpty().filter { it.isNotEmpty() }
}
