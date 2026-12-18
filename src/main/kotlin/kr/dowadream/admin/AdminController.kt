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
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.PositiveOrZero
import kr.dowadream.common.ErrorResponse
import kr.dowadream.config.OpenApiConfig
import kr.dowadream.member.AuthProvider
import kr.dowadream.member.NicknameRequest
import kr.dowadream.waiting.WaitingInfo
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
import java.time.Instant

@Schema(description = "운영자 로그인 요청")
data class AdminLoginRequest(
    @field:Schema(description = "운영자 아이디 (서버 환경변수 ADMIN_BOOTSTRAP_LOGIN)", example = "admin")
    @field:NotBlank(message = "아이디를 넣어 주세요.")
    val loginId: String,
    @field:Schema(description = "운영자 비밀번호", example = "change-me-please")
    @field:NotBlank(message = "비밀번호를 넣어 주세요.")
    val password: String,
)

@Schema(description = "운영자 토큰")
data class AdminTokenResponse(
    @field:Schema(description = "운영자 토큰(12시간). 이후 Authorization: Bearer <토큰> 으로 보냅니다")
    val token: String,
)

@Schema(description = "운영자 화면의 회원 한 명")
data class AdminMemberResponse(
    @field:Schema(description = "회원 id", example = "12")
    val id: Long,
    @field:Schema(description = "닉네임", example = "김순자")
    val nickname: String,
    @field:Schema(description = "가입 방법")
    val provider: AuthProvider,
    @field:Schema(description = "아이디 (아이디 가입만)", nullable = true, example = "dowa123")
    val loginId: String?,
    @field:Schema(description = "이메일 (아이디 가입만)", nullable = true, example = "grandma@example.com")
    val email: String?,
    @field:Schema(description = "가입 시각")
    val createdAt: Instant,
    @field:Schema(description = "마지막 접속 시각", nullable = true)
    val lastSeenAt: Instant?,
    @field:Schema(description = "탈퇴 시각 (탈퇴 회원만)", nullable = true)
    val deletedAt: Instant?,
)

@Schema(description = "운영자 화면의 병원 한 곳과 대기 상태")
data class AdminHospitalResponse(
    @field:Schema(description = "병원 id", example = "101")
    val id: Long,
    @field:Schema(description = "병원 이름", example = "월계연세의원")
    val name: String,
    @field:Schema(description = "종별", nullable = true, example = "의원")
    val typeName: String?,
    @field:Schema(description = "주소", nullable = true)
    val address: String?,
    @field:Schema(description = "의사 수 (공공데이터)", nullable = true, example = "2")
    val doctorTotal: Int?,
    @field:Schema(description = "환자 한 명 평균 진료시간(분). 예상 대기시간 계산에 씀", example = "5")
    val avgConsultMin: Double,
    @field:Schema(description = "직원이 입력한 대기 인원 (30분 동안 앱에 보임)", nullable = true, example = "4")
    val adminWaiting: Int?,
    @field:Schema(description = "직원 입력 시각", nullable = true)
    val adminUpdatedAt: Instant?,
    @field:Schema(description = "장치가 센 대기 인원 (3분 동안 앱에 보임)", nullable = true)
    val sensorWaiting: Int?,
    @field:Schema(description = "장치 값 시각", nullable = true)
    val sensorUpdatedAt: Instant?,
    @field:Schema(description = "지금 앱에 보이는 대기 정보. null이면 앱에는 '정보 없음'(전국 평균 참고)", nullable = true)
    val waiting: WaitingInfo?,
)

@Schema(description = "직원이 센 대기 인원")
data class WaitingRequest(
    @field:Schema(description = "대기 인원 (0~200). null이면 입력값을 지움", nullable = true, example = "4")
    @field:PositiveOrZero(message = "대기 인원은 0 이상으로 넣어 주세요.")
    @field:Max(200, message = "대기 인원은 200명까지 넣을 수 있어요.")
    val people: Int?,
)

@Schema(description = "평균 진료시간 바꾸기")
data class ConsultMinRequest(
    @field:Schema(description = "환자 한 명 평균 진료시간(분, 1~60)", example = "6")
    @field:DecimalMin("1", message = "평균 진료시간은 1~60분으로 넣어 주세요.")
    @field:DecimalMax("60", message = "평균 진료시간은 1~60분으로 넣어 주세요.")
    val avgConsultMin: Double,
    @field:Schema(description = "무엇으로 맞췄는지 (병원 페이지에서 보냄, 없으면 숫자로 적은 것)", nullable = true)
    @field:Valid
    val basis: ConsultBasis? = null,
)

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
