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
import java.time.Duration
import java.time.Instant
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 식약처 DUR 품목정보(공공데이터포털 15059486)에서 병용금기·효능군 중복을 받는다.
 * - 병용금기는 제품끼리 짝지은 약 79만 줄(500건씩 1,600번쯤, 1시간 넘게 걸림)이라, 받는 대로 성분 짝으로 줄이고 원본은 버린다(메모리·저장 공간 아끼기).
 * - 매일 05:30·10:30·14:30에 보고 마지막 성공이 7일 안이면 건너뜀. 자료가 없으면 서버가 켜질 때도 받는다. 오래 걸려서 따로 돌린다(다른 예약 작업을 막지 않게).
 * - 중간에 끊기면 옛 자료를 그대로 둔다.
 */
@Component
class DurSyncJob(
    private val client: PublicDataClient,
    private val jdbc: JdbcTemplate,
    private val tx: TransactionTemplate,
    private val runs: HospitalSyncStore,
) {
    private val log = LoggerFactory.getLogger(javaClass)
    private val running = AtomicBoolean(false)

    @Volatile
    private var current: DurIndex = DurIndex.EMPTY

    val index: DurIndex get() = current
    val isRunning: Boolean get() = running.get()

    @EventListener(ApplicationReadyEvent::class)
    fun onStartup() {
        reload()
        startIfStale()
    }

    @Scheduled(cron = "\${app.drug.dur-sync-cron:0 30 5,10,14 * * *}", zone = "\${app.zone:Asia/Seoul}")
    fun startIfStale() {
        if (!client.hasKey) return
        val stale = SOURCES.filter { s -> runs.lastSuccessAt(s)?.let { Duration.between(it, Instant.now()) >= Duration.ofDays(7).minusHours(1) } ?: true }
        if (stale.isEmpty() || !running.compareAndSet(false, true)) return
        Thread({
            try {
                stale.forEach { sync(it) }
            } finally {
                running.set(false)
            }
        }, "dur-sync").start()
    }

    private fun sync(source: String) {
        val started = Instant.now()
        try {
            val ingredients = jdbc.query("SELECT item_seq, ingredients FROM drug_product") { rs, _ -> rs.getString(1) to rs.getString(2) }.toMap()
            if (ingredients.isEmpty()) throw PublicDataException("약 목록을 아직 받지 못해 복합제를 가릴 수 없음")
            val data = DurData(ingredients)
            var received = 0
            var pageNo = 1
            while (true) {
                val page = client.get(PATHS.getValue(source), mapOf("pageNo" to pageNo, "numOfRows" to PAGE_SIZE))
                if (source == TABOO) page.items.forEach(data::addTaboo) else page.items.forEach(data::addEffect)
                received += page.items.size
                if (pageNo == 1 && data.ingredients.isEmpty()) {
                    throw PublicDataException("응답에서 성분을 찾지 못함 (받은 필드: ${page.items.firstOrNull()?.keys})")
                }
                if (page.items.isEmpty() || received >= page.totalCount) {
                    if (received < page.totalCount * 0.99) throw PublicDataException("받은 건수가 모자라 기존 자료를 둡니다 ($received/${page.totalCount})")
                    break
                }
                pageNo++
                Thread.sleep(PAUSE_MS)
            }
            replace(source, data)
            reload()
            runs.recordRun(source, started, updated = received)
            log.info("식약처 DUR {} {}건 받음 (성분 {}개, 짝 {}개)", source, received, data.ingredients.size, data.pairs.size)
        } catch (e: Exception) {
            log.error("식약처 DUR {} 받기 실패: {}", source, e.message)
            runs.recordRun(source, started, error = e.message)
        }
    }

    private fun replace(source: String, data: DurData) = tx.executeWithoutResult {
        jdbc.update("DELETE FROM dur_ingredient WHERE source = ?", source)
        jdbc.batchUpdate(
            "INSERT INTO dur_ingredient (source, code, name, effect) VALUES (?, ?, ?, ?)",
            data.ingredients.values.map { arrayOf<Any?>(source, it.code, it.name, it.effect) },
        )
        jdbc.update("DELETE FROM dur_item WHERE source = ?", source)
        jdbc.batchUpdate("INSERT INTO dur_item (source, item_seq, code) VALUES (?, ?, ?)", data.items.map { arrayOf<Any?>(source, it.first, it.second) })
        if (source == TABOO) {
            jdbc.update("DELETE FROM dur_taboo")
            jdbc.batchUpdate("INSERT INTO dur_taboo (code_a, code_b, reason) VALUES (?, ?, ?)", data.pairs.map { (k, reason) -> arrayOf<Any?>(k.first, k.second, reason) })
        }
    }

    fun reload() {
        fun ingredients(source: String) =
            jdbc.query("SELECT code, name, effect FROM dur_ingredient WHERE source = ?", { rs, _ -> DurIngredient(rs.getString(1), rs.getString(2), rs.getString(3)) }, source)
        current = DurIndex(
            taboo = jdbc.query("SELECT code_a, code_b, reason FROM dur_taboo") { rs, _ -> DurPair(rs.getString(1), rs.getString(2), rs.getString(3)) },
            tabooIngredients = ingredients(TABOO),
            effectIngredients = ingredients(EFFECT),
            products = jdbc.query("SELECT DISTINCT p.item_name, d.code FROM dur_item d JOIN drug_product p ON p.item_seq = d.item_seq") { rs, _ -> rs.getString(1) to rs.getString(2) },
        )
    }

    companion object {
        const val TABOO = "DUR_TABOO"
        const val EFFECT = "DUR_EFFECT"
        /** 건수가 적은 효능군 중복 먼저 */
        private val SOURCES = listOf(EFFECT, TABOO)
        private const val BASE = "/1471000/DURPrdlstInfoService03"
        private val PATHS = mapOf(TABOO to "$BASE/getUsjntTabooInfoList03", EFFECT to "$BASE/getEfcyDplctInfoList03")
        private const val PAGE_SIZE = 500
        private const val PAUSE_MS = 300L
    }
}

