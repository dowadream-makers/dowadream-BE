package kr.dowadream.config

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter
import java.security.MessageDigest
import java.util.Base64

/**
 * API 문서(Swagger 화면 /swagger-ui 아래, 원본 JSON /v3/api-docs 아래)는 아이디·비밀번호(HTTP Basic)를 물어본다.
 * 값은 DOCS_USERNAME·DOCS_PASSWORD 환경변수(서버 .env)에서 읽는다. 둘 중 하나라도 비어 있으면 문서를 아예 닫는다(404).
 * 실제 API(/api 아래, /actuator/health)는 건드리지 않는다.
 */
@Component
class DocsBasicAuthFilter(
    @Value("\${app.docs.username:}") username: String,
    @Value("\${app.docs.password:}") password: String,
) : OncePerRequestFilter() {
    private val expected: ByteArray? =
        if (username.isBlank() || password.isEmpty()) null
        else "Basic ${Base64.getEncoder().encodeToString("$username:$password".toByteArray(Charsets.UTF_8))}"
            .toByteArray(Charsets.UTF_8)

    override fun shouldNotFilter(request: HttpServletRequest): Boolean {
        val path = request.requestURI.removePrefix(request.contextPath)
        return PATH_PREFIXES.none { path.startsWith(it) }
    }

    override fun doFilterInternal(request: HttpServletRequest, response: HttpServletResponse, chain: FilterChain) {
        if (expected == null) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND)
            return
        }
        val given = request.getHeader("Authorization")?.trim()?.toByteArray(Charsets.UTF_8)
        if (given == null || !MessageDigest.isEqual(given, expected)) {
            response.setHeader("WWW-Authenticate", "Basic realm=\"dowadream-docs\", charset=\"UTF-8\"")
            response.setHeader("Cache-Control", "no-store")
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED)
            return
        }
        chain.doFilter(request, response)
    }

    companion object {
        val PATH_PREFIXES = listOf("/swagger-ui", "/v3/api-docs")
    }
}
