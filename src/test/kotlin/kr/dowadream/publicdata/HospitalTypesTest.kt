package kr.dowadream.publicdata

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class HospitalTypesTest {
    @Test
    fun `치과로 찾으면 치과 세부 과목까지 함께 본다`() {
        val codes = HospitalTypes.searchDeptCodes("49")
        assertTrue("49" in codes)
        assertTrue("54" in codes) // 치주과
        assertTrue("51" in codes) // 치과보철과
        assertTrue("61" in codes) // 통합치의학과
        assertEquals(12, codes.size)
    }

    @Test
    fun `다른 과는 그 코드 하나만 본다`() {
        assertEquals(listOf("03"), HospitalTypes.searchDeptCodes("03"))
        assertEquals(listOf("05"), HospitalTypes.searchDeptCodes("05"))
    }
}
