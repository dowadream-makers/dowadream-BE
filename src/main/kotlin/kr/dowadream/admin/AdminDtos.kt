package kr.dowadream.admin

import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.Valid
import jakarta.validation.constraints.DecimalMax
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.PositiveOrZero
import kr.dowadream.member.AuthProvider
import kr.dowadream.waiting.WaitingInfo
import java.time.Instant

@Schema(description = "운영자 로그인 요청")
data class AdminLoginRequest(
    @field:Schema(description = "운영자 아이디 (서버 환경변수 ADMIN_BOOTSTRAP_LOGIN)", example = "admin")
    @field:NotBlank(message = "아이디를 넣어 주세요.")
    val loginId: String,
    @field:Schema(description = "운영자 비밀번호", example = "change-me-please")
    @field:NotBlank(message = "비밀번호를 넣어 주세요.")
    val password: String,
)

@Schema(description = "운영자 토큰")
data class AdminTokenResponse(
    @field:Schema(description = "운영자 토큰(12시간). 이후 Authorization: Bearer <토큰> 으로 보냅니다")
    val token: String,
)

@Schema(description = "운영자 화면의 회원 한 명")
data class AdminMemberResponse(
    @field:Schema(description = "회원 id", example = "12")
    val id: Long,
    @field:Schema(description = "닉네임", example = "김순자")
    val nickname: String,
    @field:Schema(description = "가입 방법")
    val provider: AuthProvider,
    @field:Schema(description = "아이디 (아이디 가입만)", nullable = true, example = "dowa123")
    val loginId: String?,
    @field:Schema(description = "이메일 (아이디 가입만)", nullable = true, example = "grandma@example.com")
    val email: String?,
    @field:Schema(description = "가입 시각")
    val createdAt: Instant,
    @field:Schema(description = "마지막 접속 시각", nullable = true)
    val lastSeenAt: Instant?,
    @field:Schema(description = "탈퇴 시각 (탈퇴 회원만)", nullable = true)
    val deletedAt: Instant?,
)

@Schema(description = "운영자 화면의 병원 한 곳과 대기 상태")
data class AdminHospitalResponse(
    @field:Schema(description = "병원 id", example = "101")
    val id: Long,
    @field:Schema(description = "병원 이름", example = "월계연세의원")
    val name: String,
    @field:Schema(description = "종별", nullable = true, example = "의원")
    val typeName: String?,
    @field:Schema(description = "주소", nullable = true)
    val address: String?,
    @field:Schema(description = "의사 수 (공공데이터)", nullable = true, example = "2")
    val doctorTotal: Int?,
    @field:Schema(description = "환자 한 명 평균 진료시간(분). 예상 대기시간 계산에 씀", example = "5")
    val avgConsultMin: Double,
    @field:Schema(description = "직원이 입력한 대기 인원 (30분 동안 앱에 보임)", nullable = true, example = "4")
    val adminWaiting: Int?,
    @field:Schema(description = "직원 입력 시각", nullable = true)
    val adminUpdatedAt: Instant?,
    @field:Schema(description = "장치가 센 대기 인원 (3분 동안 앱에 보임)", nullable = true)
    val sensorWaiting: Int?,
    @field:Schema(description = "장치 값 시각", nullable = true)
    val sensorUpdatedAt: Instant?,
    @field:Schema(description = "지금 앱에 보이는 대기 정보. null이면 앱에는 '정보 없음'(전국 평균 참고)", nullable = true)
    val waiting: WaitingInfo?,
)

@Schema(description = "직원이 센 대기 인원")
data class WaitingRequest(
    @field:Schema(description = "대기 인원 (0~200). null이면 입력값을 지움", nullable = true, example = "4")
    @field:PositiveOrZero(message = "대기 인원은 0 이상으로 넣어 주세요.")
    @field:Max(200, message = "대기 인원은 200명까지 넣을 수 있어요.")
    val people: Int?,
)

@Schema(description = "평균 진료시간 바꾸기")
data class ConsultMinRequest(
    @field:Schema(description = "환자 한 명 평균 진료시간(분, 1~60)", example = "6")
    @field:DecimalMin("1", message = "평균 진료시간은 1~60분으로 넣어 주세요.")
    @field:DecimalMax("60", message = "평균 진료시간은 1~60분으로 넣어 주세요.")
    val avgConsultMin: Double,
    @field:Schema(description = "무엇으로 맞췄는지 (병원 페이지에서 보냄, 없으면 숫자로 적은 것)", nullable = true)
    @field:Valid
    val basis: ConsultBasis? = null,
)
