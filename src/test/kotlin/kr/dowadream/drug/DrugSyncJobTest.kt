package kr.dowadream.drug

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** 12/7 맥미니에서 받은 실제 응답 모양 (getDrugPrdtPrmsnInq08) */
class DrugSyncJobTest {
    @Test
    fun `응답 항목을 목록 한 줄로 바꾼다`() {
        val ok = DrugSyncJob.toEntry(
            mapOf(
                "ITEM_SEQ" to "200500001", "ITEM_NAME" to "아모디핀정5밀리그램(암로디핀캄실산염)", "ENTP_NAME" to "한미약품(주)",
                "SPCLTY_PBLC" to "전문의약품", "ITEM_INGR_NAME" to "Amlodipine Camsylate", "CANCEL_DATE" to "", "CANCEL_NAME" to "정상",
            ),
        )!!
        assertEquals("아모디핀정5밀리그램(암로디핀캄실산염)", ok.name)
        assertEquals("전문의약품", ok.kind)
        assertFalse(ok.cancelled)

        val gone = DrugSyncJob.toEntry(mapOf("ITEM_SEQ" to "1", "ITEM_NAME" to "제일와파린정(와파린나트륨)", "CANCEL_DATE" to "20240704", "CANCEL_NAME" to "취하"))!!
        assertTrue(gone.cancelled)
        assertEquals(null, DrugSyncJob.toEntry(mapOf("ITEM_NAME" to "번호 없음")))
    }

    @Test
    fun `함량 이름과 수출용 괄호`() {
        val index = DrugIndex(
            listOf(
                DrugEntry("아모디핀정2.5밀리그램(암로디핀캄실산염)", false),
                DrugEntry("뉴파린정(와파린나트륨)(수출용)", false),
                DrugEntry("판토케이정40밀리그램(판토프라졸나트륨세스키히드레이트)", false),
                DrugEntry("포시가정10밀리그램(다파글리플로진프로판디올수화물)", false),
            ),
        )
        assertTrue(index.contains("아모디핀"))
        assertTrue(index.contains("와파린"))
        assertTrue(index.contains("판토프라졸"))
        assertTrue(index.contains("다파글리플로진"))
        assertEquals("판토케이정", DrugIndex.displayName("판토케이정40밀리그램(판토프라졸나트륨세스키히드레이트)"))
        assertFalse(index.contains("수출용"))
    }
}
