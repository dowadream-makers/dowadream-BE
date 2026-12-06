package kr.dowadream.device

import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.PositiveOrZero
import java.time.Instant
import java.time.OffsetDateTime

/**
 * 장치가 보내는 JSON. 펌웨어(dowadream-arduino ada34e3 reporter.h) 기본 형식 그대로.
 * 펌웨어는 더 올리지 않을 예정이라 이 형식은 바꾸지 않는다. 계산 방식은 서버(device.mode)에서 바꾼다.
 */
@Schema(description = "장치 보고. 대기 인원 = 대기 구역 안에 일정 시간(평소 30초, 시연 3초) 이상 머문 사람")
data class DeviceReportRequest(
    @field:Schema(description = "장치 ID (주소의 deviceId와 같아야 함, 선택)", example = "demo-1", nullable = true)
    val deviceId: String? = null,
    @field:Schema(description = "장치별 증가 번호. 같은 번호·같은 값이 다시 오면 재전송으로 보고 한 번만 저장", example = "42", nullable = true)
    @field:PositiveOrZero val seq: Long? = null,
    @field:Schema(description = "집계 끝 시각 (UTC ISO 8601). 장치가 시각을 모르면 null → 받은 시각으로 채움", example = "2026-12-06T04:40:00Z", nullable = true)
    val measuredAt: OffsetDateTime? = null,
    @field:Schema(description = "보고 주기 동안 1초마다 잰 대기 인원의 평균", example = "1.5", minimum = "0", requiredMode = Schema.RequiredMode.REQUIRED)
    @field:PositiveOrZero val avgWaiting: Double,
    @field:Schema(description = "보고 주기 동안 대기 인원의 최대", example = "2", minimum = "0", requiredMode = Schema.RequiredMode.REQUIRED)
    @field:PositiveOrZero val maxWaiting: Int,
    @field:Schema(description = "평균을 낸 측정 횟수", example = "60", minimum = "0", nullable = true)
    @field:PositiveOrZero val samples: Int? = null,
    @field:Schema(description = "보낼 때 보인 전체 인원", example = "2", minimum = "0", nullable = true)
    @field:PositiveOrZero val people: Int? = null,
    @field:Schema(description = "보낼 때 대기 구역 안 인원", example = "2", minimum = "0", nullable = true)
    @field:PositiveOrZero val inZone: Int? = null,
    @field:Schema(description = "보낼 때 대기 인원", example = "1", minimum = "0", requiredMode = Schema.RequiredMode.REQUIRED)
    @field:PositiveOrZero val waiting: Int,
)

@Schema(description = "장치 보고 응답")
data class DeviceReportResponse(
    @field:Schema(description = "저장 성공 (재전송이라 건너뛴 경우도 true)", example = "true")
    val ok: Boolean,
    @field:Schema(description = "true면 이미 받은 보고라 다시 저장하지 않음", example = "false")
    val duplicate: Boolean,
    @field:Schema(description = "이 보고 뒤 서버가 정한 병원 센서 대기 인원", example = "2")
    val sensorWaiting: Int?,
)

@Schema(description = "시연 장치 실시간 현황 (홈 화면용, 로그인 없이)")
data class DeviceLiveResponse(
    @field:Schema(description = "장치 ID", example = "demo-1")
    val deviceId: String,
    @field:Schema(description = "계산 방식 (NORMAL 3분 평균×보정, DEMO 방금 값 그대로)")
    val mode: DeviceMode,
    @field:Schema(description = "연결된 병원 id", example = "770")
    val hospitalId: Long,
    @field:Schema(description = "연결된 병원 이름", example = "도와드림 시연 의원")
    val hospitalName: String,
    @field:Schema(description = "장치가 마지막으로 보고한 시각 (없으면 null)")
    val lastSeenAt: Instant?,
    @field:Schema(description = "마지막 보고가 3분 이내면 true", example = "true")
    val online: Boolean,
    @field:Schema(description = "최근 보고 (최신 먼저, 최대 10개)")
    val recent: List<DeviceReportView>,
)

@Schema(description = "저장된 장치 보고 하나")
data class DeviceReportView(
    @field:Schema(description = "장치 증가 번호", example = "42") val seq: Long?,
    @field:Schema(description = "집계 끝 시각") val measuredAt: OffsetDateTime,
    @field:Schema(description = "서버가 받은 시각") val receivedAt: Instant,
    @field:Schema(description = "평균 대기 인원", example = "1.5") val avgWaiting: Double,
    @field:Schema(description = "최대 대기 인원", example = "2") val maxWaiting: Int,
    @field:Schema(description = "보낼 때 대기 인원", example = "1") val waiting: Int,
    @field:Schema(description = "보낼 때 대기 구역 안 인원", example = "2") val inZone: Int?,
    @field:Schema(description = "보낼 때 전체 인원", example = "2") val people: Int?,
    @field:Schema(description = "측정 횟수", example = "10") val samples: Int?,
)
