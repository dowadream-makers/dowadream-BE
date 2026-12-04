package kr.dowadream.config

import org.springframework.web.server.ResponseStatusException
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class AuthRateLimitTest {
    private var now = Instant.parse("2026-12-04T00:00:00Z")
    private val limit = AuthRateLimit().also { l -> l.clock = object : Clock() {
        override fun getZone() = ZoneOffset.UTC
        override fun withZone(zone: java.time.ZoneId?) = this
        override fun instant() = now
    } }

    @Test
    fun `한 IP는 10분에 30번까지, 다른 IP는 따로, 10분 뒤 풀림`() {
        repeat(AuthRateLimit.LIMIT) { limit.take("1.1.1.1") }
        val e = assertFailsWith<ResponseStatusException> { limit.take("1.1.1.1") }
        assertEquals(429, e.statusCode.value())
        limit.take("2.2.2.2")
        now = now.plusSeconds(601)
        limit.take("1.1.1.1")
    }
}
