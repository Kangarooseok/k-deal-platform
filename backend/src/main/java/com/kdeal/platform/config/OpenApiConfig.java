package com.kdeal.platform.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * SpringDoc OpenAPI 설정
 * - Swagger UI: http://localhost:8080/swagger-ui/index.html
 * - OpenAPI JSON: http://localhost:8080/v3/api-docs
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI kdealOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("K-Deal 리뷰 분석 AI 플랫폼 API")
                        .description("""
                                K-Deal 상품 리뷰 분석 및 AI 요약 보고서 생성 플랫폼의 REST API 명세입니다.

                                ## 주요 기능
                                - 상품 URL 입력 → 리뷰 크롤링 → 감성 분석 → AI 요약 보고서 생성
                                - Python FastAPI(포트 8000) + Spring Boot(포트 8080) + Ollama(포트 11434) 연동

                                ## 서버 실행 순서
                                1. Python FastAPI: `uvicorn main:app --reload --port 8000`
                                2. Ollama: `ollama serve`
                                3. Spring Boot: `./gradlew bootRun`
                                4. React: `npm run dev`
                                """)
                        .version("v1.0.0")
                        .contact(new Contact()
                                .name("K-Deal Platform")
                                .email("kdeal@example.com")))
                .servers(List.of(
                        new Server().url("http://localhost:8080").description("로컬 개발 서버")
                ));
    }
}
