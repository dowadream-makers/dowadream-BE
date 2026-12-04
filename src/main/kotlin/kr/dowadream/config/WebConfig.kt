package kr.dowadream.config

import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Configuration
import org.springframework.web.servlet.config.annotation.CorsRegistry
import org.springframework.web.servlet.config.annotation.InterceptorRegistry
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer

@Configuration
class WebConfig(
    @Value("\${app.cors.allowed-origins}") private val allowedOrigins: String,
    private val authRateLimit: AuthRateLimit,
) : WebMvcConfigurer {
    // 로그인·가입·찾기 POST는 IP마다 10분에 30번까지 (AuthRateLimit)
    override fun addInterceptors(registry: InterceptorRegistry) {
        registry.addInterceptor(authRateLimit).addPathPatterns(AuthRateLimit.PATHS)
    }

    // 프론트 주소만 허용. 여러 개면 쉼표로 구분.
    override fun addCorsMappings(registry: CorsRegistry) {
        registry.addMapping("/api/**")
            .allowedOrigins(*allowedOrigins.split(",").map { it.trim() }.toTypedArray())
            .allowedMethods("GET", "POST", "PUT", "DELETE")
    }
}
