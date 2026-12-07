package kr.dowadream.drug

/** 문서에서 뽑은 약 이름 하나. key는 목록과 맞춰 볼 때 쓰는 열쇠 (DrugNames.key) */
data class DrugMention(val name: String, val key: String)

/**
 * 약 이름 뽑기와 이름 맞추기 규칙 (AI 없이 규칙만). docs/document-ai.md "약 이름 확인".
 * - 함량이 붙은 말(아토르바스타틴 10mg), 제형으로 끝나는 말(와파린정, 레보플록사신 점안액)을 약 이름 후보로 본다.
 * - 목록과 맞출 때는 함량·괄호·제형·염 이름을 떼어 낸 열쇠로 비교한다 (아모디핀정 5mg → 아모디핀).
 */
object DrugNames {
    private const val UNIT = """(?:밀리그램|밀리그람|마이크로그램|밀리리터|mg|㎎|mcg|㎍|μg|g|mL|ml|㎖|IU)"""

    /** 함량: 5mg, 2.5 mg, 500mL. mg/dL처럼 뒤에 /가 붙은 검사 수치는 뺀다 */
    private val DOSE = Regex("""^\s*\d+(?:[.,]\d+)?\s*$UNIT(?![A-Za-z/])""")

    private val WORD = Regex("""[가-힣][가-힣A-Za-z0-9\-]*""")

    /** 낱말 끝에 붙는 제형. 긴 것부터 */
    private val FORMS = listOf(
        "필름코팅정", "장용코팅정", "구강붕해정", "서방캡슐", "연질캡슐", "경질캡슐", "장용캡슐", "츄어블정", "서방정", "장용정",
        "발포정", "분산정", "저작정", "설하정", "캡슐", "시럽", "현탁액", "점안액", "점안제", "점이액", "점비액", "주사액",
        "연고", "크림", "겔", "패치", "첩부제", "과립", "좌제", "좌약", "흡입제", "흡입액", "내복액", "정", "산", "액", "주",
    ).sortedByDescending { it.length }

    /** 이 말로 끝나면 문서 속 약 이름 후보로 본다 (산·액·주·크림·겔은 보통 낱말과 너무 자주 겹쳐 뺌) */
    private val NAME_FORMS = FORMS - setOf("산", "액", "주", "크림", "겔")

    /** 앞 낱말과 띄어 쓴 제형 (레보플록사신 점안액) */
    private val SEPARATE_FORMS = setOf("점안액", "점안제", "연고", "시럽", "캡슐", "현탁액", "주사액", "패치", "크림", "겔", "정", "서방정")

    /** '정'으로 끝나는 보통 낱말 (일정, 예정 …). 함량이 붙지 않으면 약으로 보지 않는다 */
    private val JEONG_WORDS = setOf(
        "일정", "예정", "결정", "조정", "측정", "판정", "인정", "지정", "수정", "확정", "규정", "안정", "과정", "사정", "설정",
        "선정", "개정", "행정", "재정", "추정", "감정", "한정", "특정", "고정", "산정", "책정", "긍정", "부정", "정정", "가정",
        "진정", "열정", "표정", "우정", "애정", "의정", "시정", "공정", "검정", "내정", "미정", "잠정", "협정", "상정", "단정",
        "순정", "실정", "심정", "여정", "교정", "경정", "방정", "이정", "작정", "통정", "청정", "평정", "합정", "중정",
    )

    /** 함량이 붙어도 약이 아닌 말 (혈당 126mg) */
    private val NOT_DRUGS = setOf(
        "혈당", "공복혈당", "식후혈당", "콜레스테롤", "중성지방", "당화혈색소", "크레아티닌", "요산", "혈압", "체중", "수치",
        "단백질", "나트륨", "칼슘", "철분", "카페인", "포도당", "비타민", "식염수", "알코올", "니코틴", "물", "음료", "우유",
    )

    /** 조사 */
    private val PARTICLES = listOf("으로", "에게", "께서", "까지", "부터", "보다", "처럼", "을", "를", "이", "가", "은", "는", "과", "와", "의", "도", "만", "에", "로", "께")

    /** 성분 이름 뒤 염·수화물 (아토르바스타틴칼슘삼수화물 → 아토르바스타틴) */
    private val SALTS = listOf(
        "브롬화수소산염", "타르타르산염", "베실산염", "캄실산염", "말레산염", "메실산염", "숙신산염", "푸마르산염", "시트르산염", "아세트산염",
        "글루콘산염", "살리실산염", "토실산염", "벤조산염", "탄산염", "말산염", "염산염", "황산염", "인산염", "질산염",
        "세스키히드레이트", "세스퀴히드레이트", "모노히드레이트", "디히드레이트", "트리히드레이트", "헤미히드레이트", "히드레이트",
        "세스키수화물", "세스퀴수화물", "반수화물", "프로판디올", "오수화물", "칠수화물", "삼수화물", "이수화물", "일수화물", "수화물", "무수물",
        "칼슘", "이나트륨", "나트륨", "칼륨", "마그네슘",
    ).sortedByDescending { it.length }

