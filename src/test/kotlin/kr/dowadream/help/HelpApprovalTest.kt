package kr.dowadream.help

import kr.dowadream.member.AuthProvider
import kr.dowadream.member.Member
import kr.dowadream.member.MemberRepository
import kr.dowadream.member.MemberService
import org.mockito.Mockito
import org.springframework.web.server.ResponseStatusException
import java.time.Instant
import java.util.Optional
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** 운영자가 승인하지 않은 학생은 어르신 요청을 보거나 맡을 수 없어야 한다 */
class HelpApprovalTest {
    private val repo = Mockito.mock(HelpRequestRepository::class.java)
    private val members = Mockito.mock(MemberRepository::class.java)
    private val memberService = Mockito.mock(MemberService::class.java)
    private val reports = Mockito.mock(HelpReportRepository::class.java)
    private val help = HelpService(repo, members, memberService, reports)

    private fun member(id: Long, role: String?, status: String? = null) =
        Member(id = id, nickname = "회원$id", authProvider = AuthProvider.LOCAL, providerId = "p$id", role = role, schoolName = "가대학교", schoolLevel = "UNIV", helperStatus = status).also {
            Mockito.`when`(memberService.me(id)).thenReturn(it)
            Mockito.`when`(members.findById(id)).thenReturn(Optional.of(it))
        }

    private fun request(status: HelpStatus, helperId: Long? = null) =
        HelpRequest(id = 10, requesterId = 1, kind = "HOSPITAL", place = "월계역 앞", meetAt = Instant.now().plusSeconds(3600), contact = "010-1234-5678", status = status.name, helperId = helperId)
            .also {
                Mockito.`when`(repo.findById(10)).thenReturn(Optional.of(it))
                Mockito.`when`(repo.findForUpdate(10)).thenReturn(it)
            }

    private fun code(block: () -> Unit) = assertFailsWith<ResponseStatusException> { block() }.statusCode.value()

    @Test
    fun `승인 전이거나 막힌 학생은 목록도 수락도 안 된다`() {
        request(HelpStatus.OPEN)
        listOf(null, "PENDING", "BLOCKED").forEachIndexed { i, status ->
            val id = 20L + i
            member(id, "STUDENT", status)
            assertEquals(403, code { help.open(id, null, null) })
            assertEquals(403, code { help.accept(id, 10) })
            assertEquals(400, code { help.adminAssign(10, id) })
        }
    }

    @Test
    fun `학생으로 등록하거나 학교를 바꾸면 확인을 기다리고 막힌 회원은 역할을 바꿔도 막힌 채다`() {
        val new = member(2, null)
        assertEquals("PENDING", help.setProfile(2, HelpProfileRequest("STUDENT", "가대학교", "UNIV")).helperStatus)
        new.helperStatus = "APPROVED"
        assertEquals("APPROVED", help.setProfile(2, HelpProfileRequest("STUDENT", "가대학교", "UNIV")).helperStatus)
        assertEquals("PENDING", help.setProfile(2, HelpProfileRequest("STUDENT", "나대학교", "UNIV")).helperStatus)
        new.helperStatus = "BLOCKED"
        assertNull(help.setProfile(2, HelpProfileRequest("ELDER")).helperStatus)
        assertEquals("BLOCKED", help.setProfile(2, HelpProfileRequest("STUDENT", "다대학교", "UNIV")).helperStatus)
    }

    @Test
    fun `막으면 약속한 도움은 다른 학생을 기다리고 연락처도 안 보인다`() {
        member(3, "STUDENT", "APPROVED")
        val r = request(HelpStatus.MATCHED, helperId = 3)
        Mockito.`when`(repo.findByHelperIdOrderByMeetAtDesc(3)).thenReturn(listOf(r))
        Mockito.`when`(repo.findMatchedForUpdate(3)).thenReturn(listOf(r))
        assertEquals("010-1234-5678", help.activities(3).single().contact)
        help.adminSetHelperStatus(3, HelperStatus.BLOCKED)
        assertEquals("OPEN", r.status)
        assertNull(r.helperId)
        assertNull(help.activities(3).single().contact)
    }

    @Test
    fun `신고는 연결된 두 사람만 할 수 있다`() {
        member(1, "ELDER"); member(3, "STUDENT", "APPROVED"); member(4, "STUDENT", "APPROVED")
        request(HelpStatus.OPEN)
        assertEquals(409, code { help.report(1, 10, HelpReportRequest("RUDE")) })
        request(HelpStatus.MATCHED, helperId = 3)
        assertEquals(404, code { help.report(4, 10, HelpReportRequest("RUDE")) })
        help.report(1, 10, HelpReportRequest("RUDE"))
        Mockito.`when`(reports.existsByRequestIdAndReporterId(10, 1)).thenReturn(true)
        help.report(1, 10, HelpReportRequest("RUDE"))
        Mockito.verify(reports, Mockito.times(1)).save(Mockito.any(HelpReport::class.java))
    }
}
