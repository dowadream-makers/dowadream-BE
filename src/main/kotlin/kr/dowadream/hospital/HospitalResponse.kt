package kr.dowadream.hospital

import io.swagger.v3.oas.annotations.media.Schema
import kr.dowadream.waiting.WaitingInfo

@Schema(description = "병원 한 곳")
data class HospitalResponse(
    @field:Schema(description = "병원 id", example = "4")
    val id: Long,
    @field:Schema(description = "병원 이름", example = "가상 바른정형외과의원")
    val name: String,
    /** 카드에 보여 줄 진료과. dept로 찾았으면 그 과, 아니면 첫 진료과, 없으면 종별(의원 등) */
    @field:Schema(description = "카드에 보여 줄 진료과. dept로 찾았으면 그 과, 아니면 첫 진료과, 없으면 종별(의원 등)", example = "정형외과", nullable = true)
    val deptName: String?,
    @field:Schema(description = "이 병원의 진료과 전체", example = "[\"정형외과\"]")
    val departments: List<String>,
    @field:Schema(description = "종별 (의원, 병원, 치과의원 등)", example = "의원", nullable = true)
    val typeName: String?,
    @field:Schema(description = "전화번호", example = "02-000-0000", nullable = true)
    val phone: String?,
    @field:Schema(description = "주소", example = "서울특별시 노원구 ...", nullable = true)
    val address: String?,
    @field:Schema(description = "병원 위도", example = "37.6583", nullable = true)
    val lat: Double?,
    @field:Schema(description = "병원 경도", example = "127.0568", nullable = true)
    val lng: Double?,
    @field:Schema(description = "병원 전체 전문의 수(모든 진료과). 없으면 화면에서 숨김", example = "2", nullable = true)
    val specialistTotal: Int?,
    @field:Schema(description = "deptName 진료과의 전문의 수. 진료과 정보가 없으면 null", example = "1", nullable = true)
    val deptSpecialistCount: Int?,
    /** 요청에 lat/lng가 있고 병원 좌표가 있을 때만 값이 있음 */
    @field:Schema(description = "사용자와의 직선거리(미터). 요청에 lat·lng가 있고 병원 좌표가 있을 때만 값이 있음", example = "446", nullable = true)
    val distanceM: Int?,
    /** null이면 "정보 없음" */
    @field:Schema(description = "지금 대기 현황. null이면 \"정보 없음\" (최근 30분 관리자 입력도, 최근 3분 센서 보고도 없음)", nullable = true)
    val waiting: WaitingInfo?,
    /** 시연용 가상 병원이면 true */
    @field:Schema(description = "시연용 가상 병원이면 true", example = "true")
    val demo: Boolean,
)
