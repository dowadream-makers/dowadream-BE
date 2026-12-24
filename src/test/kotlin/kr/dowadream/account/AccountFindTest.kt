package kr.dowadream.account

import kr.dowadream.member.AuthProvider
import kr.dowadream.member.Member
import kr.dowadream.member.MemberRepository
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito
import org.springframework.web.server.ResponseStatusException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** 아이디·비밀번호 찾기로 남의 이메일이 가입돼 있는지 알아낼 수 없어야 한다 */
class AccountFindTest {
    private val members = Mockito.mock(MemberRepository::class.java)
    private val mailer = Mockito.mock(AccountMailer::class.java)
    private val service = AccountService(members, EmailCodes(), mailer, LoginAttempts())

    @Test
    fun `가입하지 않은 이메일도 똑같이 받고 메일은 안 보냄`() {
        service.sendFindIdCode("none@b.kr")
        service.sendResetCode("nobody", "none@b.kr")
        Thread.sleep(100)
        Mockito.verify(mailer, Mockito.times(2)).requireReady()
        Mockito.verifyNoMoreInteractions(mailer)
        // 바로 다시 받으면 가입한 이메일과 똑같이 429
        assertEquals(429, assertFailsWith<ResponseStatusException> { service.sendFindIdCode("none@b.kr") }.statusCode.value())
    }

    @Test
    fun `인증번호 없이는 아이디와 이메일이 맞는지 알려 주지 않음`() {
        Mockito.`when`(members.findByLoginId(anyString())).thenReturn(Member(id = 1, nickname = "가", authProvider = AuthProvider.LOCAL, providerId = "p", loginId = "dowa", email = "a@b.kr"))
        val right = assertFailsWith<ResponseStatusException> { service.resetPassword("dowa", "a@b.kr", "000000", "newpass12") }
        val wrong = assertFailsWith<ResponseStatusException> { service.resetPassword("dowa", "x@b.kr", "000000", "newpass12") }
        assertEquals(right.reason, wrong.reason)
        assertEquals(400, wrong.statusCode.value())
    }
}
