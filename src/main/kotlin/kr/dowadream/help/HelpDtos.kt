package kr.dowadream.help

import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.DecimalMax
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import java.math.BigDecimal
import java.time.Instant

@Schema(description = "생활 도움에서 쓰는 내 역할")
data class HelpProfile(
    @field:Schema(description = "ELDER(어르신·도움 받기) / STUDENT(학생 봉사자). null이면 아직 안 고름", nullable = true, example = "STUDENT")
    val role: String?,
    @field:Schema(description = "학교 이름 (학생만)", nullable = true, example = "인덕대학교")
    val schoolName: String?,
    @field:Schema(description = "학교 급 (학생만): UNIV 대학교(비교과), HIGH 고등학교·MIDDLE 중학교(봉사시간)", nullable = true, example = "UNIV")
    val schoolLevel: String?,
    @field:Schema(description = "학생만: PENDING(운영자 확인 기다림), APPROVED(수락할 수 있음), BLOCKED(이용할 수 없음)", nullable = true, example = "APPROVED")
    val helperStatus: String?,
)

@Schema(description = "역할 정하기")
data class HelpProfileRequest(
    @field:Schema(description = "ELDER 또는 STUDENT", example = "STUDENT")
    @field:Pattern(regexp = "^(ELDER|STUDENT)$", message = "역할을 골라 주세요.")
    val role: String,
    @field:Schema(description = "학교 이름 (학생이면 꼭)", nullable = true, example = "인덕대학교")
    @field:Size(max = 40, message = "학교 이름은 40자까지 넣어 주세요.")
    val schoolName: String? = null,
    @field:Schema(description = "학교 급 (학생이면 꼭): UNIV, HIGH, MIDDLE", nullable = true, example = "UNIV")
    @field:Pattern(regexp = "^(UNIV|HIGH|MIDDLE)$", message = "학교 급을 골라 주세요.")
    val schoolLevel: String? = null,
)

@Schema(description = "생활 도움 요청 보내기 (어르신)")
data class HelpCreateRequest(
    @field:Schema(description = "도움 종류: HOSPITAL 병원 동행, PAPER 서류 발급, PHONE 휴대폰 사용, OTHER 다른 도움", example = "HOSPITAL")
    @field:Pattern(regexp = "^(HOSPITAL|PAPER|PHONE|OTHER)$", message = "도움 종류를 골라 주세요.")
    val kind: String,
    @field:Schema(description = "만날 곳", example = "월계역 1번 출구")
    @field:NotBlank(message = "만날 곳을 적어 주세요.")
    @field:Size(max = 100, message = "만날 곳은 100자까지 적어 주세요.")
    val place: String,
    @field:Schema(description = "만날 곳 근처 위도 (선택, 가까운 학생에게 먼저 보이게)", nullable = true, example = "37.6543")
    val lat: Double? = null,
    @field:Schema(description = "만날 곳 근처 경도 (선택)", nullable = true, example = "127.0565")
    val lng: Double? = null,
    @field:Schema(description = "만날 시각 (지금부터 30일 안)", example = "2026-12-10T01:00:00Z")
    @field:NotNull(message = "만날 날짜와 시간을 골라 주세요.")
    val meetAt: Instant?,
    @field:Schema(description = "필요한 도움 (선택, 300자)", nullable = true, example = "정형외과 진료 접수를 도와주세요")
    @field:Size(max = 300, message = "300자까지 적어 주세요.")
    val memo: String? = null,
    @field:Schema(description = "연락처 (선택). 연결된 학생과 운영자만 봅니다", nullable = true, example = "010-1234-5678")
    @field:Size(max = 30, message = "연락처는 30자까지 넣어 주세요.")
    @field:Pattern(regexp = "^\\s*$|^\\s*0\\d{1,2}[- ]?\\d{3,4}[- ]?\\d{4}\\s*$", message = "전화번호를 숫자로 넣어 주세요. 예: 010-1234-5678")
    val contact: String? = null,
)

@Schema(description = "도움에 연결된 학생")
data class HelpPerson(
    @field:Schema(description = "회원 id", example = "21")
    val id: Long,
    @field:Schema(description = "이름(닉네임)", example = "김도움")
    val nickname: String,
    @field:Schema(description = "학교 이름 (학생만)", nullable = true, example = "인덕대학교")
    val schoolName: String?,
    @field:Schema(description = "학교 급 (학생만)", nullable = true, example = "UNIV")
    val schoolLevel: String?,
)

