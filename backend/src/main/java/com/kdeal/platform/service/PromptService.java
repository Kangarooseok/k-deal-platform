package com.kdeal.platform.service;

import com.kdeal.platform.domain.ReviewAnalysis;
import org.springframework.stereotype.Service;

/**
 * AI에게 전달할 프롬프트를 생성하는 서비스
 * - ReviewAnalysis 수치를 받아 구조화된 지시문(Prompt)으로 변환
 * - Java 21 Text Block(""") + formatted() 활용
 */
@Service
public class PromptService {

    /**
     * 리뷰 분석 수치 → AI 요약 요청 프롬프트 생성
     *
     * @param analysis ReviewAnalysis 엔티티 (긍정/부정 수치)
     * @return Ollama에 전달할 완성된 프롬프트 문자열
     */
    /**
     * 리뷰 수집 실패 시 AI에게 전달할 안내 프롬프트 생성
     */
    public String createNoReviewPrompt(String failReason) {
        return """
                리뷰 데이터를 수집하지 못했습니다.
                사유: %s

                구매자에게 아래 형식으로 안내 메시지를 작성해 주세요.

                - 배송: (측정 불가 — 리뷰 데이터 없음)
                - 품질: (측정 불가 — 리뷰 데이터 없음)
                - 가격: (측정 불가 — 리뷰 데이터 없음)
                """.formatted(failReason != null ? failReason : "알 수 없는 이유");
    }

    public String createReviewSummaryPrompt(ReviewAnalysis analysis) {

        // ── 수치 변수 먼저 추출 → formatted() 가독성 확보 ──────────────
        int deliveryPos = analysis.getDeliveryPositive();
        int deliveryNeg = analysis.getDeliveryNegative();
        int qualityPos  = analysis.getQualityPositive();
        int qualityNeg  = analysis.getQualityNegative();
        int pricePos    = analysis.getPricePositive();
        int priceNeg    = analysis.getPriceNegative();

        // ── Java 21 Text Block + formatted() ───────────────────────────
        return """
                아래는 상품 리뷰 감성 분석 결과입니다.

                배송 만족도: 긍정 %d%%, 부정 %d%%
                품질 만족도: 긍정 %d%%, 부정 %d%%
                가격 만족도: 긍정 %d%%, 부정 %d%%

                위 데이터를 바탕으로 구매자를 위한 요약 보고서를 한국어로 작성해 주세요.
                아래 형식을 그대로 사용하세요.

                - 배송: (배송 만족도 한 줄 요약)
                - 품질: (품질 만족도 한 줄 요약)
                - 가격: (가격 만족도 한 줄 요약)
                """.formatted(
                        deliveryPos, deliveryNeg,
                        qualityPos,  qualityNeg,
                        pricePos,    priceNeg
                );
    }
}
