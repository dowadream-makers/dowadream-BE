package kr.dowadream.admin

import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.http.HttpStatus
import kr.dowadream.help.HelperStatus
import kr.dowadream.help.HelpReportResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import kr.dowadream.common.ErrorResponse
import kr.dowadream.config.OpenApiConfig
import kr.dowadream.document.DocumentLog
import kr.dowadream.document.DocumentStats
import kr.dowadream.help.HelpAssignRequest
import kr.dowadream.help.HelpConfirmRequest
import kr.dowadream.help.HelpRequestResponse
import kr.dowadream.help.HelpService
import kr.dowadream.help.HelpStudentResponse
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

private const val AUTH = "Authorization"

/** 운영자 페이지의 생활 도움·문서 쉽게 보기 탭 (12/7 회의). 전체 관리자만 */
@Tag(name = "운영자", description = "관리자 페이지(/admin)용 API")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
@ApiResponse(responseCode = "403", description = "병원 계정으로는 쓸 수 없음", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
@RestController
@RequestMapping("/api/admin")
class AdminHelpController(
    private val adminAuth: AdminAuth,
    private val help: HelpService,
    private val documentLog: DocumentLog,
) {
    @Operation(summary = "생활 도움 요청 전체", description = "최근 요청 순. 이름·연락처·연결된 학생이 모두 들어 있습니다.")
    @GetMapping("/help/requests")
    fun requests(@Parameter(hidden = true) @RequestHeader(AUTH) authorization: String): List<HelpRequestResponse> {
        adminAuth.superFrom(authorization)
        return help.adminList()
    }

    @Operation(summary = "학생 봉사자 목록", description = "확인된 활동 시간 많은 순. 학생을 직접 연결할 때 씁니다.")
    @GetMapping("/help/students")
    fun students(@Parameter(hidden = true) @RequestHeader(AUTH) authorization: String): List<HelpStudentResponse> {
        adminAuth.superFrom(authorization)
        return help.adminStudents()
    }

    @Operation(summary = "학생 봉사자 승인", description = "승인한 학생만 어르신 요청을 보고 수락할 수 있습니다. 학교를 바꾸면 다시 승인해야 합니다.")
    @PostMapping("/help/students/{id}/approve")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun approve(
        @Parameter(hidden = true) @RequestHeader(AUTH) authorization: String,
        @Parameter(description = "학생 회원 id") @PathVariable id: Long,
    ) {
        adminAuth.superFrom(authorization)
        help.adminSetHelperStatus(id, HelperStatus.APPROVED)
    }

    @Operation(summary = "학생 봉사자 막기", description = "더는 요청을 보거나 수락하지 못합니다. 약속해 둔 도움은 다른 학생을 기다리는 상태로 돌아갑니다.")
    @PostMapping("/help/students/{id}/block")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun block(
        @Parameter(hidden = true) @RequestHeader(AUTH) authorization: String,
        @Parameter(description = "학생 회원 id") @PathVariable id: Long,
    ) {
        adminAuth.superFrom(authorization)
        help.adminSetHelperStatus(id, HelperStatus.BLOCKED)
    }

    @Operation(summary = "신고 목록", description = "최근 신고 순. 신고된 도움 요청이 함께 들어 있습니다.")
    @GetMapping("/help/reports")
    fun reports(@Parameter(hidden = true) @RequestHeader(AUTH) authorization: String): List<HelpReportResponse> {
        adminAuth.superFrom(authorization)
        return help.adminReports()
    }

    @Operation(summary = "신고 확인 마침")
    @PostMapping("/help/reports/{id}/handled")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun reportHandled(
        @Parameter(hidden = true) @RequestHeader(AUTH) authorization: String,
        @Parameter(description = "신고 id") @PathVariable id: Long,
    ) {
        adminAuth.superFrom(authorization)
        help.adminHandleReport(id)
    }

    @Operation(summary = "학생 직접 연결", description = "아무도 수락하지 않은 요청에 운영자가 학생을 붙입니다. 이미 연결돼 있으면 바꿉니다.")
    @PostMapping("/help/requests/{id}/assign")
    fun assign(
        @Parameter(hidden = true) @RequestHeader(AUTH) authorization: String,
        @Parameter(description = "요청 id") @PathVariable id: Long,
        @Valid @RequestBody req: HelpAssignRequest,
    ): HelpRequestResponse {
        adminAuth.superFrom(authorization)
        return help.adminAssign(id, req.helperId!!)
    }

    @Operation(summary = "활동 확인", description = "학생의 활동을 확인하고 인정 시간을 정합니다. 확인되면 학생이 활동 확인서를 출력할 수 있습니다(봉사시간·비교과 제출용 참고 자료).")
    @PostMapping("/help/requests/{id}/confirm")
    fun confirm(
        @Parameter(hidden = true) @RequestHeader(AUTH) authorization: String,
        @Parameter(description = "요청 id") @PathVariable id: Long,
        @Valid @RequestBody req: HelpConfirmRequest,
    ): HelpRequestResponse {
        adminAuth.superFrom(authorization)
        return help.adminConfirm(id, req.hours!!, req.note)
    }

    @Operation(summary = "요청 취소", description = "확인이 끝난 활동은 취소할 수 없습니다.")
    @PostMapping("/help/requests/{id}/cancel")
    fun cancel(
        @Parameter(hidden = true) @RequestHeader(AUTH) authorization: String,
        @Parameter(description = "요청 id") @PathVariable id: Long,
    ): HelpRequestResponse {
        adminAuth.superFrom(authorization)
        return help.adminCancel(id)
    }

    @Operation(
        summary = "문서 쉽게 보기 사용 현황",
        description = "최근 14일 날짜별 사용 횟수·실패·평균 걸린 시간과 AI 켜짐 여부. 문서 내용·사진은 저장하지 않아 볼 수 없습니다.",
    )
    @GetMapping("/documents/stats")
    fun documentStats(@Parameter(hidden = true) @RequestHeader(AUTH) authorization: String): DocumentStats {
        adminAuth.superFrom(authorization)
        return documentLog.stats()
    }
}
