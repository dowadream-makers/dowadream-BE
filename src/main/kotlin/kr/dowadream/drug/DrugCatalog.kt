package kr.dowadream.drug

import org.slf4j.LoggerFactory
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Component

/** 문서에서 뽑은 약 이름을 목록과 맞춘 결과 */
data class DrugReport(val checks: List<DrugCheck>) {
    val needsCare: List<DrugCheck> get() = checks.filter { it.status != DrugStatus.CONFIRMED }
}

/**
 * 맥미니 DB(drug_product)의 식약처 허가 목록을 메모리 색인으로 들고 있다. 약 이름은 밖으로 보내지 않고 여기서만 맞춰 본다.
 * 서버가 켜질 때와 동기화가 끝날 때 다시 읽는다.
 */
@Component
class DrugCatalog(private val jdbc: JdbcTemplate) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Volatile
    private var current: DrugIndex = DrugIndex.EMPTY

    val index: DrugIndex get() = current

    @EventListener(ApplicationReadyEvent::class)
    fun reload() {
        val entries = jdbc.query("SELECT item_name, cancelled, ingredients FROM drug_product") { rs, _ ->
            DrugEntry(rs.getString(1), rs.getBoolean(2), rs.getString(3))
        }
        current = DrugIndex(entries)
        log.info("약 이름 목록 {}개 제품, 열쇠 {}개를 읽음", entries.size, index.size)
    }

    fun productCount(): Int = jdbc.queryForObject("SELECT count(*) FROM drug_product", Int::class.java) ?: 0

    /** 문서 글에서 약 이름을 뽑아 목록과 맞춘다. 목록이 비어 있으면 빈 결과 */
    fun check(text: String): DrugReport = check(text, index)

    companion object {
        fun check(text: String, index: DrugIndex): DrugReport {
            if (index.isEmpty) return DrugReport(emptyList())
            val mentions = DrugNames.extract(text, known = index::contains)
            return DrugReport(mentions.map { index.check(it) })
        }

        /**
         * AI 답에 나온 약 이름 중 원문에 없던 것 (AI가 보탠 약). 목록 없이도 동작한다.
         * 원문 열쇠와 같거나, 띄어쓰기를 뺀 원문 안에 그 이름이 그대로 있으면 원문에 있던 것으로 본다.
         */
        fun unverified(source: String, outputs: List<String>, index: DrugIndex): List<String> {
            val context = DrugNames.hasDrugContext(source)
            val sourceKeys = DrugNames.extract(source, context, index::contains).map { it.key }.toSet()
            val flatSource = source.filterNot { it.isWhitespace() }
            return outputs.asSequence()
                .flatMap { DrugNames.extract(it, context, index::contains) }
                .filter { it.key !in sourceKeys && it.key !in flatSource && it.name.filterNot { c -> c.isWhitespace() } !in flatSource }
                .map { it.name }
                .distinct()
                .toList()
        }

        /** <약 확인> 뒤에 붙이는 지시. resources/document-ai/drug-guide.txt (채점 스크립트 run_drug_eval.py와 같이 씀) */
        val GUIDE: String by lazy {
            DrugCatalog::class.java.getResourceAsStream("/document-ai/drug-guide.txt")!!.bufferedReader(Charsets.UTF_8).readText().trim()
        }

        /** AI에게 문서와 함께 줄 약 확인 결과. 약이 없거나 모두 목록에 있으면 빈 글 (멀쩡한 문서의 지시문은 그대로 둠) */
        fun hint(report: DrugReport): String {
            if (report.needsCare.isEmpty()) return ""
            val lines = report.checks.joinToString("\n") { c ->
                "- ${c.name}: " + when (c.status) {
                    DrugStatus.CONFIRMED -> "식약처 의약품 목록에 있음"
                    DrugStatus.CANCELLED -> "식약처 목록에 있지만 허가가 취소된 약"
                    DrugStatus.SIMILAR -> "목록에 같은 이름이 없음. 글자가 잘못 읽혔을 수 있음"
                    DrugStatus.NOT_FOUND -> "식약처 의약품 목록에서 찾지 못함"
                }
            }
            return "<약 확인>\n$lines\n</약 확인>\n$GUIDE\n\n"
        }
    }
}
