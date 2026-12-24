package kr.dowadream.member

import org.springframework.data.repository.findByIdOrNull
import org.springframework.http.HttpStatus
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import java.time.Instant

@Service
class MemberService(
    private val memberRepository: MemberRepository,
    private val jdbc: JdbcTemplate,
) {

    /** 소셜 로그인 성공 시: 처음이면 가입, 있으면 그대로. 탈퇴하면 회원 번호를 지우므로 다시 오면 새로 가입한다. */
    @Transactional
    fun signIn(provider: AuthProvider, providerId: String, nickname: String?): Member {
        val now = Instant.now()
        val member = memberRepository.findByAuthProviderAndProviderId(provider, providerId)
            ?: Member(nickname = defaultNickname(nickname), authProvider = provider, providerId = providerId, createdAt = now)
        member.lastSeenAt = now
        return memberRepository.save(member)
    }

    @Transactional
    fun me(memberId: Long): Member {
        val member = active(memberId)
        member.lastSeenAt = Instant.now()
        return member
    }

    @Transactional
    fun rename(memberId: Long, nickname: String): Member {
        val member = active(memberId)
        member.nickname = nickname.trim()
        return member
    }

    /**
     * 탈퇴: 누구인지 알 수 있는 정보를 모두 지운다. 이전에 탈퇴한 회원은 V15가 같은 방식으로 지웠다.
     * 도움 요청 줄은 상대 학생의 봉사 시간 기록이라 남기되 만날 곳·연락처·메모·좌표는 지운다.
     */
    @Transactional
    fun withdraw(memberId: Long) {
        val member = active(memberId)
        member.deletedAt = Instant.now()
        member.nickname = WITHDRAWN_NAME
        member.providerId = "withdrawn-$memberId"
        member.loginId = null
        member.passwordHash = null
        member.email = null
        member.role = null
        member.schoolName = null
        member.schoolLevel = null
        member.helperStatus = null
        memberRepository.saveAndFlush(member)
        jdbc.update("UPDATE help_request SET status = 'CANCELED' WHERE requester_id = ? AND status IN ('OPEN', 'MATCHED')", memberId)
        jdbc.update("UPDATE help_request SET place = '(탈퇴한 회원)', memo = NULL, contact = NULL, lat = NULL, lng = NULL WHERE requester_id = ?", memberId)
        // 학생이 탈퇴하면 약속한 도움은 다른 학생이 맡을 수 있게 돌려놓음
        jdbc.update("UPDATE help_request SET status = 'OPEN', helper_id = NULL, matched_at = NULL WHERE helper_id = ? AND status = 'MATCHED'", memberId)
        jdbc.update("UPDATE document_log SET member_id = NULL WHERE member_id = ?", memberId)
        jdbc.update("DELETE FROM member_favorite WHERE member_id = ?", memberId)
    }

    private fun active(memberId: Long): Member =
        memberRepository.findByIdOrNull(memberId)?.takeIf { it.deletedAt == null }
            ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED)

    private fun defaultNickname(nickname: String?) = nickname?.trim()?.take(20)?.ifBlank { null } ?: "도와드림 이용자"

    companion object {
        const val WITHDRAWN_NAME = "탈퇴한 회원"
    }
}
