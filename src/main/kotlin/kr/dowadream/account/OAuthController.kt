package kr.dowadream.account

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.media.ArraySchema
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.servlet.http.HttpServletResponse
import kr.dowadream.auth.MemberTokens
import kr.dowadream.common.ErrorResponse
import kr.dowadream.member.MemberService
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.core.env.Environment
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseCookie
import org.springframework.http.client.SimpleClientHttpRequestFactory
import org.springframework.util.LinkedMultiValueMap
import org.springframework.web.bind.annotation.CookieValue
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.client.RestClient
import org.springframework.web.server.ResponseStatusException
import org.springframework.web.util.UriComponentsBuilder
import tools.jackson.databind.JsonNode
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Duration
import java.util.Base64

/**
 * 소셜 로그인 (구글·카카오·네이버, OAuth 2.0 인가 코드 방식).
 * 1) 프론트가 브라우저를 /api/auth/{회사}/start 로 보냄 → 회사 로그인 화면
 * 2) 회사가 /api/auth/{회사}/callback?code=..&state=.. 로 돌려보냄
 * 3) 서버가 code로 회원 번호를 받아 가입/로그인 → 프론트 /login/callback#token=.. 로 보냄
 * 토큰은 주소의 # 뒤에 넣어서 서버 로그·Referer에 남지 않게 한다.
 */
