package kr.dowadream.drug

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DrugNamesTest {
    @Test
    fun `열쇠는 함량·괄호·제형·염 이름을 뗀다`() {
        assertEquals("아모디핀", DrugNames.key("아모디핀정 5mg"))
        assertEquals("아모디핀", DrugNames.key("아모디핀정(암로디핀캄실산염)"))
        assertEquals("메트포르민", DrugNames.key("메트포르민서방정 500mg"))
        assertEquals("아토르바스타틴", DrugNames.key("아토르바스타틴칼슘삼수화물"))
        assertEquals("리피토", DrugNames.key("리피토정10밀리그램(아토르바스타틴칼슘삼수화물)"))
        assertEquals("레보플록사신", DrugNames.key("레보플록사신 점안액"))
        assertEquals("와파린", DrugNames.key("와파린"))
    }

    @Test
    fun `제품명 괄호 속 성분 이름`() {
        assertEquals(listOf("아세트아미노펜", "카페인무수물"), DrugNames.ingredientsInName("어떤정(아세트아미노펜,카페인무수물)"))
    }

    private fun names(text: String, known: Set<String> = emptySet()) =
        DrugNames.extract(text, known = { it in known }).map { it.name }

    @Test
    fun `복약 안내에서 약 이름을 뽑는다`() {
        val rx = "복약 안내\n1. 아모디핀정 5mg : 1일 1회 1정, 아침 식후 30분 (혈압약)\n2. 메트포르민서방정 500mg : 1일 2회 1정\n3. 아토르바스타틴 10mg : 1일 1회 1정, 취침 전\n처방일수: 30일"
        assertEquals(listOf("아모디핀정", "메트포르민서방정", "아토르바스타틴"), names(rx))
    }

    @Test
    fun `띄어 쓴 제형과 조사가 붙은 약 이름`() {
        assertEquals(listOf("레보플록사신 점안액", "히알루론산 점안액"), names("레보플록사신 점안액: 1일 4회 점안\n히알루론산 점안액: 수시로"))
        assertEquals(listOf("와파린정"), names("와파린정을 매일 같은 시간에 복용하세요."))
    }

    @Test
    fun `보통 낱말과 검사 수치는 약으로 보지 않는다`() {
        assertEquals(emptyList(), names("검사 일정이 결정되면 예정대로 복용하세요. 공복혈당 126mg/dL, 물 500mL"))
        assertEquals(emptyList(), names("혈당 126mg 이상이면 처방이 필요해요."))
        assertEquals(emptyList(), names("재검사 기간 안내. 신분증을 지참하세요. 과정 수정"))
    }

    @Test
    fun `약 이야기가 없는 글에선 제형 규칙을 쓰지 않는다`() {
        assertEquals(emptyList(), names("주민센터 일정 안내: 노원구 어르신 가정 방문 결정"))
        assertEquals(emptyList(), names("어떤 가상캡슐 이야기"))
    }

    @Test
    fun `성분 이름만 적힌 약은 목록에 있을 때만 뽑는다`() {
        val text = "와파린 복용 환자 주의사항. 아스피린 등 진통제와 함께 드시지 마세요."
        assertEquals(emptyList(), names(text))
        assertEquals(listOf("와파린", "아스피린"), names(text, setOf("와파린", "아스피린")))
    }

    @Test
    fun `자모 거리`() {
        assertEquals(1, DrugNames.distance(DrugNames.jamo("아모디핀"), DrugNames.jamo("아모디판"), 2))
        assertTrue(DrugNames.distance(DrugNames.jamo("아모디핀"), DrugNames.jamo("도와드림"), 2) > 2)
    }
}
