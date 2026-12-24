package kr.dowadream.drug

import io.swagger.v3.oas.annotations.media.Schema

enum class InteractionKind {
    /** 병용금기: 함께 먹으면 안 되는 약 */
    TABOO,

    /** 효능군 중복: 비슷한 효과의 약이 겹침 */
    DUPLICATE,
}

@Schema(description = "함께 먹기 전에 약사에게 물어봐야 하는 약 한 쌍")
data class DrugWarning(
    @field:Schema(description = "TABOO: 식약처 병용금기, DUPLICATE: 비슷한 효과의 약이 겹침", example = "TABOO")
    val kind: InteractionKind,
    @field:Schema(description = "문서에 적힌 약 이름 두 개", example = "[\"와파린정\", \"케토롤락정\"]")
    val drugs: List<String>,
    @field:Schema(description = "식약처 자료에 적힌 이유 (금기 이유 또는 효능군 이름)", nullable = true, example = "출혈 위험 증가")
    val reason: String?,
)

@Schema(description = "문서 한 장에 적힌 약끼리 식약처 DUR 자료와 맞춰 본 결과. 안전하다는 뜻이 아님")
data class DrugInteractions(
    @field:Schema(description = "자료와 맞춰 봤는지. false면 자료를 아직 못 받아 확인하지 못함", example = "true")
    val checked: Boolean,
    @field:Schema(description = "조심할 약 짝. 비어 있어도 안전하다는 뜻이 아니라 자료에서 찾지 못했다는 뜻")
    val warnings: List<DrugWarning> = emptyList(),
    @field:Schema(description = "이름이 확실하지 않거나 바르는 약이라 맞춰 보지 못한 약", example = "[]")
    val unchecked: List<String> = emptyList(),
)

data class DurIngredient(val code: String, val name: String, val effect: String? = null)

data class DurPair(val a: String, val b: String, val reason: String?)

/**
 * 식약처 DUR 자료로 문서 속 약끼리 맞춰 본다. AI는 쓰지 않는다 (규칙만).
 * 제품 이름은 품목기준코드로, 성분 이름은 한글 성분명으로 성분 코드를 찾는다.
 */
class DurIndex(
    taboo: List<DurPair>,
    tabooIngredients: List<DurIngredient>,
    effectIngredients: List<DurIngredient>,
    /** 제품 이름 → 성분 코드 */
    products: List<Pair<String, String>>,
) {
    private val pairs = taboo.associateBy { it.a to it.b }
    private val effects = effectIngredients.filter { it.effect != null }.associate { it.code to it.effect!! }
    private val byIngredient = HashMap<String, MutableSet<String>>()
    private val byProduct = HashMap<String, MutableSet<String>>()

    init {
        for (i in tabooIngredients + effectIngredients) byIngredient.getOrPut(DrugNames.key(i.name)) { mutableSetOf() } += i.code
        for ((name, code) in products) byProduct.getOrPut(DrugNames.key(name)) { mutableSetOf() } += code
    }

    val isEmpty: Boolean get() = pairs.isEmpty()

    /** 문서에 약이 두 가지 이상일 때만 결과가 있음 */
    fun check(checks: List<DrugCheck>): DrugInteractions? {
        if (checks.size < 2) return null
        if (isEmpty) return DrugInteractions(checked = false)
        val (sure, unsure) = checks.partition { it.status in KNOWN && !isTopical(it.name) }
        val drugs = sure.map { Found(it.name, DrugNames.key(it.name)) }
        val warnings = mutableListOf<DrugWarning>()
        for (i in drugs.indices) for (j in i + 1 until drugs.size) compare(drugs[i], drugs[j])?.let { warnings += it }
        return DrugInteractions(checked = true, warnings = warnings.sortedBy { it.kind }, unchecked = unsure.map { it.name })
    }

    private inner class Found(val name: String, key: String) {
        val isIngredient = key in byIngredient
        val codes: Set<String> = byIngredient[key].orEmpty() + byProduct[key].orEmpty()
    }

    private fun compare(x: Found, y: Found): DrugWarning? {
        val names = listOf(x.name, y.name)
        for (a in x.codes) for (b in y.codes) {
            pairs[if (a < b) a to b else b to a]?.let { return DrugWarning(InteractionKind.TABOO, names, it.reason) }
        }
        // "아모디핀정(암로디핀)"처럼 한 약을 제품·성분 이름으로 두 번 적은 것은 겹친 약이 아님
        if ((x.isIngredient || y.isIngredient) && x.codes.any { it in y.codes }) return null
        val shared = x.codes.mapNotNull { effects[it] }.firstOrNull { e -> y.codes.any { effects[it] == e } } ?: return null
        return DrugWarning(InteractionKind.DUPLICATE, names, shared)
    }

    companion object {
        val EMPTY = DurIndex(emptyList(), emptyList(), emptyList(), emptyList())

        private val KNOWN = setOf(DrugStatus.CONFIRMED, DrugStatus.CANCELLED)

        /** 바르거나 넣는 약. DUR 병용금기는 먹는 약·주사 기준이라 이름만으로 맞추면 틀릴 수 있어 확인하지 못했다고 알림 */
        private val TOPICAL = Regex("점안|점이|점비|연고|크림|겔|패치|첩부|흡입|좌제|좌약")

        private fun isTopical(name: String) = TOPICAL.containsMatchIn(name)
    }
}