/** 받은 줄을 성분 단위로 모음. 복합제는 성분 구성마다 따로 ([DurCode]) */
internal class DurData(private val ingredientsByItem: Map<String, String?> = emptyMap()) {
    val ingredients = HashMap<String, DurIngredient>()
    val items = HashSet<Pair<String, String>>()
    val pairs = HashMap<Pair<String, String>, String?>()

    private fun Map<String, String>.text(key: String) = this[key]?.trim()?.ifEmpty { null }

    private fun Map<String, String>.code(codeKey: String, itemKey: String) = text(codeKey)?.let { DurCode.of(it, ingredientsByItem[text(itemKey)]) }

    fun addTaboo(row: Map<String, String>) {
        val a = row.code("INGR_CODE", "ITEM_SEQ") ?: return
        val b = row.code("MIXTURE_INGR_CODE", "MIXTURE_ITEM_SEQ") ?: return
        val nameA = row.text("INGR_KOR_NAME") ?: return
        val nameB = row.text("MIXTURE_INGR_KOR_NAME") ?: return
        ingredients.putIfAbsent(a, DurIngredient(a, nameA))
        ingredients.putIfAbsent(b, DurIngredient(b, nameB))
        row.text("ITEM_SEQ")?.let { items += it to a }
        row.text("MIXTURE_ITEM_SEQ")?.let { items += it to b }
        val key = if (a < b) a to b else b to a
        pairs[key] = pairs[key] ?: row.text("PROHBT_CONTENT")
    }

    fun addEffect(row: Map<String, String>) {
        val code = row.code("INGR_CODE", "ITEM_SEQ") ?: return
        val name = row.text("INGR_NAME") ?: row.text("INGR_KOR_NAME") ?: return
        val effect = row.text("EFFECT_NAME") ?: return
        ingredients.putIfAbsent(code, DurIngredient(code, name, effect))
        row.text("ITEM_SEQ")?.let { items += it to code }
    }
}
