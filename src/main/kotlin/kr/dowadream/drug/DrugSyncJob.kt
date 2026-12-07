package kr.dowadream.drug

import kr.dowadream.publicdata.HospitalSyncStore
import kr.dowadream.publicdata.PublicDataClient
import kr.dowadream.publicdata.PublicDataException
import org.slf4j.LoggerFactory
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import org.springframework.transaction.support.TransactionTemplate
import java.sql.Timestamp
import java.time.Duration
import java.time.Instant
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 식약처 의약품 제품 허가정보(공공데이터포털 15095677)를 통째로 받아 drug_product를 바꾼다.
 * - 매일 05:00(서울)에 보고, 마지막 성공이 7일 안이면 건너뜀 → 사실상 주 1회. 목록이 비어 있으면 서버가 켜질 때도 한 번 받는다.
 * - 받은 건수가 전체의 90%가 안 되면(중간에 끊김) 기존 목록을 그대로 둔다.
 * - 공공데이터포털에서 이 서비스를 '활용신청'해야 같은 PUBLIC_DATA_KEY로 받을 수 있다.
 */
@Component
class DrugSyncJob(
    private val client: PublicDataClient,
    private val jdbc: JdbcTemplate,
    private val tx: TransactionTemplate,
    private val catalog: DrugCatalog,
    private val runs: HospitalSyncStore,
) {
    private val log = LoggerFactory.getLogger(javaClass)
    private val running = AtomicBoolean(false)

    val isRunning: Boolean get() = running.get()

    @Scheduled(cron = "\${app.drug.sync-cron:0 0 5 * * *}", zone = "\${app.zone:Asia/Seoul}")
    fun scheduled() {
        val last = lastSuccessAt()
        if (last != null && Duration.between(last, Instant.now()) < Duration.ofDays(7).minusHours(1)) return
        run()
    }

    @EventListener(ApplicationReadyEvent::class)
    fun onStartup() {
        if (client.hasKey && catalog.productCount() == 0) Thread({ run() }, "drug-sync").start()
    }

    /** 백그라운드로 시작. 이미 돌고 있으면 false */
    fun startAsync(): Boolean {
        if (running.get()) return false
        Thread({ run() }, "drug-sync").start()
        return true
    }

    fun run() {
        if (!client.hasKey) {
            log.info("PUBLIC_DATA_KEY가 없어 약 목록 동기화를 건너뜁니다.")
            return
        }
        if (!running.compareAndSet(false, true)) return
        val started = Instant.now()
        try {
            val items = mutableListOf<Map<String, String>>()
            var total: Int
            var pageNo = 1
            while (true) {
                val page = client.get(LIST_PATH, mapOf("pageNo" to pageNo, "numOfRows" to PAGE_SIZE))
                total = page.totalCount
                items += page.items
                if (page.items.isEmpty() || items.size >= total) break
                pageNo++
            }
            val rows = items.mapNotNull { toEntry(it) }.distinctBy { it.itemSeq }
            if (rows.isEmpty() || rows.size < total * 0.9) {
                throw PublicDataException("받은 건수가 모자라 기존 목록을 둡니다 (${rows.size}/$total)")
            }
            replaceAll(rows, Instant.now())
            catalog.reload()
            runs.recordRun(SOURCE, started, updated = rows.size)
            log.info("식약처 약 목록 {}건 받음 (전체 {})", rows.size, total)
        } catch (e: Exception) {
            log.error("식약처 약 목록 동기화 실패: {}", e.message)
            runs.recordRun(SOURCE, started, error = e.message)
        } finally {
            running.set(false)
        }
    }

    private fun replaceAll(rows: List<Row>, now: Instant) {
        tx.executeWithoutResult {
            jdbc.update("DELETE FROM drug_product")
            jdbc.batchUpdate(
                "INSERT INTO drug_product (item_seq, item_name, entp_name, kind, ingredients, cancelled, synced_at) VALUES (?, ?, ?, ?, ?, ?, ?)",
                rows.map { arrayOf<Any?>(it.itemSeq, it.name, it.company, it.kind, it.ingredients, it.cancelled, Timestamp.from(now)) },
            )
        }
    }

    fun lastSuccessAt(): Instant? =
        jdbc.query("SELECT max(finished_at) FROM sync_run WHERE source = ? AND error IS NULL", { rs, _ -> rs.getTimestamp(1)?.toInstant() }, SOURCE)
            .firstOrNull()

    fun lastError(): String? =
        jdbc.query("SELECT error FROM sync_run WHERE source = ? ORDER BY id DESC LIMIT 1", { rs, _ -> rs.getString(1) }, SOURCE).firstOrNull()

    data class Row(val itemSeq: String, val name: String, val company: String?, val kind: String?, val ingredients: String?, val cancelled: Boolean)

    companion object {
        const val SOURCE = "MFDS_DRUG"
        const val LIST_PATH = "/1471000/DrugPrdtPrmsnInfoService08/getDrugPrdtPrmsnInq08"
        /** 한 번에 최대 500건 (1000은 resultCode 11 "numOfRows maximum is =[500]", 12/7 확인). 12/7 전체 42,686건 → 86번 호출 */
        private const val PAGE_SIZE = 500

        /**
         * 12/7 맥미니에서 확인한 응답 필드: ITEM_SEQ, ITEM_NAME, ENTP_NAME, SPCLTY_PBLC(전문의약품/일반의약품), ITEM_INGR_NAME(영어 성분명),
         * CANCEL_NAME(정상/취하/취소), CANCEL_DATE(YYYYMMDD) 등 21개. 혹시 바뀌어도 읽히게 소문자·낙타 표기도 본다
         */
        private fun Map<String, String>.field(vararg names: String): String? =
            names.firstNotNullOfOrNull { n -> (this[n] ?: this[n.lowercase()] ?: this[camel(n)])?.trim()?.ifEmpty { null } }

        private fun camel(n: String) = n.lowercase().split('_').mapIndexed { i, p -> if (i == 0) p else p.replaceFirstChar { it.uppercase() } }.joinToString("")

        internal fun toEntry(item: Map<String, String>): Row? {
            val seq = item.field("ITEM_SEQ") ?: return null
            val name = item.field("ITEM_NAME") ?: return null
            val cancelName = item.field("CANCEL_NAME")
            val cancelled = (cancelName != null && cancelName != "정상") || item.field("CANCEL_DATE") != null
            return Row(
                itemSeq = seq,
                name = name,
                company = item.field("ENTP_NAME"),
                kind = item.field("SPCLTY_PBLC", "ETC_OTC_CODE", "ETC_OTC_NAME"),
                ingredients = item.field("ITEM_INGR_NAME", "MAIN_ITEM_INGR"),
                cancelled = cancelled,
            )
        }
    }
}
