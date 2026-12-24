package kr.dowadream.account

import org.slf4j.LoggerFactory
import org.springframework.beans.factory.ObjectProvider
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpStatus
import org.springframework.mail.SimpleMailMessage
import org.springframework.mail.javamail.JavaMailSender
import org.springframework.stereotype.Component
import org.springframework.web.server.ResponseStatusException

/**
 * 인증번호 메일. SPRING_MAIL_HOST 등 메일 설정이 없으면 보내지 않고 503 (docs/account-login.md)
 */
@Component
class AccountMailer(
    private val mailSender: ObjectProvider<JavaMailSender>,
    @Value("\${app.mail.from:}") private val fromAddress: String,
    @Value("\${spring.mail.username:}") private val username: String,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    /** 메일 설정이 없으면 503. 가입 여부와 상관없이 먼저 확인한다 */
    fun requireReady() {
        mailSender.ifAvailable ?: throw ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "이메일 보내기가 아직 준비되지 않았어요. 관리자에게 알려 주세요.")
    }

    fun sendCode(to: String, purpose: EmailCodes.Purpose, code: String) {
        val sender = mailSender.ifAvailable
            ?: throw ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "이메일 보내기가 아직 준비되지 않았어요. 관리자에게 알려 주세요.")
        val what = when (purpose) {
            EmailCodes.Purpose.FIND_ID -> "아이디 찾기"
            EmailCodes.Purpose.RESET_PASSWORD -> "비밀번호 다시 만들기"
        }
        val message = SimpleMailMessage().apply {
            fromAddress.ifBlank { username }.takeIf { it.isNotBlank() }?.let { setFrom(it) }
            setTo(to)
            subject = "[도와드림] $what 인증번호 $code"
            text = """
                |도와드림 $what 인증번호입니다.
                |
                |    $code
                |
                |화면에 이 6자리 숫자를 넣어 주세요. 10분 동안 쓸 수 있어요.
                |직접 요청하지 않았다면 이 메일은 무시하셔도 됩니다.
            """.trimMargin()
        }
        try {
            sender.send(message)
        } catch (e: Exception) {
            log.warn("인증번호 메일 보내기 실패: {}", e.message)
            throw ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "메일을 보내지 못했어요. 잠시 뒤 다시 시도해 주세요.")
        }
    }
}
