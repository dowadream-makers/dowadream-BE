package kr.dowadream.help

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import kr.dowadream.auth.MemberTokens
import kr.dowadream.common.ErrorResponse
import kr.dowadream.config.OpenApiConfig
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

private const val AUTH = "Authorization"

@Tag(
    name = "생활 도움",
    description = "어르신 생활 도움 요청 ↔ 학생 봉사자 연결. 회원 토큰(bearerAuth)이 필요하고, 먼저 /api/help/profile로 역할(ELDER/STUDENT)을 정합니다. " +
        "흐름: 어르신 요청(OPEN) → 학생 수락(MATCHED) → 학생 '도움 마침'(DONE) → 운영자 확인(CONFIRMED, 확인서). " +
        "연결 전 학생에게는 이름·연락처를 보여 주지 않습니다.",
)
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
@ApiResponse(responseCode = "401", description = "회원 토큰이 없거나 틀림", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
@RestController
@RequestMapping("/api/help")
class HelpController(
    private val help: HelpService,
    private val tokens: MemberTokens,
) {
    @Operation(summary = "내 역할 보기", description = "role이 null이면 아직 안 골랐으니 화면에서 '도움 받기/학생 봉사' 고르기를 보여 줍니다.")
    @GetMapping("/profile")
    fun profile(@Parameter(hidden = true) @RequestHeader(AUTH) authorization: String) = help.profile(tokens.memberIdFrom(authorization))

    @Operation(summary = "내 역할 정하기", description = "ELDER(도움 받기) 또는 STUDENT(학생 봉사). 학생은 학교 이름·학교 급이 꼭 필요합니다. 나중에 바꿀 수 있습니다.")
    @ApiResponse(responseCode = "400", description = "학생인데 학교 정보가 없음", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @PutMapping("/profile")
    fun setProfile(
        @Parameter(hidden = true) @RequestHeader(AUTH) authorization: String,
        @Valid @RequestBody req: HelpProfileRequest,
    ) = help.setProfile(tokens.memberIdFrom(authorization), req)

    @Operation(summary = "도움 요청 보내기 (어르신)", description = "만날 시각은 지금부터 30일 안. 진행 중인 요청은 3개까지. 연락처는 연결된 학생·운영자만 봅니다.")
    @ApiResponse(responseCode = "201", description = "요청됨 (OPEN)")
    @ApiResponse(responseCode = "403", description = "어르신(ELDER)으로 등록하지 않음", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @ApiResponse(responseCode = "409", description = "진행 중인 요청이 너무 많음", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @PostMapping("/requests")
    @ResponseStatus(HttpStatus.CREATED)
    fun create(
        @Parameter(hidden = true) @RequestHeader(AUTH) authorization: String,
        @Valid @RequestBody req: HelpCreateRequest,
    ) = help.create(tokens.memberIdFrom(authorization), req)

    @Operation(summary = "내 요청 목록 (어르신)", description = "진행 중인 요청이 먼저(가까운 날부터), 그다음 지났거나 끝난 요청(최근 것부터). 학생이 연결되면 helper에 이름·학교가 들어 있습니다.")
    @GetMapping("/requests/mine")
    fun mine(@Parameter(hidden = true) @RequestHeader(AUTH) authorization: String) = help.mine(tokens.memberIdFrom(authorization))

    @Operation(summary = "내 요청 취소 (어르신)", description = "학생을 기다리거나 연결된 상태에서만 취소할 수 있습니다.")
    @ApiResponse(responseCode = "409", description = "이미 끝난 요청", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @PostMapping("/requests/{id}/cancel")
    fun cancel(
        @Parameter(hidden = true) @RequestHeader(AUTH) authorization: String,
        @Parameter(description = "요청 id") @PathVariable id: Long,
    ) = help.cancelByRequester(tokens.memberIdFrom(authorization), id)

    @Operation(summary = "도움을 기다리는 요청 (학생)", description = "lat·lng를 주면 가까운 순, 없으면 만날 시각 순. 이름·연락처는 비어 있습니다. 위치는 저장하지 않습니다.")
    @ApiResponse(responseCode = "403", description = "학생(STUDENT)으로 등록하지 않음", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @GetMapping("/open")
    fun open(
        @Parameter(hidden = true) @RequestHeader(AUTH) authorization: String,
        @Parameter(description = "학생 위도 (선택)", example = "37.6543") @RequestParam(required = false) lat: Double?,
        @Parameter(description = "학생 경도 (선택)", example = "127.0565") @RequestParam(required = false) lng: Double?,
    ) = help.open(tokens.memberIdFrom(authorization), lat, lng)

    @Operation(summary = "요청 수락 (학생)", description = "먼저 누른 한 명만 연결됩니다. 연결되면 어르신 이름·연락처를 볼 수 있습니다.")
    @ApiResponse(responseCode = "409", description = "이미 다른 학생이 수락했거나 취소됨", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @PostMapping("/requests/{id}/accept")
    fun accept(
        @Parameter(hidden = true) @RequestHeader(AUTH) authorization: String,
        @Parameter(description = "요청 id") @PathVariable id: Long,
    ) = help.accept(tokens.memberIdFrom(authorization), id)

    @Operation(summary = "수락 취소 (학생)", description = "못 가게 됐을 때. 요청은 다시 다른 학생을 기다립니다(OPEN).")
    @PostMapping("/requests/{id}/give-up")
    fun giveUp(
        @Parameter(hidden = true) @RequestHeader(AUTH) authorization: String,
        @Parameter(description = "요청 id") @PathVariable id: Long,
    ) = help.giveUp(tokens.memberIdFrom(authorization), id)

    @Operation(summary = "도움 마침 (학생)", description = "만날 시각이 지난 뒤에 누릅니다. 운영자가 확인하면 활동 확인서를 받을 수 있습니다.")
    @PostMapping("/requests/{id}/done")
    fun done(
        @Parameter(hidden = true) @RequestHeader(AUTH) authorization: String,
        @Parameter(description = "요청 id") @PathVariable id: Long,
    ) = help.done(tokens.memberIdFrom(authorization), id)

    @Operation(summary = "신고하기 (어르신·학생)", description = "연결된 어르신과 학생만 할 수 있습니다. 운영자가 확인합니다. 같은 도움을 다시 신고해도 한 번만 남습니다.")
    @PostMapping("/requests/{id}/report")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun report(
        @Parameter(hidden = true) @RequestHeader(AUTH) authorization: String,
        @Parameter(description = "요청 id") @PathVariable id: Long,
        @Valid @RequestBody req: HelpReportRequest,
    ) = help.report(tokens.memberIdFrom(authorization), id, req)

    @Operation(summary = "내 봉사 활동 (학생)", description = "수락한 도움 전체. CONFIRMED인 것은 hours가 인정 시간이고 확인서를 출력할 수 있습니다.")
    @GetMapping("/activities")
    fun activities(@Parameter(hidden = true) @RequestHeader(AUTH) authorization: String) = help.activities(tokens.memberIdFrom(authorization))
}
