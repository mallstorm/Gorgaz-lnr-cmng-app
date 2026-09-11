package app.gaslk.core.network

import app.gaslk.core.model.AccountRef
import app.gaslk.core.model.Balance
import app.gaslk.core.model.DashboardSnapshot
import app.gaslk.core.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountListResolverTest {
    private val resolver = AccountListResolver()

    @Test
    fun addsCurrentProfileAccountWhenBackendLinksContainOnlyOtherObjects() {
        val dashboard = dashboard(
            current = "000000006212",
            address = "Краснодонский р-н, с. Верхнешевыревка, ул. Садовая, д. 12",
            accounts = listOf(
                AccountRef("1801", "000000001801", "основной аккаунт", isPrimary = true),
                AccountRef("0734", "000000000734", "ЛНР г.Краснодон кв. Баракова 2. кв 71"),
            ),
        )

        val result = resolver.resolve(dashboard, primaryAccountNumber = "000000001801")

        assertEquals(3, result.accounts.size)
        assertTrue(result.accounts.any { it.number == "000000006212" && it.isCurrent })
        assertTrue(result.accounts.any { it.number == "000000001801" && it.isPrimary })
    }

    @Test
    fun doesNotDuplicateCurrentAccountWhenItAlreadyHasLink() {
        val dashboard = dashboard(
            current = "000000006212",
            address = "Текущий адрес",
            accounts = listOf(
                AccountRef("6212", "000000006212", "Текущий адрес"),
                AccountRef("1801", "000000001801", "Основной"),
            ),
        )

        val result = resolver.resolve(dashboard)

        assertEquals(2, result.accounts.size)
        assertEquals(1, result.accounts.count { it.number == "000000006212" })
        assertTrue(result.accounts.first { it.number == "000000006212" }.isCurrent)
    }

    private fun dashboard(
        current: String,
        address: String,
        accounts: List<AccountRef>,
    ) = DashboardSnapshot(
        profile = UserProfile(address = address, accountNumber = current),
        balance = Balance(),
        meters = emptyList(),
        equipment = emptyList(),
        readings = emptyList(),
        receipts = emptyList(),
        serviceCenter = null,
        accounts = accounts,
    )
}
