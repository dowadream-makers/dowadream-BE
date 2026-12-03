package kr.dowadream.config

import io.swagger.v3.oas.models.Components
import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.info.Info
import io.swagger.v3.oas.models.security.SecurityScheme
import io.swagger.v3.oas.models.servers.Server
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

/**
 * Swagger UI(/swagger-ui/index.html) 첫 화면 설명과 인증 버튼(Authorize).
 * - bearerAuth: 회원 토큰. /api/me 처럼 로그인이 필요한 API
 * - deviceKey: 장치 키(X-Device-Key). 장치 보고 API
 */
@Configuration
class OpenApiConfig(
    @Value("\${app.auth.backend-url}") private val backendUrl: String,
) {
    @Bean
    fun openApi(): OpenAPI = OpenAPI()
        .info(
            Info()
                .title("도와드림 API")
                .version("v1")
                .description(
                    """
                    노원구 병원 찾기·대기 현황 서비스 '도와드림'의 백엔드 API입니다.

                    - 공통 규칙(JSON 모양, 오류, 날짜): 저장소 `docs/api-conventions.md`
                    - 오류는 모두 `ErrorResponse` 모양으로 옵니다 (`status`, `code`, `message`, `path`, `timestamp`).
                    - 로그인이 필요한 API는 오른쪽 위 **Authorize** 에 회원 토큰을 넣고 시험하세요 ("Bearer " 없이 토큰만).
                      회원 토큰은 소셜 로그인 후 프론트 주소 `/login/callback#token=...` 에서 얻습니다.
                    """.trimIndent(),
                ),
        )
        // Cloudflare 터널 뒤에서도 Try it out 요청이 https 주소로 가도록 공개 주소를 직접 적는다.
        .addServersItem(Server().url(backendUrl.trimEnd('/')).description("이 서버"))
        .components(
            Components()
                .addSecuritySchemes(
                    BEARER_AUTH,
                    SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")
                        .description("회원 토큰 (유효기간 30일)"),
                )
                .addSecuritySchemes(
                    DEVICE_KEY,
                    SecurityScheme().type(SecurityScheme.Type.APIKEY).`in`(SecurityScheme.In.HEADER).name("X-Device-Key")
                        .description("장치마다 발급한 키"),
                ),
        )

    companion object {
        const val BEARER_AUTH = "bearerAuth"
        const val DEVICE_KEY = "deviceKey"
    }
}
