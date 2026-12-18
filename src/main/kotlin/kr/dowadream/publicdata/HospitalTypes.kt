package kr.dowadream.publicdata

/** 심평원 종별코드(clCd) → 앱 분류 (docs/backend-roadmap.md 1-2) */
object HospitalTypes {
    fun appType(clCd: String?): String = when (clCd) {
        "31" -> "CLINIC"
        "01", "11", "21" -> "HOSPITAL"
        "71", "72", "73", "75" -> "PUBLIC"
        "41", "51" -> "DENTAL"
        "92", "93" -> "KOREAN_MED"
        "28", "29" -> "CARE"
        else -> "OTHER"
    }

    /**
     * 대학병원인지 (12/7 회의: 예약이 어려워 어르신께 권하기 어려우니 목록에서 뺀다).
     * 상급종합병원(01)은 모두, 종합병원(11)·병원(21)은 이름에 '대학'이 들어가면 대학병원으로 본다.
     * 예: 인제대학교상계백병원, 노원을지대학교병원. 시연 병원(인덕대학교 등)은 typeCode가 없어 해당하지 않는다.
     */
    fun isUniversityHospital(clCd: String?, name: String): Boolean =
        clCd == "01" || (clCd in setOf("11", "21") && name.contains("대학"))

    /** 심평원 진료과목코드 49 치과 */
    const val DENTAL = "49"

    /**
     * 치과 세부 과목 코드(49 치과 ~ 61 통합치의학과, 60은 없음).
     * 치과의원은 '치과(49)' 대신 치주과(54)·치과보철과(51) 같은 세부 과목으로만 잡혀 있어서
     * 49 하나로 찾으면 노원구 치과 202곳 중 1곳만 나왔다(12/17 운영 데이터 확인).
     */
    val DENTAL_DEPT_CODES = listOf("49", "50", "51", "52", "53", "54", "55", "56", "57", "58", "59", "61")

    /** 진료과목코드로 찾을 때 실제로 볼 코드들. 치과(49)는 치과 세부 과목 전부를 함께 본다. */
    fun searchDeptCodes(deptCode: String): List<String> =
        if (deptCode == DENTAL) DENTAL_DEPT_CODES else listOf(deptCode)
}
