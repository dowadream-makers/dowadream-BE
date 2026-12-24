package kr.dowadream.member

import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.springframework.data.jpa.repository.JpaRepository
import java.time.Instant

@io.swagger.v3.oas.annotations.media.Schema(description = "가입 방법. LOCAL은 아이디·비밀번호, 나머지는 소셜 로그인 회사")
enum class AuthProvider { LOCAL, GOOGLE, KAKAO, NAVER }

@Entity
@Table(name = "member")
class Member(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null,
    var nickname: String,
    @Enumerated(EnumType.STRING)
    var authProvider: AuthProvider,
    var providerId: String,
    var largeText: Boolean = false,
    var createdAt: Instant = Instant.now(),
    var lastSeenAt: Instant? = null,
    var deletedAt: Instant? = null,
    /** 아이디·비밀번호 가입(LOCAL)만 채움 */
    var loginId: String? = null,
    var passwordHash: String? = null,
    var email: String? = null,
    /** 생활 도움에서 고른 역할: ELDER(어르신), STUDENT(학생 봉사자). null이면 아직 안 고름 */
    var role: String? = null,
    /** 학생만: 학교 이름, 학교 급(UNIV 대학교, HIGH 고등학교, MIDDLE 중학교) */
    var schoolName: String? = null,
    var schoolLevel: String? = null,
    /** 학생만: 운영자 확인 상태 PENDING, APPROVED, BLOCKED (HelperStatus) */
    var helperStatus: String? = null,
)

interface MemberRepository : JpaRepository<Member, Long> {
    fun findByAuthProviderAndProviderId(authProvider: AuthProvider, providerId: String): Member?
    fun findByLoginId(loginId: String): Member?
    fun findByEmail(email: String): Member?
    fun existsByLoginId(loginId: String): Boolean
    fun existsByEmail(email: String): Boolean
}
