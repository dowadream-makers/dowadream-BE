package kr.dowadream.drug

import io.swagger.v3.oas.annotations.media.Schema

/** 약 이름 확인 결과 */
enum class DrugStatus {
    /** 식약처 허가 목록에 있음 */
    CONFIRMED,

    /** 허가가 취소·취하된 약만 있음 */
    CANCELLED,

    /** 같은 이름은 없고 비슷한 이름이 있음 (글자를 잘못 읽었을 수 있음) */
    SIMILAR,

    /** 목록에서 찾지 못함 */
    NOT_FOUND,
}

@Schema(description = "문서에 나온 약 이름 하나를 식약처 의약품 허가 목록과 맞춰 본 결과")
data class DrugCheck(
    @field:Schema(description = "문서에 적힌 약 이름", example = "아모디핀정")
    val name: String,
    @field:Schema(description = "CONFIRMED: 목록에 있음, CANCELLED: 허가 취소·취하된 약, SIMILAR: 비슷한 이름만 있음, NOT_FOUND: 목록에 없음", example = "CONFIRMED")
    val status: DrugStatus,
    @field:Schema(description = "SIMILAR일 때 혹시 이 약인지 보여 줄 이름(최대 3개). 자동으로 바꿔 쓰지 않음", example = "[]")
    val suggestions: List<String> = emptyList(),
)

/** 목록 한 줄 (DB drug_product에서 읽음) */
data class DrugEntry(val name: String, val cancelled: Boolean, val ingredients: String? = null)

/**
 * 식약처 허가 목록으로 만든 이름 색인. 제품명과 제품명 괄호 속 성분 이름을 열쇠(DrugNames.key)로 바꿔 둔다.
 * 비어 있으면(아직 못 받음) 아무 약도 판정하지 않는다.
 */
class DrugIndex(entries: List<DrugEntry>) {
    private class Slot(val display: String, var active: Boolean)

    private val byKey = HashMap<String, Slot>()
    private val jamoByKey: List<Pair<String, String>>

    init {
        for (e in entries) {
            val product = DrugNames.key(e.name)
            put(product, displayName(e.name), !e.cancelled)
            val ingredients = DrugNames.ingredientsInName(e.name) + (e.ingredients?.split(',', '|', '/', ';')?.map { it.trim() } ?: emptyList())
            for (ingr in ingredients) put(DrugNames.key(ingr), DrugNames.key(ingr), !e.cancelled)
        }
        jamoByKey = byKey.keys.map { it to DrugNames.jamo(it) }
    }

    private fun put(key: String, display: String, active: Boolean) {
        if (key.count { it in '가'..'힣' } < 2) return
        val slot = byKey[key]
        if (slot == null) {
            byKey[key] = Slot(display, active)
        } else {
            if (active) slot.active = true
            // 같은 열쇠의 제품이 여럿이면 짧은 이름을 보여 줌
            if (display.length < slot.display.length) byKey[key] = Slot(display, slot.active)
        }
    }

    val size: Int get() = byKey.size
    val isEmpty: Boolean get() = byKey.isEmpty()

    fun contains(key: String): Boolean = key in byKey

    fun check(mention: DrugMention): DrugCheck {
        byKey[mention.key]?.let { return DrugCheck(mention.name, if (it.active) DrugStatus.CONFIRMED else DrugStatus.CANCELLED) }
        val similar = similar(mention.key)
        return if (similar.isEmpty()) DrugCheck(mention.name, DrugStatus.NOT_FOUND) else DrugCheck(mention.name, DrugStatus.SIMILAR, similar)
    }

    /** 자모로 1~2개만 다른 열쇠 (짧은 이름은 1개까지). 가까운 순, 최대 3개 */
    private fun similar(key: String): List<String> {
        val syllables = key.count { it in '가'..'힣' }
        if (syllables < 3) return emptyList()
        val limit = if (syllables <= 3) 1 else 2
        val target = DrugNames.jamo(key)
        return jamoByKey.asSequence()
            .map { (k, j) -> k to DrugNames.distance(target, j, limit) }
            .filter { it.second <= limit }
            .sortedBy { it.second }
            .map { byKey[it.first]!!.display }
            .distinct()
            .take(3)
            .toList()
    }

    companion object {
        val EMPTY = DrugIndex(emptyList())

        private val PARENS = Regex("""\s*[(\[（][^)\]）]*[)\]）]""")
        private val DOSE = Regex("""\s*\d+(?:[.,/]\d+)*\s*(?:밀리그램|밀리그람|마이크로그램|밀리리터|mg|㎎|mcg|㎍|μg|g|mL|ml|㎖|IU)(?![A-Za-z])""")

        /** 보여 줄 이름: 괄호 속 성분 이름과 함량을 뺀 제품명 (판토라졸정40밀리그램(…) → 판토라졸정) */
        fun displayName(name: String) = DOSE.replace(PARENS.replace(name, ""), "").trim().ifEmpty { name }
    }
}
