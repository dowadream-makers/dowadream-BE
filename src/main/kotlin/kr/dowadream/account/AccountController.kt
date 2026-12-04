package kr.dowadream.account

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import jakarta.validation.constraints.Email
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import kr.dowadream.auth.MemberTokens
import kr.dowadream.common.ErrorResponse
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.time.Instant

private const val LOGIN_ID_REGEX = "^[A-Za-z0-9_]{4,20}$"
private const val LOGIN_ID_RULE = "영문·숫자 4~20자로 넣어 주세요."
private const val PASSWORD_RULE = "비밀번호는 8~64자로 넣어 주세요."
private const val EMAIL_RULE = "이메일 주소를 바르게 넣어 주세요."

@Schema(description = "회원가입 요청")
data class SignUpRequest(
    @field:Schema(description = "아이디 (영문·숫자·_ 4~20자, 대소문자 구분 없음)", example = "dowa123")
    @field:Pattern(regexp = LOGIN_ID_REGEX, message = LOGIN_ID_RULE)
    val loginId: String,
    @field:Schema(description = "비밀번호 (8~64자)", example = "nowon2026")
    @field:Size(min = 8, max = 64, message = PASSWORD_RULE)
    val password: String,
    @field:Schema(description = "아이디·비밀번호를 잊었을 때 인증번호를 받을 이메일 (한 이메일에 아이디 하나)", example = "grandma@example.com")
    @field:NotBlank(message = EMAIL_RULE)
    @field:Email(message = EMAIL_RULE)
    @field:Size(max = 100, message = EMAIL_RULE)
    val email: String,
    @field:Schema(description = "부를 이름 (없으면 '도와드림 이용자')", example = "김순자", nullable = true)
    @field:Size(max = 20, message = "이름은 20자까지 넣어 주세요.")
    val nickname: String? = null,
)

@Schema(description = "아이디 로그인 요청")
data class LoginRequest(
    @field:Schema(description = "아이디", example = "dowa123")
    @field:NotBlank(message = "아이디를 넣어 주세요.")
    val loginId: String,
    @field:Schema(description = "비밀번호", example = "nowon2026")
    @field:NotBlank(message = "비밀번호를 넣어 주세요.")
    val password: String,
)

@Schema(description = "회원 토큰")
data class TokenResponse(
    @field:Schema(description = "회원 토큰(30일). 이후 Authorization: Bearer <토큰> 으로 보냅니다")
    val token: String,
)

@Schema(description = "아이디를 쓸 수 있는지")
data class LoginIdAvailableResponse(
    @field:Schema(description = "true면 아직 아무도 안 쓰는 아이디", example = "true")
    val available: Boolean,
)

@Schema(description = "아이디 찾기 인증번호 받기")
data class FindIdCodeRequest(
    @field:Schema(description = "가입할 때 넣은 이메일", example = "grandma@example.com")
    @field:NotBlank(message = EMAIL_RULE)
    @field:Email(message = EMAIL_RULE)
    val email: String,
)

@Schema(description = "아이디 찾기")
data class FindIdRequest(
    @field:Schema(description = "가입할 때 넣은 이메일", example = "grandma@example.com")
    @field:NotBlank(message = EMAIL_RULE)
    @field:Email(message = EMAIL_RULE)
    val email: String,
    @field:Schema(description = "메일로 받은 6자리 인증번호", example = "123456")
    @field:Pattern(regexp = "^\\s*\\d{6}\\s*$", message = "인증번호 6자리 숫자를 넣어 주세요.")
    val code: String,
)

@Schema(description = "찾은 아이디")
data class FindIdResponse(
    @field:Schema(description = "아이디", example = "dowa123")
    val loginId: String,
    @field:Schema(description = "가입 시각", example = "2026-12-04T01:00:00Z")
    val createdAt: Instant,
)

@Schema(description = "비밀번호 찾기 인증번호 받기")
data class ResetCodeRequest(
    @field:Schema(description = "아이디", example = "dowa123")
    @field:NotBlank(message = "아이디를 넣어 주세요.")
    val loginId: String,
    @field:Schema(description = "가입할 때 넣은 이메일", example = "grandma@example.com")
    @field:NotBlank(message = EMAIL_RULE)
    @field:Email(message = EMAIL_RULE)
    val email: String,
)

@Schema(description = "새 비밀번호 만들기")
data class ResetPasswordRequest(
    @field:Schema(description = "아이디", example = "dowa123")
    @field:NotBlank(message = "아이디를 넣어 주세요.")
    val loginId: String,
    @field:Schema(description = "가입할 때 넣은 이메일", example = "grandma@example.com")
    @field:NotBlank(message = EMAIL_RULE)
    @field:Email(message = EMAIL_RULE)
    val email: String,
    @field:Schema(description = "메일로 받은 6자리 인증번호", example = "123456")
    @field:Pattern(regexp = "^\\s*\\d{6}\\s*$", message = "인증번호 6자리 숫자를 넣어 주세요.")
    val code: String,
    @field:Schema(description = "새 비밀번호 (8~64자)", example = "nowon2027")
    @field:Size(min = 8, max = 64, message = PASSWORD_RULE)
    val newPassword: String,
)

