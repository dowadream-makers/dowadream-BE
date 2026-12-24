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

    @Test
    fun `12를 더해 괄호에 남긴 시각은 통과`() {
        assertEquals(emptyList(), DocumentExplainer.unverifiedNumbers("저녁은 오후 7시 이전에", listOf("오후 7시(19시) 전에 드세요.")))
    }

    @Test
    fun `글자 인식이 O와 l로 읽은 숫자는 원문 숫자로 봄`() {
        val ocr = "기간: 2O26. 12. 3l.\n문의: O2-93O-1234"
        assertEquals(emptyList(), DocumentExplainer.unverifiedNumbers(ocr, listOf("12월 31일까지", "02-930-1234로 전화하세요.")))
    }

    @Test
    fun `괄호에 같은 말을 되풀이하면 지움`() {
        assertEquals("대상포진 예방접종이에요.", DocumentExplainer.dropEchoParens("대상포진(대상포진) 예방접종이에요."))
        assertEquals("참여신청서는 현장에서 쓰세요.", DocumentExplainer.dropEchoParens("참여신청서(참여 신청서)는 현장에서 쓰세요."))
        assertEquals("금식(아무것도 드시지 않기)하세요.", DocumentExplainer.dropEchoParens("금식(아무것도 드시지 않기)하세요."))
        assertEquals("밤 9시(21시)", DocumentExplainer.dropEchoParens("밤 9시(21시)"))
        assertEquals("소화기 질환은 과식을 피하세요.", DocumentExplainer.dropEchoParens("소화기 질환(소화기 질환)은 과식을 피하세요."))
        assertEquals("와파린정 2mg은 저녁에 드세요.", DocumentExplainer.dropEchoParens("와파린정(약 이름) 2mg은 저녁에 드세요."))
    }

    @Test
    fun `의심 문자 답에선 링크 주소를 뺌`() {
        val scam = "환급금이 미수령입니다. 아래 링크에서 계좌번호와 비밀번호를 입력하세요. http://nhis-refund.co/kr"
        val (s, p) = DocumentExplainer.tidy(scam, "nhis-refund.co/kr 링크가 적힌 문자예요.", listOf("링크 주소는 http://nhis-refund.co/kr 입니다.", "링크는 누르지 마세요."))
        assertEquals("링크 링크가 적힌 문자예요.", s)
        assertEquals(listOf("링크는 누르지 마세요."), p)
        // 12/24 채점: AI가 "입력하면 입금된다"를 "입금하라고 한다"로 뒤집어 씀
        val (first, rest) = EasyTerms.guardScam(scam, listOf("이 문자는 환급금을 입금하라고 합니다."), listOf("환급금이 아직 안 들어왔다고 적혀 있어요."))
        assertEquals(EasyTerms.SCAM_FIRST, first)
        assertEquals(listOf("환급금이 아직 안 들어왔다고 적혀 있어요."), rest)
        assertEquals(listOf("가") to listOf("나"), EasyTerms.guardScam("12월 15일에 입금하세요.", listOf("가"), listOf("나")))
        val bill = "가상계좌 및 위택스(www.wetax.go.kr)로 납부 가능"
        assertEquals(listOf("위택스(www.wetax.go.kr)로 내도 돼요."), DocumentExplainer.tidy(bill, "", listOf("위택스(www.wetax.go.kr)로 내도 돼요.")).second)
    }
}
