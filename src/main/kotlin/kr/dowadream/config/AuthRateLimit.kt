package kr.dowadream.config

import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component
import org.springframework.web.server.ResponseStatusException
import org.springframework.web.servlet.HandlerInterceptor
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

/**
 * 로그인·가입·아이디/비밀번호 찾기·운영자 로그인(POST)을 접속한 곳(IP)마다 10분에 30번까지로 막는다.
 * 아이디별 잠금(LoginAttempts)만으로는 여러 아이디에 흔한 비밀번호를 돌려 보는 공격과 대량 가입을 못 막아서 둔다.
 * 서버는 Cloudflare 터널 뒤(127.0.0.1)에만 열려 있으므로 Cloudflare가 넣어 주는 CF-Connecting-IP를 믿는다.
 * CORS 처리 뒤에 도는 인터셉터라 429 응답도 프론트가 읽을 수 있다.
 */
@Component
class AuthRateLimit : HandlerInterceptor {
    /** 테스트에서 시각을 바꿀 때만 */
    internal var clock: Clock = Clock.systemUTC()

    private class Window(var start: Instant, var count: Int)

    private val windows = ConcurrentHashMap<String, Window>()

    override fun preHandle(request: HttpServletRequest, response: HttpServletResponse, handler: Any): Boolean {
        if (request.method == "POST") take(clientIp(request))
        return true
    }

    fun take(ip: String) {
        val now = clock.instant()
        if (windows.size > CLEANUP_OVER) windows.values.removeIf { it.start.plus(WINDOW) <= now }
        val w = windows.computeIfAbsent(ip) { Window(now, 0) }
        synchronized(w) {
            if (w.start.plus(WINDOW) <= now) {
                w.start = now
                w.count = 0
            }
            if (w.count >= LIMIT) {
                throw ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "요청이 너무 많아요. 10분 뒤에 다시 해 주세요.")
            }
            w.count++
        }
    }

    private fun clientIp(request: HttpServletRequest): String =
        request.getHeader("CF-Connecting-IP")?.trim()?.takeIf { it.isNotEmpty() } ?: request.remoteAddr

    companion object {
        const val LIMIT = 30
        val WINDOW: Duration = Duration.ofMinutes(10)
        private const val CLEANUP_OVER = 1_000
        /** 이 인터셉터를 거는 주소 */
        val PATHS = listOf("/api/auth/**", "/api/admin/login")
    }
}
