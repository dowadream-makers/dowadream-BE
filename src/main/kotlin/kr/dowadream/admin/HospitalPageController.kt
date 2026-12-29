package kr.dowadream.admin

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import kr.dowadream.common.ErrorResponse
import kr.dowadream.config.OpenApiConfig
import kr.dowadream.device.Device
import org.springframework.http.HttpStatus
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

private const val AUTH = "Authorization"

/** 병원 전용 관리 페이지(/hospital) API (2026-12-18). 권한은 운영자 토큰, 병원 계정은 자기 병원만. */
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
