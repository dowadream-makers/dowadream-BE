package kr.dowadream.publicdata

import kr.dowadream.common.SyncRuns
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 노원구 병원 공공데이터 동기화 (docs/backend-roadmap.md 1-3). 매일 04:00(서울)에 받고, 못 받은 자료만 23시까지 매시간 다시 시도한다(심평원 서버가 자주 느리거나 끊김).
 * 1) ① 심평원 병원정보: 노원구 전체 → hospital
 * 2) ② 심평원 상세정보: 병원마다 진료과목·과목별 전문의 수 → hospital_department (오늘 받은 병원은 건너뜀)
 * 3) ③ 국립중앙의료원: 노원구 목록 → ①과 짝지어 hospital_hours
 * 키(PUBLIC_DATA_KEY)가 없으면 건너뛴다.
 */
@Component
class HospitalSyncJob(
    private val client: PublicDataClient,
    private val store: HospitalSyncStore,
    private val runs: SyncRuns,
    @Value("\${app.public-data.region.sido-name:서울특별시}") private val sidoName: String,
    @Value("\${app.public-data.region.sggu-name:노원구}") private val sgguName: String,
    @Value("\${app.public-data.region.sido-cd:110000}") private val sidoCd: String,
    @Value("\${app.public-data.region.sggu-cd:110022}") private val sgguCd: String,
    @Value("\${app.public-data.sync-on-startup:false}") private val syncOnStartup: Boolean,
    @Value("\${app.zone:Asia/Seoul}") private val zone: ZoneId,
) {
    private val log = LoggerFactory.getLogger(javaClass)
    private val running = AtomicBoolean(false)

    /** 진료과목까지 받으면 몇 시간 걸릴 때가 있어 다른 예약 작업을 막지 않게 따로 돌린다 */
    @Scheduled(cron = "\${app.public-data.sync-cron:0 0 4-23 * * *}", zone = "\${app.zone:Asia/Seoul}")
    fun scheduled() {
        Thread({ run() }, "public-data-sync").start()
    }

    @EventListener(ApplicationReadyEvent::class)
    fun onStartup() {
        if (syncOnStartup) Thread({ run() }, "public-data-sync").start()
    }

    fun run() {
        if (!client.hasKey) {
            log.info("PUBLIC_DATA_KEY가 없어 공공데이터 동기화를 건너뜁니다.")
            return
        }
        if (!running.compareAndSet(false, true)) {
            log.info("공공데이터 동기화가 이미 실행 중입니다.")
            return
        }
        try {
            val basisReady = doneToday("HIRA_BASIS") || syncBasis()
            if (!doneToday("NMC")) syncHours()
            if (basisReady) syncDepartments() // 병원마다 한 번씩 불러 몇 시간 걸릴 수 있어 마지막에
        } finally {
            running.set(false)
        }
    }

    private fun todayStart(): Instant = LocalDate.now(zone).atStartOfDay(zone).toInstant()

    private fun doneToday(source: String): Boolean = runs.lastSuccessAt(source)?.let { !it.isBefore(todayStart()) } ?: false

    private fun syncBasis(): Boolean {
        val started = Instant.now()
        return try {
            // 심평원 서버가 자주 느리거나 끊겨서 한 번에 다 받는다 (노원구 766건, 12/24 확인)
            val page = client.get(BASIS_PATH, mapOf("sidoCd" to sidoCd, "sgguCd" to sgguCd, "pageNo" to 1, "numOfRows" to 1000))
            val items = page.items
            // 덜 받은 목록으로 바꾸면 빠진 병원이 폐업한 것처럼 숨겨진다
            if (items.isEmpty() || items.size < page.totalCount || items.any { it["sgguCdNm"] != sgguName }) {
                throw PublicDataException("$sgguName 병원 목록이 온전하지 않아 기존 목록을 둡니다 (${items.size}/${page.totalCount}건)")
            }
            val r = store.upsertBasis(items, sgguCd, Instant.now())
            runs.recordRun("HIRA_BASIS", started, r.inserted, r.updated, r.deactivated, 0)
            log.info("심평원 병원정보 {}({}): {}건, 추가 {} 변경 {} 비활성 {}", sgguName, sgguCd, items.size, r.inserted, r.updated, r.deactivated)
            true
        } catch (e: Exception) {
            log.error("심평원 병원정보 동기화 실패", e)
            runs.recordRun("HIRA_BASIS", started, error = e.message)
            false
        }
    }

    private fun syncDepartments() {
        val started = Instant.now()
        val needing = store.needingDepartments(todayStart())
        if (needing.isEmpty()) return
        var done = 0
        var failed = 0
        var failedInRow = 0
        for (h in needing) {
            if (failedInRow == MAX_FAILED_IN_ROW) break // 심평원 서버가 멈춘 때. 남은 병원은 다음 시간에 이어서 받는다
            try {
                val items = client.getAll(DEPT_PATH, mapOf("ykiho" to h.ykiho!!))
                val departments = items.mapNotNull { item ->
                    val code = item["dgsbjtCd"]?.ifBlank { null } ?: return@mapNotNull null
                    DepartmentItem(code, item["dgsbjtCdNm"] ?: code, item["dgsbjtPrSdrCnt"]?.toIntOrNull())
                }
                store.replaceDepartments(h.id!!, departments, Instant.now())
                done++
                failedInRow = 0
            } catch (e: Exception) {
                failed++
                failedInRow++
                log.warn("진료과목 동기화 실패 {}: {}", h.name, e.message)
            }
        }
        runs.recordRun("HIRA_DETAIL", started, updated = done, failed = failed)
        log.info("심평원 진료과목: 성공 {} 실패 {}", done, failed)
    }

    private fun syncHours() {
        val started = Instant.now()
        try {
            val items = client.getAll(NMC_PATH, mapOf("Q0" to sidoName, "Q1" to sgguName))
            val others = items.map {
                HospitalMatcher.Candidate(-1, it["dutyName"].orEmpty(), it["dutyTel1"], it["wgs84Lat"]?.toDoubleOrNull(), it["wgs84Lon"]?.toDoubleOrNull())
            }
            val (matched, unmatched) = HospitalMatcher.match(store.matchCandidates(), others)
            matched.forEach { (hospitalId, index) ->
                store.replaceHours(hospitalId, items[index]["hpid"], parseHours(items[index]))
            }
            val unmatchedNames = unmatched.map { items[it]["dutyName"].orEmpty() }
            runs.recordRun("NMC", started, updated = matched.size, failed = unmatched.size, unmatched = unmatchedNames)
            log.info("국립중앙의료원 진료시간: {}건 중 짝 {} / 못 찾음 {}", items.size, matched.size, unmatched.size)
        } catch (e: Exception) {
            log.error("국립중앙의료원 진료시간 동기화 실패", e)
            runs.recordRun("NMC", started, error = e.message)
        }
    }

    companion object {
        private const val MAX_FAILED_IN_ROW = 5
        const val BASIS_PATH = "/B551182/hospInfoServicev2/getHospBasisList"
        const val DEPT_PATH = "/B551182/MadmDtlInfoService2.8/getDgsbjtInfo2.8"
        const val NMC_PATH = "/B552657/HsptlAsembySearchService/getHsptlMdcncListInfoInqire"

        /** dutyTime{1..8}s/c ("0830"/"1830") → 요일 → ("08:30", "18:30"). 2400 넘는 종료는 24:00으로 둔다. */
        fun parseHours(item: Map<String, String>): Map<Int, Pair<String, String>> =
            (1..8).mapNotNull { day ->
                val open = toTime(item["dutyTime${day}s"]) ?: return@mapNotNull null
                val close = toTime(item["dutyTime${day}c"]) ?: return@mapNotNull null
                day to (open to close)
            }.toMap()

        private fun toTime(hhmm: String?): String? {
            val v = hhmm?.trim()?.toIntOrNull() ?: return null
            if (hhmm.trim().length != 4) return null
            val clamped = v.coerceAtMost(2400)
            val h = clamped / 100
            val m = clamped % 100
            if (m >= 60) return null
            return "%02d:%02d".format(h, m)
        }
    }
}
