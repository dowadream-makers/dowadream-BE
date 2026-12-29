package kr.dowadream.waiting

import io.swagger.v3.oas.annotations.media.Schema
import java.time.Duration
import java.time.Instant
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/** 혼잡 단계: 여유 0–2 / 보통 3–5 / 혼잡 6–9 / 포화 10+ (시안 기준, 팀 확정 전) */
@Schema(description = "혼잡도. RELAXED 여유 0–2명 / NORMAL 보통 3–5명 / BUSY 혼잡 6–9명 / FULL 포화 10명 이상")
enum class CrowdLevel { RELAXED, NORMAL, BUSY, FULL }

@Schema(description = "대기 정보 출처. ADMIN 접수 직원 입력 / SENSOR 대기실 레이더 장치 / HOSPITAL 병원이 잠깐 직접 정한 예상 시간(병원 안내)")
enum class WaitingSource { ADMIN, SENSOR, HOSPITAL }

@Schema(description = "지금 대기 현황")
data class WaitingInfo(
    @field:Schema(description = "대기 인원. 병원 안내(HOSPITAL)만 있고 인원 정보가 없으면 null", nullable = true, example = "4")
    val people: Int?,
    @field:Schema(description = "예상 대기 분 (5분 단위로 올림, 병원 안내면 병원이 정한 분)", example = "15")
    val minutes: Int,
    @field:Schema(description = "혼잡도")
    val level: CrowdLevel,
    @field:Schema(description = "대기 인원 출처")
    val source: WaitingSource,
    /** 이 값을 마지막으로 확인한 시각 ("3분 전 확인") */
    @field:Schema(description = "이 값을 마지막으로 확인한 시각 (\"3분 전 확인\")", example = "2026-11-23T11:42:24.847Z")
    val updatedAt: Instant,
)

/**
 * 대기 인원·예상 시간 계산 (계획서 5장). DB 없이 테스트할 수 있게 순수 함수로만 둔다.
 */
object WaitingCalculator {
    val ADMIN_FRESH: Duration = Duration.ofMinutes(30)
    val SENSOR_FRESH: Duration = Duration.ofMinutes(3)

    /**
     * 1) 관리자 입력이 30분 이내면 그 값, 2) 아니면 센서 값이 3분 이내면 그 값, 3) 둘 다 없으면 null("정보 없음").
     * 병원이 잠깐 정한 예상 분(overrideUntil 전까지)이 있으면 분·출처는 그 값으로 바꾸고, 인원은 위 규칙대로(없으면 null).
     * TODO: 진료시간(hospital_hours) 동기화가 생기면 "진료 시간이 아니에요" 판단을 추가한다.
     */
    fun calculate(
        adminWaiting: Int?,
        adminUpdatedAt: Instant?,
        sensorWaiting: Int?,
        sensorUpdatedAt: Instant?,
        avgConsultMin: Double,
        doctorCount: Int?,
        now: Instant,
        overrideMinutes: Int? = null,
        overrideUntil: Instant? = null,
        overrideSetAt: Instant? = null,
    ): WaitingInfo? {
        val counted = when {
            isFresh(adminWaiting, adminUpdatedAt, ADMIN_FRESH, now) -> Triple(adminWaiting!!, WaitingSource.ADMIN, adminUpdatedAt!!)
            isFresh(sensorWaiting, sensorUpdatedAt, SENSOR_FRESH, now) -> Triple(sensorWaiting!!, WaitingSource.SENSOR, sensorUpdatedAt!!)
            else -> null
        }
        if (overrideMinutes != null && overrideUntil != null && overrideUntil.isAfter(now)) {
            val people = counted?.first
            return WaitingInfo(
                people, overrideMinutes, people?.let(::levelOf) ?: levelOfMinutes(overrideMinutes), WaitingSource.HOSPITAL,
                overrideSetAt ?: counted?.third ?: now,
            )
        }
        val (people, source, updatedAt) = counted ?: return null
        return WaitingInfo(people, estimateMinutes(people, avgConsultMin, doctorCount), levelOf(people), source, updatedAt)
    }

    /** DB에 저장된 '지금' 상태로 계산. 상태가 아직 없으면(null) "정보 없음" */
    fun calculate(status: WaitingStatus?, avgConsultMin: Double, doctorCount: Int?, now: Instant): WaitingInfo? = status?.let {
        calculate(
            it.adminWaiting, it.adminUpdatedAt, it.sensorWaiting, it.sensorUpdatedAt, avgConsultMin, doctorCount, now,
            it.overrideMinutes, it.overrideUntil, it.overrideSetAt,
        )
    }

    /** 인원 없이 분만 있을 때의 혼잡 단계: 10분까지 여유, 25분까지 보통, 45분까지 혼잡, 그 위 포화 */
    fun levelOfMinutes(minutes: Int): CrowdLevel = when {
        minutes <= 10 -> CrowdLevel.RELAXED
        minutes <= 25 -> CrowdLevel.NORMAL
        minutes <= 45 -> CrowdLevel.BUSY
        else -> CrowdLevel.FULL
    }

    /** 센서의 최근 평균 인원 × 보정계수(보호자 동반 보정)를 반올림 */
    fun sensorPeople(recentAvg: Double, waitingFactor: Double): Int = (recentAvg * waitingFactor).roundToInt()

    /** 예상 분 = ceil(대기 인원 × 평균 진료시간 ÷ max(의사 수, 1) ÷ 5) × 5 */
    fun estimateMinutes(people: Int, avgConsultMin: Double, doctorCount: Int?): Int {
        val doctors = max(doctorCount ?: 1, 1)
        return ceil(people * avgConsultMin / doctors / 5).toInt() * 5
    }

    fun levelOf(people: Int): CrowdLevel = when {
        people <= 2 -> CrowdLevel.RELAXED
        people <= 5 -> CrowdLevel.NORMAL
        people <= 9 -> CrowdLevel.BUSY
        else -> CrowdLevel.FULL
    }

    private fun isFresh(value: Int?, updatedAt: Instant?, limit: Duration, now: Instant): Boolean =
        value != null && updatedAt != null && Duration.between(updatedAt, now) <= limit
}
