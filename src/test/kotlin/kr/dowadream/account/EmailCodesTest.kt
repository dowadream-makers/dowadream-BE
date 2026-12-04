package kr.dowadream.account

import org.springframework.web.server.ResponseStatusException
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class EmailCodesTest {
    private var now = Instant.parse("2026-12-04T00:00:00Z")
    private val codes = EmailCodes().also { c -> c.clock = object : Clock() {
        override fun getZone() = ZoneOffset.UTC
        override fun withZone(zone: java.time.ZoneId?) = this
        override fun instant() = now
    } }
    private val p = EmailCodes.Purpose.FIND_ID
    private val mail = "a@b.kr"

    @Test
    fun `맞는 번호는 한 번만 통과`() {
        val code = codes.issue(p, mail)
        assertEquals(6, code.length)
        codes.verify(p, mail, code)
        assertFailsWith<ResponseStatusException> { codes.verify(p, mail, code) }
    }

    @Test
    fun `1분 안에 다시 받으면 429, 1분 뒤엔 새 번호`() {
        codes.issue(p, mail)
        val e = assertFailsWith<ResponseStatusException> { codes.issue(p, mail) }
        assertEquals(429, e.statusCode.value())
        now = now.plusSeconds(61)
        codes.issue(p, mail)
    }

    @Test
    fun `10분 지나면 무효`() {
        val code = codes.issue(p, mail)
        now = now.plusSeconds(601)
        assertFailsWith<ResponseStatusException> { codes.verify(p, mail, code) }
    }

    @Test
    fun `5번 틀리면 맞는 번호도 무효`() {
        val code = codes.issue(p, mail)
        val wrong = if (code == "000000") "111111" else "000000"
        repeat(EmailCodes.MAX_ATTEMPTS) { assertFailsWith<ResponseStatusException> { codes.verify(p, mail, wrong) } }
        assertFailsWith<ResponseStatusException> { codes.verify(p, mail, code) }
    }

    @Test
    fun `용도가 다르면 다른 번호`() {
        val code = codes.issue(p, mail)
        assertFailsWith<ResponseStatusException> { codes.verify(EmailCodes.Purpose.RESET_PASSWORD, mail, code) }
    }

    @Test
    fun `5번 틀려 무효가 돼도 1시간에 5번까지만 새 번호`() {
        repeat(EmailCodes.MAX_ISSUES) {
            val code = codes.issue(p, mail)
            val wrong = if (code == "000000") "111111" else "000000"
            repeat(EmailCodes.MAX_ATTEMPTS) { assertFailsWith<ResponseStatusException> { codes.verify(p, mail, wrong) } }
            now = now.plusSeconds(61)
        }
        val e = assertFailsWith<ResponseStatusException> { codes.issue(p, mail) }
        assertEquals(429, e.statusCode.value())
        codes.issue(p, "other@b.kr")
        now = now.plusSeconds(3600)
        codes.issue(p, mail)
    }

    @Test
    fun `메일 보내기에 실패해 취소한 번호는 횟수에 안 셈`() {
        repeat(EmailCodes.MAX_ISSUES + 2) {
            codes.issue(p, mail)
            codes.cancel(p, mail)
        }
        codes.issue(p, mail)
    }
}
