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
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@Tag(name = "장치", description = "대기실 레이더 장치(ESP32)가 부르는 API. 이 API만 JSON이 snake_case")
@RestController
@RequestMapping("/api/devices")
class DeviceController(private val deviceService: DeviceService) {

    /** ESP32가 1분마다 보내는 집계값. 이 요청이 곧 하트비트 */
    @Operation(
        summary = "장치 1분 집계 보고",
        description = "ESP32가 1분마다 보냅니다. 이 요청이 곧 하트비트입니다. " +
            "받으면 최근 3분 people_avg 평균 × 병원 보정계수(기본 0.8)를 반올림해 그 병원의 센서 대기 인원으로 저장합니다. " +
            "Swagger에서 시험하려면 Authorize의 deviceKey에 장치 키를 넣으세요.",
        security = [SecurityRequirement(name = OpenApiConfig.DEVICE_KEY)],
    )
    @ApiResponse(responseCode = "200", description = "저장됨")
    @ApiResponse(responseCode = "400", description = "본문 형식이 틀리거나 음수 값", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @ApiResponse(responseCode = "401", description = "X-Device-Key가 없거나 틀림", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @ApiResponse(responseCode = "404", description = "등록되지 않은 deviceId", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @PostMapping("/{deviceId}/reports")
    fun report(
        @Parameter(description = "장치 id (device 표에 등록된 값)")
        @PathVariable deviceId: String,
        @Parameter(hidden = true) // Authorize의 deviceKey로 보냄
        @RequestHeader("X-Device-Key") deviceKey: String,
        @Valid @RequestBody req: DeviceReportRequest,
    ): DeviceReportResponse {
        deviceService.saveReport(deviceId, deviceKey, req)
        // 시연 모드(레이더 점 화면)는 아직 없음
        return DeviceReportResponse(ok = true, demoMode = false)
    }
}
