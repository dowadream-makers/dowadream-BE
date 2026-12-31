package kr.dowadream.help

import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.LockModeType
import jakarta.persistence.Table
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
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

/** 학생 봉사자 확인 상태. 운영자가 APPROVED로 바꿔야 요청을 보고 수락할 수 있다 */
enum class HelperStatus { PENDING, APPROVED, BLOCKED }

/** 신고 이유 */
enum class ReportReason(val label: String) { NO_SHOW("약속한 때 오지 않음"), MONEY("돈이나 물건을 달라고 함"), RUDE("말이나 행동이 불편함"), OTHER("다른 문제") }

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
) {
    /** 아직 끝나지 않은 요청: 학생을 기다리거나 학생이 연결됨 */
    fun isActive(): Boolean = status == HelpStatus.OPEN.name || status == HelpStatus.MATCHED.name

    /** 연결된 학생을 떼고 다시 다른 학생을 기다림 */
    fun reopen() {
        status = HelpStatus.OPEN.name
        helperId = null
        matchedAt = null
    }
}

@Entity
@Table(name = "help_report")
class HelpReport(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null,
    var requestId: Long,
    var reporterId: Long,
    var reason: String,
    var createdAt: Instant = Instant.now(),
    var handledAt: Instant? = null,
)

interface HelpReportRepository : JpaRepository<HelpReport, Long> {
    fun existsByRequestIdAndReporterId(requestId: Long, reporterId: Long): Boolean
    fun findAllByOrderByCreatedAtDesc(): List<HelpReport>
}

interface HelpRequestRepository : JpaRepository<HelpRequest, Long> {
    fun findByRequesterIdOrderByMeetAtDesc(requesterId: Long): List<HelpRequest>
    fun findByHelperIdOrderByMeetAtDesc(helperId: Long): List<HelpRequest>
    fun findByStatusAndMeetAtAfter(status: String, after: Instant): List<HelpRequest>
    fun findAllByOrderByCreatedAtDesc(): List<HelpRequest>

    /** 상태를 바꾸기 전에 읽을 때: 그 줄을 잠가, 겹친 수락·취소가 서로의 값을 옛 값으로 덮어쓰지 않게 */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from HelpRequest r where r.id = :id")
    fun findForUpdate(id: Long): HelpRequest?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from HelpRequest r where r.helperId = :helperId and r.status = 'MATCHED' order by r.id")
    fun findMatchedForUpdate(helperId: Long): List<HelpRequest>

    /** 두 학생이 동시에 수락해도 한 명만 되게: 아직 OPEN일 때만 바꾸고, 바뀐 줄 수(0 또는 1)를 돌려줌 */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update HelpRequest r set r.status = 'MATCHED', r.helperId = :helperId, r.matchedAt = :now where r.id = :id and r.status = 'OPEN'")
    fun claim(id: Long, helperId: Long, now: Instant): Int
}
