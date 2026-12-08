package kr.dowadream.help

import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import java.math.BigDecimal
import java.time.Instant

/** 도움 종류 */
enum class HelpKind(val label: String) { HOSPITAL("병원 동행"), PAPER("서류 발급"), PHONE("휴대폰 사용"), OTHER("다른 도움") }

/**
 * 요청 상태: OPEN(학생 기다림) → MATCHED(학생 연결) → DONE(학생이 마침) → CONFIRMED(운영자 확인, 확인서 발급)
 * 어르신·운영자는 CONFIRMED 전이면 CANCELED로 바꿀 수 있다.
 */
enum class HelpStatus { OPEN, MATCHED, DONE, CONFIRMED, CANCELED }

@Entity
@Table(name = "help_request")
class HelpRequest(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null,
    var requesterId: Long,
    var kind: String,
    var memo: String? = null,
    var place: String,
    var lat: Double? = null,
    var lng: Double? = null,
    var meetAt: Instant,
    var contact: String? = null,
    var status: String = HelpStatus.OPEN.name,
    var helperId: Long? = null,
    var matchedAt: Instant? = null,
    var doneAt: Instant? = null,
    var confirmedAt: Instant? = null,
    var hours: BigDecimal? = null,
    var adminNote: String? = null,
    var createdAt: Instant = Instant.now(),
)

interface HelpRequestRepository : JpaRepository<HelpRequest, Long> {
    fun findByRequesterIdOrderByMeetAtDesc(requesterId: Long): List<HelpRequest>
    fun findByHelperIdOrderByMeetAtDesc(helperId: Long): List<HelpRequest>
    fun findByStatusAndMeetAtAfter(status: String, after: Instant): List<HelpRequest>
    fun findAllByOrderByCreatedAtDesc(): List<HelpRequest>

    /** 두 학생이 동시에 수락해도 한 명만 되게: 아직 OPEN일 때만 바꾸고, 바뀐 줄 수(0 또는 1)를 돌려줌 */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update HelpRequest r set r.status = 'MATCHED', r.helperId = :helperId, r.matchedAt = :now where r.id = :id and r.status = 'OPEN'")
    fun claim(id: Long, helperId: Long, now: Instant): Int
}
