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

    @Test
    fun `성분이 반복되거나 표기만 다르면 단일제로 본다`() {
        assertEquals("A", DurCode.of("A", "Aceclofenac/Aceclofenac"))
        assertEquals("A", DurCode.of("A", "Levofloxacin/Levofloxacin Hydrate"))
        assertEquals("A", DurCode.of("A", null))
        assertEquals("A+ezetimibe/simvastatin", DurCode.of("A", "Simvastatin/Ezetimibe/Ezetimibe/Simvastatin"))
    }

    @Test
    fun `복합제의 금기를 같은 성분의 단일제에 옮기지 않는다`() {
        val d = DurData(mapOf("1" to "Ezetimibe/Simvastatin", "2" to "Ketoconazole"))
        d.addTaboo(mapOf("INGR_CODE" to "E", "INGR_KOR_NAME" to "에제티미브", "ITEM_SEQ" to "1", "MIXTURE_INGR_CODE" to "K", "MIXTURE_INGR_KOR_NAME" to "케토코나졸", "MIXTURE_ITEM_SEQ" to "2", "PROHBT_CONTENT" to "근증"))
        val names = mapOf("1" to "바이토린정10/20", "2" to "니조랄정")
        val index = DurIndex(d.pairs.map { (k, v) -> DurPair(k.first, k.second, v) }, d.ingredients.values.toList(), emptyList(), d.items.map { (seq, code) -> names.getValue(seq) to code })

        assertEquals("근증", index.check(found("바이토린정", "케토코나졸"))!!.warnings.single().reason)
        val single = index.check(found("에제티미브", "케토코나졸"))!!
        assertTrue(single.warnings.isEmpty())
        assertEquals(listOf("에제티미브"), single.unchecked)
        assertTrue(index.check(found("이지트롤정", "케토코나졸"))!!.warnings.isEmpty())
    }

    @Test
    fun `복합제와 그 안의 성분 이름은 겹친 약이 아니다`() {
        val i = DurIndex(
            listOf(DurPair("X", "Y", null)), emptyList(),
            listOf(DurIngredient("E1", "로라타딘", "항히스타민제"), DurIngredient("E1+a/b", "로라타딘", "항히스타민제")),
            listOf("복합로라정" to "E1+a/b"),
        )
        assertTrue(i.check(found("복합로라정", "로라타딘"))!!.warnings.isEmpty())
    }
}
