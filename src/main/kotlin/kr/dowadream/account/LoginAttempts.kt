package kr.dowadream.account

import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component
import org.springframework.web.server.ResponseStatusException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

/**
 * 비밀번호를 5번 틀리면 그 아이디는 5분 동안 로그인을 막는다 (메모리에만 둠).
 * 마지막으로 틀린 지 1시간이 지난 기록은 지운다: 틀린 횟수가 몇 달씩 쌓이지 않게,
 * 없는 아이디로 계속 틀려도 메모리가 끝없이 늘지 않게.
 */
@Component
class LoginAttempts{
    /** 테스트에서 시각을 바꿀 때만 */
    internal var clock: Clock = Clock.systemUTC()

    private data class Failures(var count: Int, var lockedUntil: Instant?, var lastAt: Instant)

    private val failures = ConcurrentHashMap<String, Failures>()

    fun checkNotLocked(loginId: String) {
        val until = failures[loginId]?.lockedUntil ?: return
        if (until > clock.instant()) {
            throw ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "비밀번호를 여러 번 틀렸어요. 5분 뒤에 다시 해 주세요.")
        }
        failures.remove(loginId)
    }

    fun failed(loginId: String) {
        val now = clock.instant()
        failures.values.removeIf { it.lastAt.plus(FORGET_AFTER) < now && (it.lockedUntil ?: now) <= now }
        val f = failures.computeIfAbsent(loginId) { Failures(0, null, now) }
        synchronized(f) {
            f.count++
            f.lastAt = now
            if (f.count >= MAX_FAILURES) f.lockedUntil = now.plus(LOCK)
        }
    }

    fun succeeded(loginId: String) {
        failures.remove(loginId)
    }

    companion object {
        const val MAX_FAILURES = 5
        val LOCK: Duration = Duration.ofMinutes(5)
        val FORGET_AFTER: Duration = Duration.ofHours(1)
    }
}
