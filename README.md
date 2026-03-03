# 🛒 K-Deal 리뷰 분석 AI 플랫폼

쿠팡 상품 URL을 입력하면 리뷰를 크롤링·분석하고, Ollama(llama3.2)로 AI 요약 보고서를 생성하는 풀스택 AI 플랫폼입니다.

---

## 🏗️ 아키텍처

```
React (5173)
    ↓  POST /api/test/full-process
Spring Boot (8080)
    ↓  POST /analyze          ↓  ChatClient
Python FastAPI (8000)      Ollama (11434)
```

---

## 🚀 서버 가동 순서

> **반드시 아래 순서대로** 서버를 실행하세요.
> 각 단계는 **별도 터미널**에서 실행합니다.

---

### 1️⃣ Python FastAPI 서버 (포트 8000)

```bash
cd K-Deal_Platform/ai_server

# 최초 1회: 가상환경 생성 & 패키지 설치
python3 -m venv venv
pip install -r requirements.txt

# 가상환경 활성화 (매번 실행 전)
source venv/bin/activate          # macOS / Linux
# venv\Scripts\activate           # Windows

# 서버 실행
uvicorn main:app --reload --port 8000
```

✅ 확인: http://localhost:8000/docs (Swagger UI)

---

### 2️⃣ Ollama (포트 11434)

```bash
# 최초 1회: 모델 다운로드 (약 2GB)
ollama pull llama3.2

# 서버 실행 (백그라운드에서 자동 실행됨)
ollama serve
```

✅ 확인: http://localhost:11434

---

### 3️⃣ Spring Boot 백엔드 (포트 8080)

```bash
cd K-Deal_Platform/backend

# Gradle Wrapper로 실행
./gradlew bootRun
```

> **IntelliJ 사용 시:** Gradle 탭 → backend → Tasks → application → `bootRun` 더블클릭

✅ 확인: http://localhost:8080/h2-console (H2 DB 콘솔)

---

### 4️⃣ React 프론트엔드 (포트 5173)

```bash
cd K-Deal_Platform/frontend

# 최초 1회: 패키지 설치
npm install

# 개발 서버 실행
npm run dev
```

✅ 확인: http://localhost:5173

---

## 🌐 접속 URL 요약

| 서버 | URL | 설명 |
|------|-----|------|
| React 프론트엔드 | http://localhost:5173 | 메인 대시보드 |
| Spring Boot API | http://localhost:8080 | REST API 서버 |
| H2 DB 콘솔 | http://localhost:8080/h2-console | 인메모리 DB 확인 |
| Python FastAPI | http://localhost:8000/docs | 분석 서버 Swagger |
| Ollama | http://localhost:11434 | 로컬 LLM 서버 |

---

## 🔧 사전 준비 (Prerequisites)

- **Python** 3.10 이상
- **Java** 21 이상
- **Node.js** 18 이상
- **Ollama** 설치 (https://ollama.com)
- **llama3.2** 모델 다운로드 완료

---

## 📁 프로젝트 구조

```
K-Deal_Platform/
├── ai_server/          # Python FastAPI (크롤링·감성 분석)
│   ├── main.py
│   ├── requirements.txt
│   └── venv/
├── backend/            # Spring Boot (JPA + Spring AI)
│   ├── build.gradle
│   ├── settings.gradle
│   └── src/
│       └── main/java/com/kdeal/platform/
│           ├── KDealApplication.java
│           ├── client/         # AiClient (Python 호출)
│           ├── config/         # AiConfig, WebMvcConfig
│           ├── controller/     # TestController
│           ├── domain/         # Product, ReviewAnalysis, SummaryReport
│           ├── dto/            # AnalysisRequest, AnalysisResponse
│           ├── repository/     # JPA Repositories
│           └── service/        # AnalysisService, PromptService
└── frontend/           # React + Vite + Tailwind CSS
    ├── src/
    │   ├── api/axios.js
    │   ├── App.jsx
    │   └── App.css
    └── package.json
```

---

## 📡 주요 API

| Method | URL | 설명 |
|--------|-----|------|
| POST | `/api/test/full-process` | 전체 파이프라인 실행 (분석 요청) |
| GET | `/api/test/connection?url=` | Python 서버 연동 테스트 |
| GET | `/api/test/chat?message=` | Ollama 채팅 테스트 |

### 요청 예시 (full-process)

```json
POST http://localhost:8080/api/test/full-process
Content-Type: application/json

{
  "url": "https://www.coupang.com/vp/products/..."
}
```

### 응답 예시

```json
{
  "productId": 1,
  "productName": "테스트 상품",
  "originalPrice": 50000,
  "reviewAnalysis": {
    "deliveryPositive": 80,
    "deliveryNegative": 20,
    "qualityPositive": 70,
    "qualityNegative": 30,
    "pricePositive": 60,
    "priceNegative": 40
  },
  "summaryText": "AI 요약 보고서 내용..."
}
```

---

## 🛑 서버 종료

각 터미널에서 `Ctrl + C` 로 종료합니다.

---

*Powered by Spring Boot 3.2 · Spring AI · Ollama llama3.2 · React · Tailwind CSS*
