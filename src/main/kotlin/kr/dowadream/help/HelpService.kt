package kr.dowadream.help

import kr.dowadream.member.Member
import kr.dowadream.member.MemberRepository
import kr.dowadream.member.MemberService
import org.springframework.data.repository.findByIdOrNull
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import java.math.BigDecimal
import java.time.Clock
import java.time.Duration
import java.time.Instant
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 생활 도움 요청 ↔ 학생 봉사 연결 (12/7 회의).
 * 어르신이 시간·장소를 정해 요청 → 가까운 학생이 보고 수락 → 만나서 도움 → 학생이 '마침' → 운영자가 확인하면 확인서.
 * 개인정보: 연결 전 학생에게는 종류·시각·장소·거리만 보이고, 이름·연락처는 연결된 학생·운영자에게만.
 */
@Service
class HelpService(
    private val repo: HelpRequestRepository,
    private val memberRepository: MemberRepository,
    private val memberService: MemberService,
) {
    /** 테스트에서 시각을 바꿀 때만 */
    internal var clock: Clock = Clock.systemUTC()

    // ── 역할 ──

    @Transactional(readOnly = true)
    fun profile(memberId: Long): HelpProfile = memberService.me(memberId).toProfile()

    @Transactional
    fun setProfile(memberId: Long, req: HelpProfileRequest): HelpProfile {
        val m = memberService.me(memberId)
        if (req.role == STUDENT && (req.schoolName.isNullOrBlank() || req.schoolLevel == null)) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "학교 이름과 학교 급을 넣어 주세요.")
        }
        m.role = req.role
        m.schoolName = if (req.role == STUDENT) req.schoolName!!.trim() else null
        m.schoolLevel = if (req.role == STUDENT) req.schoolLevel else null
        return m.toProfile()
    }

    // ── 어르신 ──

    @Transactional
    fun create(memberId: Long, req: HelpCreateRequest): HelpRequestResponse {
        val m = requireRole(memberId, ELDER)
        val now = clock.instant()
        val meetAt = req.meetAt!!
        if (meetAt.isBefore(now) || meetAt.isAfter(now.plus(MAX_AHEAD))) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "만날 시각은 지금부터 30일 안으로 골라 주세요.")
        }
        val openCount = repo.findByRequesterIdOrderByMeetAtDesc(memberId).count { it.status == HelpStatus.OPEN.name || it.status == HelpStatus.MATCHED.name }
        if (openCount >= MAX_ACTIVE_PER_ELDER) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "진행 중인 요청이 ${MAX_ACTIVE_PER_ELDER}개예요. 끝나거나 취소한 뒤에 새로 요청해 주세요.")
        }
        val saved = repo.save(
            HelpRequest(
                requesterId = memberId,
                kind = req.kind,
                memo = req.memo?.trim()?.ifBlank { null },
                place = req.place.trim(),
                lat = req.lat,
                lng = req.lng,
                meetAt = meetAt,
                contact = req.contact?.trim()?.ifBlank { null },
                createdAt = now,
            ),
        )
        return view(saved, Viewer.OWNER, members = mapOf(m.id!! to m))
    }

    @Transactional(readOnly = true)
    fun mine(memberId: Long): List<HelpRequestResponse> {
        memberService.me(memberId)
        val list = repo.findByRequesterIdOrderByMeetAtDesc(memberId)
        val now = clock.instant()
        // 진행 중인 요청을 먼저(가까운 날부터), 끝나거나 취소된 요청은 뒤에(최근 것부터)
        val (active, ended) = list.partition { it.status == HelpStatus.OPEN.name || it.status == HelpStatus.MATCHED.name }
        val (coming, past) = active.partition { it.meetAt >= now }
        return views(coming.sortedBy { it.meetAt } + past + ended, Viewer.OWNER)
    }

    @Transactional
    fun cancelByRequester(memberId: Long, id: Long): HelpRequestResponse {
        val r = find(id)
        if (r.requesterId != memberId) throw notFound()
        if (r.status !in listOf(HelpStatus.OPEN.name, HelpStatus.MATCHED.name)) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "이미 끝난 요청은 취소할 수 없어요.")
        }
        r.status = HelpStatus.CANCELED.name
        return views(listOf(r), Viewer.OWNER).first()
    }

    // ── 학생 ──

    /** 아직 학생이 없는 요청. 위치를 주면 가까운 순(좌표 없는 요청은 뒤), 없으면 만날 시각 순 */
    @Transactional(readOnly = true)
    fun open(memberId: Long, lat: Double?, lng: Double?): List<HelpRequestResponse> {
        requireRole(memberId, STUDENT)
        val list = repo.findByStatusAndMeetAtAfter(HelpStatus.OPEN.name, clock.instant())
            .filter { it.requesterId != memberId }
        val views = list.map { view(it, Viewer.STRANGER, lat = lat, lng = lng) }
        return if (lat != null && lng != null) {
            views.sortedWith(compareBy<HelpRequestResponse, Int?>(nullsLast()) { it.distanceM }.thenBy { it.meetAt })
        } else {
            views.sortedBy { it.meetAt }
        }
    }

    @Transactional
    fun accept(memberId: Long, id: Long): HelpRequestResponse {
        requireRole(memberId, STUDENT)
        val r = find(id)
        if (r.requesterId == memberId) throw ResponseStatusException(HttpStatus.BAD_REQUEST, "내 요청은 수락할 수 없어요.")
        if (r.status != HelpStatus.OPEN.name) throw ResponseStatusException(HttpStatus.CONFLICT, "이미 다른 학생이 수락했거나 취소된 요청이에요.")
        if (r.meetAt.isBefore(clock.instant())) throw ResponseStatusException(HttpStatus.CONFLICT, "만날 시각이 지난 요청이에요.")
        if (repo.claim(id, memberId, clock.instant()) == 0) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "이미 다른 학생이 수락했거나 취소된 요청이에요.")
        }
        return views(listOf(find(id)), Viewer.HELPER).first()
    }

    /** 수락한 학생이 못 가게 됐을 때: 다시 다른 학생을 기다림 */
    @Transactional
    fun giveUp(memberId: Long, id: Long): HelpRequestResponse {
        val r = helperRequest(memberId, id)
        if (r.status != HelpStatus.MATCHED.name) throw ResponseStatusException(HttpStatus.CONFLICT, "연결된 상태에서만 취소할 수 있어요.")
        r.status = HelpStatus.OPEN.name
        r.helperId = null
        r.matchedAt = null
        return view(r, Viewer.STRANGER)
    }

    @Transactional
    fun done(memberId: Long, id: Long): HelpRequestResponse {
        val r = helperRequest(memberId, id)
        if (r.status != HelpStatus.MATCHED.name) throw ResponseStatusException(HttpStatus.CONFLICT, "연결된 도움만 마칠 수 있어요.")
        if (r.meetAt.isAfter(clock.instant())) throw ResponseStatusException(HttpStatus.CONFLICT, "만날 시각이 지난 뒤에 마칠 수 있어요.")
        r.status = HelpStatus.DONE.name
        r.doneAt = clock.instant()
        return views(listOf(r), Viewer.HELPER).first()
    }

    @Transactional(readOnly = true)
    fun activities(memberId: Long): List<HelpRequestResponse> {
        requireRole(memberId, STUDENT)
        return views(repo.findByHelperIdOrderByMeetAtDesc(memberId), Viewer.HELPER)
    }

    // ── 운영자 ──

    @Transactional(readOnly = true)
    fun adminList(): List<HelpRequestResponse> = views(repo.findAllByOrderByCreatedAtDesc(), Viewer.ADMIN)

    @Transactional
    fun adminAssign(id: Long, helperId: Long): HelpRequestResponse {
        val r = find(id)
        if (r.status !in listOf(HelpStatus.OPEN.name, HelpStatus.MATCHED.name)) throw ResponseStatusException(HttpStatus.CONFLICT, "끝났거나 취소된 요청이에요.")
        val helper = memberRepository.findByIdOrNull(helperId)?.takeIf { it.deletedAt == null && it.role == STUDENT }
            ?: throw ResponseStatusException(HttpStatus.BAD_REQUEST, "학생 봉사자로 등록된 회원이 아니에요.")
        r.status = HelpStatus.MATCHED.name
        r.helperId = helper.id
        r.matchedAt = clock.instant()
        return views(listOf(r), Viewer.ADMIN).first()
    }

    @Transactional
    fun adminConfirm(id: Long, hours: BigDecimal, note: String?): HelpRequestResponse {
        val r = find(id)
        if (r.helperId == null || r.status !in listOf(HelpStatus.MATCHED.name, HelpStatus.DONE.name, HelpStatus.CONFIRMED.name)) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "학생이 연결된 도움만 확인할 수 있어요.")
        }
        r.status = HelpStatus.CONFIRMED.name
        r.doneAt = r.doneAt ?: clock.instant()
        r.confirmedAt = clock.instant()
        r.hours = hours
        r.adminNote = note?.trim()?.ifBlank { null }
        return views(listOf(r), Viewer.ADMIN).first()
    }

    @Transactional
    fun adminCancel(id: Long): HelpRequestResponse {
        val r = find(id)
        if (r.status == HelpStatus.CONFIRMED.name) throw ResponseStatusException(HttpStatus.CONFLICT, "확인이 끝난 활동은 취소할 수 없어요.")
        r.status = HelpStatus.CANCELED.name
        return views(listOf(r), Viewer.ADMIN).first()
    }

    @Transactional(readOnly = true)
    fun adminStudents(): List<HelpStudentResponse> {
        val students = memberRepository.findAll().filter { it.role == STUDENT && it.deletedAt == null }
        val byHelper = repo.findAll().filter { it.helperId != null }.groupBy { it.helperId!! }
        return students.map { s ->
            val list = byHelper[s.id].orEmpty()
            val confirmed = list.filter { it.status == HelpStatus.CONFIRMED.name }
            HelpStudentResponse(
                id = s.id!!,
                nickname = s.nickname,
                schoolName = s.schoolName,
                schoolLevel = s.schoolLevel,
                active = list.count { it.status == HelpStatus.MATCHED.name || it.status == HelpStatus.DONE.name },
                confirmed = confirmed.size,
                totalHours = confirmed.mapNotNull { it.hours }.fold(BigDecimal.ZERO, BigDecimal::add),
            )
        }.sortedWith(compareByDescending<HelpStudentResponse> { it.totalHours }.thenBy { it.nickname })
    }

    // ── 공통 ──

    private enum class Viewer { OWNER, HELPER, STRANGER, ADMIN }

    private fun views(list: List<HelpRequest>, viewer: Viewer): List<HelpRequestResponse> {
        val ids = list.flatMap { listOfNotNull(it.requesterId, it.helperId) }.toSet()
        val members = memberRepository.findAllById(ids).associateBy { it.id!! }
        return list.map { view(it, viewer, members) }
    }

    private fun view(r: HelpRequest, viewer: Viewer, members: Map<Long, Member> = emptyMap(), lat: Double? = null, lng: Double? = null): HelpRequestResponse {
        val seesPerson = viewer != Viewer.STRANGER
        val helper = r.helperId?.let { members[it] }
        return HelpRequestResponse(
            id = r.id!!,
            kind = r.kind,
            kindName = runCatching { HelpKind.valueOf(r.kind).label }.getOrDefault(r.kind),
            memo = r.memo,
            place = r.place,
            meetAt = r.meetAt,
            status = r.status,
            distanceM = if (lat != null && lng != null && r.lat != null && r.lng != null) distanceMeters(lat, lng, r.lat!!, r.lng!!) else null,
            lat = if (seesPerson) r.lat else null,
            lng = if (seesPerson) r.lng else null,
            requesterName = if (seesPerson) members[r.requesterId]?.nickname else null,
            contact = if (seesPerson) r.contact else null,
            helper = if (seesPerson && helper != null) HelpPerson(helper.id!!, helper.nickname, helper.schoolName, helper.schoolLevel) else null,
            doneAt = r.doneAt,
            confirmedAt = r.confirmedAt,
            hours = r.hours,
            createdAt = r.createdAt,
        )
    }

    private fun find(id: Long) = repo.findByIdOrNull(id) ?: throw notFound()

    private fun helperRequest(memberId: Long, id: Long): HelpRequest {
        requireRole(memberId, STUDENT)
        return find(id).takeIf { it.helperId == memberId } ?: throw notFound()
    }

    private fun requireRole(memberId: Long, role: String): Member {
        val m = memberService.me(memberId)
        if (m.role != role) {
            val name = if (role == STUDENT) "학생 봉사자로" else "도움 받는 분으로"
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "$name 등록한 뒤에 쓸 수 있어요.")
        }
        return m
    }

    private fun notFound() = ResponseStatusException(HttpStatus.NOT_FOUND, "요청을 찾지 못했어요.")

    private fun Member.toProfile() = HelpProfile(role, schoolName, schoolLevel)

    private fun distanceMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Int {
        val r = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2).pow(2)
        return (2 * r * asin(sqrt(a))).roundToInt()
    }

    companion object {
        const val ELDER = "ELDER"
        const val STUDENT = "STUDENT"
        const val MAX_ACTIVE_PER_ELDER = 3
        val MAX_AHEAD: Duration = Duration.ofDays(30)
    }
}
