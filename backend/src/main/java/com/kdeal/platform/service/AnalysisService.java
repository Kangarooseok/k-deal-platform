package com.kdeal.platform.service;

import com.kdeal.platform.client.AiClient;
import com.kdeal.platform.domain.Product;
import com.kdeal.platform.domain.ReviewAnalysis;
import com.kdeal.platform.domain.SummaryReport;
import com.kdeal.platform.dto.AnalysisResponse;
import com.kdeal.platform.repository.ProductRepository;
import com.kdeal.platform.repository.ReviewAnalysisRepository;
import com.kdeal.platform.repository.SummaryReportRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class AnalysisService {

    private final ProductRepository        productRepository;
    private final ReviewAnalysisRepository reviewAnalysisRepository;
    private final SummaryReportRepository  summaryReportRepository;
    private final AiClient                 aiClient;
    private final ChatClient               chatClient;
    private final PromptService            promptService;

    /**
     * 전체 분석 파이프라인 실행
     * Python 분석 → DB 저장 → AI 요약 → DB 저장 → productId 반환
     *
     * @param url 분석할 상품 URL
     * @return 저장된 Product의 ID
     */
    @Transactional
    public Long processAnalysis(String url) {

        // ── Step 1. Python 서버 호출 ─────────────────────────────────────
        log.info("[1/6] Python 서버 분석 요청 | url={}", url);

        AnalysisResponse analysisResponse = callPythonServer(url);

        log.info("[1/6] Python 서버 응답 수신 | product={}, price={}",
                analysisResponse.productName(), analysisResponse.originalPrice());

        // ── Step 2. Product 저장 (중복 URL 처리) ─────────────────────────
        log.info("[2/6] Product 저장");

        Product product = productRepository.findByUrl(url)
                .orElseGet(() -> productRepository.save(
                        Product.builder()
                                .url(url)
                                .name(analysisResponse.productName())
                                .price(analysisResponse.originalPrice())
                                .build()
                ));

        // ── Step 3. ReviewAnalysis 저장 ──────────────────────────────────
        log.info("[3/6] ReviewAnalysis 저장");

        var sentiment       = analysisResponse.sentiment();
        var reviewCount     = analysisResponse.reviewCount() != null ? analysisResponse.reviewCount() : 0;
        var failReason      = analysisResponse.reviewFailReason();
        boolean hasReviews  = sentiment != null;

        ReviewAnalysis.ReviewAnalysisBuilder raBuilder = ReviewAnalysis.builder()
                .product(product)
                .reviewCount(reviewCount)
                .reviewFailReason(failReason);

        if (hasReviews) {
            var delivery = sentiment.get("delivery");   // 키워드 언급 없으면 null
            var quality  = sentiment.get("quality");
            var price    = sentiment.get("price");
            // null이면 해당 카테고리 키워드 언급 없음 → DB에 null 저장 (측정불가)
            if (delivery != null) {
                raBuilder.deliveryPositive(delivery.get("positive"))
                         .deliveryNegative(delivery.get("negative"));
            }
            if (quality != null) {
                raBuilder.qualityPositive(quality.get("positive"))
                         .qualityNegative(quality.get("negative"));
            }
            if (price != null) {
                raBuilder.pricePositive(price.get("positive"))
                         .priceNegative(price.get("negative"));
            }
        }

        ReviewAnalysis reviewAnalysis = reviewAnalysisRepository.save(raBuilder.build());

        // ── Step 4. 프롬프트 생성 ────────────────────────────────────────
        log.info("[4/6] 프롬프트 생성");

        String prompt = hasReviews
                ? promptService.createReviewSummaryPrompt(reviewAnalysis)
                : promptService.createNoReviewPrompt(failReason);

        log.debug("생성된 프롬프트:\n{}", prompt);

        // ── Step 5. Ollama AI 요약 요청 ──────────────────────────────────
        log.info("[5/6] Ollama AI 요약 요청");

        String summaryText = callOllama(prompt);

        log.info("[5/6] Ollama 요약 완료 | length={}자", summaryText.length());

        // ── Step 6. SummaryReport 저장 ───────────────────────────────────
        log.info("[6/6] SummaryReport 저장");

        summaryReportRepository.save(
                SummaryReport.builder()
                        .product(product)
                        .summaryText(summaryText)
                        .build()
        );

        log.info("✅ 분석 파이프라인 완료 | productId={}", product.getId());

        return product.getId();
    }

    /**
     * productId로 가장 최근 ReviewAnalysis 조회
     */
    @Transactional(readOnly = true)
    public ReviewAnalysis getLatestAnalysis(Long productId) {
        return reviewAnalysisRepository.findAll().stream()
                .filter(a -> a.getProduct().getId().equals(productId))
                .reduce((first, second) -> second)   // 마지막 저장된 항목
                .orElseThrow(() -> new RuntimeException("ReviewAnalysis를 찾을 수 없습니다."));
    }

    // ── private 헬퍼 메서드 ──────────────────────────────────────────────

    /**
     * Python FastAPI 서버 호출
     * 실패 시 @Transactional 롤백 트리거
     */
    private AnalysisResponse callPythonServer(String url) {
        try {
            return aiClient.analyze(url);
        } catch (Exception e) {
            log.error("❌ Python 서버 호출 실패 | url={} | error={}", url, e.getMessage());
            throw new RuntimeException("Python 분석 서버에 연결할 수 없습니다. 서버 실행 여부를 확인하세요.", e);
        }
    }

    /**
     * Ollama ChatClient 호출
     * 실패 시 @Transactional 롤백 트리거
     */
    private String callOllama(String prompt) {
        try {
            String raw = chatClient
                    .prompt()
                    .system("""
                            당신은 한국어 전용 리뷰 분석 AI입니다.
                            반드시 한국어로만 답변하세요.
                            영어, 한자, 베트남어, 기타 외국어는 절대 사용하지 마세요.
                            브랜드명·제품명도 한국어 표기를 우선 사용하세요.
                            """)
                    .user(prompt)
                    .call()
                    .content();

            String cleaned = removeNonKorean(raw);
            log.debug("AI 응답 원문:\n{}", raw);
            log.debug("AI 응답 정제 후:\n{}", cleaned);
            return cleaned;

        } catch (Exception e) {
            log.error("❌ Ollama 호출 실패 | error={}", e.getMessage());
            throw new RuntimeException("AI 요약 서버(Ollama)에 연결할 수 없습니다. Ollama 실행 여부를 확인하세요.", e);
        }
    }

    /**
     * AI 응답에서 외국어(영어·한자·기타)를 제거합니다.
     * - 한글, 숫자, 기본 문장부호, 공백, 줄바꿈은 유지
     * - 연속 공백은 단일 공백으로 정리
     */
    private String removeNonKorean(String text) {
        if (text == null) return "";

        // 허용 문자: 한글(가-힣, ㄱ-ㅎ, ㅏ-ㅣ), 숫자, 문장부호, 공백, 줄바꿈
        // %는 퍼센트 표기에 필요하므로 유지
        String cleaned = text.replaceAll("[^가-힣ㄱ-ㅎㅏ-ㅣ0-9\\s\\r\\n.,!?%~·:/-]", "");

        // 연속 공백 정리 (줄바꿈은 유지)
        cleaned = cleaned.replaceAll("[ \\t]+", " ");

        // 각 줄 앞뒤 공백 정리
        String[] lines = cleaned.split("\\n");
        StringBuilder sb = new StringBuilder();
        for (String line : lines) {
            String trimmed = line.strip();
            if (!trimmed.isEmpty()) {
                sb.append(trimmed).append("\n");
            }
        }

        return sb.toString().strip();
    }
}
