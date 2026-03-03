# 🛒 K-Deal 리뷰 분석 AI 플랫폼

> 상품 URL 하나로 리뷰 크롤링 → 감성 분석 → AI 요약 보고서까지 자동 생성하는 풀스택 AI 플랫폼

[![Java](https://img.shields.io/badge/Java-21-orange?logo=openjdk)](https://openjdk.org/)
[![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.x-brightgreen?logo=springboot)](https://spring.io/projects/spring-boot)
[![Python](https://img.shields.io/badge/Python-3.10+-blue?logo=python)](https://python.org)
[![React](https://img.shields.io/badge/React-18-61DAFB?logo=react)](https://react.dev)
[![Ollama](https://img.shields.io/badge/Ollama-llama3.2-black?logo=ollama)](https://ollama.com)

---

## 📌 프로젝트 소개

K-Deal 플랫폼은 국내 쇼핑몰(imweb, 카페24 등) 상품 URL을 입력받아
**리뷰 자동 수집 → 감성 분석 → LLM 기반 요약 보고서**를 생성하는 AI 서비스입니다.

### 주요 기능

| 기능 | 설명 |
|------|------|
| 🔍 상품 크롤링 | 상품명·가격 자동 수집 (imweb / 카페24 / JSON-LD 폴백) |
| 💬 리뷰 수집 | 플랫폼별 AJAX API + Crema 위젯 API 지원 |
| 📊 감성 분석 | 배송·품질·가격 키워드 카운팅 → 긍/부정 % 계산 |
| 🤖 AI 요약 | Ollama(llama3.2) 기반 리뷰 요약 보고서 생성 |
| ❓ 측정불가 처리 | 리뷰 수집 실패 시 원인 메시지 표시 |
| 📄 API 문서화 | Swagger UI 자동 생성 (`/swagger-ui/index.html`) |

---

## 🏗️ 시스템 아키텍처

```
┌─────────────────────────────────────────────────────────┐
│                     사용자 브라우저                        │
│              React + Vite + Tailwind CSS                 │
│                   localhost:5173                         │
└──────────────────────┬──────────────────────────────────┘
                       │ POST /api/test/full-process
                       ▼
┌─────────────────────────────────────────────────────────┐
│                  Spring Boot 3.x                         │
│         AnalysisService / PromptService                  │
│           H2 인메모리 DB (JPA)                            │
│                   localhost:8080                         │
└──────────┬───────────────────────────┬──────────────────┘
           │ POST /analyze             │ ChatClient
           ▼                           ▼
┌──────────────────────┐   ┌──────────────────────────────┐
│  Python FastAPI 0.3  │   │      Ollama llama3.2          │
│  크롤링 + 감성 분석    │   │      AI 요약 보고서 생성       │
│   localhost:8000     │   │      localhost:11434          │
└──────────────────────┘   └──────────────────────────────┘
```

---

## 🗂️ ERD (Entity Relationship Diagram)

```
┌─────────────────┐       ┌──────────────────────┐       ┌─────────────────────┐
│    product      │       │   review_analysis     │       │   summary_report    │
├─────────────────┤       ├──────────────────────┤       ├─────────────────────┤
│ id (PK)         │◄──1:1─┤ id (PK)              │       │ id (PK)             │
│ name            │       │ product_id (FK)       │  1:1─►│ product_id (FK)     │
│ url             │◄──────┤ delivery_positive     │       │ summary_text        │
│ price           │       │ delivery_negative     │       │ created_at          │
│ created_at      │       │ quality_positive      │       └─────────────────────┘
└─────────────────┘       │ quality_negative      │
                          │ price_positive        │
                          │ price_negative        │
                          │ review_count          │
                          │ review_fail_reason    │
                          └──────────────────────┘
```

---

## 📁 프로젝트 구조

```
K-Deal_Platform/
├── ai_server/                          # Python FastAPI 서버
│   ├── main.py                         # 크롤링 + 감성 분석 엔드포인트
│   └── requirements.txt
│
├── backend/                            # Spring Boot 백엔드
│   ├── build.gradle
│   └── src/main/java/com/kdeal/platform/
│       ├── KDealApplication.java
│       ├── client/
│       │   └── AiClient.java           # Python FastAPI 호출 (RestClient)
│       ├── config/
│       │   ├── AiConfig.java           # Spring AI (Ollama) 설정
│       │   ├── OpenApiConfig.java      # Swagger UI 메타정보
│       │   └── WebMvcConfig.java       # CORS 설정
│       ├── controller/
│       │   └── TestController.java     # REST API 엔드포인트
│       ├── domain/
│       │   ├── Product.java            # 상품 엔티티
│       │   ├── ReviewAnalysis.java     # 감성 분석 결과 엔티티
│       │   └── SummaryReport.java      # AI 요약 보고서 엔티티
│       ├── dto/
│       │   ├── AnalysisRequest.java
│       │   └── AnalysisResponse.java   # Python 응답 DTO
│       ├── repository/                 # Spring Data JPA
│       └── service/
│           ├── AnalysisService.java    # 전체 파이프라인 조율
│           └── PromptService.java      # Ollama 프롬프트 생성
│
└── frontend/                           # React 프론트엔드
    ├── src/
    │   ├── App.jsx                     # 메인 대시보드 컴포넌트
    │   ├── api/axios.js                # API 호출 설정
    │   └── index.css / App.css
    └── package.json
```

---

## 🚀 실행 방법

> **반드시 아래 순서대로** 각 서버를 **별도 터미널**에서 실행하세요.

### 사전 준비 (Prerequisites)

| 도구 | 버전 | 설치 |
|------|------|------|
| Python | 3.10 이상 | [python.org](https://python.org) |
| Java | 21 이상 | [adoptium.net](https://adoptium.net) |
| Node.js | 18 이상 | [nodejs.org](https://nodejs.org) |
| Ollama | 최신 | [ollama.com](https://ollama.com) |

---

### 1️⃣ Python FastAPI 서버 (포트 8000)

```bash
cd K-Deal_Platform/ai_server

# 최초 1회: 가상환경 생성 & 패키지 설치
python3 -m venv venv
source venv/bin/activate       # macOS / Linux
# venv\Scripts\activate        # Windows
pip install -r requirements.txt

# 서버 실행
uvicorn main:app --reload --port 8000
```

✅ 확인: http://localhost:8000/docs

---

### 2️⃣ Ollama (포트 11434)

```bash
# 최초 1회: 모델 다운로드 (약 2GB)
ollama pull llama3.2

# 서버 실행
ollama serve
```

✅ 확인: http://localhost:11434

---

### 3️⃣ Spring Boot 백엔드 (포트 8080)

```bash
cd K-Deal_Platform/backend
./gradlew bootRun
```

> IntelliJ 사용 시: Gradle 탭 → Tasks → application → `bootRun` 더블클릭

✅ 확인: http://localhost:8080/swagger-ui/index.html

---

### 4️⃣ React 프론트엔드 (포트 5173)

```bash
cd K-Deal_Platform/frontend
npm install      # 최초 1회
npm run dev
```

✅ 확인: http://localhost:5173

---

## 🌐 접속 URL 요약

| 서비스 | URL | 설명 |
|--------|-----|------|
| 프론트엔드 | http://localhost:5173 | 메인 대시보드 |
| Swagger UI | http://localhost:8080/swagger-ui/index.html | API 문서 & 테스트 |
| H2 DB 콘솔 | http://localhost:8080/h2-console | 인메모리 DB 조회 |
| Python API | http://localhost:8000/docs | FastAPI Swagger |
| Ollama | http://localhost:11434 | LLM 서버 |

---

## 📡 API 명세

> 전체 인터랙티브 문서: **http://localhost:8080/swagger-ui/index.html**

### POST `/api/test/full-process`
전체 분석 파이프라인 실행 (크롤링 → 감성 분석 → AI 요약 → DB 저장)

**요청**
```json
{
  "url": "https://lunalab.co.kr/monitorarm/?idx=206"
}
```

**응답 (리뷰 수집 성공 시)**
```json
{
  "productId": 1,
  "productName": "루나랩 모니터암",
  "originalPrice": 59000,
  "reviewAnalysis": {
    "deliveryPositive": 85,
    "deliveryNegative": 15,
    "qualityPositive": 72,
    "qualityNegative": 28,
    "pricePositive": 68,
    "priceNegative": 32,
    "reviewCount": 42,
    "reviewFailReason": null
  },
  "summaryText": "전반적으로 배송이 빠르고 품질 만족도가 높습니다..."
}
```

**응답 (리뷰 수집 실패 시)**
```json
{
  "productId": 2,
  "productName": "상품명",
  "originalPrice": 35000,
  "reviewAnalysis": {
    "deliveryPositive": null,
    "deliveryNegative": null,
    "qualityPositive": null,
    "qualityNegative": null,
    "pricePositive": null,
    "priceNegative": null,
    "reviewCount": 0,
    "reviewFailReason": "카페24 쇼핑몰의 리뷰는 외부 위젯(Crema 등)을 사용하여 수집할 수 없습니다."
  },
  "summaryText": "리뷰 수집에 실패하여 분석을 진행할 수 없습니다."
}
```

### GET `/api/test/connection?url={상품URL}`
Python FastAPI 서버 직접 응답 확인 (연동 테스트용)

### GET `/api/test/chat?message={메시지}`
Ollama llama3.2 직접 채팅 테스트

---

## 🧠 감성 분석 방식

리뷰 텍스트에서 카테고리별 **키워드 카운팅** 방식으로 긍/부정 비율을 계산합니다.

| 카테고리 | 긍정 키워드 예시 | 부정 키워드 예시 |
|----------|----------------|----------------|
| 배송 | 빠르, 당일, 로켓, 새벽, 신속 | 늦, 지연, 배송사고, 분실 |
| 품질 | 튼튼, 만족, 가성비, 추천 | 불량, 파손, 실망, 최악 |
| 가격 | 저렴, 합리적, 가격대비 | 비싸, 아깝, 과하 |

> 해당 카테고리 키워드가 리뷰에 전혀 언급되지 않으면 **측정불가(❓)** 로 표시됩니다.

---

## 🛑 서버 종료

각 터미널에서 `Ctrl + C`

---

## 🔧 기술 스택

| 영역 | 기술 |
|------|------|
| AI 서버 | Python 3.10+, FastAPI, BeautifulSoup4, Uvicorn |
| 백엔드 | Java 21, Spring Boot 3.x, Spring AI, Spring Data JPA |
| LLM | Ollama llama3.2 (로컬 실행) |
| DB | H2 인메모리 DB |
| API 문서 | springdoc-openapi (Swagger UI) |
| 프론트엔드 | React 18, Vite, Tailwind CSS, Recharts |

---

*Powered by Spring Boot 3 · Spring AI · Ollama llama3.2 · React · Tailwind CSS*
