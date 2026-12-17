package kr.dowadream.symptom

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController

/** 증상 → 진료과 안내 규칙. 진단이 아니라 진료과 안내용 */
@Entity
@Table(name = "symptom_rule")
class SymptomRule(
    @Id
    var id: Long,
    var symptom: String,
    var category: String,
    var deptCode: String?,
    var deptName: String?,
    var isEmergency: Boolean,
    var priority: Int,
    var featured: Boolean,
)

interface SymptomRuleRepository : JpaRepository<SymptomRule, Long>

@Schema(description = "증상 칩 하나")
data class SymptomResponse(
    @field:Schema(description = "증상 id", example = "6")
    val id: Long,
    @field:Schema(description = "칩에 보일 증상 이름", example = "무릎이 아파요")
    val name: String,
    @field:Schema(description = "부위 이름. 화면에서 부위 칸을 누르면 이 부위 증상만 보여 줌", example = "뼈·관절·근육")
    val category: String,
    @field:Schema(description = "안내할 진료과목코드. 병원 목록 dept에 그대로 넣으면 됨", example = "05", nullable = true)
    val deptCode: String?,
    @field:Schema(description = "안내할 진료과 이름", example = "정형외과", nullable = true)
    val deptName: String?,
    @field:Schema(description = "true면 병원 대신 119 안내로 보냄", example = "false")
    val emergency: Boolean,
    @field:Schema(description = "true면 첫 화면 '어르신이 많이 찾는 증상'에도 보여 줌", example = "true")
    val featured: Boolean,
)

@Tag(name = "증상", description = "증상 칩과 진료과 안내 (진단이 아니라 어느 과로 갈지 안내)")
@RestController
class SymptomController(private val repository: SymptomRuleRepository) {
    /** 증상 칩 목록. featured = 첫 화면 칩, category = 부위 */
    @Operation(summary = "증상 칩 목록", description = "많이 찾는 순(우선순위 높은 순)으로 정렬된 전체 목록입니다. featured는 첫 화면 칩, category는 부위입니다.")
    @GetMapping("/api/symptoms")
    fun list(): List<SymptomResponse> =
        repository.findAll()
            .sortedWith(compareByDescending<SymptomRule> { it.priority }.thenBy { it.id })
            .map { SymptomResponse(it.id, it.symptom, it.category, it.deptCode, it.deptName, it.isEmergency, it.featured) }
}
