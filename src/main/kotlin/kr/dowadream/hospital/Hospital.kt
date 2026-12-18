package kr.dowadream.hospital

import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.time.LocalDate

@Entity
@Table(name = "hospital")
class Hospital(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null,
    var ykiho: String? = null,
    var hpid: String? = null,
    var name: String,
    var typeCode: String? = null,
    var typeName: String? = null,
    var phone: String? = null,
    var address: String? = null,
    var lat: Double? = null,
    var lng: Double? = null,
    var doctorTotal: Int? = null,
    var specialistTotal: Int? = null,
    var avgConsultMin: Double = 5.0,
    var waitingFactor: Double = 0.8,
    var isDemo: Boolean = false,
    var syncedAt: Instant? = null,
    /** 공공데이터 동기화에서 빠진 병원은 false (지우지 않음) */
    var active: Boolean = true,
    /** 앱 분류: CLINIC, HOSPITAL, PUBLIC, DENTAL, KOREAN_MED, CARE, OTHER */
    var appType: String? = null,
    var sgguCd: String? = null,
    var deptSyncedAt: Instant? = null,
    /** 한 분 진료 시간을 무엇으로 맞췄는지: MANUAL 숫자 / DAILY 하루 기록 / FILE 병원 기록 파일 (파일 내용은 저장 안 함) */
    var consultBasisMethod: String? = null,
    var consultBasisCount: Int? = null,
    var consultBasisFrom: LocalDate? = null,
    var consultBasisTo: LocalDate? = null,
    var consultUpdatedAt: Instant? = null,
)
