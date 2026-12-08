package kr.dowadream.admin

import kr.dowadream.account.LoginAttempts
import kr.dowadream.auth.Jwt
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.data.repository.findByIdOrNull
import org.springframework.http.HttpStatus
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import tools.jackson.databind.ObjectMapper
import java.security.SecureRandom
import java.time.Duration
import java.util.Base64

/**
 * 운영자 로그인. 계정은 서버 환경변수 ADMIN_BOOTSTRAP_LOGIN / ADMIN_BOOTSTRAP_PASSWORD로 만든다.
 * 서버를 켤 때마다 이 값으로 계정을 만들거나 비밀번호를 맞춘다 (비밀번호를 바꾸려면 .env를 고치고 다시 켜기).
 * 운영자 토큰은 12시간, 회원 토큰과 비밀값은 같고 종류(typ=admin)로 구분한다.
 */
@Component
class AdminAuth(
    private val adminUserRepository: AdminUserRepository,
    private val loginAttempts: LoginAttempts,
    @Value("\${app.auth.jwt-secret:}") secret: String,
    @Value("\${app.admin.bootstrap-login:}") private val bootstrapLogin: String,
    @Value("\${app.admin.bootstrap-password:}") private val bootstrapPassword: String,
    objectMapper: ObjectMapper,
) : ApplicationRunner {
    private val log = LoggerFactory.getLogger(javaClass)
    private val jwt = Jwt(secret.ifBlank { temporarySecret() }, objectMapper)
    private val encoder = BCryptPasswordEncoder()

    @Transactional
    override fun run(args: ApplicationArguments) {
        val loginId = bootstrapLogin.trim().lowercase()
        if (loginId.isBlank() || bootstrapPassword.isBlank()) {
            log.info("ADMIN_BOOTSTRAP_LOGIN/PASSWORD가 없어 운영자 계정을 만들지 않았어요.")
            return
        }
        if (bootstrapPassword.length < 8) {
            log.warn("ADMIN_BOOTSTRAP_PASSWORD가 8자보다 짧아 운영자 계정을 만들지 않았어요.")
            return
        }
        val admin = adminUserRepository.findByLoginId(loginId)
        if (admin == null) {
            adminUserRepository.save(AdminUser(loginId = loginId, passwordHash = encoder.encode(bootstrapPassword)!!))
            log.info("운영자 계정 {}을(를) 만들었어요.", loginId)
        } else if (!encoder.matches(bootstrapPassword, admin.passwordHash)) {
            admin.passwordHash = encoder.encode(bootstrapPassword)!!
            log.info("운영자 계정 {}의 비밀번호를 환경변수 값으로 바꿨어요.", loginId)
        }
    }

    fun login(loginId: String, password: String): String {
        val key = "admin:" + loginId.trim().lowercase()
        loginAttempts.checkNotLocked(key)
        val admin = adminUserRepository.findByLoginId(loginId.trim().lowercase())
        if (admin == null || !encoder.matches(password, admin.passwordHash)) {
            loginAttempts.failed(key)
            throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "아이디나 비밀번호가 맞지 않아요.")
        }
        loginAttempts.succeeded(key)
        return jwt.issue(admin.id.toString(), TYPE, TTL)
    }

    /** "Bearer <토큰>" → 운영자. 토큰이 틀렸거나 계정이 지워졌으면 401 */
    fun adminFrom(authorization: String): AdminUser {
        val id = jwt.verify(authorization.removePrefix("Bearer ").trim(), TYPE)?.toLongOrNull()
        return id?.let { adminUserRepository.findByIdOrNull(it) }
            ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "운영자 로그인이 필요해요.")
    }

    /** 전체 관리자만 (회원 관리, 병원 계정 만들기). 병원 계정이면 403 */
    fun superFrom(authorization: String): AdminUser {
        val admin = adminFrom(authorization)
        if (admin.hospitalId != null) throw ResponseStatusException(HttpStatus.FORBIDDEN, "전체 관리자만 쓸 수 있어요.")
        return admin
    }

    /** 이 병원을 다룰 수 있는지. 병원 계정은 자기 병원만 */
    fun checkHospital(admin: AdminUser, hospitalId: Long) {
        if (admin.hospitalId != null && admin.hospitalId != hospitalId) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "다른 병원은 관리할 수 없어요.")
        }
    }

    fun encode(password: String): String = encoder.encode(password)!!

    private fun temporarySecret(): String {
        val bytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
        return Base64.getEncoder().encodeToString(bytes)
    }

    companion object {
        const val TYPE = "admin"
        val TTL: Duration = Duration.ofHours(12)
    }
}
