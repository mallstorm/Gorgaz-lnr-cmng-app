package app.gaslk.core.network.parsers

import app.gaslk.core.network.BackendOperationException
import app.gaslk.core.network.GuestBranch
import app.gaslk.core.network.GuestFormRejectedException
import app.gaslk.core.network.GuestManagement
import app.gaslk.core.network.GuestMeter
import app.gaslk.core.network.GuestReadingRequest
import app.gaslk.core.network.GuestReadingsPayloadFactory
import app.gaslk.core.network.GuestVerification
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

/** Uses the page captured from https://www.chmng.ru/pokazania/ (2026-11-21). */
class GuestReadingsLiveContractTest {
    private val html = requireNotNull(javaClass.classLoader?.getResource("guest_readings_form.html")).readText()
    private val page = GuestReadingsPageParser().parse(html, "https://www.chmng.ru/pokazania/".toHttpUrl())

    private val lugansk get() = page.branches.first { it.id == GuestBranch.LUGANSKGAZ }
    private val request get() = GuestReadingRequest(
        branch = lugansk,
        management = page.managements.first { it.label == "Краснодонское управление (Краснодон)" },
        accountNumber = "810808000001",
        reading = "40174",
        meter = GuestMeter("eq-1", "Газдевайс", "1745927"),
        captchaCode = "code",
        captchaWord = "12345",
    )

    @Test fun parsesBranchesWithSiteBaseValues() {
        assertEquals(listOf("luganskgaz", "hersongaz", "zaporozhgaz", "donbassgaz"), page.branches.map { it.id })
        assertEquals("«Луганскгаз» филиал ООО «ЧМНГ»", lugansk.label)
        assertEquals("zapozhgaz", page.branches.first { it.id == "zaporozhgaz" }.base)
        assertEquals("Луганскгаз", lugansk.shortLabel)
        assertTrue(lugansk.requiresManagement)
        assertEquals(12, lugansk.accountLength)
    }

    @Test fun parsesManagementsWithAccountPrefixes() {
        assertEquals(36, page.managements.size)
        assertEquals(GuestManagement("Алчевское управление (Алчевск)", "81010"), page.managements.first())
        assertEquals("810808", page.managements.first { it.label.contains("(Краснодон)") }.accountPrefix)
    }

    @Test fun parsesCaptcha() {
        assertEquals("0473xw9wx33gsfqi6zcy2vm2m70um3bl", page.captcha.code)
        assertEquals("www.chmng.ru", page.captcha.imageUrl.host)
        assertTrue(page.captcha.imageUrl.encodedPath.endsWith("/bitrix/tools/captcha.php"))
    }

    @Test fun verifyPayloadMatchesSendFormJs() {
        val body = GuestReadingsPayloadFactory().verify(request)
        assertEquals(
            listOf("branch", "uch", "account-number", "meter-reading", "equipmUuid", "captcha_code", "captcha_word", "consent", "base"),
            body.keys.toList(),
        )
        assertEquals("Краснодонское управление (Краснодон)", body["uch"]!!.jsonPrimitive.content)
        assertEquals("luganskgaz", body["base"]!!.jsonPrimitive.content)
        assertEquals("1", body["consent"]!!.jsonPrimitive.content)
    }

    @Test fun otherBranchesSendEmptyManagement() {
        val herson = page.branches.first { it.id == "hersongaz" }
        val body = GuestReadingsPayloadFactory().verify(request.copy(branch = herson, management = null))
        assertEquals("", body["uch"]!!.jsonPrimitive.content)
        assertEquals("hersongaz", body["base"]!!.jsonPrimitive.content)
    }

    @Test fun submitPayloadMatchesCheckForm() {
        val verification = GuestVerification(request, "ab-1", "eq-1", "40164", "21.11.2026", BigDecimal("82.91"))
        val body = GuestReadingsPayloadFactory().submit(verification)
        assertEquals("40164", body["meter-old"]!!.jsonPrimitive.content)
        assertEquals("40174", body["meter-new"]!!.jsonPrimitive.content)
        assertEquals("21.11.2026", body["data"]!!.jsonPrimitive.content)
        assertEquals("1", body["sendEquipments"]!!.jsonPrimitive.content)
        assertEquals(10.0, verification.consumption!!, 0.0001)
    }

    @Test fun successfulVerification() {
        val reply = Json.parseToJsonElement("""{"result":"success","abonentUuid":"ab-1","equipmUuid":"eq-1","beforeValue":"40164","pay":"82.91"}""")
        val v = GuestReadingsResponseParser().parseVerification(200, reply, request, "21.11.2026")
        assertEquals("40164", v.beforeValue)
        assertEquals(BigDecimal("82.91"), v.pay)
    }

    @Test fun rejectedVerificationCarriesNewCaptcha() {
        val reply = Json.parseToJsonElement("""{"error":"Неверно введён код с картинки","captcha_code":"newcode","link":"/bitrix/tools/captcha.php?captcha_code=newcode"}""")
        val error = runCatching { GuestReadingsResponseParser().parseVerification(400, reply, request, "x") }.exceptionOrNull()
        error as GuestFormRejectedException
        assertEquals("Неверно введён код с картинки", error.message)
        assertNotNull(error.newCaptcha)
        assertEquals("newcode", error.newCaptcha!!.code)
        assertEquals("www.chmng.ru", error.newCaptcha!!.imageUrl.host)
    }

    @Test fun meterListMayBeEmpty() {
        assertEquals(emptyList<GuestMeter>(), GuestReadingsResponseParser().parseMeters(Json.parseToJsonElement("""{"meters":[]}""")))
        assertEquals(2, GuestReadingsResponseParser().parseMeters(Json.parseToJsonElement("""{"meters":[{"uuid":"a","name":"A","serial":"1"},{"uuid":"b","name":"B","serial":"2"}]}""")).size)
    }

    @Test fun submissionLikeSite() {
        val parser = GuestReadingsResponseParser()
        assertEquals("Ваши показания приняты!", parser.parseSubmission(200, Json.parseToJsonElement("""{"result":"success"}"""), null).message)
        assertEquals("Ваши показания приняты!", parser.parseSubmission(400, Json.parseToJsonElement("""{}"""), null).message)
        val error = runCatching { parser.parseSubmission(400, Json.parseToJsonElement("""{"error":"Показания уже переданы"}"""), null) }.exceptionOrNull()
        assertTrue(error is BackendOperationException)
        assertEquals("Показания уже переданы", error!!.message)
    }
}
