package kr.dowadream.document

import kr.dowadream.drug.DrugCatalog
import kr.dowadream.drug.DrugIndex
import kr.dowadream.drug.DrugReport
import kr.dowadream.drug.DurIndex
import kr.dowadream.drug.DurSyncJob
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
    /** 식약처 약 목록 (없으면 약 이름 확인을 하지 않음. 원문에 없던 약 이름 찾기는 목록 없이도 함) */
    private val drugCatalog: DrugCatalog? = null,
    /** 사진 글자 옮겨 적기만 하는 작은 모델. 비우면 model이 읽기까지 함 (12/7 채점: e4b가 읽기 2배 빠르고 글자 오류 0~1%로 같음) */
    @Value("\${app.document-ai.read-model:gemma4:e4b}") private val readModel: String = "gemma4:e4b",
    /** 식약처 DUR 자료 (문서에 적힌 약끼리 맞춰 봄) */
    private val dur: DurSyncJob? = null,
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

    fun explain(text: String): DocumentExplainResponse = withSlot {
        // 약 이름을 먼저 목록과 맞춰 보고, 목록에 없는 약이 있으면 AI에게 효능을 쓰지 말라고 함께 알려 줌
        val drugs = DrugCatalog.check(text, drugIndex())
        val json = parse(callOllama(userMessage(text, drugs), null, RESPONSE_SCHEMA))
        respond(text, json, null)
    }

    private fun userMessage(text: String, drugs: DrugReport) =
        EasyTerms.hint(text) + DrugCatalog.hint(drugs) + DocumentKinds.hint(DocumentKinds.of(text)) + "<문서>\n$text\n</문서>"

    private fun drugIndex(): DrugIndex = drugCatalog?.index ?: DrugIndex.EMPTY

    /**
     * 사진을 모델이 직접 읽고 풀어 씀 (휴대폰 글자 인식이 틀리는 문서용). 사진은 저장하지 않는다.
     * 두 단계: 작은 모델(readModel)이 글자만 옮겨 적고 → 그 글자를 explain과 똑같이(용어 풀이·약 확인 포함) 큰 모델이 풀어 씀.
     * 12/7 맥미니 채점(사진 14건): 한 번에 하던 방식보다 요약이 빨리 나오고(6.7→4.0초) 핵심 사실 79→97%, 약 문서 1/3→3/3.
     */
    fun explainImage(imageBase64: String): DocumentExplainResponse = explainImageStreaming(imageBase64) {}

    /** explainImage와 같지만 AI가 쓰는 글을 나오는 대로 onDelta로 넘긴다. 읽기 단계 JSON({"text":..}) 다음에 풀이 단계 JSON({"summary":..})이 이어짐 */
    fun explainImageStreaming(imageBase64: String, onDelta: (String) -> Unit): DocumentExplainResponse = withSlot {
        val text = readImage(imageBase64, onDelta)
        if (text.isEmpty()) throw ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "사진에서 글자를 찾지 못했어요. 문서가 화면에 가득 차게 다시 찍어 주세요.")
        val drugs = DrugCatalog.check(text, drugIndex())
        val json = parse(callOllamaStreaming(model, SYSTEM_PROMPT, userMessage(text, drugs), null, RESPONSE_SCHEMA, CONTEXT_TOKENS, onDelta))
        respond(text, json, text)
    }

    /** 사진 글자 옮겨 적기. 작은 모델이 없거나 실패하면 큰 모델로 한 번 더 */
    private fun readImage(imageBase64: String, onDelta: (String) -> Unit): String {
        val models = listOf(readModel.ifBlank { model }, model).distinct()
        for ((i, m) in models.withIndex()) {
            try {
                val json = parse(callOllamaStreaming(m, READ_SYSTEM, READ_INSTRUCTION, imageBase64, READ_SCHEMA, READ_CONTEXT_TOKENS, onDelta))
                return json.path("text").asString("").trim()
            } catch (e: ResponseStatusException) {
                if (i == models.lastIndex) throw e
                log.warn("읽기 모델 {} 실패, {}로 다시: {}", m, model, e.reason)
            }
        }
        return ""
    }

    private fun <T> withSlot(block: () -> T): T {
        if (ollamaUrl.isBlank()) throw ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "AI 풀어 쓰기가 아직 켜져 있지 않아요.")
        // 줄이 너무 길면 기다리게 하지 않고 바로 돌려보냄 (서버 일꾼이 모두 기다리느라 다른 화면까지 느려지지 않게)
        if (slot.queueLength >= MAX_WAITING) {
            throw ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "지금 AI를 쓰는 분이 많아요. 잠시 뒤에 다시 눌러 주세요.")
        }
        if (!slot.tryAcquire(60, TimeUnit.SECONDS)) {
            throw ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "지금 다른 분 문서를 풀고 있어요. 잠시 뒤에 다시 눌러 주세요.")
        }
        try {
            return block()
        } finally {
            slot.release()
        }
    }

    private fun parse(content: String): JsonNode =
        runCatching { objectMapper.readTree(content) }.getOrNull()
            ?: throw ResponseStatusException(HttpStatus.BAD_GATEWAY, "AI 답을 읽지 못했어요. 다시 눌러 주세요.")

    private fun respond(source: String, json: JsonNode, text: String?): DocumentExplainResponse {
        val index = drugIndex()
        fun sentences(key: String) = json.path(key).let { arr -> (0 until arr.size()).map { arr[it].asString("").trim() } }
        val (rawSummary, aiFirst) = tidy(source, json.path("summary").asString("").trim(), sentences("first"))
        val (rawFirst, rawRest) = EasyTerms.guardScam(source, aiFirst, tidy(source, "", sentences("points")).second)
        val names = DrugCatalog.namesIn(source, index)
        val summary = DrugCatalog.dropInventedParens(source, rawSummary, names)
        val first = rawFirst.map { DrugCatalog.dropInventedParens(source, it, names) }.distinct()
        // 먼저 알 것 + 나머지를 한 목록으로 (화면은 firstCount로 가름, 옛 화면은 그대로 한 목록으로 보여 줌)
        val points = (first + rawRest.map { DrugCatalog.dropInventedParens(source, it, names) }).distinct()
        if (summary.isEmpty() && points.isEmpty()) {
            throw ResponseStatusException(HttpStatus.BAD_GATEWAY, "AI 답이 비어 있어요. 다시 눌러 주세요.")
        }
        val outputs = listOf(summary) + points
        val kind = DocumentKinds.of(source)
        val drugs = DrugCatalog.check(source, index).checks
        return DocumentExplainResponse(
            summary, points, unverifiedNumbers(source, outputs), model, text,
            drugs = drugs,
            unverifiedDrugs = DrugCatalog.unverified(source, outputs, index),
            kind = kind?.code,
            kindName = kind?.name,
            firstCount = first.size,
            interactions = (dur?.index ?: DurIndex.EMPTY).check(drugs),
        )
    }

    private fun chatBody(
        model: String, system: String, userContent: String, imageBase64: String?, schema: Map<String, Any>, contextTokens: Int, stream: Boolean,
    ): Map<String, Any> {
        val user = mutableMapOf<String, Any>("role" to "user", "content" to userContent)
        if (imageBase64 != null) user["images"] = listOf(imageBase64)
        return mapOf(
            "model" to model,
            "stream" to stream,
            "think" to false,
            "keep_alive" to "30m",
            "format" to schema,
            // num_predict: 답이 끝없이 길어지는 것만 막는 상한 (보통 300~900토큰)
            // num_ctx: 기본 32K 대신 12K로 맥미니 메모리(대화 기억 공간)를 덜 씀. 지시문+용어 풀이+글자 4,000자+답을 넉넉히 담는 크기
            "options" to mapOf("temperature" to 0.2, "num_predict" to MAX_OUTPUT_TOKENS, "num_ctx" to contextTokens),
            "messages" to listOf(
                mapOf("role" to "system", "content" to system),
                user,
            ),
        )
    }

    private fun callOllamaStreaming(
        model: String, system: String, userContent: String, imageBase64: String?, schema: Map<String, Any>, contextTokens: Int, onDelta: (String) -> Unit,
    ): String {
        val body = chatBody(model, system, userContent, imageBase64, schema, contextTokens, stream = true)
        val all = StringBuilder()
        try {
            restClient.post().uri("${ollamaUrl.trimEnd('/')}/api/chat")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .exchange { _, res ->
                    if (res.statusCode.isError) throw IllegalStateException("Ollama ${res.statusCode} ($model)")
                    res.body.bufferedReader(Charsets.UTF_8).useLines { lines ->
                        for (line in lines) {
                            if (line.isBlank()) continue
                            val piece = objectMapper.readTree(line).path("message").path("content").asString("")
                            if (piece.isNotEmpty()) {
                                all.append(piece)
                                onDelta(piece)
                            }
                        }
                    }
                }
        } catch (e: ResponseStatusException) {
            throw e
        } catch (e: Exception) {
            log.warn("Ollama 호출 실패: {}", e.message)
            throw ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "AI가 지금 쉬고 있어요. 잠시 뒤에 다시 눌러 주세요.")
        }
        return all.toString()
    }

    private fun callOllama(userContent: String, imageBase64: String?, schema: Map<String, Any>): String {
        val body = chatBody(model, SYSTEM_PROMPT, userContent, imageBase64, schema, CONTEXT_TOKENS, stream = false)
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
        private const val MAX_WAITING = 5
        private const val MAX_OUTPUT_TOKENS = 1500
        private const val CONTEXT_TOKENS = 12288

        private val RESPONSE_SCHEMA = mapOf(
            "type" to "object",
            "properties" to mapOf(
                "summary" to mapOf("type" to "string"),
                "first" to mapOf("type" to "array", "items" to mapOf("type" to "string")),
                "points" to mapOf("type" to "array", "items" to mapOf("type" to "string")),
            ),
            "required" to listOf("summary", "first", "points"),
        )

        private const val READ_CONTEXT_TOKENS = 4096

        private val READ_SCHEMA = mapOf(
            "type" to "object",
            "properties" to mapOf("text" to mapOf("type" to "string")),
            "required" to listOf("text"),
        )

        /** 읽기 단계 지시 (채점 eval/document-ai/run_image_eval.py와 같게) */
        const val READ_SYSTEM = "너는 문서 사진 속 글자를 그대로 옮겨 적는 도구야. 고치거나 보태거나 요약하지 마."
        const val READ_INSTRUCTION = "사진 속 글자를 위에서 아래로 보이는 그대로 text에 옮겨 적어. 줄은 바꿔 쓰고, 안 보이는 글자는 빼."

        /** 지시문은 resources/document-ai/system-prompt.txt (채점 스크립트와 같이 씀). 바꾸면 eval/document-ai로 다시 잴 것 */
        val SYSTEM_PROMPT: String by lazy {
            DocumentExplainer::class.java.getResourceAsStream("/document-ai/system-prompt.txt")!!
                .bufferedReader(Charsets.UTF_8).readText().trim()
        }

        private val NUMBER = Regex("""\d[\d,.]*""")

        /** 답에 나온 숫자 중 원문 숫자들에 없는 것 (쉼표는 빼고 비교, "2026.12.15"는 마침표로 나눈 조각도 원문 숫자로 봄, 1자리 숫자는 순서·횟수라 뺌) */
        internal fun unverifiedNumbers(source: String, outputs: List<String>): List<String> {
            val sourceNumbers = NUMBER.findAll(fixOcrDigits(source))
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

        /** "21시"↔"밤 9시"처럼 12를 빼거나 더한 시각은 원문에 있는 것으로 본다 ("오후 7시"를 "19시"로 덧붙인 경우 포함) */
        private fun isTwelveHour(d: String, sourceNumbers: Set<String>): Boolean {
            val n = d.toIntOrNull() ?: return false
            return (n in 1..12 && (n + 12).toString() in sourceNumbers) || (n in 13..24 && (n - 12).toString() in sourceNumbers)
        }

        private val OCR_DIGIT = Regex("""(?<=\d)[OoIl]|[OoIl](?=\d)""")

        /** 사진 글자 인식이 0을 O로, 1을 l·I로 읽은 것을 숫자로 되돌린다 ("O2-93O" → "02-930") */
        internal fun fixOcrDigits(s: String): String {
            var cur = s
            while (true) {
                val next = OCR_DIGIT.replace(cur) { if (it.value == "O" || it.value == "o") "0" else "1" }
                if (next == cur) return cur
                cur = next
            }
        }

        private val LINK = Regex("""(https?://|www\.)\S+|[A-Za-z0-9-]+\.[A-Za-z0-9.-]+/\S*""", RegexOption.IGNORE_CASE)

        /** 답 다듬기: 괄호 되풀이를 지우고, 의심 문자면 링크 주소를 뺀다 (채점에서 사기 주소를 한 줄로 옮긴 일이 있음) */
        internal fun tidy(source: String, summary: String, points: List<String>): Pair<String, List<String>> {
            val scam = EasyTerms.isMoneyRequest(source)
            val s = dropEchoParens(summary).let { if (scam) LINK.replace(it, "링크") else it }
            val p = points.map { dropEchoParens(it) }.filter { it.isNotEmpty() && !(scam && LINK.containsMatchIn(it)) }
            return s to p
        }

        private val LABEL_PAREN = Regex("""\s*\((약|병|검사|서류)\s*이름\)""")

        /** "대상포진(대상포진)"처럼 괄호에 같은 말을 되풀이하거나 "와파린정(약 이름)"처럼 이름표만 단 괄호를 지운다. 지시문으로는 안 막혔다(채점 결과) */
        internal fun dropEchoParens(s: String): String {
            val t = LABEL_PAREN.replace(s, "")
            // "소화기 질환(소화기 질환)"처럼 괄호 안이 바로 앞 여러 낱말과 같아도 지움 (빈칸은 빼고 비교)
            return PAREN.replace(t) { m ->
                val inside = m.groupValues[1].filterNot { it.isWhitespace() }
                val before = t.substring(0, m.range.first).trimEnd().filterNot { it.isWhitespace() }
                if (inside.isNotEmpty() && before.endsWith(inside)) "" else m.value
            }
        }

        private val PAREN = Regex("""\s*\(([^()]*)\)""")
    }
}
