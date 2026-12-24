package kr.dowadream.help

import jakarta.validation.Validation
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

class HelpContactTest {
    private val validator = Validation.buildDefaultValidatorFactory().validator

    private fun ok(contact: String?) =
        validator.validate(HelpCreateRequest(kind = "HOSPITAL", place = "노원역 앞", meetAt = Instant.now(), contact = contact)).isEmpty()

    @Test
    fun `전화번호가 아닌 연락처는 받지 않음`() {
        listOf("가나다", "010-abcd-5678", "전화 010-1234-5678", "1234", "010-1234-56789").forEach { assertEquals(false, ok(it), it) }
    }

    @Test
    fun `전화번호이거나 비어 있으면 받음`() {
        listOf(null, "", "010-1234-5678", "01012345678", "010 1234 5678", "02-930-1234").forEach { assertEquals(true, ok(it), "$it") }
    }
}
