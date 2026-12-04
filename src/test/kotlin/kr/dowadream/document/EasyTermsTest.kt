package kr.dowadream.document

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EasyTermsTest {
    @Test
    fun `문서에 나온 말만 고름`() {
        val found = EasyTerms.find("검사 전일 21시 이후 금식하시고 신분증을 지참하여 내원하시기 바랍니다.").map { it.first }
        assertEquals(setOf("전일", "금식", "지참", "내원"), found.toSet())
    }

    @Test
    fun `2글자 말은 낱말 속에 있으면 안 고름`() {
        // "계좌"는 낱말 첫머리, "미납"은 "추가미납" 속이라 안 고름
        val found = EasyTerms.find("계좌로 추가미납분을").map { it.first }
        assertTrue("계좌" in found)
        assertTrue("미납" !in found)
    }

    @Test
    fun `나온 말이 없으면 빈 글`() {
        assertEquals("", EasyTerms.hint("안녕하세요"))
    }

    @Test
    fun `비밀번호를 달라는 글엔 풀이 대신 주의를 붙임`() {
        assertTrue(EasyTerms.find("환급금 미수령, 계좌번호와 비밀번호를 입력하세요").isNotEmpty())
        assertEquals(EasyTerms.SCAM_NOTE, EasyTerms.hint("환급금 미수령, 계좌번호와 비밀번호를 입력하세요"))
        assertEquals(EasyTerms.SCAM_NOTE, EasyTerms.hint("엄마 카드 비밀번호 좀 보내줘"))
        assertTrue(EasyTerms.hint("환급금 신청 안내. 공단은 문자로 계좌 비밀번호를 요구하지 않습니다.").startsWith("<용어 풀이>"))
    }

    @Test
    fun `지시문 파일을 읽음`() {
        assertTrue(DocumentExplainer.SYSTEM_PROMPT.startsWith("너는 노원구 어르신께"))
    }
}
