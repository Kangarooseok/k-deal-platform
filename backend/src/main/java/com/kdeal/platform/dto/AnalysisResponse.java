package com.kdeal.platform.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Map;

/**
 * Python FastAPI /analyze 응답 DTO
 * Java 21 record — 불변 객체
 *
 * 수신 JSON 구조:
 * {
 *   "product_name": "테스트 상품",
 *   "original_price": 50000,
 *   "sentiment": {
 *     "delivery": { "positive": 80, "negative": 20 },
 *     "quality":  { "positive": 70, "negative": 30 },
 *     "price":    { "positive": 60, "negative": 40 }
 *   }
 * }
 */
public record AnalysisResponse(

        @JsonProperty("product_name")
        String productName,

        @JsonProperty("original_price")
        Integer originalPrice,

        // sentiment → { "delivery": { "positive": 80, "negative": 20 }, ... }
        // 리뷰 수집 실패 시 null
        Map<String, Map<String, Integer>> sentiment,

        @JsonProperty("review_count")
        Integer reviewCount,

        @JsonProperty("review_fail_reason")
        String reviewFailReason
) {
}
