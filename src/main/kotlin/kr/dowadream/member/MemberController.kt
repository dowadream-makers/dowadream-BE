package kr.dowadream.member

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import kr.dowadream.auth.MemberTokens
import kr.dowadream.common.ErrorResponse
import kr.dowadream.config.OpenApiConfig
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.time.Instant

@Schema(description = "내 회원 정보")
data class MeResponse(
    @field:Schema(description = "회원 id", example = "12")
    val id: Long,
    @field:Schema(description = "가입 때 적은 이름이나 소셜 계정에서 받은 이름(없으면 기본값)", example = "어르신")
    val nickname: String,
    @field:Schema(description = "가입 방법 (LOCAL = 아이디·비밀번호)")
    val provider: AuthProvider,
    @field:Schema(description = "아이디 (아이디·비밀번호로 가입한 회원만, 소셜 로그인은 null)", example = "dowa123", nullable = true)
    val loginId: String?,
    @field:Schema(description = "가입 시각", example = "2026-11-25T07:00:00Z")
    val createdAt: Instant,
)

@Schema(description = "닉네임 바꾸기")
data class NicknameRequest(
    @field:Schema(description = "새 닉네임 (1~20자)", example = "김순자")
    @field:NotBlank(message = "닉네임을 넣어 주세요.")
    @field:Size(max = 20, message = "닉네임은 20자까지 넣어 주세요.")
    val nickname: String,
)

@Tag(name = "회원", description = "로그인한 회원 본인 정보. Authorize의 bearerAuth에 회원 토큰을 넣고 시험하세요")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
@RestController
@RequestMapping("/api/me")
class MemberController(
    private val memberService: MemberService,
    private val memberTokens: MemberTokens,
) {
    @Operation(summary = "내 정보", description = "로그인 직후 회원 토큰이 맞는지 확인하고 이름을 보여 줄 때 씁니다.")
    @ApiResponse(responseCode = "200", description = "내 정보")
    @ApiResponse(responseCode = "401", description = "토큰이 없거나 틀리거나 만료, 또는 탈퇴한 회원", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @GetMapping
    fun me(@Parameter(hidden = true) @RequestHeader("Authorization") authorization: String): MeResponse {
        val m = memberService.me(memberTokens.memberIdFrom(authorization))
        return MeResponse(m.id!!, m.nickname, m.authProvider, m.loginId, m.createdAt)
    }

    @Operation(summary = "내 닉네임 바꾸기", description = "앱에서 '○○님'으로 부를 이름을 바꿉니다.")
    @ApiResponse(responseCode = "200", description = "바뀐 내 정보")
    @ApiResponse(responseCode = "400", description = "비었거나 20자보다 김", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @ApiResponse(responseCode = "401", description = "토큰이 없거나 틀림", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @PutMapping("/nickname")
    fun rename(
        @Parameter(hidden = true) @RequestHeader("Authorization") authorization: String,
        @Valid @RequestBody req: NicknameRequest,
    ): MeResponse {
        val m = memberService.rename(memberTokens.memberIdFrom(authorization), req.nickname)
        return MeResponse(m.id!!, m.nickname, m.authProvider, m.loginId, m.createdAt)
    }

    @Operation(summary = "회원 탈퇴", description = "탈퇴하고 이름·아이디·이메일·회원 번호·학교와 도움 요청의 연락처·만날 곳을 지웁니다. 되돌릴 수 없습니다. 이후 같은 토큰으로는 401이 납니다.")
    @ApiResponse(responseCode = "204", description = "탈퇴됨 (본문 없음)")
    @ApiResponse(responseCode = "401", description = "토큰이 없거나 틀림", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun withdraw(@Parameter(hidden = true) @RequestHeader("Authorization") authorization: String) {
        memberService.withdraw(memberTokens.memberIdFrom(authorization))
    }
}
