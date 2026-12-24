package kr.dowadream.document

import com.sun.net.httpserver.HttpServer
import kr.dowadream.auth.MemberTokens
import kr.dowadream.member.AuthProvider
import kr.dowadream.member.Member
import kr.dowadream.member.MemberService
import org.mockito.Mockito
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.request
import tools.jackson.databind.json.JsonMapper
import java.net.InetSocketAddress
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 가짜 Ollama가 답을 조각조각 보내면, 화면에 delta 여러 개와 마지막 result가 가는지 (사진은 작은 모델이 읽고 → 큰 모델이 풀어 씀) */
class DocumentStreamTest {
    private val mapper = JsonMapper.builder().build()
    private val calls = mutableListOf<String>()
    private val fakeOllama = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/api/chat") { ex ->
            val req = mapper.readTree(ex.requestBody.readAllBytes())
            calls += req.path("model").asString("")
            val answer = if (req.toString().contains("\"images\"")) {
                """{"text":"검사 전일 21시 이후 금식"}"""
            } else {
                """{"summary":"검사 안내예요.","first":["전날 밤 9시(21시)부터 굶으세요."],"points":["전날 밤 9시(21시)부터 굶으세요.","검사 안내문이에요."]}"""
            }
            ex.sendResponseHeaders(200, 0)
            ex.responseBody.use { out ->
                answer.chunked(15).forEach { piece ->
                    out.write((mapper.writeValueAsString(mapOf("message" to mapOf("content" to piece), "done" to false)) + "\n").toByteArray())
                    out.flush()
                }
                out.write("{\"done\":true}\n".toByteArray())
            }
        }
        start()
    }

    @AfterTest
    fun stop() = fakeOllama.stop(0)

    @Test
    fun `조각마다 delta를 보내고 끝에 result를 보냄`() {
        val explainer = DocumentExplainer("http://127.0.0.1:${fakeOllama.address.port}", "gemma4:12b", mapper)
        val tokens = MemberTokens("x".repeat(40), mapper)
        val members = Mockito.mock(MemberService::class.java)
        Mockito.`when`(members.me(1L)).thenReturn(Member(id = 1, nickname = "시험", authProvider = AuthProvider.LOCAL, providerId = "p"))
        val mvc = MockMvcBuilders.standaloneSetup(DocumentController(explainer, tokens, members, DocumentUsage(), DocumentLog(Mockito.mock(org.springframework.jdbc.core.JdbcTemplate::class.java), explainer), mapper)).build()
        val started = mvc.perform(
            post("/api/documents/explain-image/stream")
                .header("Authorization", "Bearer ${tokens.issue(1)}")
                .contentType("application/json")
                .content("""{"image":"AAAA"}"""),
        ).andExpect(request().asyncStarted()).andReturn()
        val body = mvc.perform(asyncDispatch(started)).andReturn().response.getContentAsString(Charsets.UTF_8)
        val events = body.split("\n\n").filter { it.startsWith("data: ") }
        assertTrue(events.count { "\"delta\"" in it } > 3, body)
        assertContains(events.last(), "\"result\"")
        assertContains(events.last(), "검사 안내예요.")
        assertContains(events.last(), "검사 전일 21시 이후 금식")
        // 먼저 알 것이 앞에 오고, 되풀이한 문장은 한 번만 보냄
        assertContains(events.last(), "\"points\":[\"전날 밤 9시(21시)부터 굶으세요.\",\"검사 안내문이에요.\"]")
        assertContains(events.last(), "\"firstCount\":1")
        assertContains(events.last(), "\"kind\":\"HOSPITAL\"")
        assertEquals(listOf("gemma4:e4b", "gemma4:12b"), calls)
    }
}
