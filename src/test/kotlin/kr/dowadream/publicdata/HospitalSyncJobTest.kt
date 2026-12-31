package kr.dowadream.publicdata

import kr.dowadream.common.SyncRuns
import org.mockito.Mockito.mock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals

/** 못 받은 자료만 다시 받는지. 새벽에 공공데이터포털이 자주 응답하지 않아 하루에 여러 번 시도한다. */
class HospitalSyncJobTest {
    private val now = Instant.now()

    /** 부른 API 주소와 남긴 기록(자료 이름 → 성공 여부) */
    private val called = mutableListOf<String>()
    private val recorded = mutableListOf<Pair<String, Boolean>>()

    private fun run(basisAt: Instant?, hoursAt: Instant?, basisFails: Boolean = false, total: Int = 1) {
        val client = mock(PublicDataClient::class.java) { call ->
            when (call.method.name) {
                "getHasKey" -> true
                "get", "getAll" -> {
                    val path = call.getArgument<String>(0)
                    called += path
                    if (basisFails && path == HospitalSyncJob.BASIS_PATH) throw PublicDataException("Read timed out")
                    if (call.method.name == "getAll") emptyList<Map<String, String>>()
                    else PublicDataPage(listOf(mapOf("sgguCdNm" to "노원구")), total)
                }
                else -> null
            }
        }
        val store = mock(HospitalSyncStore::class.java) { call ->
            when (call.method.name) {
                "upsertBasis" -> BasisResult(0, 0, 0)
                "needingDepartments", "matchCandidates" -> emptyList<Any>()
                else -> null
            }
        }
        val runs = mock(SyncRuns::class.java) { call ->
            when (call.method.name) {
                "lastSuccessAt" -> if (call.getArgument<String>(0) == "NMC") hoursAt else basisAt
                "recordRun" -> {
                    recorded += call.getArgument<String>(0) to (call.arguments.last() == null)
                    null
                }
                else -> null
            }
        }
        HospitalSyncJob(client, store, runs, "서울특별시", "노원구", "110000", "110022", false, ZoneId.of("Asia/Seoul")).run()
    }

    @Test
    fun `오늘 이미 다 받았으면 부르지 않는다`() {
        run(basisAt = now, hoursAt = now)
        assertEquals(emptyList(), called)
    }

    @Test
    fun `병원 목록을 못 받아도 진료시간은 받는다`() {
        run(basisAt = now.minus(Duration.ofDays(1)), hoursAt = null, basisFails = true)
        assertEquals(listOf("HIRA_BASIS" to false, "NMC" to true), recorded)
    }

    @Test
    fun `어제 받은 자료는 다시 받고 오늘 받은 자료는 건너뛴다`() {
        run(basisAt = now.minus(Duration.ofDays(1)), hoursAt = now)
        assertEquals(listOf("HIRA_BASIS" to true), recorded)
    }

    @Test
    fun `덜 받은 병원 목록은 쓰지 않는다`() {
        run(basisAt = null, hoursAt = now, total = 766)
        assertEquals(listOf("HIRA_BASIS" to false), recorded)
    }
}
