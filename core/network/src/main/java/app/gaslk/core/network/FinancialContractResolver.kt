package app.gaslk.core.network

import app.gaslk.core.model.BalanceKind
import app.gaslk.core.model.DashboardSnapshot
import app.gaslk.core.model.MoneyAmount
import org.jsoup.Jsoup
import kotlin.math.abs

/**
 * Reconciles the financial summary with explicit server wording before it reaches UI.
 *
 * The legacy parser intentionally stayed conservative and could return UNKNOWN when the page
 * contained a non-zero `Долг на начало` but no literal `задолженность` label. The live CHMNG
 * profile also exposes an authoritative `К оплате` value. That explicit value wins over any
 * derived arithmetic so adjustments/recalculations on the backend are not guessed by the app.
 */
class FinancialContractResolver {
    fun resolve(html: String, dashboard: DashboardSnapshot): DashboardSnapshot {
        val balance = dashboard.balance
        val text = Jsoup.parse(html).text().replace('\u00A0', ' ')

        val payable = findMoney(text, listOf("к оплате"))
        val overpayment = findMoney(text, listOf("переплата"))

        val resolved = when {
            payable != null && payable > EPSILON -> balance.copy(
                headline = MoneyAmount(payable),
                headlineKind = BalanceKind.DEBT,
            )

            payable != null && abs(payable) <= EPSILON && overpayment != null && overpayment > EPSILON ->
                balance.copy(
                    headline = MoneyAmount(overpayment),
                    headlineKind = BalanceKind.OVERPAYMENT,
                )

            payable != null && abs(payable) <= EPSILON -> balance.copy(
                headline = MoneyAmount(0.0),
                headlineKind = BalanceKind.ZERO,
            )

            balance.headlineKind != BalanceKind.UNKNOWN -> balance

            // Fallback for older profile layouts that do not print `К оплате` but do explicitly
            // print a positive debt at period start. Do not calculate debt from accrued-paid here:
            // server-side adjustments may exist and must not be invented by the client.
            balance.debtAtPeriodStart?.rubles?.let { it > EPSILON } == true -> balance.copy(
                headline = balance.headline
                    ?.takeIf { it.rubles > EPSILON }
                    ?: balance.debtAtPeriodStart,
                headlineKind = BalanceKind.DEBT,
            )

            else -> balance
        }

        return if (resolved == balance) dashboard else dashboard.copy(balance = resolved)
    }

    private fun findMoney(text: String, labels: List<String>): Double? {
        // Keep the numeric token bounded to the label. The previous pattern allowed whitespace
        // inside a greedy digit class and could consume the separator before the decimal part,
        // turning `0,00 ₽` into an unrecognized value in a multi-field summary.
        val moneyToken = "([-+]?\\s*\\d+(?:\\s\\d{3})*(?:[.,]\\d{1,2})?)"
        for (label in labels) {
            val match = Regex(
                pattern = "(?i)${Regex.escape(label)}\\s*[:—-]?\\s*$moneyToken\\s*(?:₽|р(?:уб)?\\.?)",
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
