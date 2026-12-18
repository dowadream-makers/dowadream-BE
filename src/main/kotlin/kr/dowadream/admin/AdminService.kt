package kr.dowadream.admin

import kr.dowadream.hospital.HospitalRepository
import kr.dowadream.member.Member
import kr.dowadream.member.MemberRepository
import kr.dowadream.member.MemberService
import kr.dowadream.waiting.WaitingCalculator
import kr.dowadream.waiting.WaitingStatus
import kr.dowadream.waiting.WaitingStatusRepository
import org.springframework.data.domain.Sort
import org.springframework.data.repository.findByIdOrNull
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import java.time.Instant

@Service
class AdminService(
    private val memberRepository: MemberRepository,
    private val memberService: MemberService,
    private val hospitalRepository: HospitalRepository,
    private val waitingStatusRepository: WaitingStatusRepository,
) {
    // ── 회원 ──

    /** 최근 가입 순. q는 닉네임·아이디·이메일에서 찾는다 */
    @Transactional(readOnly = true)
    fun members(q: String?, includeDeleted: Boolean): List<AdminMemberResponse> {
        val keyword = q?.trim()?.lowercase().orEmpty()
        return memberRepository.findAll(Sort.by(Sort.Direction.DESC, "createdAt"))
            .filter { includeDeleted || it.deletedAt == null }
            .filter {
                keyword.isEmpty() || it.nickname.lowercase().contains(keyword) ||
                    it.loginId?.contains(keyword) == true || it.email?.contains(keyword) == true
            }
            .map { it.toAdminResponse() }
    }

    @Transactional
    fun renameMember(id: Long, nickname: String): AdminMemberResponse {
        activeMember(id)
        return memberService.rename(id, nickname).toAdminResponse()
    }

    @Transactional
    fun withdrawMember(id: Long) {
        activeMember(id)
        memberService.withdraw(id)
    }

    private fun activeMember(id: Long): Member =
        memberRepository.findByIdOrNull(id)?.takeIf { it.deletedAt == null }
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "회원을 찾지 못했어요. 이미 탈퇴했을 수 있어요.")

    // ── 병원 대기시간 ──

    /** 운영 중인 병원 전체(노원구 약 766곳), 이름순. q는 병원 이름. onlyHospitalId가 있으면(병원 계정) 그 병원만 */
    @Transactional(readOnly = true)
    fun hospitals(q: String?, onlyHospitalId: Long? = null): List<AdminHospitalResponse> {
        var hospitals = if (onlyHospitalId != null) listOfNotNull(hospitalRepository.findByIdOrNull(onlyHospitalId))
        else hospitalRepository.findAll().filter { it.active }
        if (!q.isNullOrBlank()) hospitals = hospitals.filter { it.name.contains(q.trim()) }
        val statuses = waitingStatusRepository.findAllById(hospitals.mapNotNull { it.id }).associateBy { it.hospitalId }
        val now = Instant.now()
        return hospitals.sortedBy { it.name }.map { toHospitalResponse(it.id!!, statuses[it.id], now) }
    }

    /** 접수 직원이 센 대기 인원 저장. null이면 지움 (이후 센서 값이나 '정보 없음') */
    @Transactional
    fun setWaiting(hospitalId: Long, people: Int?): AdminHospitalResponse {
        hospital(hospitalId)
        val now = Instant.now()
        val status = waitingStatusRepository.findByIdOrNull(hospitalId) ?: WaitingStatus(hospitalId = hospitalId)
        status.adminWaiting = people
        status.adminUpdatedAt = if (people == null) null else now
        waitingStatusRepository.save(status)
        return toHospitalResponse(hospitalId, status, now)
    }

    @Transactional
    fun setAvgConsultMin(hospitalId: Long, minutes: Double, basis: ConsultBasis? = null): AdminHospitalResponse {
        val h = hospital(hospitalId)
        h.avgConsultMin = minutes
        h.consultBasisMethod = (basis?.method ?: ConsultMethod.MANUAL).name
        h.consultBasisCount = basis?.count
        h.consultBasisFrom = basis?.from
        h.consultBasisTo = basis?.to
        h.consultUpdatedAt = Instant.now()
        return toHospitalResponse(hospitalId, waitingStatusRepository.findByIdOrNull(hospitalId), Instant.now())
    }

    private fun hospital(id: Long) = hospitalRepository.findByIdOrNull(id)
        ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "병원을 찾지 못했어요.")

    private fun toHospitalResponse(id: Long, s: WaitingStatus?, now: Instant): AdminHospitalResponse {
        val h = hospital(id)
        return AdminHospitalResponse(
            id = id,
            name = h.name,
            typeName = h.typeName,
            address = h.address,
            doctorTotal = h.doctorTotal,
            avgConsultMin = h.avgConsultMin,
            adminWaiting = s?.adminWaiting,
            adminUpdatedAt = s?.adminUpdatedAt,
            sensorWaiting = s?.sensorWaiting,
            sensorUpdatedAt = s?.sensorUpdatedAt,
            waiting = WaitingCalculator.calculate(
                s?.adminWaiting, s?.adminUpdatedAt, s?.sensorWaiting, s?.sensorUpdatedAt, h.avgConsultMin, h.doctorTotal, now,
                s?.overrideMinutes, s?.overrideUntil, s?.overrideSetAt,
            ),
        )
    }

    private fun Member.toAdminResponse() =
        AdminMemberResponse(id!!, nickname, authProvider, loginId, email, createdAt, lastSeenAt, deletedAt)
}
