package app.gaslk.core.network.parsers

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EquipmentParserContractTest {
    private val parser = ProfilePageParser()
    private val pageUrl = "https://luganskgaz.chmng.ru/lk/profile.php".toHttpUrl()

    @Test
    fun yearOnePlaceholderIsUndefinedButRealPastDateIsPreserved() {
        val html = """
            <html><body>
              <section>
                <h2>Установленное оборудование</h2>
                <table>
                  <tr><th>Название</th><th>Тип</th><th>Поверка</th></tr>
                  <tr><td>VIZAR</td><td>Счётчик</td><td>01.07.2024</td></tr>
                  <tr><td>ПГ-4</td><td>Плита</td><td>01.01.0001</td></tr>
                  <tr><td>Термо АОГВ-7,5 C</td><td>Отопительный прибор</td><td>01.01.0001</td></tr>
                </table>
              </section>
            </body></html>
        """.trimIndent()

        val equipment = parser.parse(html, pageUrl).dashboard.equipment

        assertEquals(3, equipment.size)
        assertEquals("2024-07-01", equipment.first { it.name == "VIZAR" }.verificationDate.toString())
        assertNull(equipment.first { it.name == "ПГ-4" }.verificationDate)
        assertNull(equipment.first { it.name.startsWith("Термо") }.verificationDate)
    }
}
