package kr.dowadream.document

import kotlin.test.Test
import kotlin.test.assertEquals

class DocumentExplainerTest {
    private val source = "재검사 기간: 2026. 12. 15.(화) ~ 2026. 12. 31.(목)\n검사 전일 21시 이후 금식. 본인부담금 13,500원. 문의 02-2116-4567"

    @Test
    fun `원문에 있는 숫자는 통과`() {
        val out = listOf("12월 15일부터 12월 31일까지 검사하세요.", "늦으면 13,500원을 내요.", "02-2116-4567로 전화하세요.")
        assertEquals(emptyList(), DocumentExplainer.unverifiedNumbers(source, out))
    }

    @Test
    fun `24시를 12시로 바꾼 시각은 통과`() {
        assertEquals(emptyList(), DocumentExplainer.unverifiedNumbers(source, listOf("밤 9시(21시)부터 굶으세요.")))
    }

    @Test
    fun `원문에 없는 숫자는 잡아냄`() {
        val out = listOf("12월 20일까지 15,000원을 내세요.", "1번 창구로 가세요.")
        assertEquals(listOf("20", "15,000"), DocumentExplainer.unverifiedNumbers(source, out))
    }

    @Test
    fun `붙여 쓴 날짜의 조각도 원문 숫자로 봄`() {
        assertEquals(emptyList(), DocumentExplainer.unverifiedNumbers("납기 2026.12.28", listOf("12월 28일까지 내세요.")))
    }
}
