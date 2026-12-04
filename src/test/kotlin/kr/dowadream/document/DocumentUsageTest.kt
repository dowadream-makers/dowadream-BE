package kr.dowadream.document

import org.springframework.web.server.ResponseStatusException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertFailsWith

class DocumentUsageTest {
    @Test
    fun `한 시간에 10번 넘으면 막고 한 시간 지나면 다시 됨`() {
        val usage = DocumentUsage()
        val start = Instant.parse("2026-12-04T10:00:00Z")
        usage.clock = Clock.fixed(start, ZoneOffset.UTC)
        repeat(DocumentUsage.LIMIT) { usage.take(1) }
        assertFailsWith<ResponseStatusException> { usage.take(1) }
        usage.take(2) // 다른 회원은 따로 셈
        usage.clock = Clock.fixed(start.plus(Duration.ofHours(1)), ZoneOffset.UTC)
        usage.take(1)
    }
}
