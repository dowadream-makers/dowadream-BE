package kr.dowadream.hospital

import kr.dowadream.publicdata.HospitalTypes
import kr.dowadream.waiting.WaitingCalculator
import kr.dowadream.waiting.WaitingStatus
import kr.dowadream.waiting.WaitingStatusRepository
import org.springframework.data.repository.findByIdOrNull
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import java.time.Instant
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

@Service
@Transactional(readOnly = true)
class HospitalService(
    private val hospitalRepository: HospitalRepository,
    private val waitingStatusRepository: WaitingStatusRepository,
) {
    /**
     * 진료과(deptCode)·이름(q)·id 목록(ids)으로 거른다. 조건은 함께 쓸 수 있다.
     * 위치가 있으면 가까운 순(좌표 없는 병원은 뒤로), 없으면 이름순.
     * 대학병원은 예약이 어려워 빼되, 이름으로 직접 찾거나(q) 관심 병원(ids)으로 부르면 보여 준다.
     */
    fun list(deptCode: String?, q: String?, ids: List<Long>?, lat: Double?, lng: Double?): List<HospitalResponse> {
        var hospitals = (if (deptCode.isNullOrBlank()) hospitalRepository.findAll() else hospitalRepository.findByDeptCodes(HospitalTypes.searchDeptCodes(deptCode)))
            .filter { it.active }
        if (!q.isNullOrBlank()) hospitals = hospitals.filter { it.name.contains(q.trim()) }
        if (q.isNullOrBlank() && ids == null) hospitals = hospitals.filterNot { !it.isDemo && HospitalTypes.isUniversityHospital(it.typeCode, it.name) }
        if (ids != null) hospitals = hospitals.filter { it.id in ids }
        val hospitalIds = hospitals.mapNotNull { it.id }
        if (hospitalIds.isEmpty()) return emptyList()

        val statuses = waitingStatusRepository.findAllById(hospitalIds).associateBy { it.hospitalId }
        val departments = hospitalRepository.findDepartments(hospitalIds).groupBy { it.hospitalId }
        val now = Instant.now()
        val result = hospitals.map { toResponse(it, departments[it.id].orEmpty(), deptCode, statuses[it.id], lat, lng, now) }
        return if (lat != null && lng != null) {
            result.sortedWith(compareBy(nullsLast()) { it.distanceM })
        } else {
            result.sortedBy { it.name }
        }
    }

    /** deptCode를 주면 목록과 같은 진료과로 보여 준다 */
    fun get(id: Long, deptCode: String?, lat: Double?, lng: Double?): HospitalResponse {
        val hospital = hospitalRepository.findByIdOrNull(id) ?: throw ResponseStatusException(HttpStatus.NOT_FOUND)
        val departments = hospitalRepository.findDepartments(listOf(id))
        return toResponse(hospital, departments, deptCode, waitingStatusRepository.findByIdOrNull(id), lat, lng, Instant.now())
    }

    private fun toResponse(
        h: Hospital,
        departments: List<DepartmentRow>,
        deptCode: String?,
        status: WaitingStatus?,
        lat: Double?,
        lng: Double?,
        now: Instant,
    ): HospitalResponse {
        val shown = shownDepartments(departments, deptCode)
        return HospitalResponse(
            id = h.id!!,
            name = h.name,
            deptName = cardDeptName(h, shown, deptCode),
            departments = departments.map { it.deptName },
            typeName = h.typeName,
            phone = h.phone,
            address = h.address,
            lat = h.lat,
            lng = h.lng,
            specialistTotal = h.specialistTotal,
            deptSpecialistCount = shown.mapNotNull { it.specialistCount }.takeIf { it.isNotEmpty() }?.sum(),
            distanceM = if (lat != null && lng != null && h.lat != null && h.lng != null) distanceMeters(lat, lng, h.lat!!, h.lng!!) else null,
            waiting = WaitingCalculator.calculate(
                adminWaiting = status?.adminWaiting,
                adminUpdatedAt = status?.adminUpdatedAt,
                sensorWaiting = status?.sensorWaiting,
                sensorUpdatedAt = status?.sensorUpdatedAt,
                avgConsultMin = h.avgConsultMin,
                doctorCount = h.doctorTotal,
                now = now,
                overrideMinutes = status?.overrideMinutes,
                overrideUntil = status?.overrideUntil,
                overrideSetAt = status?.overrideSetAt,
            ),
            demo = h.isDemo,
        )
    }

    /** 카드에 보여 줄 진료과: 찾은 과, 없으면 첫 진료과. 치과(49)로 찾았는데 세부 과목(치주과 등)만 있으면 그 과목 모두 */
    private fun shownDepartments(departments: List<DepartmentRow>, deptCode: String?): List<DepartmentRow> {
        departments.find { it.deptCode == deptCode }?.let { return listOf(it) }
        if (deptCode == HospitalTypes.DENTAL) departments.filter { it.deptCode in HospitalTypes.DENTAL_DEPT_CODES }.ifEmpty { null }?.let { return it }
        return departments.take(1)
    }

    /** shownDepartments가 고른 진료과의 이름. 치과 세부 과목이면 '치과', 진료과 정보가 없으면 종별 */
    private fun cardDeptName(h: Hospital, shown: List<DepartmentRow>, deptCode: String?): String? = when {
        shown.isEmpty() -> h.typeName
        deptCode == HospitalTypes.DENTAL && shown.first().deptCode in HospitalTypes.DENTAL_DEPT_CODES && shown.first().deptCode != deptCode -> "치과"
        else -> shown.first().deptName
    }

    /** 두 좌표 사이 직선거리(미터, 하버사인 공식) */
    private fun distanceMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Int {
        val r = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2).pow(2)
        return (2 * r * asin(sqrt(a))).roundToInt()
    }
}
