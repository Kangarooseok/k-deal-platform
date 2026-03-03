package com.kdeal.platform.dto;

/**
 * Python FastAPI /analyze 요청 DTO
 * Java 21 record — 불변 객체, getter/equals/hashCode/toString 자동 생성
 *
 * 전송 JSON: { "url": "https://..." }
 */
public record AnalysisRequest(String url) {
}
