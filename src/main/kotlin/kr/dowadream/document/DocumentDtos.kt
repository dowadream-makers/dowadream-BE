package kr.dowadream.document

import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.NotBlank
import kr.dowadream.drug.DrugCheck
import kr.dowadream.drug.DrugInteractions
import jakarta.validation.constraints.Size

@Schema(description = "쉽게 풀어 쓸 문서 글자 (휴대폰이 사진에서 읽은 글자. 사진은 받지 않음)")
data class DocumentExplainRequest(
    @field:Schema(
        description = "문서에서 읽은 글자. 최대 4,000자",
        example = "재검사 기간: 2026. 12. 15.(화) ~ 2026. 12. 31.(목)\n검사 전일 21시 이후 금식하시고, 신분증을 지참하여 내원하시기 바랍니다.",
        requiredMode = Schema.RequiredMode.REQUIRED,
    )
    @field:NotBlank @field:Size(max = DocumentExplainer.MAX_CHARS)
    val text: String,
)

@Schema(description = "AI가 쉽게 풀어 쓴 결과 (참고용)")
data class DocumentExplainResponse(
    @field:Schema(description = "무슨 문서인지 한두 문장 요약", example = "보건소에서 보낸 건강검진 재검사 안내예요.")
    val summary: String,
    @field:Schema(description = "쉬운 말로 풀어 쓴 핵심 문장들. 중요한 것부터", example = "[\"12월 15일부터 12월 31일 사이에 다시 검사를 받으세요.\", \"검사 전날 밤 9시부터는 아무것도 드시지 마세요.\"]")
    val points: List<String>,
    @field:Schema(description = "AI 글에는 있는데 원문에서 찾지 못한 숫자. 있으면 화면에 '원문과 다를 수 있어요'를 띄움", example = "[]")
    val unverifiedNumbers: List<String>,
    @field:Schema(description = "풀어 쓴 모델 이름", example = "gemma4:12b")
    val model: String,
    @field:Schema(description = "사진으로 보냈을 때만: 모델이 사진에서 옮겨 적은 글자", nullable = true)
    val text: String? = null,
    @field:Schema(description = "문서에 나온 약 이름을 식약처 의약품 허가 목록과 맞춰 본 결과. 서버가 목록을 아직 못 받았으면 빈 배열")
    val drugs: List<DrugCheck> = emptyList(),
    @field:Schema(description = "AI 글에는 있는데 원문에서 찾지 못한 약 이름. 있으면 화면에 '원문에 없는 약 이름이 있어요'를 띄움", example = "[]")
    val unverifiedDrugs: List<String> = emptyList(),
    @field:Schema(description = "문서 종류. DRUG(약 안내), HOSPITAL(병원·검사), BILL(고지서·영수증), OFFICE(관공서·복지). 모르겠으면 null", example = "HOSPITAL", nullable = true)
    val kind: String? = null,
    @field:Schema(description = "화면에 보여 줄 문서 종류 이름", example = "병원·검사 안내", nullable = true)
    val kindName: String? = null,
    @field:Schema(description = "points 앞에서부터 몇 개가 '꼭 먼저 알아 두실 것'인지. 0이면 나누지 않음", example = "3")
    val firstCount: Int = 0,
    @field:Schema(description = "문서에 적힌 약끼리 식약처 DUR 자료(병용금기·효능군 중복)와 맞춰 본 결과. 약이 두 가지가 안 되면 null. AI가 아니라 규칙으로 확인", nullable = true)
    val interactions: DrugInteractions? = null,
)

@Schema(description = "AI가 직접 읽을 문서 사진")
data class DocumentImageRequest(
    @field:Schema(description = "JPEG 사진을 base64로 (data: 머리말 없이). 휴대폰이 긴 변 1,600px 안팎으로 줄여 보냄. 최대 약 3MB", requiredMode = Schema.RequiredMode.REQUIRED)
    @field:NotBlank @field:Size(max = 4_000_000)
    val image: String,
)

@Schema(description = "AI 풀어 쓰기를 쓸 수 있는지")
data class DocumentAiStatus(
    @field:Schema(description = "true면 'AI로 더 쉽게' 버튼을 보여 줌", example = "true")
    val available: Boolean,
)
