package kr.dowadream.device

import kr.dowadream.admin.HospitalPageService
import kr.dowadream.hospital.HospitalRepository
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.data.repository.findByIdOrNull
import org.springframework.web.server.ResponseStatusException
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.UUID
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * 장치가 같은 보고를 동시에 다시 보내도 한 줄만 남고, 다른 보고는 하나도 잃지 않아야 한다.
 * 잠금은 실제 PostgreSQL에서만 확인할 수 있어 TEST_DATABASE_URL이 있을 때만 돈다 (CI에는 있음).
 * 시험용 장치와 보고를 남기므로 빈 DB를 쓴다.
 */
@EnabledIfEnvironmentVariable(named = "TEST_DATABASE_URL", matches = ".+")
@SpringBootTest(
    properties = [
        "spring.datasource.url=\${TEST_DATABASE_URL}",
        "spring.datasource.hikari.maximum-pool-size=20",
    ],
)
class DeviceReportConcurrencyTest(
    @Autowired private val service: DeviceService,
    @Autowired private val devices: DeviceRepository,
    @Autowired private val reports: DeviceReportRepository,
    @Autowired private val hospitals: HospitalRepository,
    @Autowired private val hospitalPage: HospitalPageService,
) {
    private val key = "test-key"
    private val now = OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.SECONDS)

    private fun device(): String =
        devices.save(Device(id = "test-${UUID.randomUUID()}", hospitalId = hospitals.findAll().first().id!!, keyHash = DeviceKeys.hash(key))).id

    private fun report(seq: Long, measuredAt: OffsetDateTime? = now, avg: Double = 1.5) =
        DeviceReportRequest(seq = seq, measuredAt = measuredAt, avgWaiting = avg, maxWaiting = 2, samples = 60, people = 2, inZone = 2, waiting = 1)

    /** 모두 같은 순간에 보내고 응답을 돌려준다 */
    private fun together(sends: List<Pair<String, DeviceReportRequest>>): List<DeviceReportResponse> =
        Executors.newFixedThreadPool(sends.size).use { pool ->
            val start = CyclicBarrier(sends.size)
            sends.map { (id, req) ->
                pool.submit<DeviceReportResponse> {
                    start.await()
                    service.saveReport(id, key, req)
                }
            }.map { it.get() }
        }

    private fun saved(deviceId: String, seq: Long) = reports.findByDeviceIdAndSeq(deviceId, seq).size

    /** 같은 보고를 [copies]건씩 20번 동시에 보내, 번마다 저장된 줄 수를 모은다 */
    private fun rowsPerRound(copies: Int, measuredAt: OffsetDateTime?): Map<Int, Int> {
        val id = device()
        return (1L..20L).map { seq ->
            val answers = together(List(copies) { id to report(seq, measuredAt) })
            val rows = saved(id, seq)
            assertEquals(rows, answers.count { !it.duplicate })
            rows
        }.groupingBy { it }.eachCount()
    }

    @Test
    fun `같은 보고 2건이 동시에 와도 한 줄만 남는다`() = assertEquals(mapOf(1 to 20), rowsPerRound(2, now))

    @Test
    fun `같은 보고 20건이 동시에 와도 한 줄만 남는다`() = assertEquals(mapOf(1 to 20), rowsPerRound(20, now))

    @Test
    fun `시각 없는 같은 보고 20건이 동시에 와도 한 줄만 남는다`() = assertEquals(mapOf(1 to 20), rowsPerRound(20, null))

    @Test
    fun `3분 넘게 늦은 같은 보고 20건이 동시에 와도 한 줄만 남는다`() = assertEquals(mapOf(1 to 20), rowsPerRound(20, now.minusHours(1)))

    @Test
    fun `번호는 같고 값이나 시각이 다른 보고는 모두 저장된다`() {
        val id = device()
        repeat(20) {
            val seq = it.toLong()
            val answers = together(listOf(id to report(seq, avg = 1.5), id to report(seq, avg = 2.5), id to report(seq, now.minusMinutes(1))))
            assertEquals(listOf(false, false, false), answers.map { a -> a.duplicate })
            assertEquals(3, saved(id, seq))
        }
    }

    @Test
    fun `장치 20대의 동시 보고는 모두 저장된다`() {
        val ids = List(20) { device() }
        // 병원의 waiting_status 줄이 이미 있는 평소 상태
        service.saveReport(ids.first(), key, report(0))
        repeat(20) {
            val seq = it + 1L
            together(ids.map { id -> id to report(seq) })
            assertEquals(20, ids.sumOf { id -> saved(id, seq) })
        }
    }

    @Test
    fun `보고가 오는 중에 장치를 빼도 실패하지 않는다`() {
        repeat(50) {
            val id = device()
            service.saveReport(id, key, report(0))
            Executors.newFixedThreadPool(5).use { pool ->
                val start = CyclicBarrier(5)
                val sends = (1L..4L).map { seq ->
                    pool.submit<Int> {
                        start.await()
                        try {
                            service.saveReport(id, key, report(seq))
                            200
                        } catch (e: ResponseStatusException) {
                            e.statusCode.value()
                        }
                    }
                }
                val delete = pool.submit { start.await(); hospitalPage.delete(id) }
                delete.get()
                assertEquals(emptySet(), sends.map { it.get() }.toSet() - setOf(200, 404))
            }
            assertEquals(null, devices.findByIdOrNull(id))
        }
    }
}
