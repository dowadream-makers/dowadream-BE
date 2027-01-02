package kr.dowadream.device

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
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@Tag(name = "장치", description = "대기실 출입 감지 장치(ESP32-S3 + 레이더)가 부르는 API와 시연 장치 현황")
@RestController
@RequestMapping("/api/devices")
class DeviceController(private val deviceService: DeviceService) {

    /** 보드가 보고 주기(평소 60초, 시연 10초)마다 보냄. 이 요청이 곧 하트비트 */
    @Operation(
        summary = "장치 보고",
        description = "출입 감지 장치(ESP32)가 보고 주기마다 보냅니다. 이 요청이 곧 하트비트입니다. " +
            "받으면 장치의 계산 방식(device.mode)에 따라 그 병원의 센서 대기 인원을 정합니다. " +
            "NORMAL: 켜진 장치마다 최근 3분 avgWaiting 평균을 더한 값 × 병원 보정계수, DEMO: 방금 온 avgWaiting을 반올림해 그대로. " +
            "같은 seq·같은 값·같은 measuredAt이 다시 오면(재전송) 동시에 와도 한 번만 저장하고 duplicate=true로 200을 돌려줍니다. " +
            "재부팅하면 이미 쓴 seq가 다시 올 수 있어, seq가 같아도 값이나 measuredAt이 다르면 새 보고로 저장합니다. " +
            "measuredAt이 없는 보고는 seq와 값만 비교합니다. 3분보다 늦게 도착한 보고는 기록만 하고 지금 값은 바꾸지 않습니다. " +
            "Swagger에서 시험하려면 Authorize의 deviceKey에 장치 키를 넣으세요.",
        security = [SecurityRequirement(name = OpenApiConfig.DEVICE_KEY)],
    )
    @ApiResponse(responseCode = "200", description = "저장됨 (재전송이면 duplicate=true)")
    @ApiResponse(responseCode = "400", description = "본문 형식이 틀리거나 음수 값, 또는 본문 deviceId가 주소와 다름", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @ApiResponse(responseCode = "401", description = "X-Device-Key가 없거나 틀림", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @ApiResponse(responseCode = "404", description = "등록되지 않은 deviceId", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @PostMapping("/{deviceId}/reports")
    fun report(
        @Parameter(description = "장치 ID (device 표에 등록된 값)", example = "demo-1")
        @PathVariable deviceId: String,
        @Parameter(hidden = true) // Authorize의 deviceKey로 보냄
        @RequestHeader("X-Device-Key") deviceKey: String,
        @Valid @RequestBody req: DeviceReportRequest,
    ): DeviceReportResponse = deviceService.saveReport(deviceId, deviceKey, req)

    @Operation(
        summary = "시연 장치 실시간 현황",
        description = "홈 화면의 실시간 카드용. 로그인 없이 볼 수 있고, 시연 병원(is_demo)에 붙은 장치만 보여 줍니다. " +
            "병원에 보이는 대기 인원 자체는 병원 API(waiting)를 쓰세요.",
    )
    @ApiResponse(responseCode = "200", description = "장치 현황과 최근 보고 10개")
    @ApiResponse(responseCode = "404", description = "없는 장치이거나 시연 병원 장치가 아님", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @GetMapping("/{deviceId}/status")
    fun status(
        @Parameter(description = "장치 ID", example = "demo-1")
        @PathVariable deviceId: String,
    ): DeviceLiveResponse = deviceService.status(deviceId)
}
