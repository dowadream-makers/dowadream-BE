package kr.dowadream.common

import io.swagger.v3.oas.annotations.media.Schema
import java.time.Instant

/** 모든 오류 응답의 공통 모양 (docs/api-conventions.md 4장) */
@Schema(description = "오류 응답 (모든 API 공통)")
data class ErrorResponse(
    @field:Schema(description = "HTTP 상태 코드", example = "404")
    val status: Int,
    @field:Schema(description = "오류 종류. INVALID_REQUEST, UNAUTHORIZED, FORBIDDEN, NOT_FOUND, INTERNAL_ERROR 등", example = "NOT_FOUND")
    val code: String,
    @field:Schema(description = "사용자에게 보여 줄 수 있는 한국어 안내", example = "찾는 정보가 없어요.")
    val message: String,
    @field:Schema(description = "요청한 주소", example = "/api/hospitals/999")
    val path: String,
    @field:Schema(description = "오류가 난 시각", example = "2026-12-03T15:00:00Z")
    val timestamp: Instant = Instant.now(),
)
