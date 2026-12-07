package kr.dowadream.drug

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 실제 식약처 목록 대신 몇 줄짜리 목록으로 판정 규칙을 본다 */
class DrugIndexTest {
    private val index = DrugIndex(
        listOf(
            DrugEntry("아모디핀정(암로디핀캄실산염)", cancelled = false),
            DrugEntry("한미메트포르민서방정500밀리그램(메트포르민염산염)", cancelled = false),
            DrugEntry("리피토정10밀리그램(아토르바스타틴칼슘삼수화물)", cancelled = false),
            DrugEntry("쿠마딘정2밀리그램(와파린나트륨)", cancelled = false),
            DrugEntry("록소프로펜정60밀리그램(록소프로펜나트륨수화물)", cancelled = false),
            DrugEntry("옛날없어진정(옛날성분)", cancelled = true),
        ),
    )

    private fun statuses(text: String) = DrugCatalog.check(text, index).checks.associate { it.name to it.status }

    @Test
    fun `있는 약, 성분 이름, 지어낸 약, 잘못 읽은 약, 취소된 약`() {
        val text = "처방의약품: 아모디핀정 5mg 1일 1회, 메트포르민서방정 500mg, 아토르바스타틴 10mg, 도와드림정 10mg, 아모디판정 5mg, 옛날없어진정 1정\n와파린 복용 중이면 알려 주세요."
        val s = statuses(text)
        assertEquals(DrugStatus.CONFIRMED, s["아모디핀정"])
        assertEquals(DrugStatus.CONFIRMED, s["메트포르민서방정"])
        assertEquals(DrugStatus.CONFIRMED, s["아토르바스타틴"])
        assertEquals(DrugStatus.CONFIRMED, s["와파린"])
        assertEquals(DrugStatus.NOT_FOUND, s["도와드림정"])
        assertEquals(DrugStatus.SIMILAR, s["아모디판정"])
        assertEquals(DrugStatus.CANCELLED, s["옛날없어진정"])
        val similar = DrugCatalog.check(text, index).checks.first { it.name == "아모디판정" }
        assertEquals(listOf("아모디핀정"), similar.suggestions)
    }

    @Test
    fun `목록이 비어 있으면 아무것도 판정하지 않는다`() {
        assertTrue(DrugCatalog.check("도와드림정 10mg 1일 1회 복용", DrugIndex.EMPTY).checks.isEmpty())
    }

    @Test
    fun `약이 모두 목록에 있으면 AI 지시를 붙이지 않는다`() {
        assertEquals("", DrugCatalog.hint(DrugCatalog.check("아모디핀정 5mg 1일 1회 복용", index)))
        val hint = DrugCatalog.hint(DrugCatalog.check("아모디핀정 5mg, 도와드림정 10mg 1일 1회 복용", index))
        assertTrue("도와드림정: 식약처 의약품 목록에서 찾지 못함" in hint)
        assertTrue("아모디핀정: 식약처 의약품 목록에 있음" in hint)
    }

    @Test
    fun `AI가 원문에 없던 약 이름을 보태면 잡아낸다`() {
        val source = "복약 안내: 아모디핀정 5mg 1일 1회 아침 식후"
        val outputs = listOf("아모디핀정(혈압약)은 하루 한 번 아침에 드세요.", "타이레놀정 500mg도 함께 드세요.")
        assertEquals(listOf("타이레놀정"), DrugCatalog.unverified(source, outputs, DrugIndex.EMPTY))
        assertEquals(emptyList(), DrugCatalog.unverified(source, listOf("아모디핀정 5mg은 혈압약이에요."), index))
    }

    @Test
    fun `약 이름 뒤 괄호에 원문에 없는 풀이를 달면 지운다`() {
        val source = "아침: 도와정 1정, 레바미피드정 1정\n저녁: 와파린정 2mg 1정 (항응고제)\n복용"
        val names = DrugCatalog.namesIn(source, DrugIndex.EMPTY)
        assertEquals("아침에 도와정 1정과 레바미피드정 1정을 드세요.", DrugCatalog.dropInventedParens(source, "아침에 도와정 1정과 레바미피드정(소염진통제) 1정을 드세요.", names))
        assertEquals("와파린정 2mg(항응고제)은 저녁에 드세요.", DrugCatalog.dropInventedParens(source, "와파린정 2mg(항응고제)은 저녁에 드세요.", names))
        assertEquals("와파린정 2mg은 저녁에.", DrugCatalog.dropInventedParens(source, "와파린정 2mg(피를 묽게 하는 약)은 저녁에.", names))
        assertEquals("밤 9시(21시)", DrugCatalog.dropInventedParens(source, "밤 9시(21시)", names))
    }
}
