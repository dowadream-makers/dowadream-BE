package kr.dowadream.account

import kr.dowadream.member.AuthProvider
import kr.dowadream.member.Member
import kr.dowadream.member.MemberRepository
import org.springframework.http.HttpStatus
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import java.time.Instant
import java.util.UUID

/** 아이디·비밀번호 가입과 로그인, 이메일 인증번호로 아이디·비밀번호 찾기 */
@Service
class AccountService(
    private val memberRepository: MemberRepository,
    private val emailCodes: EmailCodes,
    private val mailer: AccountMailer,
    private val loginAttempts: LoginAttempts,
) {
    private val encoder = BCryptPasswordEncoder()

    fun isLoginIdAvailable(loginId: String) = !memberRepository.existsByLoginId(normalize(loginId))

    @Transactional
    fun signUp(loginId: String, password: String, email: String, nickname: String?): Member {
        val id = normalize(loginId)
        val mail = normalize(email)
        if (memberRepository.existsByLoginId(id)) throw conflict("이미 쓰고 있는 아이디예요. 다른 아이디를 넣어 주세요.")
        if (memberRepository.existsByEmail(mail)) throw conflict("이 이메일로 가입한 아이디가 있어요. 아이디 찾기를 해 주세요.")
        val now = Instant.now()
        return memberRepository.save(
            Member(
                nickname = nickname?.trim()?.take(20)?.ifBlank { null } ?: "도와드림 이용자",
                authProvider = AuthProvider.LOCAL,
                providerId = UUID.randomUUID().toString(),
                createdAt = now,
                lastSeenAt = now,
                loginId = id,
                passwordHash = encoder.encode(password),
                email = mail,
            ),
        )
    }

    @Transactional
    fun login(loginId: String, password: String): Member {
        val id = normalize(loginId)
        loginAttempts.checkNotLocked(id)
        val member = memberRepository.findByLoginId(id)
        if (member?.passwordHash == null || !encoder.matches(password, member.passwordHash)) {
            loginAttempts.failed(id)
            throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "아이디나 비밀번호가 맞지 않아요.")
        }
        loginAttempts.succeeded(id)
        member.lastSeenAt = Instant.now()
        return member
    }

    /** 아이디 찾기 1단계: 가입한 이메일로 인증번호 보내기 */
    fun sendFindIdCode(email: String) {
        val mail = normalize(email)
        send(EmailCodes.Purpose.FIND_ID, mail, registered = memberRepository.existsByEmail(mail))
    }

    /** 아이디 찾기 2단계: 인증번호가 맞으면 아이디를 알려 줌 */
    fun findId(email: String, code: String): Member {
        val mail = normalize(email)
        emailCodes.verify(EmailCodes.Purpose.FIND_ID, mail, code)
        return memberRepository.findByEmail(mail) ?: throw notFound("이 이메일로 가입한 아이디가 없어요.")
    }

    /** 비밀번호 찾기 1단계: 아이디와 이메일이 맞으면 인증번호 보내기 */
    fun sendResetCode(loginId: String, email: String) {
        val mail = normalize(email)
        send(EmailCodes.Purpose.RESET_PASSWORD, mail, registered = findOwner(loginId, mail) != null)
    }

    /** 비밀번호 찾기 2단계: 인증번호가 맞으면 새 비밀번호로 바꿈 */
    @Transactional
    fun resetPassword(loginId: String, email: String, code: String, newPassword: String) {
        val mail = normalize(email)
        emailCodes.verify(EmailCodes.Purpose.RESET_PASSWORD, mail, code)
        val member = findOwner(loginId, mail) ?: throw notFound("아이디와 이메일이 맞지 않아요. 다시 확인해 주세요.")
        member.passwordHash = encoder.encode(newPassword)
        loginAttempts.succeeded(member.loginId!!)
    }

    private fun findOwner(loginId: String, mail: String): Member? =
        memberRepository.findByLoginId(normalize(loginId))?.takeIf { it.email == mail }

    /**
     * 가입하지 않은 이메일이어도 똑같이 답한다(남의 이메일로 가입 여부를 알아내지 못하게).
     * 메일 보내는 시간으로도 구별되지 않게 메일은 뒤에서 보내고, 실패하면 바로 다시 받을 수 있게 번호를 지운다.
     */
    private fun send(purpose: EmailCodes.Purpose, mail: String, registered: Boolean) {
        mailer.requireReady()
        val code = emailCodes.issue(purpose, mail)
        if (!registered) return
        Thread.startVirtualThread {
            runCatching { mailer.sendCode(mail, purpose, code) }.onFailure { emailCodes.cancel(purpose, mail) }
        }
    }

    private fun normalize(value: String) = value.trim().lowercase()
    private fun conflict(message: String) = ResponseStatusException(HttpStatus.CONFLICT, message)
    private fun notFound(message: String) = ResponseStatusException(HttpStatus.NOT_FOUND, message)
}
