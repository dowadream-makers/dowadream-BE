package kr.dowadream.common

import org.springframework.mock.web.MockFilterChain
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import tools.jackson.databind.json.JsonMapper
import kotlin.test.Test
import kotlin.test.assertEquals

class BodySizeLimitFilterTest {
    private val filter = BodySizeLimitFilter(JsonMapper.builder().build())

    private fun call(size: Int): Int {
        val req = MockHttpServletRequest("POST", "/api/documents/explain-image").apply { setContent(ByteArray(size)) }
        val res = MockHttpServletResponse()
        filter.doFilter(req, res, MockFilterChain())
        return res.status
    }

    @Test
    fun `6MB 넘는 본문은 413, 그 아래는 통과`() {
        assertEquals(413, call(BodySizeLimitFilter.MAX_BODY_BYTES.toInt() + 1))
        assertEquals(200, call(1000))
    }
}
