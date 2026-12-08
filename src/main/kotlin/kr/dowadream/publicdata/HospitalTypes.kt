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
}
