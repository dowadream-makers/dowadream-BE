package kr.dowadream.publicdata

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HospitalTypesTest {
    @Test
    fun `상급종합병원과 이름에 대학이 든 종합병원은 대학병원`() {
        assertTrue(HospitalTypes.isUniversityHospital("01", "아무개병원"))
        assertTrue(HospitalTypes.isUniversityHospital("11", "인제대학교상계백병원"))
        assertTrue(HospitalTypes.isUniversityHospital("11", "노원을지대학교병원"))
    }

    @Test
    fun `동네 의원과 일반 종합병원, 시연 병원은 대학병원 아님`() {
        assertFalse(HospitalTypes.isUniversityHospital("11", "원자력병원"))
        assertFalse(HospitalTypes.isUniversityHospital("31", "대학내과의원"))
        assertFalse(HospitalTypes.isUniversityHospital(null, "인덕대학교"))
    }
}
