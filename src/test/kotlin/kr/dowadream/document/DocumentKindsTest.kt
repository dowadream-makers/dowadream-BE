package kr.dowadream.document

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DocumentKindsTest {
    private fun code(text: String) = DocumentKinds.of(text)?.code

    @Test
    fun `약봉투·검사·고지서·관공서 문서를 가림`() {
        assertEquals("DRUG", code("약 봉투\n김○○님 (3일분)\n아침: 레바미피드정 1정\n식후 30분에 복용하세요."))
        assertEquals("HOSPITAL", code("대장내시경 장정결제 복용 방법\n검사 전날 오후 8시: 1포를 물에 녹여 복용\n검사 당일 금식"))
        assertEquals("BILL", code("건강보험료 납부 고지서\n납부할 금액: 85,300원\n납기: 2026. 12. 10."))
        assertEquals("OFFICE", code("기초연금 신청 안내\n구비서류: 신분증, 통장 사본\n행정복지센터에 신청하세요."))
    }

    @Test
    fun `낱말 하나뿐이면 정하지 않음`() {
        assertNull(code("안녕하세요\n내일 검사 있어요"))
        assertEquals("", DocumentKinds.hint(null))
    }

    @Test
    fun `의심 문자는 종류를 정하지 않음`() {
        assertNull(code("[국민건강보험공단] 환급금 신청 안내\n계좌번호와 비밀번호를 입력하세요."))
    }

    @Test
    fun `AI에게 먼저 쓸 것을 알려 줌`() {
        assertContains(DocumentKinds.hint(DocumentKinds.all.first { it.code == "DRUG" }), "약은 하나도 빼지 마")
    }
}