    private val PARENS = Regex("""[(\[（〔【][^)\]）〕】]*[)\]）〕】]""")
    private val DOSE_ANYWHERE = Regex("""\d+(?:[.,]\d+)?\s*$UNIT""")
    private val NON_NAME = Regex("""[^가-힣a-z]""")
    private val DRUG_CONTEXT = Regex("""복용|복약|처방|투약|조제|약국|약 봉투|mg|㎎|1일\s*\d+\s*회|\d+\s*정씩""")

    /** 목록과 맞춰 볼 열쇠: 괄호·함량·숫자·기호를 지우고 끝의 제형·염 이름을 뗀다. 2글자보다 짧아지면 거기서 멈춘다 */
    fun key(name: String): String {
        var k = PARENS.replace(name, " ")
        k = DOSE_ANYWHERE.replace(k, " ").lowercase()
        k = NON_NAME.replace(k, "")
        while (true) {
            val suffix = (FORMS + SALTS).firstOrNull { k.endsWith(it) && hangulCount(k) - it.length >= 2 } ?: return k
            k = k.removeSuffix(suffix)
        }
    }

    /** 제품명 괄호 속 성분 이름들 (아모디핀정(암로디핀캄실산염) → [암로디핀캄실산염]). (수출명:…)·(수출용)은 뺀다 */
    fun ingredientsInName(productName: String): List<String> =
        PARENS.findAll(productName)
            .flatMap { it.value.drop(1).dropLast(1).split(',', '·', '/', '+', '、') }
            .map { it.trim() }
            .filter { it.isNotEmpty() && ':' !in it && "수출" !in it }
            .toList()

    /** 처방전·약 안내처럼 약 이야기가 있는 글인지 (없으면 제형 규칙을 쓰지 않아 보통 글에서 잘못 찾는 일을 막음) */
    fun hasDrugContext(text: String): Boolean = DRUG_CONTEXT.containsMatchIn(text)

    /**
     * 글에서 약 이름 후보를 뽑는다 (같은 열쇠는 한 번만).
     * @param known 목록에 있는 열쇠인지. 주면 함량·제형이 없는 성분 이름(와파린, 아스피린)도 목록에 있을 때만 뽑는다
     */
    fun extract(text: String, drugContext: Boolean = hasDrugContext(text), known: (String) -> Boolean = { false }): List<DrugMention> {
        val found = linkedMapOf<String, DrugMention>()
        fun add(raw: String) {
            val k = key(raw)
            if (hangulCount(k) >= 2 && k !in NOT_DRUGS && k !in found) found[k] = DrugMention(raw, k)
        }
        val words = WORD.findAll(text).toList()
        for ((i, m) in words.withIndex()) {
            val word = m.value
            val after = text.substring(m.range.last + 1)
            val next = words.getOrNull(i + 1)
            val gap = next?.let { text.substring(m.range.last + 1, it.range.first) }
            // 띄어 쓴 제형: "레보플록사신 점안액"
            if (next != null && gap!!.isBlank() && gap.length <= 2 && stripParticle(next.value) in SEPARATE_FORMS && word !in SEPARATE_FORMS) {
                if (DOSE.containsMatchIn(text.substring(next.range.last + 1)) || drugContext) {
                    add("$word ${stripParticle(next.value)}")
                    continue
                }
            }
            if (word in SEPARATE_FORMS) continue
            // 함량이 바로 붙은 말: "아토르바스타틴 10mg", "아모디핀정 5mg"
            if (DOSE.containsMatchIn(after) && stripParticle(word) !in NOT_DRUGS) {
                add(word)
                continue
            }
            val base = stripParticle(word)
            if (drugContext && looksLikeProduct(base)) {
                add(base)
                continue
            }
            if (drugContext && hangulCount(base) >= 3 && known(key(base))) add(base)
        }
        return found.values.toList()
    }

    private fun looksLikeProduct(word: String): Boolean {
        val form = NAME_FORMS.firstOrNull { word.endsWith(it) } ?: return false
        if (hangulCount(word) - form.length < 2) return false
        if (form == "정" && JEONG_WORDS.any { word.endsWith(it) }) return false
        return true
    }

    private fun stripParticle(word: String): String {
        val p = PARTICLES.firstOrNull { word.endsWith(it) && word.length - it.length >= 2 } ?: return word
        return word.removeSuffix(p)
    }

    private fun hangulCount(s: String) = s.count { it in '가'..'힣' }

    /** 한글을 자음·모음으로 풀어 쓴다 (글자 인식이 '핀'을 '판'으로 읽는 정도의 차이를 1로 재려고) */
    fun jamo(s: String): String = buildString {
        for (c in s) {
            if (c in '가'..'힣') {
                val i = c - '가'
                append(('ㄱ'.code + i / 588).toChar())
                append(('ㅏ'.code + (i % 588) / 28).toChar())
                if (i % 28 != 0) append(('ㄱ'.code + 100 + i % 28).toChar())
            } else {
                append(c)
            }
        }
    }

    /** 편집 거리 (limit를 넘으면 limit + 1을 돌려 일찍 멈춤) */
    fun distance(a: String, b: String, limit: Int): Int {
        if (kotlin.math.abs(a.length - b.length) > limit) return limit + 1
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            var rowMin = cur[0]
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
                if (cur[j] < rowMin) rowMin = cur[j]
            }
            if (rowMin > limit) return limit + 1
            val t = prev; prev = cur; cur = t
        }
        return prev[b.length]
    }
}
