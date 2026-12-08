package kr.dowadream.admin

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import kr.dowadream.common.ErrorResponse
import kr.dowadream.config.OpenApiConfig
import kr.dowadream.hospital.HospitalRepository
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

@Schema(description = "운영자 계정 한 개")
data class AdminAccountResponse(
    @field:Schema(description = "계정 id", example = "3")
    val id: Long,
    @field:Schema(description = "로그인 아이디", example = "wolgye01")
    val loginId: String,
    @field:Schema(description = "맡은 병원 id. null이면 전체 관리자", nullable = true, example = "101")
    val hospitalId: Long?,
    @field:Schema(description = "맡은 병원 이름. null이면 전체 관리자", nullable = true, example = "월계연세의원")
    val hospitalName: String?,
)

@Schema(description = "병원 계정 만들기")
data class AdminAccountCreateRequest(
    @field:Schema(description = "로그인 아이디 (영문·숫자·밑줄 4~20자, 소문자로 저장)", example = "wolgye01")
    @field:Pattern(regexp = "^[A-Za-z0-9_]{4,20}$", message = "아이디는 영문·숫자 4~20자로 넣어 주세요.")
    val loginId: String,
    @field:Schema(description = "비밀번호 (8자 이상)", example = "hospital-pass-1")
    @field:Size(min = 8, max = 72, message = "비밀번호는 8자 이상으로 넣어 주세요.")
    val password: String,
    @field:Schema(description = "맡을 병원 id", example = "101")
    @field:NotNull(message = "병원을 골라 주세요.")
    val hospitalId: Long?,
)

@Schema(description = "병원 계정 비밀번호 바꾸기")
data class AdminPasswordRequest(
    @field:Schema(description = "새 비밀번호 (8자 이상)")
    @field:NotBlank(message = "비밀번호를 넣어 주세요.")
    @field:Size(min = 8, max = 72, message = "비밀번호는 8자 이상으로 넣어 주세요.")
    val password: String,
)

/**
 * 병원별 운영자 계정 (12/7 회의: "운영자 페이지는 각각의 병원 별로").
 * 전체 관리자(.env로 만든 계정)가 병원 직원용 계정을 만들고, 병원 계정은 자기 병원의 대기 인원·평균 진료시간만 다룬다.
 */
@Service
class AdminAccountService(
    private val adminUserRepository: AdminUserRepository,
    private val hospitalRepository: HospitalRepository,
    private val adminAuth: AdminAuth,
) {
    @Transactional(readOnly = true)
    fun list(): List<AdminAccountResponse> = adminUserRepository.findAll()
        .sortedWith(compareBy<AdminUser>({ it.hospitalId != null }, { it.loginId }))
        .map { it.toResponse() }

    @Transactional
    fun create(req: AdminAccountCreateRequest): AdminAccountResponse {
        val loginId = req.loginId.trim().lowercase()
        if (adminUserRepository.findByLoginId(loginId) != null) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "이미 있는 아이디예요.")
        }
        val hospital = hospitalRepository.findByIdOrNull(req.hospitalId!!)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "병원을 찾지 못했어요.")
        return adminUserRepository.save(AdminUser(hospitalId = hospital.id, loginId = loginId, passwordHash = adminAuth.encode(req.password))).toResponse()
    }

    @Transactional
    fun changePassword(id: Long, password: String) {
        hospitalAccount(id).passwordHash = adminAuth.encode(password)
    }

    @Transactional
    fun delete(id: Long) = adminUserRepository.delete(hospitalAccount(id))

    /** 병원 계정만 바꾸거나 지울 수 있음. 전체 관리자 계정은 .env로만 관리 */
    private fun hospitalAccount(id: Long): AdminUser {
        val account = adminUserRepository.findByIdOrNull(id) ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "계정을 찾지 못했어요.")
        if (account.hospitalId == null) throw ResponseStatusException(HttpStatus.BAD_REQUEST, "전체 관리자 계정은 서버 설정(.env)에서만 바꿀 수 있어요.")
        return account
    }

    @Transactional(readOnly = true)
    fun me(admin: AdminUser) = admin.toResponse()

    private fun AdminUser.toResponse() = AdminAccountResponse(
        id = id!!,
        loginId = loginId,
        hospitalId = hospitalId,
        hospitalName = hospitalId?.let { hospitalRepository.findByIdOrNull(it)?.name },
    )
}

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
