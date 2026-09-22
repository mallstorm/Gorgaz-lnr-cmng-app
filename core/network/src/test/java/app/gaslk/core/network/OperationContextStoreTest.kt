package app.gaslk.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class OperationContextStoreTest {
    @Test fun sectionRefreshKeepsOperationsBoundToTheirAccount() {
        val store = OperationContextStore()
        store.replace(
            BackendOperationContext(
                accountNumber = "111111111111",
                meters = mapOf("meter-0" to MeterOperationContext("equipment-a", "abonent-a")),
            ),
        )
        store.replace(
            BackendOperationContext(
                accountNumber = "111111111111",
                payment = PaymentOperationContext("user-a", "account-a", "111111111111"),
            ),
        )
        store.replace(
            BackendOperationContext(
                accountNumber = "222222222222",
                payment = PaymentOperationContext("user-b", "account-b", "222222222222"),
            ),
        )

        assertNotNull(store.meter("meter-0", "111111111111"))
        assertEquals("account-a", store.payment("111111111111")?.accountUuid)
        assertEquals("account-b", store.payment("222222222222")?.accountUuid)
        assertNull(store.meter("meter-0", "222222222222"))
    }

    @Test fun clearRemovesEveryAccountContext() {
        val store = OperationContextStore()
        store.replace(
            BackendOperationContext(
                accountNumber = "111111111111",
                payment = PaymentOperationContext("user", "account", "111111111111"),
            ),
        )
        store.clear()
        assertNull(store.payment("111111111111"))
        assertNull(store.payment())
    }
}
