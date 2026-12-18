package kr.dowadream.admin

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import jakarta.validation.constraints.DecimalMax
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import kr.dowadream.common.ErrorResponse
import kr.dowadream.config.OpenApiConfig
import kr.dowadream.device.Device
import kr.dowadream.device.DeviceMode
import kr.dowadream.device.DeviceReportRepository
import kr.dowadream.device.DeviceRepository
import kr.dowadream.hospital.HospitalRepository
import kr.dowadream.waiting.WaitingCalculator
import kr.dowadream.waiting.WaitingStatus
import kr.dowadream.waiting.WaitingStatusRepository
import org.springframework.data.repository.findByIdOrNull
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

// 병원 전용 관리 페이지(/hospital) API (2026-12-18). 권한은 운영자 토큰, 병원 계정은 자기 병원만.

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

/** 장치 ID·키 만들기 (키 원문은 저장하지 않고 SHA-256만) */
object DeviceKeys {
    private const val CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789"
    private val random = SecureRandom()

    fun newKey(): String = (1..32).map { CHARS[random.nextInt(CHARS.length)] }.joinToString("")

    fun nextId(hospitalId: Long, existing: List<String>): String {
        val prefix = "h$hospitalId-"
        val max = existing.filter { it.startsWith(prefix) }.mapNotNull { it.removePrefix(prefix).toIntOrNull() }.maxOrNull() ?: 0
        return "$prefix${max + 1}"
    }

    fun hash(key: String): String =
        MessageDigest.getInstance("SHA-256").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }
}

@Service
class HospitalPageService(
    private val adminService: AdminService,
    private val hospitalRepository: HospitalRepository,
    private val waitingStatusRepository: WaitingStatusRepository,
    private val deviceRepository: DeviceRepository,
    private val deviceReportRepository: DeviceReportRepository,
) {
    @Transactional(readOnly = true)
    fun page(hospitalId: Long, isSuper: Boolean): HospitalPageResponse {
        val h = hospitalRepository.findByIdOrNull(hospitalId) ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "병원을 찾지 못했어요.")
        val s = waitingStatusRepository.findByIdOrNull(hospitalId)
        val now = Instant.now()
        val alive = s?.overrideUntil?.isAfter(now) == true
        return HospitalPageResponse(
            hospital = adminService.hospitals(null, hospitalId).first(),
            overrideMinutes = if (alive) s?.overrideMinutes else null,
            overrideUntil = if (alive) s?.overrideUntil else null,
            waitingFactor = h.waitingFactor,
            consultBasis = h.consultBasisMethod?.let {
                ConsultBasis(ConsultMethod.valueOf(it), h.consultBasisCount, h.consultBasisFrom, h.consultBasisTo, h.consultUpdatedAt)
            },
            devices = deviceRepository.findByHospitalIdOrderById(hospitalId).map { view(it, now) },
            isSuper = isSuper,
        )
    }

    @Transactional
    fun setOverride(hospitalId: Long, req: OverrideRequest) {
        if (req.minutes != null && (req.minutes % 5 != 0 || req.holdMinutes !in setOf(30, 60, 120))) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "예상 시간은 5분 단위, 유지 시간은 30·60·120분 중에서 골라 주세요.")
        }
        val status = waitingStatusRepository.findByIdOrNull(hospitalId) ?: WaitingStatus(hospitalId = hospitalId)
        val now = Instant.now()
        status.overrideMinutes = req.minutes
        status.overrideSetAt = req.minutes?.let { now }
        status.overrideUntil = req.minutes?.let { now.plus(Duration.ofMinutes(req.holdMinutes.toLong())) }
        waitingStatusRepository.save(status)
    }

    @Transactional
    fun setWaitingFactor(hospitalId: Long, factor: Double) {
        val h = hospitalRepository.findByIdOrNull(hospitalId) ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "병원을 찾지 못했어요.")
        h.waitingFactor = Math.round(factor * 100) / 100.0
    }

    @Transactional
    fun createDevice(hospitalId: Long, roomName: String): DeviceCreatedResponse {
        hospitalRepository.findByIdOrNull(hospitalId) ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "병원을 찾지 못했어요.")
        val key = DeviceKeys.newKey()
        val id = DeviceKeys.nextId(hospitalId, deviceRepository.findByHospitalIdOrderById(hospitalId).map { it.id })
        val device = deviceRepository.save(Device(id = id, hospitalId = hospitalId, roomName = roomName.trim(), keyHash = DeviceKeys.hash(key)))
        return DeviceCreatedResponse(view(device, Instant.now()), key)
    }

    /** 장치를 찾음 (권한 확인은 컨트롤러에서 장치의 병원으로) */
    @Transactional(readOnly = true)
    fun device(deviceId: String): Device =
        deviceRepository.findByIdOrNull(deviceId) ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "장치를 찾지 못했어요.")

    // 바꿀 칸만 트랜잭션 안에서 고친다 (같은 때 온 장치 보고의 lastSeenAt 등을 덮어쓰지 않게)

    @Transactional
    fun rename(deviceId: String, roomName: String) {
        device(deviceId).roomName = roomName.trim()
    }

    @Transactional
    fun newKey(deviceId: String): DeviceKeyResponse {
        val key = DeviceKeys.newKey()
        device(deviceId).keyHash = DeviceKeys.hash(key)
        return DeviceKeyResponse(key)
    }

    @Transactional
    fun delete(deviceId: String) {
        val d = device(deviceId)
        deviceReportRepository.deleteAllOfDevice(d.id)
        deviceRepository.delete(d)
    }

    @Transactional
    fun setMode(deviceId: String, mode: DeviceMode) {
        device(deviceId).mode = mode
    }

    private fun view(d: Device, now: Instant) = DeviceAdminView(
        id = d.id,
        roomName = d.roomName,
        mode = d.mode,
        online = d.lastSeenAt?.let { Duration.between(it, now) <= WaitingCalculator.SENSOR_FRESH } ?: false,
        lastSeenAt = d.lastSeenAt,
        lastWaiting = deviceReportRepository.findTop10ByDeviceIdOrderByIdDesc(d.id).firstOrNull()?.peopleNow,
        fwVersion = d.fwVersion,
        lastRssi = d.lastRssi,
    )
}

