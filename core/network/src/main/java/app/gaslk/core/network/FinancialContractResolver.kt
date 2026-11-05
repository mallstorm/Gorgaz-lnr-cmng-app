package app.gaslk.core.network

import app.gaslk.core.model.BalanceKind
import app.gaslk.core.model.DashboardSnapshot
import app.gaslk.core.model.DebtPeriod
import app.gaslk.core.model.MoneyAmount
import org.jsoup.Jsoup
import kotlin.math.abs

/**
 * Reconciles the financial summary with explicit server wording before it reaches UI.
 *
 * `К оплате` is authoritative. Debt period metadata is extracted only from an explicit
 * backend phrase such as `Долг на начало Августа/2026`; the client never guesses a month.
 */
class FinancialContractResolver {
    fun resolve(html: String, dashboard: DashboardSnapshot): DashboardSnapshot {
        val balance = dashboard.balance
        val text = app.gaslk.core.network.parsers.ParserSupport.normalizeSigns(
            app.gaslk.core.network.parsers.ParserSupport.clean(Jsoup.parse(html).text()),
        )

        val payable = findMoney(text, listOf("к оплате"))
        val overpayment = findMoney(text, listOf("переплата"))
        val debtPeriod = findDebtPeriod(text) ?: balance.debtPeriod

        val resolved = when {
            payable != null && payable > EPSILON -> balance.copy(
                headline = MoneyAmount(payable),
                headlineKind = BalanceKind.DEBT,
                debtPeriod = debtPeriod,
            )

            payable != null && abs(payable) <= EPSILON && overpayment != null && overpayment > EPSILON ->
                balance.copy(
                    headline = MoneyAmount(overpayment),
                    headlineKind = BalanceKind.OVERPAYMENT,
                    debtPeriod = null,
                )

            payable != null && abs(payable) <= EPSILON -> balance.copy(
                headline = MoneyAmount(0.0),
                headlineKind = BalanceKind.ZERO,
                debtPeriod = null,
            )

            balance.headlineKind == BalanceKind.DEBT -> balance.copy(debtPeriod = debtPeriod)

            balance.headlineKind != BalanceKind.UNKNOWN -> balance

            // Fallback for older profile layouts that do not print `К оплате` but do explicitly
            // print a positive debt at period start. Do not derive debt from accrued-paid:
            // server-side adjustments may exist and must not be invented by the client.
            balance.debtAtPeriodStart?.rubles?.let { it > EPSILON } == true -> balance.copy(
                headline = balance.headline
                    ?.takeIf { it.rubles > EPSILON }
                    ?: balance.debtAtPeriodStart,
                headlineKind = BalanceKind.DEBT,
                debtPeriod = debtPeriod,
            )

            else -> balance
        }

        return if (resolved == balance) dashboard else dashboard.copy(balance = resolved)
    }

    internal fun findDebtPeriod(text: String): DebtPeriod? {
        val match = Regex(
            pattern = "долг\\s+на\\s+начало\\s+([А-Яа-яЁё]+)\\s*(?:[/.-]\\s*|\\s+)(20\\d{2})",
            option = RegexOption.IGNORE_CASE,
        ).find(text) ?: return null
        val month = russianMonth(match.groupValues[1]) ?: return null
        val year = match.groupValues[2].toIntOrNull() ?: return null
        return DebtPeriod(month = month, year = year)
    }

    private fun russianMonth(raw: String): Int? {
        val value = raw.lowercase().replace('ё', 'е')
        return when {
            value.startsWith("январ") -> 1
            value.startsWith("феврал") -> 2
            value.startsWith("март") -> 3
            value.startsWith("апрел") -> 4
            value.startsWith("мая") || value == "май" -> 5
            value.startsWith("июн") -> 6
            value.startsWith("июл") -> 7
            value.startsWith("август") -> 8
            value.startsWith("сентябр") -> 9
            value.startsWith("октябр") -> 10
            value.startsWith("ноябр") -> 11
            value.startsWith("декабр") -> 12
            else -> null
        }
    }

    private fun findMoney(text: String, labels: List<String>): Double? {
        val moneyToken = "([-+]?\\s*\\d+(?:\\s\\d{3})*(?:[.,]\\d{1,2})?)"
        for (label in labels) {
            val match = Regex(
                pattern = "${Regex.escape(label)}\\s*[:—-]?\\s*$moneyToken\\s*(?:₽|р(?:уб)?\\.?)",
                option = RegexOption.IGNORE_CASE,
            ).find(text) ?: continue
            return parseMoney(match.groupValues[1])
        }
        return null
    }

    private fun parseMoney(raw: String): Double? = raw
        .replace(" ", "")
        .replace('\u00A0'.toString(), "")
        .replace(',', '.')
        .toDoubleOrNull()

    private companion object {
        const val EPSILON = 0.005
    }
}
