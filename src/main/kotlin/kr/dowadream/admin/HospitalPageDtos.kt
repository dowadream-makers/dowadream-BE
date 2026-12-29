package kr.dowadream.admin

import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.DecimalMax
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import kr.dowadream.device.DeviceMode
import java.time.Instant
import java.time.LocalDate

@Schema(description = "한 분 진료 시간을 맞춘 방법. MANUAL 숫자로 적음 / DAILY 하루 기록으로 계산 / FILE 병원 기록 파일로 계산")
enum class ConsultMethod { MANUAL, DAILY, FILE }

@Schema(description = "한 분 진료 시간의 근거 (병원 기록 파일 내용은 서버에 오지 않고 숫자만)")
data class ConsultBasis(
    @field:Schema(description = "방법")
    val method: ConsultMethod,
    @field:Schema(description = "계산에 쓴 환자 수", nullable = true, example = "1240")
    @field:Min(0)
    val count: Int? = null,
    @field:Schema(description = "기록 시작 날짜", nullable = true, example = "2026-11-01")
    val from: LocalDate? = null,
    @field:Schema(description = "기록 끝 날짜", nullable = true, example = "2026-11-30")
    val to: LocalDate? = null,
    @field:Schema(description = "맞춘 시각 (응답에만)", nullable = true, accessMode = Schema.AccessMode.READ_ONLY)
    val updatedAt: Instant? = null,
)

@Schema(description = "병원 페이지에서 보는 장치 한 대")
data class DeviceAdminView(
    @field:Schema(description = "장치 ID (보드 설정 화면의 장치 ID)", example = "h101-1")
    val id: String,
    @field:Schema(description = "이름 (설치 위치)", nullable = true, example = "1진료실 앞")
    val roomName: String?,
    @field:Schema(description = "계산 방식 (DEMO는 시연용, 전체 관리자만 바꿈)")
    val mode: DeviceMode,
    @field:Schema(description = "켜짐 = 마지막 보고가 3분 이내")
    val online: Boolean,
    @field:Schema(description = "마지막 보고 시각", nullable = true)
    val lastSeenAt: Instant?,
    @field:Schema(description = "마지막 보고에서 센 대기 인원", nullable = true, example = "2")
    val lastWaiting: Int?,
    @field:Schema(description = "펌웨어 버전 (장치가 알려 줄 때만)", nullable = true)
    val fwVersion: String?,
    @field:Schema(description = "Wi-Fi 신호 세기 (장치가 알려 줄 때만)", nullable = true)
    val lastRssi: Int?,
)

@Schema(description = "병원 페이지 한 번에 보기")
data class HospitalPageResponse(
    @field:Schema(description = "병원과 지금 앱에 보이는 값")
    val hospital: AdminHospitalResponse,
    @field:Schema(description = "잠깐 직접 정한 예상 분 (살아 있을 때만)", nullable = true, example = "40")
    val overrideMinutes: Int?,
    @field:Schema(description = "직접 정한 값이 풀리는 시각", nullable = true)
    val overrideUntil: Instant?,
    @field:Schema(description = "장치 보정값: 앱 인원 = 장치 평균 합 × 이 값 (0.5~1.5)", example = "0.8")
    val waitingFactor: Double,
    @field:Schema(description = "한 분 진료 시간의 근거", nullable = true)
    val consultBasis: ConsultBasis?,
    @field:Schema(description = "이 병원 장치")
    val devices: List<DeviceAdminView>,
    @field:Schema(description = "보는 사람이 전체 관리자인지 (시연 모드 스위치용)")
    val isSuper: Boolean,
)

@Schema(description = "예상 시간 잠깐 직접 정하기. minutes가 null이면 풀기")
data class OverrideRequest(
    @field:Schema(description = "예상 대기 분 (5~180, 5분 단위). null이면 풀기", nullable = true, example = "40")
    @field:Min(5, message = "예상 시간은 5~180분으로 정해 주세요.")
    @field:Max(180, message = "예상 시간은 5~180분으로 정해 주세요.")
    val minutes: Int?,
    @field:Schema(description = "유지 시간(분): 30, 60, 120", example = "30")
    val holdMinutes: Int = 30,
)

@Schema(description = "장치 보정값 바꾸기")
data class WaitingFactorRequest(
    @field:Schema(description = "0.5~1.5", example = "0.7")
    @field:DecimalMin("0.5", message = "보정값은 0.5~1.5로 넣어 주세요.")
    @field:DecimalMax("1.5", message = "보정값은 0.5~1.5로 넣어 주세요.")
    val waitingFactor: Double,
)

@Schema(description = "장치 이름")
data class DeviceNameRequest(
    @field:Schema(description = "설치 위치 이름", example = "1진료실 앞")
    @field:NotBlank(message = "장치 이름을 넣어 주세요.")
    @field:Size(max = 30, message = "장치 이름은 30자까지예요.")
    val roomName: String,
)

@Schema(description = "새로 만든 장치와 키. 키는 이때 한 번만 보여 줍니다")
data class DeviceCreatedResponse(
    val device: DeviceAdminView,
    @field:Schema(description = "장치 키 (보드 설정 화면에 넣음, 다시 볼 수 없음)")
    val key: String,
)

@Schema(description = "새 장치 키 (이때 한 번만)")
data class DeviceKeyResponse(val key: String)

@Schema(description = "장치 계산 방식 바꾸기 (전체 관리자만)")
data class DeviceModeRequest(val mode: DeviceMode)
