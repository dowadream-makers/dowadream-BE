package kr.dowadream.admin

import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.springframework.data.jpa.repository.JpaRepository

/** 운영자 계정 (V1의 admin_user 표). hospital_id가 비어 있으면 모든 병원을 관리하는 전체 관리자 */
@Entity
@Table(name = "admin_user")
class AdminUser(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null,
    var hospitalId: Long? = null,
    var loginId: String,
    var passwordHash: String,
)

interface AdminUserRepository : JpaRepository<AdminUser, Long> {
    fun findByLoginId(loginId: String): AdminUser?
}
