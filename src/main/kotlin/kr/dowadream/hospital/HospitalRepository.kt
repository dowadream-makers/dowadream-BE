package kr.dowadream.hospital

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.findByIdOrNull
import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException

interface HospitalRepository : JpaRepository<Hospital, Long> {
    @Query(
        value = """
            SELECT h.* FROM hospital h
            WHERE EXISTS (SELECT 1 FROM hospital_department d WHERE d.hospital_id = h.id AND d.dept_code IN (:deptCodes))
        """,
        nativeQuery = true,
    )
    fun findByDeptCodes(deptCodes: Collection<String>): List<Hospital>

    @Query(
        value = """
            SELECT hospital_id AS hospitalId, dept_code AS deptCode, dept_name AS deptName, specialist_count AS specialistCount
            FROM hospital_department WHERE hospital_id IN (:hospitalIds) ORDER BY dept_code
        """,
        nativeQuery = true,
    )
    fun findDepartments(hospitalIds: Collection<Long>): List<DepartmentRow>
}

interface DepartmentRow {
    val hospitalId: Long
    val deptCode: String
    val deptName: String
    val specialistCount: Int?
}

/** 병원을 찾고, 없으면 404 */
fun HospitalRepository.getOrNotFound(id: Long): Hospital =
    findByIdOrNull(id) ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "병원을 찾지 못했어요.")
