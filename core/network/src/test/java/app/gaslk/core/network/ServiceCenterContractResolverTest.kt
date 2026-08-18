package app.gaslk.core.network

import app.gaslk.core.model.Balance
import app.gaslk.core.model.DashboardSnapshot
import app.gaslk.core.model.ServiceCenter
import app.gaslk.core.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Test

class ServiceCenterContractResolverTest {
    @Test
    fun resolvesGasServiceDirectionWithoutInventingContactData() {
        val dashboard = DashboardSnapshot(
            profile = UserProfile(),
            balance = Balance(),
            meters = emptyList(),
            equipment = emptyList(),
            readings = emptyList(),
            receipts = emptyList(),
            serviceCenter = ServiceCenter(
                name = "Краснодонское МРУЭГХ Молодогвардейский участок",
                phones = listOf("8(85735)7-28-09", "+7959-120-22-60"),
            ),
            accounts = emptyList(),
        )
        val html = """
            <section>
              <h2>Ваш центр обслуживания</h2>
              <h3>Газоснабжение и учет газа</h3>
              <div><span>Название</span><span>Краснодонское МРУЭГХ Молодогвардейский участок</span></div>
            </section>
        """.trimIndent()

        val resolved = ServiceCenterContractResolver().resolve(html, dashboard).serviceCenter!!

        assertEquals("Газоснабжение и учет газа", resolved.department)
        assertEquals(dashboard.serviceCenter!!.name, resolved.name)
        assertEquals(dashboard.serviceCenter!!.phones, resolved.phones)
    }
}
