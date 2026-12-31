package kr.dowadream.admin

import kr.dowadream.hospital.HospitalRepository
import kr.dowadream.hospital.getOrNotFound
import org.springframework.data.repository.findByIdOrNull
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException

/**
 * 병원별 운영자 계정 (12/7 회의: "운영자 페이지는 각각의 병원 별로").
 * 전체 관리자(.env로 만든 계정)가 병원 직원용 계정을 만들고, 병원 계정은 자기 병원의 대기 인원·평균 진료시간만 다룬다.
 */
@Service
class AdminAccountService(
    private val adminUserRepository: AdminUserRepository,
    private val hospitalRepository: HospitalRepository,
    private val adminAuth: AdminAuth,
) {
    @Transactional(readOnly = true)
    fun list(): List<AdminAccountResponse> = adminUserRepository.findAll()
        .sortedWith(compareBy<AdminUser>({ it.hospitalId != null }, { it.loginId }))
        .map { it.toResponse() }

    @Transactional
    fun create(req: AdminAccountCreateRequest): AdminAccountResponse {
        val loginId = req.loginId.trim().lowercase()
        if (adminUserRepository.findByLoginId(loginId) != null) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "이미 있는 아이디예요.")
        }
        val hospital = hospitalRepository.getOrNotFound(req.hospitalId!!)
        return adminUserRepository.save(AdminUser(hospitalId = hospital.id, loginId = loginId, passwordHash = adminAuth.encode(req.password))).toResponse()
    }

    @Transactional
    fun changePassword(id: Long, password: String) {
        hospitalAccount(id).passwordHash = adminAuth.encode(password)
    }

    @Transactional
    fun delete(id: Long) = adminUserRepository.delete(hospitalAccount(id))

    /** 병원 계정만 바꾸거나 지울 수 있음. 전체 관리자 계정은 .env로만 관리 */
    private fun hospitalAccount(id: Long): AdminUser {
        val account = adminUserRepository.findByIdOrNull(id) ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "계정을 찾지 못했어요.")
        if (account.hospitalId == null) throw ResponseStatusException(HttpStatus.BAD_REQUEST, "전체 관리자 계정은 서버 설정(.env)에서만 바꿀 수 있어요.")
        return account
    }

    @Transactional(readOnly = true)
    fun me(admin: AdminUser) = admin.toResponse()

    private fun AdminUser.toResponse() = AdminAccountResponse(
        id = id!!,
        loginId = loginId,
        hospitalId = hospitalId,
        hospitalName = hospitalId?.let { hospitalRepository.findByIdOrNull(it)?.name },
    )
}
