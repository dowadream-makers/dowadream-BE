package kr.dowadream.document

/** 문서 종류 하나. guide는 AI에게 무엇을 먼저 쓸지 알려 주는 말 */
data class DocumentKind(val code: String, val name: String, val words: List<String>, val guide: String)

/**
 * 약 안내·병원 검사·고지서·관공서 문서를 낱말로 가려, 종류마다 중요한 것부터 쓰게 한다 (12/18 자문).
 * AI가 아니라 서버 규칙이 고른다. 채점(eval/document-ai/run_eval.py)도 같은 파일(resources/document-ai/kinds.tsv)과 같은 규칙을 쓴다.
 */
object DocumentKinds {
    /** 이 점수 미만이면 종류를 정하지 않음 (낱말 하나로 엉뚱하게 고르지 않게) */
    private const val MIN_SCORE = 2

    val all: List<DocumentKind> by lazy {
        javaClass.getResourceAsStream("/document-ai/kinds.tsv")!!.bufferedReader(Charsets.UTF_8).readLines()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .map { it.split('\t') }
            .map { (code, name, words, guide) -> DocumentKind(code, name, words.split(','), guide) }
    }

    /** 나온 말 수로 고름. 첫 줄(제목)에 나온 말은 3점, 다른 곳은 1점. 의심 문자는 보낸 곳을 믿을 수 없어 고르지 않음 */
    fun of(text: String): DocumentKind? {
        if (EasyTerms.isMoneyRequest(text)) return null
        val title = text.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
        fun score(k: DocumentKind) = k.words.sumOf { w -> (if (w in title) 3 else if (w in text) 1 else 0).toInt() }
        return all.maxByOrNull(::score)?.takeIf { score(it) >= MIN_SCORE }
    }

    /** AI에게 문서와 함께 줄 글 */
    fun hint(kind: DocumentKind?): String =
        if (kind == null) "" else "<문서 종류>\n${kind.name}로 보여. ${kind.guide}\n</문서 종류>\n\n"
}
