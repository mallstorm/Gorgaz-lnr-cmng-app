package app.gaslk.core.network

import app.gaslk.core.model.Balance
import app.gaslk.core.model.BalanceKind
import app.gaslk.core.model.DashboardSnapshot
import app.gaslk.core.model.MoneyAmount
import app.gaslk.core.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FinancialContractResolverTest {
    private val resolver = FinancialContractResolver()

    @Test
    fun explicitPayableTurnsUnknownHeadlineIntoDebtAndExtractsPeriod() {
        val html = """
            <section>
              <h2>Баланс</h2>
              <div>к оплате 1118.65 р.</div>
              <div>Долг на начало Августа/2026 1118.65 р.</div>
              <div>Начислено в августе 0 р.</div>
              <div>Оплачено 0 р.</div>
            </section>
        """.trimIndent()
        val dashboard = dashboard(
            Balance(
                headline = MoneyAmount(1118.65),
                headlineKind = BalanceKind.UNKNOWN,
                debtAtPeriodStart = MoneyAmount(1118.65),
                accrued = MoneyAmount(0.0),
                paid = MoneyAmount(0.0),
            ),
        )

        val result = resolver.resolve(html, dashboard).balance

        assertEquals(BalanceKind.DEBT, result.headlineKind)
        assertEquals(1118.65, result.headline!!.rubles, 0.001)
        assertEquals(8, result.debtPeriod!!.month)
        assertEquals(2026, result.debtPeriod!!.year)
    }

    @Test
    fun explicitOverpaymentRemainsOverpaymentAndHasNoDebtPeriod() {
        val html = """
            <section>
              <div>К оплате 0,00 ₽</div>
              <div>Переплата 20,00 ₽</div>
            </section>
        """.trimIndent()
        val dashboard = dashboard(Balance(headlineKind = BalanceKind.UNKNOWN))

        val result = resolver.resolve(html, dashboard).balance

        assertEquals(BalanceKind.OVERPAYMENT, result.headlineKind)
        assertEquals(20.0, result.headline!!.rubles, 0.001)
        assertNull(result.debtPeriod)
    }

    @Test
    fun positiveDebtAtPeriodStartIsDebtWhenPayableLabelIsAbsent() {
        val dashboard = dashboard(
            Balance(
                headline = MoneyAmount(900.0),
                headlineKind = BalanceKind.UNKNOWN,
                debtAtPeriodStart = MoneyAmount(900.0),
            ),
        )

        val result = resolver.resolve("<div>Долг на начало сентября/2026 900 р.</div>", dashboard).balance

        assertEquals(BalanceKind.DEBT, result.headlineKind)
        assertEquals(900.0, result.headline!!.rubles, 0.001)
        assertEquals(9, result.debtPeriod!!.month)
        assertEquals(2026, result.debtPeriod!!.year)
    }

    @Test
    fun unknownLayoutDoesNotInventDebtPeriod() {
        val result = resolver.resolve(
            "<div>К оплате 500 р.</div>",
            dashboard(Balance(headlineKind = BalanceKind.UNKNOWN)),
        ).balance

        assertEquals(BalanceKind.DEBT, result.headlineKind)
        assertNull(result.debtPeriod)
    }

    @Test
    fun supportsRussianMonthCases() {
        assertEquals(1, resolver.findDebtPeriod("Долг на начало Января/2026 1 р.")!!.month)
        assertEquals(2, resolver.findDebtPeriod("Долг на начало февраля/2026 1 р.")!!.month)
        assertEquals(5, resolver.findDebtPeriod("Долг на начало мая/2026 1 р.")!!.month)
        assertEquals(12, resolver.findDebtPeriod("Долг на начало Декабря/2026 1 р.")!!.month)
    }

    private fun dashboard(balance: Balance) = DashboardSnapshot(
        profile = UserProfile(),
        balance = balance,
        meters = emptyList(),
        equipment = emptyList(),
        readings = emptyList(),
        receipts = emptyList(),
        serviceCenter = null,
        accounts = emptyList(),
    )
}
