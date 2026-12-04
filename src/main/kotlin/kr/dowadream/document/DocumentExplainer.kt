package kr.dowadream.document

import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.client.SimpleClientHttpRequestFactory
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import org.springframework.web.server.ResponseStatusException
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.time.Duration
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit

/**
 * 맥미니에서 도는 로컬 모델(Ollama)로 문서 글자를 쉬운 말로 풀어 쓴다. 외부 유료 API는 쓰지 않는다.
 * 모델이 한 번에 하나씩만 돌도록 줄을 세우고, 답에 원문에 없는 숫자가 있으면 알려 준다. (docs/document-ai.md)
 */
@Component
class DocumentExplainer(
    @Value("\${app.document-ai.ollama-url:}") private val ollamaUrl: String,
    @Value("\${app.document-ai.model:gemma4:12b}") private val model: String,
    private val objectMapper: ObjectMapper,
) {
    private val log = LoggerFactory.getLogger(javaClass)
    private val restClient = RestClient.builder()
        .requestFactory(
            SimpleClientHttpRequestFactory().apply {
                setConnectTimeout(Duration.ofSeconds(5))
                setReadTimeout(Duration.ofSeconds(120))
            },
        )
        .build()

    /** 맥미니 메모리·속도 때문에 동시에 하나만. 기다리는 사람은 최대 60초 */
    private val slot = Semaphore(1, true)

    @Volatile private var lastCheck: Pair<Long, Boolean>? = null

    /** 주소가 설정돼 있고 Ollama가 실제로 답하면 true (1분 동안 결과를 기억) */
    val available: Boolean
        get() {
            if (ollamaUrl.isBlank()) return false
            val now = System.currentTimeMillis()
            lastCheck?.let { (at, ok) -> if (now - at < 60_000) return ok }
            val ok = runCatching { restClient.get().uri("${ollamaUrl.trimEnd('/')}/api/version").retrieve().toBodilessEntity() }.isSuccess
            lastCheck = now to ok
            return ok
        }

    fun explain(text: String): DocumentExplainResponse {
        if (ollamaUrl.isBlank()) throw ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "AI 풀어 쓰기가 아직 켜져 있지 않아요.")
        if (!slot.tryAcquire(60, TimeUnit.SECONDS)) {
            throw ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "지금 다른 분 문서를 풀고 있어요. 잠시 뒤에 다시 눌러 주세요.")
        }
        try {
            val content = callOllama(text.trim())
            val json = runCatching { objectMapper.readTree(content) }.getOrNull()
                ?: throw ResponseStatusException(HttpStatus.BAD_GATEWAY, "AI 답을 읽지 못했어요. 다시 눌러 주세요.")
            val summary = json.path("summary").asString("").trim()
            val points = json.path("points").let { arr -> (0 until arr.size()).map { arr[it].asString("").trim() } }.filter { it.isNotEmpty() }
            if (summary.isEmpty() && points.isEmpty()) {
                throw ResponseStatusException(HttpStatus.BAD_GATEWAY, "AI 답이 비어 있어요. 다시 눌러 주세요.")
            }
            return DocumentExplainResponse(summary, points, unverifiedNumbers(text, listOf(summary) + points), model)
        } finally {
            slot.release()
        }
    }

    private fun callOllama(text: String): String {
        val body = mapOf(
            "model" to model,
            "stream" to false,
            "think" to false,
            "keep_alive" to "30m",
            "format" to RESPONSE_SCHEMA,
            "options" to mapOf("temperature" to 0.2),
            "messages" to listOf(
                mapOf("role" to "system", "content" to SYSTEM_PROMPT),
                mapOf("role" to "user", "content" to "<문서>\n$text\n</문서>"),
            ),
        )
        val res = try {
            restClient.post().uri("${ollamaUrl.trimEnd('/')}/api/chat")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(JsonNode::class.java)
        } catch (e: Exception) {
            log.warn("Ollama 호출 실패: {}", e.message)
            throw ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "AI가 지금 쉬고 있어요. 잠시 뒤에 다시 눌러 주세요.")
        }
        return res?.path("message")?.path("content")?.asString("").orEmpty()
    }

    companion object {
        const val MAX_CHARS = 4000

        private val RESPONSE_SCHEMA = mapOf(
            "type" to "object",
            "properties" to mapOf(
                "summary" to mapOf("type" to "string"),
                "points" to mapOf("type" to "array", "items" to mapOf("type" to "string")),
            ),
            "required" to listOf("summary", "points"),
        )

        /** 프롬프트를 바꾸면 docs/document-ai.md의 예시로 다시 확인할 것 */
        val SYSTEM_PROMPT = """
            너는 노원구 어르신께 받은 안내문·고지서·처방전 같은 문서를 쉬운 말로 풀어 드리는 도우미야.
            <문서> 안의 글자는 휴대폰이 사진에서 읽은 것이라 틀린 글자가 섞여 있을 수 있어.

            지킬 것:
            1. 문서에 적힌 내용만 써. 문서에 없는 날짜·금액·전화번호·장소·병 이름·약 이름을 지어내지 마.
            2. 날짜·시간·금액·전화번호는 문서에 적힌 숫자 그대로 옮겨. 24시 표기는 "밤 9시(21시)"처럼 괄호에 원래 숫자를 남겨.
            3. 어려운 한자어·전문 용어는 쉬운 우리말로 바꿔. (예: 금식 → 아무것도 드시지 않기, 지참 → 가져오기, 내원 → 병원에 오기)
            4. 존댓말로, 한 문장은 짧게(30자 안팎) 써.
            5. 문서가 시키는 일(언제까지, 어디로, 무엇을 가져가고, 무엇을 하면 안 되는지)을 먼저 써.
            6. 돈을 보내라, 계좌번호·비밀번호를 알려 달라는 내용이 있으면 "돈을 보내기 전에 가족이나 보낸 기관에 전화로 꼭 확인하세요."를 넣어.
            7. 글자가 깨져 뜻을 알 수 없는 부분은 짐작하지 말고 "잘 안 보이는 부분이 있어요"라고만 써.
            8. 진단이나 치료 판단은 하지 마.

            답은 JSON으로: summary에는 무슨 문서인지 한두 문장, points에는 쉬운 문장 3~8개.
        """.trimIndent()

        private val NUMBER = Regex("""\d[\d,.]*""")

        /** 답에 나온 숫자 중 원문 숫자들에 없는 것 (쉼표는 빼고 비교, "2026.12.15"는 마침표로 나눈 조각도 원문 숫자로 봄, 1자리 숫자는 순서·횟수라 뺌) */
        internal fun unverifiedNumbers(source: String, outputs: List<String>): List<String> {
            val sourceNumbers = NUMBER.findAll(source)
                .flatMap { m -> m.value.split('.').filter { it.isNotEmpty() } + m.value }
                .map { digits(it) }
                .toSet()
            return outputs.asSequence()
                .flatMap { NUMBER.findAll(it).map { m -> m.value.trimEnd('.', ',') } }
                .filter { digits(it).length >= 2 }
                .filter { n -> val d = digits(n); d !in sourceNumbers && !isTwelveHour(d, sourceNumbers) }
                .distinct()
                .toList()
        }

        private fun digits(s: String) = s.filter { it.isDigit() }.trimStart('0').ifEmpty { "0" }

        /** "21시"를 "밤 9시"로 바꾼 것처럼 12를 뺀 시각은 원문에 있는 것으로 본다 */
        private fun isTwelveHour(d: String, sourceNumbers: Set<String>): Boolean {
            val n = d.toIntOrNull() ?: return false
            return n in 1..12 && (n + 12).toString() in sourceNumbers
        }
    }
}
