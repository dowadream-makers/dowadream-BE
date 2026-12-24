package kr.dowadream.document

/**
 * 어려운 말 → 쉬운 말 사전 (resources/document-ai/easy-terms.tsv).
 * 문서에 실제로 나온 말만 골라 AI에게 함께 주어, 용어를 어색하게 풀거나 그대로 두는 일을 줄인다.
 * 채점 스크립트(eval/document-ai/run_eval.py)도 같은 파일과 같은 규칙을 쓴다.
 */
object EasyTerms {
    const val MAX_TERMS = 40

    /** 풀이를 그대로 끼워 넣으면 문장이 어색해지거나 병 이름이 사라지는 일이 있어(채점 결과) 덧붙여 쓰게 한다 */
    const val GUIDE = "위 풀이를 참고해서 이 말들을 쉬운 말로 바꿔 써. 괄호로 덧붙이지 말고 바꿔 쓰는 게 기본이야. 병 이름·검사 이름·약 이름·서류 이름만 원래 말을 남기고 괄호에 짧게 풀이를 붙여. 풀이를 넣어 문장이 길거나 어색해지면 문장을 새로 써. 풀이가 있어도 지킬 것이 먼저야."

    val terms: List<Pair<String, String>> by lazy {
        val stream = javaClass.getResourceAsStream("/document-ai/easy-terms.tsv") ?: return@lazy emptyList()
        stream.bufferedReader(Charsets.UTF_8).readLines()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .map { it.split('\t') }
            .filter { it.size >= 2 && it[0].isNotBlank() && it[1].isNotBlank() }
            .map { it[0].trim() to it[1].trim() }
            .distinctBy { it.first }
            .sortedByDescending { it.first.length }
    }

    /** 문서에 나온 말만, 긴 말부터. 2글자 말은 낱말 첫머리에서만 찾는다 (다른 낱말 속 우연한 일치 방지) */
    fun find(text: String, max: Int = MAX_TERMS): List<Pair<String, String>> =
        terms.filter { (term, _) -> occurs(text, term) }.take(max)

    /**
     * 비밀번호·인증번호를 넣거나 보내라는 글. 용어 풀이를 붙이면 의심 문자의 보낸 사람을 사실처럼 쓰는 일이 늘어(채점 결과) 이런 글엔 붙이지 않는다.
     * "비밀번호를 요구하지 않습니다" 같은 기관 안내문의 주의 문구는 해당하지 않는다.
     */
    private val MONEY_REQUEST = Regex("""(비밀번호|인증번호)[을를]?\s*(좀\s*)?(입력|보내|알려)""")

    /** 의심 문자엔 용어 풀이 대신 이 주의를 붙인다. 아무것도 안 붙이면 summary에 보낸 곳을 사실처럼 썼다(채점 결과) */
    const val SCAM_NOTE = "<주의>\n이 글은 비밀번호나 인증번호를 넣거나 보내라고 해. 지킬 것 6번대로 summary, first, points 모두에서 보낸 곳·보낸 사람을 사실로 쓰지 말고 \"○○라고 적힌 문자예요\"처럼 써. 문서에 링크 주소가 있으면 옮기지 말고 \"링크는 누르지 마세요\"라고 써.\n</주의>\n\n"

    /**
     * 의심 문자에 맨 먼저 보여 줄 말. AI에게 맡기면 "입력하면 입금된다"를 "입금하라고 한다"로 뒤집어 쓰거나 비밀번호 주의를 빠뜨려서(12/24 채점) 정해 둔 말을 쓴다.
     * run_eval.py의 SCAM_FIRST와 같게
     */
    val SCAM_FIRST = listOf(
        "사기 문자일 수 있어요. 적힌 대로 하지 마세요.",
        "비밀번호·인증번호·계좌번호·신분증 사진은 보내거나 넣지 마세요.",
        "돈을 보내기 전에 가족이나 보낸 기관에 전화로 꼭 확인하세요.",
    )

    /** 정해 둔 말과 겹치거나 거꾸로 옮기기 쉬운 AI 문장 */
    private val SCAM_TOPIC = Regex("입금|송금|보내|비밀번호|인증번호|계좌|신분증|확인하세요")

    /** 의심 문자면 정해 둔 말을 앞에 두고, AI 문장은 겹치지 않는 것만 남긴다. 아니면 그대로 */
    fun guardScam(source: String, first: List<String>, rest: List<String>): Pair<List<String>, List<String>> =
        if (isMoneyRequest(source)) SCAM_FIRST to (first + rest).filterNot { SCAM_TOPIC.containsMatchIn(it) } else first to rest

    fun isMoneyRequest(text: String): Boolean = MONEY_REQUEST.containsMatchIn(text)

    /** AI에게 문서와 함께 줄 글. 의심 문자로 보이면 주의만, 나온 말이 없으면 빈 글 */
    fun hint(text: String): String {
        if (isMoneyRequest(text)) return SCAM_NOTE
        val found = find(text)
        if (found.isEmpty()) return ""
        return found.joinToString("\n", prefix = "<용어 풀이>\n", postfix = "\n</용어 풀이>\n$GUIDE\n\n") { (t, e) -> "- $t: $e" }
    }

    private fun occurs(text: String, term: String): Boolean {
        if (term.length >= 3) return term in text
        var i = text.indexOf(term)
        while (i >= 0) {
            if (i == 0 || !text[i - 1].isLetterOrDigit()) return true
            i = text.indexOf(term, i + 1)
        }
        return false
    }
}
