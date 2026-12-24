package kr.dowadream.hospital

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag
import kr.dowadream.common.ErrorResponse
import kr.dowadream.publicdata.HospitalSyncStore
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.time.Instant

@Schema(description = "공공데이터를 마지막으로 받은 시각")
data class HospitalDataDates(
    @field:Schema(description = "병원 이름·주소·전화·의사 수 (건강보험심사평가원)", nullable = true)
    val basis: Instant?,
    @field:Schema(description = "진료 시간 (국립중앙의료원)", nullable = true)
    val hours: Instant?,
)

@Tag(name = "병원", description = "노원구 병원 목록·상세와 지금 대기 현황")
@RestController
@RequestMapping("/api/hospitals")
class HospitalController(private val hospitalService: HospitalService, private val syncStore: HospitalSyncStore) {

    /**
     * 예: GET /api/hospitals?dept=05&lat=37.65&lng=127.05
     *     GET /api/hospitals?q=내과        (병원 이름 찾기)
     *     GET /api/hospitals?ids=1,4,7     (관심 병원)
     * 위치는 거리 계산에만 쓰고 저장하지 않는다.
     */
    @Operation(
        summary = "병원 목록",
        description = "조건은 모두 선택이고 함께 쓸 수 있습니다. lat·lng를 둘 다 주면 distanceM을 채우고 가까운 순, 없으면 이름순입니다. " +
            "위치는 거리 계산에만 쓰고 저장하지 않습니다. " +
            "대학병원(상급종합병원, 이름에 '대학'이 든 종합병원·병원)은 예약이 어려워 빼고, q(이름 찾기)나 ids(관심 병원)로 부를 때만 보여 줍니다.",
    )
    @ApiResponse(responseCode = "200", description = "병원 목록 (없으면 빈 배열)")
    @ApiResponse(responseCode = "400", description = "숫자 자리에 글자를 넣는 등 값 형식이 틀림", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @GetMapping
    fun list(
        @Parameter(description = "진료과목코드(심평원). 이 과가 있는 병원만. 예: 01 내과, 05 정형외과, 13 이비인후과. 49 치과는 치주과·치과보철과 등 치과 세부 과목(49~61)이 있는 병원까지 함께 찾음", example = "05")
        @RequestParam(required = false) dept: String?,
        @Parameter(description = "병원 이름에 이 글자가 들어간 병원만", example = "내과")
        @RequestParam(required = false) q: String?,
        @Parameter(description = "이 id들만 (관심 병원 목록용). 쉼표로 구분, 예: 1,4,7")
        @RequestParam(required = false) ids: List<Long>?,
        @Parameter(description = "사용자 위도. lng와 함께 줘야 거리순", example = "37.6543")
        @RequestParam(required = false) lat: Double?,
        @Parameter(description = "사용자 경도. lat과 함께 줘야 거리순", example = "127.0565")
        @RequestParam(required = false) lng: Double?,
    ): List<HospitalResponse> = hospitalService.list(dept, q, ids, lat, lng)

    @Operation(summary = "병원 정보를 받은 날", description = "심평원·국립중앙의료원 공공데이터를 마지막으로 성공해서 받은 시각. '서비스 안내'에 날짜로 보여 줍니다.")
    @ApiResponse(responseCode = "200", description = "받은 시각 (아직 없으면 null)")
    @GetMapping("/updated-at")
    fun updatedAt() = HospitalDataDates(basis = syncStore.lastSuccessAt("HIRA_BASIS"), hours = syncStore.lastSuccessAt("NMC"))

    @Operation(summary = "병원 하나", description = "응답 모양은 목록의 한 항목과 같습니다. lat·lng를 주면 distanceM을 채웁니다.")
    @ApiResponse(responseCode = "200", description = "병원 정보")
    @ApiResponse(responseCode = "404", description = "없는 병원 id", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @GetMapping("/{id}")
    fun get(
        @Parameter(description = "병원 id", example = "4")
        @PathVariable id: Long,
        @Parameter(description = "목록에서 찾던 진료과목코드 (선택). 주면 목록과 같은 진료과·전문의 수를 보여 줍니다", example = "05")
        @RequestParam(required = false) dept: String?,
        @Parameter(description = "사용자 위도 (선택)", example = "37.6543")
        @RequestParam(required = false) lat: Double?,
        @Parameter(description = "사용자 경도 (선택)", example = "127.0565")
        @RequestParam(required = false) lng: Double?,
    ): HospitalResponse = hospitalService.get(id, dept, lat, lng)
}
