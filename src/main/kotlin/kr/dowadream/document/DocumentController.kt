package kr.dowadream.document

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
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@Tag(name = "문서 쉽게 보기", description = "휴대폰이 사진에서 읽은 문서 글자를 맥미니의 로컬 AI 모델이 쉬운 말로 풀어 씀. 사진은 받지 않고, 글자도 저장하지 않음")
@RestController
@RequestMapping("/api/documents")
class DocumentController(
    private val explainer: DocumentExplainer,
    private val memberTokens: MemberTokens,
    private val usage: DocumentUsage,
) {

    @Operation(summary = "AI 풀어 쓰기 사용 가능 여부", description = "서버에 OLLAMA_URL이 설정돼 있고 Ollama가 답하면 true(1분마다 확인). 프론트는 true일 때만 'AI로 더 쉽게' 버튼을 보여 줍니다.")
    @ApiResponse(responseCode = "200", description = "사용 가능 여부")
    @GetMapping("/ai-status")
    fun status() = DocumentAiStatus(explainer.available)

    @Operation(
        summary = "문서 글자를 쉬운 말로 풀어 쓰기",
        description = "로컬 모델(Ollama)로 요약 한두 문장과 쉬운 문장 3~8개를 만듭니다. 한 번에 한 사람씩 처리하고 보통 수 초~수십 초 걸립니다. " +
            "로그인한 회원만 쓸 수 있고(Authorize의 bearerAuth), 회원마다 1시간에 ${DocumentUsage.LIMIT}번까지입니다. " +
            "결과는 참고용이며, 답에 원문에 없는 숫자가 있으면 unverifiedNumbers에 담습니다. 보낸 글자는 저장하지 않습니다.",
    )
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
    @ApiResponse(responseCode = "200", description = "풀어 쓴 결과")
    @ApiResponse(responseCode = "400", description = "글자가 비었거나 4,000자를 넘음", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @ApiResponse(responseCode = "401", description = "로그인 토큰이 없거나 틀리거나 만료", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @ApiResponse(responseCode = "429", description = "이 회원이 1시간 사용 횟수를 다 씀", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @ApiResponse(responseCode = "502", description = "AI 답을 읽지 못함", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @ApiResponse(responseCode = "503", description = "AI가 꺼져 있거나, 기다리는 사람이 많거나, 60초 넘게 기다림", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @PostMapping("/explain")
    fun explain(
        @Parameter(hidden = true) // Authorize의 bearerAuth로 보냄
        @RequestHeader("Authorization") authorization: String,
        @Valid @RequestBody req: DocumentExplainRequest,
    ): DocumentExplainResponse {
        usage.take(memberTokens.memberIdFrom(authorization))
        return explainer.explain(req.text)
    }

    @Operation(
        summary = "문서 사진을 AI가 직접 읽고 쉬운 말로 풀어 쓰기",
        description = "휴대폰 글자 인식이 틀리는 문서를 위해, 사진을 로컬 모델(Gemma 4, 이미지 입력)이 직접 읽습니다. " +
            "응답은 explain과 같고 text에 모델이 옮겨 적은 글자가 더 들어 있습니다. 사진은 저장하지 않습니다. " +
            "로그인한 회원만, explain과 횟수를 같이 셉니다(1시간에 ${DocumentUsage.LIMIT}번).",
    )
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
    @ApiResponse(responseCode = "200", description = "풀어 쓴 결과 (text 포함)")
    @ApiResponse(responseCode = "400", description = "사진이 비었거나 너무 큼", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @ApiResponse(responseCode = "401", description = "로그인 토큰이 없거나 틀리거나 만료", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @ApiResponse(responseCode = "422", description = "사진에서 글자를 찾지 못함", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @ApiResponse(responseCode = "429", description = "이 회원이 1시간 사용 횟수를 다 씀", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @ApiResponse(responseCode = "503", description = "AI가 꺼져 있거나, 기다리는 사람이 많거나, 60초 넘게 기다림", content = [Content(schema = Schema(implementation = ErrorResponse::class))])
    @PostMapping("/explain-image")
    fun explainImage(
        @Parameter(hidden = true) // Authorize의 bearerAuth로 보냄
        @RequestHeader("Authorization") authorization: String,
        @Valid @RequestBody req: DocumentImageRequest,
    ): DocumentExplainResponse {
        usage.take(memberTokens.memberIdFrom(authorization))
        return explainer.explainImage(req.image.substringAfter("base64,"))
    }
}
