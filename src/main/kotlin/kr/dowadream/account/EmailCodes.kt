package kr.dowadream.account

import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component
import org.springframework.web.server.ResponseStatusException
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

/**
 * 이메일 인증번호(6자리). 서버 한 대라 메모리에만 둔다 (서버를 다시 켜면 다시 받으면 됨).
 * 10분 동안 유효, 5번 틀리면 무효, 같은 이메일로 다시 보내기는 1분 뒤부터.
 */
@Component
class EmailCodes{
    /** 테스트에서 시각을 바꿀 때만 */
    internal var clock: Clock = Clock.systemUTC()

    enum class Purpose { FIND_ID, RESET_PASSWORD }

    private data class Entry(val code: String, val sentAt: Instant, var attempts: Int = 0)

    private val random = SecureRandom()
    private val entries = ConcurrentHashMap<String, Entry>()

    /** 새 번호를 만든다. 1분 안에 다시 부르면 429 */
    fun issue(purpose: Purpose, email: String): String {
        val now = clock.instant()
        entries.values.removeIf { it.sentAt.plus(TTL) < now }
        val key = key(purpose, email)
        entries[key]?.let {
            if (it.sentAt.plus(RESEND_AFTER) > now) {
                throw ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "인증번호를 방금 보냈어요. 1분 뒤에 다시 받아 주세요.")
            }
        }
        val code = "%06d".format(random.nextInt(1_000_000))
        entries[key] = Entry(code, now)
        return code
    }

    /** 맞으면 번호를 지우고 통과, 틀리면 400 */
    fun verify(purpose: Purpose, email: String, code: String) {
        val key = key(purpose, email)
        val entry = entries[key]
        if (entry == null || entry.sentAt.plus(TTL) < clock.instant()) {
            entries.remove(key)
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "인증번호가 없거나 시간이 지났어요. 인증번호를 다시 받아 주세요.")
        }
        if (!MessageDigest.isEqual(entry.code.toByteArray(), code.trim().toByteArray())) {
            entry.attempts++
            if (entry.attempts >= MAX_ATTEMPTS) {
                entries.remove(key)
                throw ResponseStatusException(HttpStatus.BAD_REQUEST, "인증번호를 여러 번 틀렸어요. 인증번호를 다시 받아 주세요.")
            }
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "인증번호가 맞지 않아요. 메일에 있는 6자리 숫자를 확인해 주세요.")
        }
        entries.remove(key)
    }

    /** 메일 보내기에 실패했을 때 바로 다시 받을 수 있게 */
    fun cancel(purpose: Purpose, email: String) {
        entries.remove(key(purpose, email))
    }

    private fun key(purpose: Purpose, email: String) = "$purpose:$email"

    companion object {
        val TTL: Duration = Duration.ofMinutes(10)
        val RESEND_AFTER: Duration = Duration.ofMinutes(1)
        const val MAX_ATTEMPTS = 5
    }
}
