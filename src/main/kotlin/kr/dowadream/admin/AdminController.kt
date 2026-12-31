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
import kr.dowadream.member.NicknameRequest
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

private const val AUTH_HEADER = "Authorization"

@Tag(
    name = "운영자",
    description = "관리자 페이지(/admin)용 API. 먼저 /api/admin/login으로 운영자 토큰을 받아 Authorize의 bearerAuth에 넣으세요. " +
        "전체 관리자 계정은 서버 환경변수 ADMIN_BOOTSTRAP_LOGIN/ADMIN_BOOTSTRAP_PASSWORD로 만들고, 병원 계정은 전체 관리자가 /api/admin/accounts로 만듭니다. " +
        "병원 계정은 자기 병원의 대기 인원·평균 진료시간만 다룰 수 있습니다.",
)
@RestController
@RequestMapping("/api/admin")
class AdminController(
    private val adminAuth: AdminAuth,
    private val adminService: AdminService,
) {
    @Operation(summary = "운영자 로그인", description = "5번 틀리면 5분 동안 막힙니다.")
    @ApiResponse(responseCode = "200", description = "운영자 토큰")
    @ApiResponse(responseCode = "401", description = "아이디나 비밀번호가 틀림", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @ApiResponse(responseCode = "429", description = "여러 번 틀려 잠시 막힘", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @PostMapping("/login")
    fun login(@Valid @RequestBody req: AdminLoginRequest) = AdminTokenResponse(adminAuth.login(req.loginId, req.password))

    @Operation(summary = "회원 목록", description = "최근 가입 순 전체. 닉네임·아이디·이메일로 찾을 수 있어요. 전체 관리자만(병원 계정은 403).", security = [SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)])
    @ApiResponse(responseCode = "401", description = "운영자 토큰이 없거나 틀림", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @GetMapping("/members")
    fun members(
        @Parameter(hidden = true) @RequestHeader(AUTH_HEADER) authorization: String,
        @Parameter(description = "찾을 말 (닉네임·아이디·이메일)") @RequestParam(required = false) q: String?,
        @Parameter(description = "true면 탈퇴한 회원도 보여 줌") @RequestParam(defaultValue = "false") includeDeleted: Boolean,
    ): List<AdminMemberResponse> {
        adminAuth.superFrom(authorization)
        return adminService.members(q, includeDeleted)
    }

    @Operation(summary = "회원 닉네임 바꾸기", description = "부적절한 닉네임을 고칠 때 씁니다.", security = [SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)])
    @ApiResponse(responseCode = "404", description = "없거나 탈퇴한 회원", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @PutMapping("/members/{id}/nickname")
    fun renameMember(
        @Parameter(hidden = true) @RequestHeader(AUTH_HEADER) authorization: String,
        @Parameter(description = "회원 id") @PathVariable id: Long,
        @Valid @RequestBody req: NicknameRequest,
    ): AdminMemberResponse {
        adminAuth.superFrom(authorization)
        return adminService.renameMember(id, req.nickname)
    }

    @Operation(summary = "회원 탈퇴 처리", description = "회원이 직접 탈퇴한 것과 같습니다. 그 회원은 다시 로그인해야 하고, 아이디·이메일은 비워집니다.", security = [SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)])
    @ApiResponse(responseCode = "204", description = "탈퇴 처리됨")
    @ApiResponse(responseCode = "404", description = "없거나 이미 탈퇴한 회원", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @DeleteMapping("/members/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun withdrawMember(
        @Parameter(hidden = true) @RequestHeader(AUTH_HEADER) authorization: String,
        @Parameter(description = "회원 id") @PathVariable id: Long,
    ) {
        adminAuth.superFrom(authorization)
        adminService.withdrawMember(id)
    }

    @Operation(summary = "병원 목록과 대기 상태", description = "운영 중인 병원 전체(이름순). 직원 입력값·장치 값·지금 앱에 보이는 값을 함께 줍니다. 병원 계정은 자기 병원 한 곳만 받습니다.", security = [SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)])
    @ApiResponse(responseCode = "401", description = "운영자 토큰이 없거나 틀림", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @GetMapping("/hospitals")
    fun hospitals(
        @Parameter(hidden = true) @RequestHeader(AUTH_HEADER) authorization: String,
        @Parameter(description = "병원 이름 일부") @RequestParam(required = false) q: String?,
    ): List<AdminHospitalResponse> {
        val admin = adminAuth.adminFrom(authorization)
        return adminService.hospitals(q, admin.hospitalId)
    }

    @Operation(
        summary = "대기 인원 입력",
        description = "접수 직원이 센 대기 인원을 저장합니다. 입력 후 30분 동안 앱에 '직원 확인'으로 보이고, 그 뒤엔 장치 값이나 '정보 없음'으로 돌아갑니다. people을 null로 보내면 지웁니다.",
        security = [SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)],
    )
    @ApiResponse(responseCode = "404", description = "없는 병원", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @PutMapping("/hospitals/{id}/waiting")
    fun setWaiting(
        @Parameter(hidden = true) @RequestHeader(AUTH_HEADER) authorization: String,
        @Parameter(description = "병원 id") @PathVariable id: Long,
        @Valid @RequestBody req: WaitingRequest,
    ): AdminHospitalResponse {
        adminAuth.checkHospital(adminAuth.adminFrom(authorization), id)
        return adminService.setWaiting(id, req.people)
    }

    @Operation(summary = "평균 진료시간 바꾸기", description = "예상 대기시간 = 대기 인원 × 평균 진료시간 ÷ 의사 수 (5분 단위 올림). 기본 5분.", security = [SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)])
    @ApiResponse(responseCode = "404", description = "없는 병원", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @PutMapping("/hospitals/{id}/consult-minutes")
    fun setConsultMinutes(
        @Parameter(hidden = true) @RequestHeader(AUTH_HEADER) authorization: String,
        @Parameter(description = "병원 id") @PathVariable id: Long,
        @Valid @RequestBody req: ConsultMinRequest,
    ): AdminHospitalResponse {
        adminAuth.checkHospital(adminAuth.adminFrom(authorization), id)
        return adminService.setAvgConsultMin(id, req.avgConsultMin, req.basis)
    }
}
