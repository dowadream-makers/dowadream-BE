package kr.dowadream.document

import io.swagger.v3.oas.annotations.media.Schema
import org.slf4j.LoggerFactory
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Component
import org.springframework.web.server.ResponseStatusException
import java.sql.Timestamp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Schema(description = "문서 쉽게 보기 하루 사용량")
data class DocumentDayStat(
    @field:Schema(description = "날짜 (한국 시간)", example = "2026-12-08")
    val date: LocalDate,
    @field:Schema(description = "글자 풀이 횟수", example = "4")
    val text: Int,
    @field:Schema(description = "사진 풀이 횟수", example = "9")
    val image: Int,
    @field:Schema(description = "실패 횟수", example = "1")
    val failed: Int,
    @field:Schema(description = "성공한 풀이의 평균 걸린 시간(초)", nullable = true, example = "18.5")
    val avgSeconds: Double?,
)

@Schema(description = "문서 쉽게 보기 사용 현황 (운영자)")
data class DocumentStats(
    @field:Schema(description = "지금 맥미니 AI가 켜져 있는지")
    val aiAvailable: Boolean,
    @field:Schema(description = "회원 한 명이 1시간에 쓸 수 있는 횟수", example = "10")
    val limitPerHour: Int,
    @field:Schema(description = "최근 14일 동안 쓴 회원 수", example = "7")
    val members14d: Int,
    @field:Schema(description = "최근 14일, 오늘부터 거꾸로")
    val days: List<DocumentDayStat>,
)

/**
 * 문서 쉽게 보기 사용 기록 (12/7 회의: 운영자 페이지에서 문서 요약도 관리).
 * 문서 내용·사진은 남기지 않고 종류·성공 여부·걸린 시간만 남긴다. 기록이 실패해도 풀이는 그대로 돌려준다.
 */
@Component
class DocumentLog(
    private val jdbc: JdbcTemplate,
    private val explainer: DocumentExplainer,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    /** 풀이 하나를 실행하고 기록. 실패(ResponseStatusException 등)는 그대로 던진다 */
    fun <T> record(memberId: Long, kind: String, action: () -> T): T {
        val start = System.nanoTime()
        try {
            return action().also { save(memberId, kind, true, null, start) }
        } catch (e: ResponseStatusException) {
            save(memberId, kind, false, e.statusCode.value(), start)
            throw e
        } catch (e: RuntimeException) {
            save(memberId, kind, false, 500, start)
            throw e
        }
    }

    private fun save(memberId: Long, kind: String, ok: Boolean, status: Int?, startNanos: Long) {
        val millis = ((System.nanoTime() - startNanos) / 1_000_000).toInt()
        runCatching {
            jdbc.update("INSERT INTO document_log (member_id, kind, ok, status, millis) VALUES (?, ?, ?, ?, ?)", memberId, kind, ok, status, millis)
        }.onFailure { log.warn("문서 사용 기록을 남기지 못했어요: {}", it.message) }
    }

    fun stats(): DocumentStats {
        val today = LocalDate.now(KST)
        val from = today.minusDays(DAYS - 1).atStartOfDay(KST).toInstant()
        val rows = jdbc.query(
            "SELECT member_id, kind, ok, millis, created_at FROM document_log WHERE created_at >= ?",
            { rs, _ -> Row(rs.getLong("member_id"), rs.getString("kind"), rs.getBoolean("ok"), rs.getInt("millis"), rs.getTimestamp("created_at").toInstant()) },
            Timestamp.from(from),
        )
        val byDay = rows.groupBy { it.at.atZone(KST).toLocalDate() }
        val days = (0 until DAYS).map { today.minusDays(it) }.map { d ->
            val list = byDay[d].orEmpty()
            val ok = list.filter { it.ok }
            DocumentDayStat(
                date = d,
                text = list.count { it.kind == TEXT },
                image = list.count { it.kind == IMAGE },
                failed = list.count { !it.ok },
                avgSeconds = if (ok.isEmpty()) null else Math.round(ok.map { it.millis }.average() / 100.0) / 10.0,
            )
        }
        return DocumentStats(explainer.available, DocumentUsage.LIMIT, rows.map { it.memberId }.toSet().size, days)
    }

    private data class Row(val memberId: Long, val kind: String, val ok: Boolean, val millis: Int, val at: Instant)

    companion object {
        const val TEXT = "TEXT"
        const val IMAGE = "IMAGE"
        private const val DAYS = 14L
        private val KST: ZoneId = ZoneId.of("Asia/Seoul")
    }
}

