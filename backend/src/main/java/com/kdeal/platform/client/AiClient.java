package com.kdeal.platform.client;

import com.kdeal.platform.dto.AnalysisRequest;
import com.kdeal.platform.dto.AnalysisResponse;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/**
 * Python FastAPI 서버와 통신하는 HTTP 클라이언트
 * Spring 3.2+ RestClient 사용 (WebClient의 동기 버전)
 */
@Service
public class AiClient {

    private final RestClient restClient;

    // RestClient.Builder는 Spring이 자동 등록 → 생성자 주입
    public AiClient(RestClient.Builder builder) {
        this.restClient = builder
                .baseUrl("http://localhost:8000")
                .build();
    }

    /**
     * Python /analyze 엔드포인트 호출
     *
     * @param url 분석할 상품 URL
     * @return AnalysisResponse (product_name, original_price, sentiment)
     */
    public AnalysisResponse analyze(String url) {
        AnalysisRequest request = new AnalysisRequest(url);

        return restClient
                .post()
                .uri("/analyze")
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(AnalysisResponse.class);
    }
}