@Tag(
    name = "소셜 로그인",
    description = "카카오·네이버·구글 로그인. start·callback은 JSON이 아니라 브라우저 이동(302)이라 Swagger의 Try it out으론 안 되고, " +
        "브라우저 주소창에 /api/auth/kakao/start 처럼 직접 열어야 합니다.",
)
@RestController
@RequestMapping("/api/auth")
class OAuthController(
    private val env: Environment,
    private val memberService: MemberService,
    private val memberTokens: MemberTokens,
    @Value("\${app.auth.backend-url}") private val backendUrl: String,
    @Value("\${app.auth.frontend-url}") private val frontendUrl: String,
) {
    private val log = LoggerFactory.getLogger(javaClass)
    private val random = SecureRandom()
    private val restClient = RestClient.builder()
        .requestFactory(
            SimpleClientHttpRequestFactory().apply {
                setConnectTimeout(Duration.ofSeconds(10))
                setReadTimeout(Duration.ofSeconds(10))
            },
        )
        .build()

    /** 키가 설정된 회사만 (프론트가 버튼을 보여 줄지 정함) */
    @Operation(summary = "쓸 수 있는 소셜 로그인 목록", description = "서버에 키가 설정된 회사만 돌려줍니다. 프론트는 이 목록에 있는 버튼만 보여 줍니다.")
    @ApiResponse(
        responseCode = "200",
        description = "회사 이름 목록",
        content = [Content(array = ArraySchema(schema = Schema(type = "string", allowableValues = ["google", "kakao", "naver"]), arraySchema = Schema(example = "[\"kakao\", \"naver\", \"google\"]")))],
    )
    @GetMapping("/providers")
    fun providers(): List<String> = OAuthProviders.ALL.filter { clientId(it).isNotBlank() }.map { it.provider.name.lowercase() }

    @Operation(
        summary = "소셜 로그인 시작 (브라우저 이동)",
        description = "프론트가 브라우저를 이 주소로 보내면 회사 로그인 화면으로 302 이동합니다. " +
            "로그인이 끝나면 프론트 /login/callback#token=<회원 토큰> (실패 시 #error=cancelled|state|failed)으로 돌아갑니다.",
    )
    @ApiResponse(responseCode = "302", description = "회사 로그인 화면으로 이동", content = [Content()])
    @ApiResponse(responseCode = "404", description = "지원하지 않거나 키가 설정되지 않은 회사", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @GetMapping("/{provider}/start")
    fun start(
        @Parameter(description = "소셜 로그인 회사 (소문자)", schema = Schema(allowableValues = ["google", "kakao", "naver"]), example = "kakao")
        @PathVariable provider: String,
        response: HttpServletResponse,
    ) {
        val spec = enabledSpec(provider)
        val state = ByteArray(24).also { random.nextBytes(it) }.let { Base64.getUrlEncoder().withoutPadding().encodeToString(it) }
        val url = UriComponentsBuilder.fromUriString(spec.authorizeUrl)
            .queryParam("response_type", "code")
            .queryParam("client_id", clientId(spec))
            .queryParam("redirect_uri", redirectUri(spec))
            .queryParam("state", state)
            .apply { if (spec.scope.isNotBlank()) queryParam("scope", spec.scope) }
            .encode()
            .build()
            .toUriString()
        response.addHeader(HttpHeaders.SET_COOKIE, stateCookie(state, Duration.ofMinutes(10)).toString())
        response.sendRedirect(url)
    }

    @Operation(
        summary = "소셜 로그인 콜백 (회사가 부름)",
        description = "각 회사 개발자 콘솔에 등록하는 Redirect URI입니다. 직접 부르지 않습니다. " +
            "처리 후 프론트 /login/callback#token=<회원 토큰> 또는 #error=cancelled|state|failed 로 302 이동합니다.",
    )
    @ApiResponse(responseCode = "302", description = "프론트 /login/callback 으로 이동", content = [Content()])
    @GetMapping("/{provider}/callback")
    fun callback(
        @Parameter(description = "소셜 로그인 회사 (소문자)", schema = Schema(allowableValues = ["google", "kakao", "naver"]), example = "kakao")
        @PathVariable provider: String,
        @Parameter(description = "회사가 준 인가 코드")
        @RequestParam(required = false) code: String?,
        @Parameter(description = "start에서 만든 위조 방지 값 (쿠키 값과 같아야 함)")
        @RequestParam(required = false) state: String?,
        @Parameter(description = "사용자가 취소하는 등 회사가 준 오류")
        @RequestParam(required = false) error: String?,
        @Parameter(hidden = true)
        @CookieValue(STATE_COOKIE, required = false) savedState: String?,
        response: HttpServletResponse,
    ) {
        response.addHeader(HttpHeaders.SET_COOKIE, stateCookie("", Duration.ZERO).toString())
        val result = try {
            val spec = enabledSpec(provider)
            when {
                error != null || code == null -> "error=cancelled"
                state == null || savedState == null || !MessageDigest.isEqual(state.toByteArray(), savedState.toByteArray()) -> "error=state"
                else -> {
                    val profile = fetchProfile(spec, code, state)
                    val member = memberService.signIn(spec.provider, profile.providerId, profile.nickname)
                    "token=${memberTokens.issue(member.id!!)}"
                }
            }
        } catch (e: Exception) {
            log.warn("소셜 로그인 실패 ({}): {}", provider, e.message)
            "error=failed"
        }
        response.sendRedirect("${frontendUrl.trimEnd('/')}/login/callback#$result")
    }

    private fun fetchProfile(spec: OAuthSpec, code: String, state: String): OAuthProfile {
        val form = LinkedMultiValueMap<String, String>().apply {
            add("grant_type", "authorization_code")
            add("client_id", clientId(spec))
            clientSecret(spec).takeIf { it.isNotBlank() }?.let { add("client_secret", it) }
            add("code", code)
            add("redirect_uri", redirectUri(spec))
            add("state", state)
        }
        val tokenRes = restClient.post().uri(spec.tokenUrl)
            .contentType(MediaType.APPLICATION_FORM_URLENCODED)
            .body(form)
            .retrieve()
            .body(JsonNode::class.java)
        val accessToken = tokenRes?.path("access_token")?.asString()?.ifBlank { null }
            ?: error("access_token 없음")
        val user = restClient.get().uri(spec.userUrl)
            .header(HttpHeaders.AUTHORIZATION, "Bearer $accessToken")
            .retrieve()
            .body(JsonNode::class.java)
        return user?.let(spec.parse) ?: error("회원 번호 없음")
    }

    private fun enabledSpec(name: String): OAuthSpec =
        OAuthProviders.of(name)?.takeIf { clientId(it).isNotBlank() }
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "지원하지 않는 로그인이에요.")

    private fun key(spec: OAuthSpec) = spec.provider.name.lowercase()
    private fun clientId(spec: OAuthSpec) = env.getProperty("app.oauth.${key(spec)}.client-id", "")
    private fun clientSecret(spec: OAuthSpec) = env.getProperty("app.oauth.${key(spec)}.client-secret", "")
    private fun redirectUri(spec: OAuthSpec) = "${backendUrl.trimEnd('/')}/api/auth/${key(spec)}/callback"

    private fun stateCookie(value: String, maxAge: Duration) = ResponseCookie.from(STATE_COOKIE, value)
        .httpOnly(true)
        .secure(backendUrl.startsWith("https"))
        .sameSite("Lax")
        .path("/api/auth")
        .maxAge(maxAge)
        .build()

    companion object {
        const val STATE_COOKIE = "dw_oauth_state"
    }
}
