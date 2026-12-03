package kr.dowadream.device

import io.swagger.v3.oas.annotations.media.Schema
import com.fasterxml.jackson.annotation.JsonProperty
import jakarta.validation.constraints.PositiveOrZero
import java.time.OffsetDateTime

/** 장치가 보내는 JSON (계획서 6-1). 필드 이름은 장치 쪽에 맞춰 snake_case */
@Schema(description = "장치 1분 집계 보고 (필드 이름은 snake_case)")
data class DeviceReportRequest(
    @field:Schema(description = "집계한 시각 (시간대 포함 ISO 8601)", example = "2026-12-07T10:31:00+09:00", requiredMode = Schema.RequiredMode.REQUIRED)
    @JsonProperty("measured_at") @field:JsonProperty("measured_at") val measuredAt: OffsetDateTime,
    @field:Schema(description = "보고 순간 대기 구역 안 인원", example = "4", minimum = "0", requiredMode = Schema.RequiredMode.REQUIRED)
    @field:PositiveOrZero @JsonProperty("people_now") @field:JsonProperty("people_now") val peopleNow: Int,
    @field:Schema(description = "지난 1분 평균 인원. 서버는 최근 3분 평균 × 보정계수로 대기 인원을 정함", example = "3.6", minimum = "0", requiredMode = Schema.RequiredMode.REQUIRED)
    @field:PositiveOrZero @JsonProperty("people_avg") @field:JsonProperty("people_avg") val peopleAvg: Double,
    @field:Schema(description = "지난 1분 최대 인원", example = "5", minimum = "0", requiredMode = Schema.RequiredMode.REQUIRED)
    @field:PositiveOrZero @JsonProperty("people_max") @field:JsonProperty("people_max") val peopleMax: Int,
    @field:Schema(description = "30초 이상 머문 사람 수 (지나가는 사람 제외)", example = "4", minimum = "0", requiredMode = Schema.RequiredMode.REQUIRED)
    @field:PositiveOrZero @JsonProperty("dwell_over_30s") @field:JsonProperty("dwell_over_30s") val dwellOver30s: Int,
    @field:Schema(description = "Wi-Fi 신호 세기(dBm), 선택", example = "-58", nullable = true)
    val rssi: Int? = null,
    @field:Schema(description = "펌웨어 버전, 선택", example = "0.3.1", nullable = true)
    val fw: String? = null,
    @field:Schema(description = "보고 일련번호, 선택", example = "812", nullable = true)
    val seq: Long? = null,
)

@Schema(description = "장치 보고 응답")
data class DeviceReportResponse(
    @field:Schema(description = "저장 성공", example = "true")
    val ok: Boolean,
    @field:Schema(description = "true면 장치가 시연 모드(1초마다 좌표 전송)로 바뀜. 지금은 항상 false", example = "false")
    @JsonProperty("demo_mode") @field:JsonProperty("demo_mode") val demoMode: Boolean,
)