private const val AUTH = "Authorization"

@Tag(name = "운영자")
@RestController
@RequestMapping("/api/admin")
class HospitalPageController(
    private val adminAuth: AdminAuth,
    private val service: HospitalPageService,
) {
    private fun allowed(authorization: String, hospitalId: Long): AdminUser =
        adminAuth.adminFrom(authorization).also { adminAuth.checkHospital(it, hospitalId) }

    @Operation(summary = "병원 페이지 한 번에 보기", description = "병원 전용 페이지(/hospital) 첫 화면: 지금 앱 값, 잠깐 정한 예상 시간, 보정값, 진료 시간 근거, 장치.", security = [SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)])
    @ApiResponse(responseCode = "403", description = "다른 병원", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @GetMapping("/hospitals/{id}/page")
    fun page(@Parameter(hidden = true) @RequestHeader(AUTH) authorization: String, @PathVariable id: Long): HospitalPageResponse {
        val admin = allowed(authorization, id)
        return service.page(id, admin.hospitalId == null)
    }

    @Operation(summary = "예상 시간 잠깐 직접 정하기", description = "정한 분이 유지 시간(30·60·120분) 동안 앱에 '병원 안내'로 보이고, 지나면 저절로 계산값으로 돌아갑니다. minutes를 null로 보내면 바로 풀립니다.", security = [SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)])
    @PutMapping("/hospitals/{id}/override")
    fun setOverride(@Parameter(hidden = true) @RequestHeader(AUTH) authorization: String, @PathVariable id: Long, @Valid @RequestBody req: OverrideRequest): HospitalPageResponse {
        val admin = allowed(authorization, id)
        service.setOverride(id, req)
        return service.page(id, admin.hospitalId == null)
    }

    @Operation(summary = "장치 보정값 바꾸기", description = "앱 인원 = 켜진 장치들의 최근 3분 평균 합 × 보정값. 장치가 많게 세면 낮추고 적게 세면 올립니다. 다음 장치 보고부터 반영.", security = [SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)])
    @PutMapping("/hospitals/{id}/waiting-factor")
    fun setWaitingFactor(@Parameter(hidden = true) @RequestHeader(AUTH) authorization: String, @PathVariable id: Long, @Valid @RequestBody req: WaitingFactorRequest): HospitalPageResponse {
        val admin = allowed(authorization, id)
        service.setWaitingFactor(id, req.waitingFactor)
        return service.page(id, admin.hospitalId == null)
    }

    @Operation(summary = "장치 등록", description = "장치 ID와 키를 만들어 줍니다. 키는 이때 한 번만 보이니 보드 설정 화면(192.168.4.1)의 장치 키 칸에 넣으세요.", security = [SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)])
    @PostMapping("/hospitals/{id}/devices")
    @ResponseStatus(HttpStatus.CREATED)
    fun createDevice(@Parameter(hidden = true) @RequestHeader(AUTH) authorization: String, @PathVariable id: Long, @Valid @RequestBody req: DeviceNameRequest): DeviceCreatedResponse {
        allowed(authorization, id)
        return service.createDevice(id, req.roomName)
    }

    private fun ownedDevice(authorization: String, deviceId: String): Pair<AdminUser, Device> {
        val admin = adminAuth.adminFrom(authorization)
        val device = service.device(deviceId)
        adminAuth.checkHospital(admin, device.hospitalId)
        return admin to device
    }

    @Operation(summary = "장치 이름 바꾸기", security = [SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)])
    @PutMapping("/devices/{deviceId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun rename(@Parameter(hidden = true) @RequestHeader(AUTH) authorization: String, @PathVariable deviceId: String, @Valid @RequestBody req: DeviceNameRequest) {
        service.rename(ownedDevice(authorization, deviceId).second.id, req.roomName)
    }

    @Operation(summary = "장치 키 다시 만들기", description = "옛 키는 바로 안 먹힙니다. 새 키를 보드 설정 화면에 다시 넣어야 보고가 이어집니다.", security = [SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)])
    @PostMapping("/devices/{deviceId}/key")
    fun newKey(@Parameter(hidden = true) @RequestHeader(AUTH) authorization: String, @PathVariable deviceId: String): DeviceKeyResponse =
        service.newKey(ownedDevice(authorization, deviceId).second.id)

    @Operation(summary = "장치 빼기", description = "장치와 그 보고 기록을 지웁니다.", security = [SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)])
    @DeleteMapping("/devices/{deviceId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun delete(@Parameter(hidden = true) @RequestHeader(AUTH) authorization: String, @PathVariable deviceId: String) {
        service.delete(ownedDevice(authorization, deviceId).second.id)
    }

    @Operation(summary = "장치 계산 방식 바꾸기 (전체 관리자만)", description = "DEMO: 방금 값 그대로(시연), NORMAL: 최근 3분 평균 합 × 보정값.", security = [SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)])
    @PutMapping("/devices/{deviceId}/mode")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun setMode(@Parameter(hidden = true) @RequestHeader(AUTH) authorization: String, @PathVariable deviceId: String, @Valid @RequestBody req: DeviceModeRequest) {
        adminAuth.superFrom(authorization)
        service.setMode(deviceId, req.mode)
    }
}
