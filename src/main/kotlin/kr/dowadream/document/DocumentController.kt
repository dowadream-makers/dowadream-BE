package kr.dowadream.document

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import kr.dowadream.common.ErrorResponse
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@Tag(name = "문서 쉽게 보기", description = "휴대폰이 사진에서 읽은 문서 글자를 맥미니의 로컬 AI 모델이 쉬운 말로 풀어 씀. 사진은 받지 않고, 글자도 저장하지 않음")
@RestController
@RequestMapping("/api/documents")
class DocumentController(private val explainer: DocumentExplainer) {

    @Operation(summary = "AI 풀어 쓰기 사용 가능 여부", description = "서버에 OLLAMA_URL이 설정돼 있고 Ollama가 답하면 true(1분마다 확인). 프론트는 true일 때만 'AI로 더 쉽게' 버튼을 보여 줍니다.")
    @ApiResponse(responseCode = "200", description = "사용 가능 여부")
    @GetMapping("/ai-status")
    fun status() = DocumentAiStatus(explainer.available)

    @Operation(
        summary = "문서 글자를 쉬운 말로 풀어 쓰기",
        description = "로컬 모델(Ollama)로 요약 한두 문장과 쉬운 문장 3~8개를 만듭니다. 한 번에 한 사람씩 처리하고 보통 수 초~수십 초 걸립니다. " +
            "결과는 참고용이며, 답에 원문에 없는 숫자가 있으면 unverifiedNumbers에 담습니다. 보낸 글자는 저장하지 않습니다.",
    )
    @ApiResponse(responseCode = "200", description = "풀어 쓴 결과")
    @ApiResponse(responseCode = "400", description = "글자가 비었거나 4,000자를 넘음", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @ApiResponse(responseCode = "502", description = "AI 답을 읽지 못함", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @ApiResponse(responseCode = "503", description = "AI가 꺼져 있거나 다른 요청 처리 중(60초 넘게 기다림)", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @PostMapping("/explain")
    fun explain(@Valid @RequestBody req: DocumentExplainRequest) = explainer.explain(req.text)
}
