package kr.dowadream.document

/**
 * 어려운 말 → 쉬운 말 사전 (resources/document-ai/easy-terms.tsv).
 * 문서에 실제로 나온 말만 골라 AI에게 함께 주어, 용어를 어색하게 풀거나 그대로 두는 일을 줄인다.
 * 채점 스크립트(eval/document-ai/run_eval.py)도 같은 파일과 같은 규칙을 쓴다.
 */
object EasyTerms {
    const val MAX_TERMS = 40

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

    /** AI에게 문서와 함께 줄 글. 나온 말이 없으면 빈 글 */
    fun hint(text: String): String {
        val found = find(text)
        if (found.isEmpty()) return ""
        return found.joinToString("\n", prefix = "<용어 풀이>\n", postfix = "\n</용어 풀이>\n문서에 위 말이 나오면 이 풀이처럼 쉬운 말로 바꿔 써.\n\n") { (t, e) -> "- $t: $e" }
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
