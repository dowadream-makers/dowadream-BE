package kr.dowadream.config

import org.springframework.mock.web.MockFilterChain
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals

class DocsBasicAuthFilterTest {
    private fun call(filter: DocsBasicAuthFilter, path: String, user: String? = null, pass: String? = null): Int {
        val req = MockHttpServletRequest("GET", path)
        if (user != null) {
            val token = Base64.getEncoder().encodeToString("$user:$pass".toByteArray())
            req.addHeader("Authorization", "Basic $token")
        }
        val res = MockHttpServletResponse()
        filter.doFilter(req, res, MockFilterChain())
        return res.status
    }

    private val filter = DocsBasicAuthFilter("docs", "s3cret+x")

    @Test
    fun `문서는 아이디·비밀번호가 맞을 때만 열린다`() {
        assertEquals(401, call(filter, "/swagger-ui/index.html"))
        assertEquals(401, call(filter, "/v3/api-docs"))
        assertEquals(401, call(filter, "/v3/api-docs/swagger-config", "docs", "wrong"))
        assertEquals(401, call(filter, "/swagger-ui.html", "other", "s3cret+x"))
        assertEquals(200, call(filter, "/swagger-ui/index.html", "docs", "s3cret+x"))
        assertEquals(200, call(filter, "/v3/api-docs", "docs", "s3cret+x"))
    }

    @Test
    fun `실제 API는 그대로`() {
        assertEquals(200, call(filter, "/api/hospitals"))
        assertEquals(200, call(filter, "/actuator/health"))
    }

    @Test
    fun `값이 비어 있으면 문서를 닫는다`() {
        val closed = DocsBasicAuthFilter("", "")
        assertEquals(404, call(closed, "/swagger-ui/index.html"))
        assertEquals(404, call(closed, "/v3/api-docs", "", ""))
        assertEquals(200, call(closed, "/api/symptoms"))
    }
}