@Schema(description = "생활 도움 요청 한 건. 보는 사람에 따라 연락처·이름이 비어 있을 수 있음")
data class HelpRequestResponse(
    @field:Schema(description = "요청 id", example = "5")
    val id: Long,
    @field:Schema(description = "도움 종류", example = "HOSPITAL")
    val kind: String,
    @field:Schema(description = "도움 종류 이름", example = "병원 동행")
    val kindName: String,
    @field:Schema(description = "필요한 도움", nullable = true)
    val memo: String?,
    @field:Schema(description = "만날 곳", example = "월계역 1번 출구")
    val place: String,
    @field:Schema(description = "만날 시각")
    val meetAt: Instant,
    @field:Schema(description = "상태: OPEN, MATCHED, DONE, CONFIRMED, CANCELED", example = "OPEN")
    val status: String,
    @field:Schema(description = "학생 위치에서 만날 곳까지 거리(m). 위치를 보냈고 좌표가 있을 때만", nullable = true, example = "850")
    val distanceM: Int?,
    @field:Schema(description = "만날 곳 대략 좌표(지도 보기용). 연결된 학생·운영자·본인만", nullable = true, example = "37.633")
    val lat: Double? = null,
    @field:Schema(description = "만날 곳 대략 좌표(지도 보기용). 연결된 학생·운영자·본인만", nullable = true, example = "127.059")
    val lng: Double? = null,
    @field:Schema(description = "요청한 어르신 이름. 연결된 학생·운영자·본인만", nullable = true)
    val requesterName: String?,
    @field:Schema(description = "연락처. 연결된 학생·운영자·본인만", nullable = true)
    val contact: String?,
    @field:Schema(description = "연결된 학생", nullable = true)
    val helper: HelpPerson?,
    @field:Schema(description = "학생이 도움을 마친 시각", nullable = true)
    val doneAt: Instant?,
    @field:Schema(description = "운영자가 활동을 확인한 시각 (확인서 발급 가능)", nullable = true)
    val confirmedAt: Instant?,
    @field:Schema(description = "인정된 활동 시간", nullable = true, example = "2.0")
    val hours: BigDecimal?,
    @field:Schema(description = "요청한 시각")
    val createdAt: Instant,
)

@Schema(description = "운영자: 학생 직접 연결")
data class HelpAssignRequest(
    @field:Schema(description = "연결할 학생 회원 id", example = "21")
    @field:NotNull(message = "학생을 골라 주세요.")
    val helperId: Long?,
)

@Schema(description = "운영자: 활동 확인 (봉사·비교과 확인서용)")
data class HelpConfirmRequest(
    @field:Schema(description = "인정할 활동 시간 (0.5~8시간, 0.5 단위 권장)", example = "2.0")
    @field:NotNull(message = "활동 시간을 넣어 주세요.")
    @field:DecimalMin("0.5", message = "활동 시간은 0.5~8시간으로 넣어 주세요.")
    @field:DecimalMax("8", message = "활동 시간은 0.5~8시간으로 넣어 주세요.")
    val hours: BigDecimal?,
    @field:Schema(description = "운영자 메모 (선택)", nullable = true)
    @field:Size(max = 200)
    val note: String? = null,
)

@Schema(description = "운영자: 학생 봉사자 한 명")
data class HelpStudentResponse(
    @field:Schema(description = "회원 id", example = "21")
    val id: Long,
    @field:Schema(description = "이름", example = "김도움")
    val nickname: String,
    @field:Schema(description = "학교 이름", nullable = true)
    val schoolName: String?,
    @field:Schema(description = "학교 급", nullable = true)
    val schoolLevel: String?,
    @field:Schema(description = "진행 중인 도움 수", example = "1")
    val active: Int,
    @field:Schema(description = "확인된 활동 수", example = "3")
    val confirmed: Int,
    @field:Schema(description = "확인된 활동 시간 합계", example = "6.0")
    val totalHours: BigDecimal,
    @field:Schema(description = "PENDING(확인 기다림), APPROVED(승인), BLOCKED(막음)", example = "PENDING")
    val helperStatus: String,
)

@Schema(description = "생활 도움 신고하기")
data class HelpReportRequest(
    @field:Schema(description = "NO_SHOW 약속한 때 오지 않음, MONEY 돈이나 물건을 달라고 함, RUDE 말이나 행동이 불편함, OTHER 다른 문제", example = "NO_SHOW")
    @field:Pattern(regexp = "^(NO_SHOW|MONEY|RUDE|OTHER)$", message = "신고 이유를 골라 주세요.")
    val reason: String,
)

@Schema(description = "운영자: 신고 한 건")
data class HelpReportResponse(
    @field:Schema(description = "신고 id", example = "3")
    val id: Long,
    @field:Schema(description = "신고 이유", example = "약속한 때 오지 않음")
    val reasonName: String,
    @field:Schema(description = "신고한 사람이 어르신이면 ELDER, 학생이면 STUDENT", example = "ELDER")
    val reporterRole: String,
    @field:Schema(description = "신고한 시각")
    val createdAt: Instant,
    @field:Schema(description = "운영자가 확인을 마친 시각", nullable = true)
    val handledAt: Instant?,
    @field:Schema(description = "신고된 도움 요청")
    val request: HelpRequestResponse,
)
