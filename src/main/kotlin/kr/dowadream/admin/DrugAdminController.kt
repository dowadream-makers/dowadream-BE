package kr.dowadream.admin

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import kr.dowadream.common.ErrorResponse
import kr.dowadream.config.OpenApiConfig
import kr.dowadream.drug.DrugCatalog
import kr.dowadream.drug.DrugCheck
import kr.dowadream.drug.DrugSyncJob
import kr.dowadream.drug.DurSyncJob
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.time.Instant

@Schema(description = "약 이름을 확인해 볼 글")
data class DrugCheckRequest(
    @field:Schema(description = "처방전·약 안내 같은 글 (최대 4,000자)", example = "아모디핀정 5mg 1일 1회, 도와드림정 10mg 1일 2회 복용", requiredMode = Schema.RequiredMode.REQUIRED)
    @field:NotBlank @field:Size(max = 4000)
    val text: String,
)

@Schema(description = "약 이름 목록(식약처 허가정보) 상태")
data class DrugCatalogStatus(
    @field:Schema(description = "DB에 받아 둔 제품 수. 0이면 문서 쉽게 보기의 약 이름 확인이 꺼져 있음", example = "0")
    val products: Int,
    @field:Schema(description = "이름 맞추기 열쇠 수 (제품 이름 + 성분 이름)", example = "0")
    val keys: Int,
    @field:Schema(description = "지금 받는 중인지", example = "false")
    val running: Boolean,
    @field:Schema(description = "마지막으로 성공한 시각", nullable = true)
    val lastSuccessAt: Instant?,
    @field:Schema(description = "마지막 시도의 오류 (성공했으면 null). SERVICE_KEY_IS_NOT_REGISTERED_ERROR면 공공데이터포털에서 활용신청이 필요함", nullable = true)
    val lastError: String?,
    @field:Schema(description = "약끼리 맞춰 보는 자료(식약처 DUR)를 받아 두었는지", example = "true")
    val interactionsReady: Boolean,
    @field:Schema(description = "DUR 자료를 지금 받는 중인지 (처음엔 1시간 넘게 걸림)", example = "false")
    val interactionsRunning: Boolean,
)

@Tag(name = "운영자")
@RestController
@RequestMapping("/api/admin/drugs")
class DrugAdminController(
    private val adminAuth: AdminAuth,
    private val catalog: DrugCatalog,
    private val job: DrugSyncJob,
    private val dur: DurSyncJob,
) {
    @Operation(summary = "약 이름 목록 상태", description = "식약처 의약품 제품 허가정보를 몇 건 받아 두었는지, 마지막 동기화 결과를 봅니다.", security = [SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)])
    @ApiResponse(responseCode = "401", description = "운영자 토큰이 없거나 틀림", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @GetMapping("/status")
    fun status(@Parameter(hidden = true) @RequestHeader("Authorization") authorization: String): DrugCatalogStatus {
        adminAuth.adminFrom(authorization)
        return currentStatus()
    }

    @Operation(
        summary = "약 이름 목록 지금 받기",
        description = "기다리지 않고 바로 받기 시작합니다(수 분~수십 분). 끝났는지는 상태 API로 봅니다. 평소에는 주 1회 새벽에 저절로 받습니다.",
        security = [SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)],
    )
    @ApiResponse(responseCode = "401", description = "운영자 토큰이 없거나 틀림", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @PostMapping("/sync")
    fun sync(@Parameter(hidden = true) @RequestHeader("Authorization") authorization: String): DrugCatalogStatus {
        adminAuth.adminFrom(authorization)
        job.startAsync()
        return currentStatus().copy(running = true)
    }

    @Operation(
        summary = "약 이름 확인 시험",
        description = "AI 없이, 글에서 약 이름을 뽑아 받아 둔 식약처 목록과 맞춰 본 결과만 돌려줍니다. 문서 쉽게 보기의 drugs와 같은 판정입니다. 글은 저장하지 않습니다.",
        security = [SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)],
    )
    @ApiResponse(responseCode = "401", description = "운영자 토큰이 없거나 틀림", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @PostMapping("/check")
    fun check(
        @Parameter(hidden = true) @RequestHeader("Authorization") authorization: String,
        @Valid @RequestBody req: DrugCheckRequest,
    ): List<DrugCheck> {
        adminAuth.adminFrom(authorization)
        return catalog.check(req.text).checks
    }

    private fun currentStatus() = DrugCatalogStatus(catalog.productCount(), catalog.index.size, job.isRunning, job.lastSuccessAt(), job.lastError(), !dur.index.isEmpty, dur.isRunning)
}
