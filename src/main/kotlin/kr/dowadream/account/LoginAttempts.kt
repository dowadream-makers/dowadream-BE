package kr.dowadream.account

import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component
import org.springframework.web.server.ResponseStatusException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

/** 비밀번호를 5번 틀리면 그 아이디는 5분 동안 로그인을 막는다 (메모리에만 둠) */
@Component
class LoginAttempts{
    /** 테스트에서 시각을 바꿀 때만 */
    internal var clock: Clock = Clock.systemUTC()

    private data class Failures(var count: Int, var lockedUntil: Instant?)

    private val failures = ConcurrentHashMap<String, Failures>()

    fun checkNotLocked(loginId: String) {
        val until = failures[loginId]?.lockedUntil ?: return
        if (until > clock.instant()) {
            throw ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "비밀번호를 여러 번 틀렸어요. 5분 뒤에 다시 해 주세요.")
        }
        failures.remove(loginId)
    }

    fun failed(loginId: String) {
        val f = failures.computeIfAbsent(loginId) { Failures(0, null) }
        f.count++
        if (f.count >= MAX_FAILURES) f.lockedUntil = clock.instant().plus(LOCK)
    }

    fun succeeded(loginId: String) {
        failures.remove(loginId)
    }

    companion object {
        const val MAX_FAILURES = 5
        val LOCK: Duration = Duration.ofMinutes(5)
    }
}
