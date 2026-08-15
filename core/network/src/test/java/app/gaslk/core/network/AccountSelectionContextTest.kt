package app.gaslk.core.network

import app.gaslk.core.model.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotEquals
import org.junit.Test

class AccountSelectionContextTest {
    @Test
    fun explicitSelectorStaysPinnedForSameAccountSectionLoads() {
        val context = AccountSelectionContext()
        context.update("selector-a", snapshot("000000000001"))
        context.update(null, snapshot("000000000001", accounts = emptyList()))

        assertEquals("selector-a", context.currentSelector())
        assertEquals("000000000001", context.currentAccountNumber())
        assertEquals(AccountSelection("selector-a", "000000000001"), context.selection.value)
    }

    @Test
    fun publishesAChangedAccountForRetainedFeatureViewModels() {
        val context = AccountSelectionContext()
        context.update("selector-a", snapshot("000000000001"))
        val first = context.selection.value

        context.update("selector-b", snapshot("000000000002"))

        assertNotEquals(first, context.selection.value)
        assertEquals(AccountSelection("selector-b", "000000000002"), context.selection.value)
    }

    @Test
    fun backendAccountChangeWithoutSelectorDropsStaleSelector() {
        val context = AccountSelectionContext()
        context.update("selector-a", snapshot("000000000001"))
        context.update(null, snapshot("000000000002", accounts = emptyList()))

        assertNull(context.currentSelector())
        assertEquals("000000000002", context.currentAccountNumber())
    }

    @Test
    fun clearRemovesRuntimeScope() {
        val context = AccountSelectionContext()
        context.update("selector-a", snapshot("000000000001"))
        context.clear()

        assertNull(context.currentSelector())
        assertNull(context.currentAccountNumber())
        assertEquals(AccountSelection(), context.selection.value)
    }

    private fun snapshot(number: String, accounts: List<AccountRef> = listOf(
        AccountRef(
            selector = "selector-for-$number",
            number = number,
            isCurrent = true,
        ),
    )) = DashboardSnapshot(
        profile = UserProfile(accountNumber = number),
        balance = Balance(),
        meters = emptyList(),
        equipment = emptyList(),
        readings = emptyList(),
        receipts = emptyList(),
        serviceCenter = null,
        accounts = accounts,
    )
}
