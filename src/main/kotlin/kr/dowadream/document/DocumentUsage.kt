package kr.dowadream.document

import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component
import org.springframework.web.server.ResponseStatusException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

/** 한 회원이 AI 풀이를 1시간에 10번까지만 쓰게 한다 (맥미니 하나로 돌리므로. 메모리에만 둠) */
@Component
class DocumentUsage {
    /** 테스트에서 시각을 바꿀 때만 */
    internal var clock: Clock = Clock.systemUTC()

    private val uses = ConcurrentHashMap<Long, ArrayDeque<Instant>>()

    fun take(memberId: Long) {
        val now = clock.instant()
        val q = uses.computeIfAbsent(memberId) { ArrayDeque() }
        synchronized(q) {
            while (q.isNotEmpty() && q.first() <= now.minus(WINDOW)) q.removeFirst()
            if (q.size >= LIMIT) {
                throw ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "AI 풀이는 한 시간에 ${LIMIT}번까지 쓸 수 있어요. 잠시 뒤에 다시 해 주세요.")
            }
            q.addLast(now)
        }
    }

    companion object {
        const val LIMIT = 10
        val WINDOW: Duration = Duration.ofHours(1)
    }
}
