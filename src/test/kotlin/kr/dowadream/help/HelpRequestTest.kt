package kr.dowadream.help

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HelpRequestTest {
    private fun request(status: HelpStatus) = HelpRequest(
        requesterId = 1, kind = "HOSPITAL", place = "월계역 1번 출구", meetAt = Instant.EPOCH,
        status = status.name, helperId = 2, matchedAt = Instant.EPOCH,
    )

    @Test
    fun `학생을 기다리거나 연결된 요청만 진행 중`() {
        assertEquals(listOf(HelpStatus.OPEN, HelpStatus.MATCHED), HelpStatus.entries.filter { request(it).isActive() })
    }

    @Test
    fun `다시 열면 학생 정보가 지워진다`() {
        val r = request(HelpStatus.MATCHED).apply { reopen() }
        assertEquals(HelpStatus.OPEN.name, r.status)
        assertNull(r.helperId)
        assertNull(r.matchedAt)
    }
}
