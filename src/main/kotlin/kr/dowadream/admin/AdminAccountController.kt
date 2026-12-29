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

@Tag(name = "운영자", description = "관리자 페이지(/admin)용 API")
@RestController
@RequestMapping("/api/admin")
class AdminAccountController(
    private val adminAuth: AdminAuth,
    private val service: AdminAccountService,
) {
    @Operation(summary = "내 운영자 계정", description = "로그인한 운영자가 전체 관리자인지, 어느 병원 계정인지 알려 줍니다.", security = [SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)])
    @ApiResponse(responseCode = "401", description = "운영자 토큰이 없거나 틀림", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @GetMapping("/me")
    fun me(@Parameter(hidden = true) @RequestHeader(AUTH) authorization: String) = service.me(adminAuth.adminFrom(authorization))

    @Operation(summary = "운영자 계정 목록", description = "전체 관리자 먼저, 그다음 병원 계정(아이디순). 전체 관리자만.", security = [SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)])
    @ApiResponse(responseCode = "403", description = "병원 계정으로는 볼 수 없음", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @GetMapping("/accounts")
    fun list(@Parameter(hidden = true) @RequestHeader(AUTH) authorization: String): List<AdminAccountResponse> {
        adminAuth.superFrom(authorization)
        return service.list()
    }

    @Operation(summary = "병원 계정 만들기", description = "병원 직원에게 줄 계정. 그 병원의 대기 인원·평균 진료시간만 바꿀 수 있습니다. 전체 관리자만.", security = [SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)])
    @ApiResponse(responseCode = "409", description = "이미 있는 아이디", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @ApiResponse(responseCode = "404", description = "없는 병원", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @PostMapping("/accounts")
    @ResponseStatus(HttpStatus.CREATED)
    fun create(
        @Parameter(hidden = true) @RequestHeader(AUTH) authorization: String,
        @Valid @RequestBody req: AdminAccountCreateRequest,
    ): AdminAccountResponse {
        adminAuth.superFrom(authorization)
        return service.create(req)
    }

    @Operation(summary = "병원 계정 비밀번호 바꾸기", description = "전체 관리자만. 전체 관리자 계정은 .env로만 바꿉니다.", security = [SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)])
    @ApiResponse(responseCode = "204", description = "바뀜")
    @PutMapping("/accounts/{id}/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun changePassword(
        @Parameter(hidden = true) @RequestHeader(AUTH) authorization: String,
        @Parameter(description = "계정 id") @PathVariable id: Long,
        @Valid @RequestBody req: AdminPasswordRequest,
    ) {
        adminAuth.superFrom(authorization)
        service.changePassword(id, req.password)
    }

    @Operation(summary = "병원 계정 지우기", description = "전체 관리자만. 지운 계정의 토큰은 바로 쓸 수 없게 됩니다.", security = [SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)])
    @ApiResponse(responseCode = "204", description = "지움")
    @DeleteMapping("/accounts/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun delete(
        @Parameter(hidden = true) @RequestHeader(AUTH) authorization: String,
        @Parameter(description = "계정 id") @PathVariable id: Long,
    ) {
        adminAuth.superFrom(authorization)
        service.delete(id)
    }
}
