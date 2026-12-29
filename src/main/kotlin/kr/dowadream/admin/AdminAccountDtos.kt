package kr.dowadream.admin

import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size

@Schema(description = "운영자 계정 한 개")
data class AdminAccountResponse(
    @field:Schema(description = "계정 id", example = "3")
    val id: Long,
    @field:Schema(description = "로그인 아이디", example = "wolgye01")
    val loginId: String,
    @field:Schema(description = "맡은 병원 id. null이면 전체 관리자", nullable = true, example = "101")
    val hospitalId: Long?,
    @field:Schema(description = "맡은 병원 이름. null이면 전체 관리자", nullable = true, example = "월계연세의원")
    val hospitalName: String?,
)

@Schema(description = "병원 계정 만들기")
data class AdminAccountCreateRequest(
    @field:Schema(description = "로그인 아이디 (영문·숫자·밑줄 4~20자, 소문자로 저장)", example = "wolgye01")
    @field:Pattern(regexp = "^[A-Za-z0-9_]{4,20}$", message = "아이디는 영문·숫자 4~20자로 넣어 주세요.")
    val loginId: String,
    @field:Schema(description = "비밀번호 (8자 이상)", example = "hospital-pass-1")
    @field:Size(min = 8, max = 72, message = "비밀번호는 8자 이상으로 넣어 주세요.")
    val password: String,
    @field:Schema(description = "맡을 병원 id", example = "101")
    @field:NotNull(message = "병원을 골라 주세요.")
    val hospitalId: Long?,
)

@Schema(description = "병원 계정 비밀번호 바꾸기")
data class AdminPasswordRequest(
    @field:Schema(description = "새 비밀번호 (8자 이상)")
    @field:NotBlank(message = "비밀번호를 넣어 주세요.")
    @field:Size(min = 8, max = 72, message = "비밀번호는 8자 이상으로 넣어 주세요.")
    val password: String,
)
