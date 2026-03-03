package com.kdeal.platform.controller;

import com.kdeal.platform.client.AiClient;
import com.kdeal.platform.domain.SummaryReport;
import com.kdeal.platform.dto.AnalysisResponse;
import com.kdeal.platform.repository.SummaryReportRepository;
import com.kdeal.platform.service.AnalysisService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * K-Deal 전체 파이프라인 API 컨트롤러
 * Python FastAPI + Spring AI(Ollama) 통합 엔드포인트
 */
@Slf4j
@RestController
@RequestMapping("/api/test")
@RequiredArgsConstructor
@Tag(name = "K-Deal 분석 API", description = "상품 URL을 입력받아 리뷰 크롤링 → 감성 분석 → AI 요약 보고서를 생성하는 전체 파이프라인 API")
public class TestController {

    private final AiClient               aiClient;
    private final ChatClient             chatClient;
    private final AnalysisService        analysisService;
    private final SummaryReportRepository summaryReportRepository;

    // ── request record (Java 21) ──────────────────────────────────────
    record FullProcessRequest(String url) {}

    // ── 감성 수치 record ──────────────────────────────────────────────
    record ReviewAnalysisResult(
            Integer deliveryPositive, Integer deliveryNegative,
            Integer qualityPositive,  Integer qualityNegative,
            Integer pricePositive,    Integer priceNegative,
            Integer reviewCount,      // 수집된 리뷰 수
            String  reviewFailReason  // 측정 불가 이유 (성공 시 null)
    ) {}

    // ── response record (Java 21) — 차트 수치 포함 ────────────────────
    record FullProcessResult(
            Long   productId,
            String productName,
            Integer originalPrice,
            ReviewAnalysisResult reviewAnalysis,
            String summaryText
    ) {}

    /**
     * POST /api/test/full-process
     * 전체 파이프라인: Python 분석 → DB 저장 → AI 요약 → DB 저장 → 결과 반환
     */
    @Operation(
        summary = "전체 분석 파이프라인 실행",
        description = """
                상품 URL을 입력받아 전체 분석 파이프라인을 실행합니다.

                **처리 순서:**
                1. Python FastAPI 서버에 리뷰 크롤링 + 감성 분석 요청
                2. Product / ReviewAnalysis DB 저장
                3. Ollama(llama3.2)로 AI 요약 보고서 생성
                4. SummaryReport DB 저장
                5. 결과 반환 (상품명, 가격, 감성 수치, AI 요약)
                """,
        requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
            content = @Content(examples = @ExampleObject(
                name = "예시 요청",
                value = "{ \"url\": \"https://lunalab.co.kr/monitorarm/?idx=206\" }"
            ))
        ),
        responses = {
            @ApiResponse(responseCode = "200", description = "분석 성공",
                content = @Content(schema = @Schema(implementation = FullProcessResult.class))),
            @ApiResponse(responseCode = "500", description = "Python 서버 또는 Ollama 연결 실패")
        }
    )
    @PostMapping("/full-process")
    public ResponseEntity<FullProcessResult> fullProcess(
            @RequestBody FullProcessRequest request
    ) {
        log.info("▶ 전체 파이프라인 테스트 시작 | url={}", request.url());

        // 1. 파이프라인 실행 → productId 반환
        Long productId = analysisService.processAnalysis(request.url());

        // 2. Product 조회
        var product = summaryReportRepository.findAll().stream()
                .filter(r -> r.getProduct().getId().equals(productId))
                .map(SummaryReport::getProduct)
                .findFirst()
                .orElseThrow();

        // 3. ReviewAnalysis 조회
        var analysis = analysisService.getLatestAnalysis(productId);

        // 4. 요약문 조회
        String summaryText = summaryReportRepository.findAll().stream()
                .filter(r -> r.getProduct().getId().equals(productId))
                .map(SummaryReport::getSummaryText)
                .findFirst()
                .orElse("요약문을 찾을 수 없습니다.");

        log.info("◀ 전체 파이프라인 완료 | productId={}", productId);

        return ResponseEntity.ok(new FullProcessResult(
                productId,
                product.getName(),
                product.getPrice(),
                new ReviewAnalysisResult(
                        analysis.getDeliveryPositive(), analysis.getDeliveryNegative(),
                        analysis.getQualityPositive(),  analysis.getQualityNegative(),
                        analysis.getPricePositive(),    analysis.getPriceNegative(),
                        analysis.getReviewCount(),
                        analysis.getReviewFailReason()
                ),
                summaryText
        ));
    }

    @Operation(
        summary = "Python 서버 연동 테스트",
        description = "Python FastAPI 서버(/analyze)에 직접 요청하여 크롤링·감성 분석 결과를 그대로 반환합니다.",
        responses = {
            @ApiResponse(responseCode = "200", description = "Python 서버 정상 응답"),
            @ApiResponse(responseCode = "500", description = "Python 서버 연결 실패 (포트 8000 실행 여부 확인)")
        }
    )
    @GetMapping("/connection")
    public ResponseEntity<AnalysisResponse> testConnection(
            @Parameter(description = "분석할 상품 URL", example = "https://lunalab.co.kr/monitorarm/?idx=206")
            @RequestParam String url
    ) {
        log.info("▶ Python 서버 연동 테스트 시작 | url={}", url);

        AnalysisResponse response = aiClient.analyze(url);

        log.info("◀ Python 서버 응답 수신 | product={}, price={}",
                response.productName(), response.originalPrice());

        return ResponseEntity.ok(response);
    }

    @Operation(
        summary = "Ollama 채팅 테스트",
        description = "Spring AI를 통해 Ollama(llama3.2)에 직접 메시지를 전송하고 응답을 반환합니다.",
        responses = {
            @ApiResponse(responseCode = "200", description = "Ollama 정상 응답"),
            @ApiResponse(responseCode = "500", description = "Ollama 연결 실패 (포트 11434 실행 여부 확인)")
        }
    )
    @GetMapping("/chat")
    public ResponseEntity<String> testChat(
            @Parameter(description = "Ollama에 전달할 메시지", example = "안녕하세요")
            @RequestParam String message
    ) {
        log.info("▶ Ollama 채팅 테스트 시작 | message={}", message);

        String reply = chatClient
                .prompt()
                .user(message)
                .call()
                .content();

        log.info("◀ Ollama 응답 수신 | reply={}", reply);

        return ResponseEntity.ok(reply);
    }
}
