package kr.dowadream.account

import org.springframework.web.server.ResponseStatusException
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertFailsWith

class LoginAttemptsTest {
    private var now = Instant.parse("2026-12-04T00:00:00Z")
    private val attempts = LoginAttempts().also { a -> a.clock = object : Clock() {
        override fun getZone() = ZoneOffset.UTC
        override fun withZone(zone: java.time.ZoneId?) = this
        override fun instant() = now
    } }

    @Test
    fun `5번 틀리면 5분 동안 막고 그 뒤 풀림`() {
        repeat(4) { attempts.failed("dowa") }
        attempts.checkNotLocked("dowa")
        attempts.failed("dowa")
        assertFailsWith<ResponseStatusException> { attempts.checkNotLocked("dowa") }
        attempts.checkNotLocked("other")
        now = now.plusSeconds(301)
        attempts.checkNotLocked("dowa")
    }

    @Test
    fun `성공하면 틀린 횟수 초기화`() {
        repeat(4) { attempts.failed("dowa") }
        attempts.succeeded("dowa")
        attempts.failed("dowa")
        attempts.checkNotLocked("dowa")
    }

    @Test
    fun `마지막으로 틀린 지 1시간 지나면 틀린 횟수를 잊음`() {
        repeat(4) { attempts.failed("dowa") }
        now = now.plusSeconds(3601)
        attempts.failed("someone")
        attempts.failed("dowa")
        attempts.checkNotLocked("dowa")
    }
}