@Tag(
    name = "아이디 로그인",
    description = "아이디·비밀번호 회원가입·로그인, 이메일 인증번호로 아이디 찾기·비밀번호 다시 만들기. " +
        "인증번호 메일은 서버에 메일 설정(SPRING_MAIL_*)이 있어야 보내지고, 없으면 503입니다.",
)
@RestController
@RequestMapping("/api/auth")
class AccountController(
    private val accountService: AccountService,
    private val memberTokens: MemberTokens,
) {
    @Operation(summary = "아이디 중복 확인", description = "회원가입 화면에서 아이디를 쓸 수 있는지 미리 봅니다.")
    @ApiResponse(responseCode = "200", description = "확인 결과")
    @GetMapping("/login-id/available")
    fun loginIdAvailable(
        @Parameter(description = "확인할 아이디", example = "dowa123") @RequestParam loginId: String,
    ) = LoginIdAvailableResponse(accountService.isLoginIdAvailable(loginId))

    @Operation(summary = "회원가입", description = "아이디·비밀번호·이메일로 가입하고 바로 로그인한 회원 토큰을 돌려줍니다.")
    @ApiResponse(responseCode = "201", description = "가입됨")
    @ApiResponse(responseCode = "400", description = "아이디·비밀번호·이메일 형식이 틀림", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @ApiResponse(responseCode = "409", description = "이미 쓰는 아이디나 이메일", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @PostMapping("/signup")
    @ResponseStatus(HttpStatus.CREATED)
    fun signUp(@Valid @RequestBody req: SignUpRequest): TokenResponse {
        val member = accountService.signUp(req.loginId, req.password, req.email, req.nickname)
        return TokenResponse(memberTokens.issue(member.id!!))
    }

    @Operation(summary = "아이디 로그인", description = "비밀번호를 5번 틀리면 그 아이디는 5분 동안 429가 납니다.")
    @ApiResponse(responseCode = "200", description = "로그인됨")
    @ApiResponse(responseCode = "401", description = "아이디나 비밀번호가 틀림", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @ApiResponse(responseCode = "429", description = "여러 번 틀려 잠시 막힘", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @PostMapping("/login")
    fun login(@Valid @RequestBody req: LoginRequest): TokenResponse {
        val member = accountService.login(req.loginId, req.password)
        return TokenResponse(memberTokens.issue(member.id!!))
    }

    @Operation(summary = "아이디 찾기: 인증번호 받기", description = "가입한 이메일로 6자리 인증번호(10분 유효)를 보냅니다. 같은 이메일로 다시 받기는 1분 뒤부터.")
    @ApiResponse(responseCode = "204", description = "메일 보냄 (본문 없음)")
    @ApiResponse(responseCode = "404", description = "그 이메일로 가입한 아이디가 없음", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @ApiResponse(responseCode = "429", description = "1분 안에 다시 요청함", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @ApiResponse(responseCode = "503", description = "서버에 메일 설정이 없거나 메일 보내기 실패", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @PostMapping("/find-id/code")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun findIdCode(@Valid @RequestBody req: FindIdCodeRequest) = accountService.sendFindIdCode(req.email)

    @Operation(summary = "아이디 찾기: 아이디 보기", description = "인증번호가 맞으면 아이디를 알려 줍니다. 5번 틀리면 인증번호를 다시 받아야 해요.")
    @ApiResponse(responseCode = "200", description = "찾은 아이디")
    @ApiResponse(responseCode = "400", description = "인증번호가 틀리거나 시간이 지남", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @PostMapping("/find-id")
    fun findId(@Valid @RequestBody req: FindIdRequest): FindIdResponse {
        val member = accountService.findId(req.email, req.code)
        return FindIdResponse(member.loginId!!, member.createdAt)
    }

    @Operation(summary = "비밀번호 찾기: 인증번호 받기", description = "아이디와 가입 이메일이 맞으면 그 이메일로 6자리 인증번호를 보냅니다.")
    @ApiResponse(responseCode = "204", description = "메일 보냄 (본문 없음)")
    @ApiResponse(responseCode = "404", description = "아이디와 이메일이 맞지 않음", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @ApiResponse(responseCode = "429", description = "1분 안에 다시 요청함", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @ApiResponse(responseCode = "503", description = "서버에 메일 설정이 없거나 메일 보내기 실패", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @PostMapping("/password-reset/code")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun resetCode(@Valid @RequestBody req: ResetCodeRequest) = accountService.sendResetCode(req.loginId, req.email)

    @Operation(summary = "비밀번호 찾기: 새 비밀번호 만들기", description = "인증번호가 맞으면 새 비밀번호로 바꿉니다. 이후 새 비밀번호로 로그인하세요.")
    @ApiResponse(responseCode = "204", description = "바뀜 (본문 없음)")
    @ApiResponse(responseCode = "400", description = "인증번호가 틀리거나 시간이 지남, 새 비밀번호 형식이 틀림", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @ApiResponse(responseCode = "404", description = "아이디와 이메일이 맞지 않음", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @PostMapping("/password-reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun resetPassword(@Valid @RequestBody req: ResetPasswordRequest) =
        accountService.resetPassword(req.loginId, req.email, req.code, req.newPassword)
}
