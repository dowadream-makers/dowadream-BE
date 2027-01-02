package kr.dowadream.device

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.LockModeType
import jakarta.persistence.Table
import kr.dowadream.waiting.WaitingCalculator
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime

@Entity
@Table(name = "device")
class Device(
    @Id
    var id: String,
    var hospitalId: Long,
    var roomName: String? = null,
    /** 장치 키 원문은 저장하지 않고 SHA-256 16진수만 저장 */
    var keyHash: String,
    var lastSeenAt: Instant? = null,
    var lastRssi: Int? = null,
    var fwVersion: String? = null,
    /** 대기 인원 계산 방식. 펌웨어를 다시 올리지 않고 서버에서 바꾼다 */
    @Enumerated(EnumType.STRING)
    var mode: DeviceMode = DeviceMode.NORMAL,
) {
    /** 켜짐 = 마지막 보고가 3분 이내 */
    fun isOnline(now: Instant): Boolean = lastSeenAt?.let { Duration.between(it, now) <= WaitingCalculator.SENSOR_FRESH } ?: false
}

enum class DeviceMode {
    /** 최근 3분 평균 대기 인원 × 병원 보정계수 */
    NORMAL,

    /** 시연: 방금 온 보고의 평균 대기 인원을 반올림해 그대로 (보정 없음) */
    DEMO,
}

/** 장치가 보고 주기(평소 60초, 시연 10초)마다 보내는 집계값 원본 */
@Entity
@Table(name = "device_report")
class DeviceReport(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null,
    var deviceId: String,
    var measuredAt: OffsetDateTime,
    var peopleNow: Int,
    var peopleAvg: Double,
    var peopleMax: Int,
    @Column(name = "dwell_over_30s")
    var dwellOver30s: Int,
    var receivedAt: Instant = Instant.now(),
    var seq: Long? = null,
    var samples: Int? = null,
    var people: Int? = null,
    var inZone: Int? = null,
    /** false면 장치가 시각을 몰라 받은 시각으로 채운 값 */
    var measuredAtFromDevice: Boolean = true,
)

interface DeviceRepository : JpaRepository<Device, String> {
    fun findByHospitalIdOrderById(hospitalId: Long): List<Device>

    /** 장치 키 확인용. 장치를 미리 읽어 두면 findForUpdate가 잠그기 전의 옛 값을 돌려주므로 해시만 읽는다 */
    @Query("select d.keyHash from Device d where d.id = :id")
    fun findKeyHash(id: String): String?

    /** 보고를 저장하기 전에 장치 줄을 잠가, 동시에 온 같은 보고가 앞 보고의 저장이 끝난 뒤에 중복인지 확인하게 */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from Device d where d.id = :id")
    fun findForUpdate(id: String): Device?
}

interface DeviceReportRepository : JpaRepository<DeviceReport, Long> {
    /**
     * 이 병원 장치마다의 최근 평균 (그 시각 이후 보고가 있는 장치만 = 켜진 장치).
     * 장치 시계가 앞서 있어도 꺼진 장치가 섞이지 않게 서버가 받은 시각(receivedAt)으로도 거른다.
     */
    @Query(
        "SELECT AVG(r.peopleAvg) FROM DeviceReport r, Device d WHERE d.id = r.deviceId AND d.hospitalId = :hospitalId " +
            "AND r.measuredAt >= :since AND r.receivedAt >= :receivedSince GROUP BY r.deviceId",
    )
    fun averagePerDeviceSince(hospitalId: Long, since: OffsetDateTime, receivedSince: Instant): List<Double>

    /** 장치 빼기: 보고 기록을 한 번에 지움 (하나씩 읽어 지우지 않게) */
    @Modifying
    @Query("DELETE FROM DeviceReport r WHERE r.deviceId = :deviceId")
    fun deleteAllOfDevice(deviceId: String): Int

    fun findByDeviceIdAndSeq(deviceId: String, seq: Long): List<DeviceReport>

    fun findTop10ByDeviceIdOrderByIdDesc(deviceId: String): List<DeviceReport>
}
