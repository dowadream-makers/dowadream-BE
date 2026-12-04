package kr.dowadream.common

import jakarta.servlet.FilterChain
import jakarta.servlet.ReadListener
import jakarta.servlet.ServletInputStream
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletRequestWrapper
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter
import tools.jackson.databind.ObjectMapper
import java.io.IOException

/**
 * 요청 본문은 6MB까지 (문서 사진 base64 4,000,000자에 여유를 둔 값).
 * 아주 큰 본문을 보내 서버 메모리(힙 1GB)를 채워 멈추게 하는 것을 막는다.
 * 길이를 밝히면 읽기 전에 413, 길이를 안 밝히고(chunked) 보내면 6MB에서 읽기를 끊는다(400).
 */
@Component
class BodySizeLimitFilter(private val objectMapper: ObjectMapper) : OncePerRequestFilter() {
    override fun doFilterInternal(request: HttpServletRequest, response: HttpServletResponse, chain: FilterChain) {
        if (request.contentLengthLong > MAX_BODY_BYTES) {
            val status = HttpStatus.CONTENT_TOO_LARGE
            response.status = status.value()
            response.contentType = MediaType.APPLICATION_JSON_VALUE
            response.characterEncoding = "UTF-8"
            response.writer.write(
                objectMapper.writeValueAsString(
                    ErrorResponse(status.value(), status.name, "보내신 내용이 너무 커요. 사진은 더 작게 보내 주세요.", request.requestURI),
                ),
            )
            return
        }
        chain.doFilter(LimitedBodyRequest(request), response)
    }

    private class LimitedBodyRequest(request: HttpServletRequest) : HttpServletRequestWrapper(request) {
        private val limited by lazy { LimitedInputStream(request.inputStream) }
        override fun getInputStream(): ServletInputStream = limited
    }

    private class LimitedInputStream(private val inner: ServletInputStream) : ServletInputStream() {
        private var read = 0L
        override fun read(): Int = inner.read().also { if (it >= 0) count(1) }
        override fun read(b: ByteArray, off: Int, len: Int): Int = inner.read(b, off, len).also { if (it > 0) count(it.toLong()) }
        override fun isFinished() = inner.isFinished
        override fun isReady() = inner.isReady
        override fun setReadListener(listener: ReadListener?) = inner.setReadListener(listener)
        private fun count(n: Long) {
            read += n
            if (read > MAX_BODY_BYTES) throw IOException("요청 본문이 너무 커요.")
        }
    }

    companion object {
        const val MAX_BODY_BYTES = 6L * 1024 * 1024
    }
}
