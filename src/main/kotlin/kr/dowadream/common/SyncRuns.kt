package kr.dowadream.common

import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Repository
import tools.jackson.databind.ObjectMapper
import java.sql.Timestamp
import java.time.Instant

/** 공공데이터를 언제 받았고 성공했는지 기록(sync_run). source는 자료 이름(HIRA_BASIS, NMC, MFDS_DRUG 등) */
@Repository
class SyncRuns(private val jdbc: JdbcTemplate, private val objectMapper: ObjectMapper) {
    fun lastSuccessAt(source: String): Instant? =
        jdbc.query("SELECT max(finished_at) FROM sync_run WHERE source = ? AND error IS NULL", { rs, _ -> rs.getTimestamp(1)?.toInstant() }, source).firstOrNull()

    /** 마지막 시도의 오류. 마지막이 성공이면 null */
    fun lastError(source: String): String? =
        jdbc.query("SELECT error FROM sync_run WHERE source = ? ORDER BY id DESC LIMIT 1", { rs, _ -> rs.getString(1) }, source).firstOrNull()

    fun recordRun(
        source: String,
        startedAt: Instant,
        inserted: Int? = null,
        updated: Int? = null,
        deactivated: Int? = null,
        failed: Int? = null,
        unmatched: List<String>? = null,
        error: String? = null,
    ) {
        jdbc.update(
            """INSERT INTO sync_run (source, started_at, finished_at, inserted, updated, deactivated, failed, unmatched, error)
               VALUES (?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?)""",
            source, Timestamp.from(startedAt), Timestamp.from(Instant.now()),
            inserted, updated, deactivated, failed, unmatched?.let { objectMapper.writeValueAsString(it) }, error,
        )
    }
}
