package kr.dowadream.drug

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 이름·코드는 시험용으로 지어낸 짝 (실제 금기 정보 아님) */
class DurIndexTest {
    private val index = DurIndex(
        taboo = listOf(DurPair("A1", "B1", "시험 이유")),
        tabooIngredients = listOf(DurIngredient("A1", "와파린나트륨"), DurIngredient("B1", "케토롤락트로메타민")),
        effectIngredients = listOf(DurIngredient("E1", "로라타딘", "항히스타민제"), DurIngredient("E2", "세티리진염산염", "항히스타민제")),
        products = listOf("쿠마딘정2밀리그램(와파린나트륨)" to "A1", "타라신정(케토롤락트로메타민)" to "B1", "클라리틴정(로라타딘)" to "E1", "지르텍정(세티리진염산염)" to "E2", "로라틴정(로라타딘)" to "E1"),
    )

    private fun found(vararg names: String, status: DrugStatus = DrugStatus.CONFIRMED) = names.map { DrugCheck(it, status) }

    @Test
    fun `함께 먹으면 안 되는 짝을 제품 이름으로 찾는다`() {
        val r = index.check(found("타라신정", "소화정", "쿠마딘정"))!!
        assertEquals(listOf(DrugWarning(InteractionKind.TABOO, listOf("타라신정", "쿠마딘정"), "시험 이유")), r.warnings)
    }

    @Test
    fun `성분 이름으로 적혀 있어도 찾는다`() {
        assertEquals(InteractionKind.TABOO, index.check(found("와파린정", "타라신정"))!!.warnings.single().kind)
    }

    @Test
    fun `비슷한 효과의 약이 겹치면 알린다`() {
        val w = index.check(found("클라리틴정", "지르텍정"))!!.warnings.single()
        assertEquals(InteractionKind.DUPLICATE to "항히스타민제", w.kind to w.reason)
        assertEquals(1, index.check(found("클라리틴정", "로라틴정"))!!.warnings.size)
    }

    @Test
    fun `한 약을 제품과 성분 이름으로 적은 것은 겹친 약이 아니다`() {
        assertTrue(index.check(found("클라리틴정", "로라타딘"))!!.warnings.isEmpty())
    }

    @Test
    fun `이름이 확실하지 않거나 넣는 약은 확인하지 못했다고 한다`() {
        val r = index.check(found("쿠마딘정", "타라신 점안액") + found("모르는정", status = DrugStatus.NOT_FOUND))!!
        assertTrue(r.warnings.isEmpty())
        assertEquals(listOf("타라신 점안액", "모르는정"), r.unchecked)
    }

    @Test
    fun `자료가 없으면 확인하지 못한 것이고 약이 하나면 결과가 없다`() {
        assertFalse(DurIndex.EMPTY.check(found("쿠마딘정", "타라신정"))!!.checked)
        assertNull(index.check(found("쿠마딘정")))
    }

    @Test
    fun `양방향으로 온 제품 짝을 성분 짝 하나로 줄인다`() {
        val d = DurData()
        d.addTaboo(mapOf("INGR_CODE" to "B", "INGR_KOR_NAME" to "나", "ITEM_SEQ" to "2", "MIXTURE_INGR_CODE" to "A", "MIXTURE_INGR_KOR_NAME" to "가", "MIXTURE_ITEM_SEQ" to "1", "PROHBT_CONTENT" to ""))
        d.addTaboo(mapOf("INGR_CODE" to "A", "INGR_KOR_NAME" to "가", "ITEM_SEQ" to "1", "MIXTURE_INGR_CODE" to "B", "MIXTURE_INGR_KOR_NAME" to "나", "MIXTURE_ITEM_SEQ" to "2", "PROHBT_CONTENT" to " 이유\n"))
        d.addTaboo(mapOf("ITEM_SEQ" to "3"))
        assertEquals<Map<Pair<String, String>, String?>>(mapOf(("A" to "B") to "이유"), d.pairs)
        assertEquals(setOf("1" to "A", "2" to "B"), d.items)
    }
}
