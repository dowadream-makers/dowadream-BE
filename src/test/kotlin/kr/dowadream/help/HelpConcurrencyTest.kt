package kr.dowadream.help

import kr.dowadream.member.AuthProvider
import kr.dowadream.member.Member
import kr.dowadream.member.MemberRepository
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.data.repository.findByIdOrNull
import org.springframework.web.server.ResponseStatusException
import java.time.Instant
import java.util.UUID
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * 같은 요청을 동시에 바꿔도 서로 덮어쓰지 않아야 한다. 잠금은 실제 PostgreSQL에서만 확인할 수 있어 TEST_DATABASE_URL이 있을 때만 돈다 (CI에는 있음).
 * 시험용 회원과 요청을 남기므로 빈 DB를 쓴다.
 */
@EnabledIfEnvironmentVariable(named = "TEST_DATABASE_URL", matches = ".+")
@SpringBootTest(
    properties = [
        "spring.datasource.url=\${TEST_DATABASE_URL}",
        "spring.datasource.hikari.maximum-pool-size=20",
    ],
)
class HelpConcurrencyTest(
    @Autowired private val help: HelpService,
    @Autowired private val requests: HelpRequestRepository,
    @Autowired private val members: MemberRepository,
) {
    private fun member(role: String, status: String? = null) = members.save(
        Member(
            nickname = "시험", authProvider = AuthProvider.LOCAL, providerId = UUID.randomUUID().toString(),
            role = role, schoolName = "가대학교", schoolLevel = "UNIV", helperStatus = status,
        ),
    ).id!!

    private fun request(elder: Long) =
        requests.save(HelpRequest(requesterId = elder, kind = "HOSPITAL", place = "월계역 앞", meetAt = Instant.now().plusSeconds(3600))).id!!

    /** 모두 같은 순간에 시작하고 응답 코드를 돌려준다 */
    private fun together(vararg actions: () -> Unit): List<Int> = Executors.newFixedThreadPool(actions.size).use { pool ->
        val start = CyclicBarrier(actions.size)
        actions.map { action ->
            pool.submit<Int> {
                start.await()
                try {
                    action()
                    200
                } catch (e: ResponseStatusException) {
                    e.statusCode.value()
                }
            }
        }.map { it.get() }
    }

    @Test
    fun `학생 20명이 동시에 수락하면 한 명만 연결된다`() {
        val elder = member("ELDER")
        val students = List(20) { member("STUDENT", "APPROVED") }
        repeat(20) {
            val id = request(elder)
            val codes = together(*students.map { s -> { help.accept(s, id); Unit } }.toTypedArray())
            assertEquals(mapOf(200 to 1, 409 to 19), codes.groupingBy { it }.eachCount())
            assertEquals(students[codes.indexOf(200)], requests.findByIdOrNull(id)!!.helperId)
        }
    }

    @Test
    fun `수락과 취소가 겹쳐도 수락한 학생이 지워지지 않는다`() {
        val elder = member("ELDER")
        val student = member("STUDENT", "APPROVED")
        repeat(100) {
            val id = request(elder)
            val (accepted, canceled) = together({ help.accept(student, id) }, { help.cancelByRequester(elder, id) })
            val saved = requests.findByIdOrNull(id)!!
            assertEquals(200, canceled)
            assertEquals("CANCELED", saved.status)
            assertEquals(if (accepted == 200) student else null, saved.helperId)
        }
    }

    @Test
    fun `운영자 연결과 취소가 겹쳐도 취소된 요청이 되살아나지 않는다`() {
        val elder = member("ELDER")
        val student = member("STUDENT", "APPROVED")
        repeat(100) {
            val id = request(elder)
            val (_, canceled) = together({ help.adminAssign(id, student) }, { help.cancelByRequester(elder, id) })
            assertEquals(200, canceled)
            assertEquals("CANCELED", requests.findByIdOrNull(id)!!.status)
        }
    }
}
