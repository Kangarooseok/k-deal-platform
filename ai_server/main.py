from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel
import uvicorn
import requests
from bs4 import BeautifulSoup
import re
import json


# ── 요청 / 응답 스키마 ────────────────────────────────────────────
class ItemRequest(BaseModel):
    url: str


class SentimentScore(BaseModel):
    positive: int
    negative: int


class SentimentDetail(BaseModel):
    delivery: SentimentScore | None   # 배송 키워드 언급 없으면 null
    quality: SentimentScore | None    # 품질 키워드 언급 없으면 null
    price: SentimentScore | None      # 가격 키워드 언급 없으면 null


class AnalysisResponse(BaseModel):
    product_name: str
    original_price: int
    sentiment: SentimentDetail | None   # 리뷰 수집 실패 시 null
    review_count: int                   # 실제 수집된 리뷰 수
    review_fail_reason: str | None      # 수집 실패 이유 (성공 시 null)


# ── FastAPI 앱 생성 ───────────────────────────────────────────────
app = FastAPI(
    title="K-Deal 리뷰 분석 AI",
    description="상품 URL을 받아 리뷰를 분석하고 감성 점수를 반환합니다.",
    version="0.3.0",
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

# ── 공통 헤더 ─────────────────────────────────────────────────────
HEADERS = {
    "User-Agent": (
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) "
        "AppleWebKit/537.36 (KHTML, like Gecko) "
        "Chrome/120.0.0.0 Safari/537.36"
    ),
    "Accept-Language": "ko-KR,ko;q=0.9",
}

# ── 감성 키워드 사전 ──────────────────────────────────────────────
KEYWORDS = {
    "delivery": {
        "positive": ["빠르", "빨리", "당일", "로켓", "새벽", "익일", "신속", "제때", "일찍", "일 만에", "하루만에", "이틀만에"],
        "negative": ["늦", "지연", "오래", "배송사고", "분실", "파손", "안와", "아직", "기다"],
    },
    "quality": {
        "positive": ["좋", "튼튼", "견고", "만족", "품질", "가성비", "완벽", "딱", "잘됨", "잘 됨", "훌륭", "깔끔", "깨끗", "고급", "추천"],
        "negative": ["불량", "파손", "불편", "흔들", "약함", "약하", "부러", "망가", "실망", "별로", "최악", "힘들", "어렵"],
    },
    "price": {
        "positive": ["저렴", "싸", "합리적", "가성비", "가격대비", "적당", "괜찮", "이 가격", "이가격", "값어치", "값 어치"],
        "negative": ["비싸", "비쌈", "돈이 아깝", "아깝", "과하", "과대"],
    },
}


def parse_price(text: str) -> int:
    """가격 문자열에서 숫자만 추출 (예: '114,000원' → 114000)"""
    digits = re.sub(r"[^\d]", "", text)
    return int(digits) if digits else 0


def crawl_product_info(url: str) -> tuple[str, int]:
    """상품 페이지에서 상품명과 가격을 파싱합니다."""
    try:
        resp = requests.get(url, headers=HEADERS, timeout=10)
        resp.raise_for_status()
        soup = BeautifulSoup(resp.text, "html.parser")

        # ── 상품명 ───────────────────────────────────────────────
        name = "알 수 없는 상품"
        tag = soup.find("h1", class_="view_tit")
        if tag:
            name = tag.get_text(strip=True)
        elif soup.select_one("h2.prod-buy-header__title"):
            name = soup.select_one("h2.prod-buy-header__title").get_text(strip=True)
        elif soup.find("meta", {"property": "og:title"}):
            raw = soup.find("meta", {"property": "og:title"})["content"]
            name = raw.split(":")[0].strip() if ":" in raw else raw
        elif soup.find("title"):
            raw = soup.find("title").get_text(strip=True)
            name = raw.split(":")[0].strip() if ":" in raw else raw

        # ── 가격: 할인가 우선, 없으면 정상가 ───────────────────
        price = 0

        # [할인가 선택자 목록] — 쇼핑몰마다 다른 클래스명을 모두 시도
        SALE_SELECTORS = [
            "span.real_price",           # 루나랩(imweb) 할인가
            "p.salePrice",               # 카페24 할인가
            ".sale-price",
            "span.discount-price",
            "span.selling-price",
            "span.final-price",
            "[class*='discount_price']",
            "[class*='sale_price_num']",
            "[class*='selling_price']",
            "[class*='final_price']",
            "span.total-price > strong", # 쿠팡
            ".price-now",
            ".prod-price__value",
        ]

        # [정상가 선택자 목록] — 할인가를 못 찾았을 때 폴백
        NORMAL_SELECTORS = [
            "p.price",                   # 카페24 정상가
            "span.sale_price",           # 루나랩(imweb) 정상가 (취소선)
            "[class*='origin_price']",
            "[class*='original_price']",
            "[class*='normal_price']",
            ".price-original",
        ]

        # 1단계: 할인가 시도
        for sel in SALE_SELECTORS:
            tag = soup.select_one(sel)
            if tag:
                v = parse_price(tag.get_text())
                if v > 0:
                    price = v
                    print(f"[가격 파싱] 할인가 선택자={sel} → {v}")
                    break

        # 2단계: 할인가 못 찾으면 정상가 시도
        if price == 0:
            for sel in NORMAL_SELECTORS:
                tag = soup.select_one(sel)
                if tag:
                    v = parse_price(tag.get_text())
                    if v > 0:
                        price = v
                        print(f"[가격 파싱] 정상가 선택자={sel} → {v}")
                        break

        # 3단계: JSON-LD offers.price (대부분의 쇼핑몰 공통)
        if price == 0:
            for script in soup.find_all("script", {"type": "application/ld+json"}):
                try:
                    data = json.loads(script.string or "")
                    items = data if isinstance(data, list) else [data]
                    for item in items:
                        if item.get("@type") == "Product":
                            offers = item.get("offers", {})
                            if isinstance(offers, list):
                                offers = offers[0]
                            # lowPrice(할인가) 우선, 없으면 price(정상가)
                            p = offers.get("lowPrice") or offers.get("price", 0)
                            price = int(float(str(p))) if p else 0
                            if price:
                                print(f"[가격 파싱] JSON-LD → {price}")
                            break
                except Exception:
                    continue

        return name, price

    except Exception as e:
        print(f"[상품정보 크롤링 오류] {e}")
        return "알 수 없는 상품", 0


def extract_prod_idx(url: str) -> str | None:
    """URL에서 imweb 상품 idx 파라미터 추출 (예: ?idx=206 → '206')"""
    match = re.search(r"idx=(\d+)", url)
    return match.group(1) if match else None


def extract_cafe24_product_no(url: str) -> str | None:
    """카페24 URL에서 product_no 추출 (예: /product/name/571/... → '571')"""
    match = re.search(r"/product/[^/]+/(\d+)/", url)
    return match.group(1) if match else None


def crawl_reviews_imweb(base_url: str, prod_idx: str, max_reviews: int) -> list[str]:
    """imweb 쇼핑몰 AJAX API로 리뷰 수집"""
    reviews: list[str] = []
    ajax_url = f"{base_url}/shop/prod_review_pc_html.cm"
    ajax_headers = {**HEADERS, "X-Requested-With": "XMLHttpRequest"}
    prev_set: set[str] = set()

    for page in range(1, 10):
        if len(reviews) >= max_reviews:
            break
        try:
            resp = requests.post(
                ajax_url,
                data={"prod_idx": prod_idx, "review_page": page - 1, "qna_page": 0},
                headers=ajax_headers,
                timeout=10,
            )
            if resp.status_code != 200 or not resp.text.strip():
                break
            soup = BeautifulSoup(resp.text, "html.parser")
            texts = []
            for body_tag in soup.select("._review_body"):
                for noise in body_tag.select("._dummy, .badge, .blind"):
                    noise.decompose()
                text = body_tag.get_text(separator=" ", strip=True)
                if len(text) > 5:
                    texts.append(text)
            if not texts:
                break
            cur_set = set(texts)
            if cur_set == prev_set:
                break
            prev_set = cur_set
            reviews.extend(texts)
        except Exception as e:
            print(f"[imweb 리뷰 오류] {e}")
            break

    print(f"[imweb 리뷰 수집] {len(reviews)}개")
    return reviews


def crawl_reviews_cafe24(base_url: str, product_no: str, page_url: str, max_reviews: int) -> list[str]:
    """카페24 쇼핑몰 리뷰 수집 (내장 API + Crema 위젯 API)"""
    reviews: list[str] = []

    # ── 방법 1: 카페24 기본 리뷰 API ─────────────────────────────
    try:
        api_url = f"{base_url}/exec/front/Product/ProductReview/"
        ajax_headers = {**HEADERS, "X-Requested-With": "XMLHttpRequest", "Referer": page_url}
        for page in range(1, 6):
            if len(reviews) >= max_reviews:
                break
            resp = requests.get(
                api_url,
                params={"product_no": product_no, "page": page, "limit": 20},
                headers=ajax_headers,
                timeout=10,
            )
            if resp.status_code != 200:
                break
            try:
                data = resp.json()
                items = data.get("reviews", data.get("data", []))
                if not items:
                    break
                for item in items:
                    body = item.get("content", item.get("body", item.get("review_content", "")))
                    if body and len(body.strip()) > 5:
                        reviews.append(body.strip())
            except Exception:
                # JSON이 아니면 HTML 파싱 시도
                soup = BeautifulSoup(resp.text, "html.parser")
                for sel in [".review_cont", ".review-content", ".xans-review-detail", "td.cont"]:
                    found = [t.get_text(strip=True) for t in soup.select(sel) if len(t.get_text(strip=True)) > 5]
                    if found:
                        reviews.extend(found)
                        break
                if not reviews:
                    break
        if reviews:
            print(f"[카페24 기본 리뷰 수집] {len(reviews)}개")
    except Exception as e:
        print(f"[카페24 기본 리뷰 오류] {e}")

    # ── 방법 2: Crema 위젯 API (카페24 외부 리뷰 서비스) ─────────
    if not reviews:
        try:
            # 페이지 HTML에서 Crema shop_key 추출
            resp = requests.get(page_url, headers=HEADERS, timeout=10)
            shop_key_match = re.search(r'crema[._]?shop[._]?key\s*[=:]\s*["\']([^"\']+)["\']', resp.text, re.I)
            if not shop_key_match:
                shop_key_match = re.search(r'data-shop-key=["\']([^"\']+)["\']', resp.text)

            if shop_key_match:
                shop_key = shop_key_match.group(1)
                crema_url = f"https://api.crema.co/v1/reviews?shop_key={shop_key}&product_code={product_no}&per_page=30"
                crema_resp = requests.get(crema_url, headers=HEADERS, timeout=10)
                if crema_resp.status_code == 200:
                    data = crema_resp.json()
                    for item in data.get("reviews", []):
                        body = item.get("body", item.get("content", ""))
                        if body and len(body.strip()) > 5:
                            reviews.append(body.strip())
                    print(f"[Crema 리뷰 수집] {len(reviews)}개")
        except Exception as e:
            print(f"[Crema 리뷰 오류] {e}")

    return reviews[:max_reviews]


def crawl_reviews(url: str, max_reviews: int = 50) -> list[str]:
    """
    쇼핑몰 플랫폼을 자동 감지하여 리뷰를 수집합니다.
    - imweb: AJAX API (/shop/prod_review_pc_html.cm)
    - 카페24: 기본 API + Crema 위젯
    - 공통 폴백: JSON-LD review 필드
    """
    reviews: list[str] = []
    base_url = re.match(r"(https?://[^/]+)", url).group(1)

    # ── imweb 쇼핑몰 감지 ─────────────────────────────────────────
    prod_idx = extract_prod_idx(url)
    if prod_idx:
        reviews = crawl_reviews_imweb(base_url, prod_idx, max_reviews)

    # ── 카페24 쇼핑몰 감지 ───────────────────────────────────────
    if not reviews:
        product_no = extract_cafe24_product_no(url)
        if product_no:
            reviews = crawl_reviews_cafe24(base_url, product_no, url, max_reviews)

    # ── 공통 폴백: JSON-LD review 필드 ───────────────────────────
    if not reviews:
        try:
            resp = requests.get(url, headers=HEADERS, timeout=10)
            soup = BeautifulSoup(resp.text, "html.parser")
            for script in soup.find_all("script", {"type": "application/ld+json"}):
                try:
                    data = json.loads(script.string or "")
                    items = data if isinstance(data, list) else [data]
                    for item in items:
                        for r in item.get("review", []):
                            body = r.get("reviewBody", "").strip()
                            if body:
                                reviews.append(body)
                except Exception:
                    continue
            if reviews:
                print(f"[JSON-LD 리뷰 수집] {len(reviews)}개")
        except Exception as e:
            print(f"[JSON-LD 리뷰 오류] {e}")

    return reviews[:max_reviews]


def analyze_sentiment(reviews: list[str]) -> SentimentDetail | None:
    """
    키워드 카운팅 방식으로 배송/품질/가격 긍부정 비율을 계산합니다.
    리뷰가 없으면 None을 반환합니다.
    """
    if not reviews:
        return None

    counts = {
        category: {"positive": 0, "negative": 0}
        for category in KEYWORDS
    }

    for review_text in reviews:
        text = review_text.lower()
        for category, words in KEYWORDS.items():
            for word in words["positive"]:
                if word in text:
                    counts[category]["positive"] += 1
            for word in words["negative"]:
                if word in text:
                    counts[category]["negative"] += 1

    def to_score(pos: int, neg: int) -> SentimentScore | None:
        total = pos + neg
        if total == 0:
            # 관련 키워드 언급 없음 → None (측정불가)
            return None
        pos_pct = round(pos / total * 100)
        return SentimentScore(positive=pos_pct, negative=100 - pos_pct)

    print(f"[키워드 카운트] {counts}")

    return SentimentDetail(
        delivery=to_score(counts["delivery"]["positive"], counts["delivery"]["negative"]),
        quality=to_score(counts["quality"]["positive"],  counts["quality"]["negative"]),
        price=to_score(counts["price"]["positive"],      counts["price"]["negative"]),
    )


# ── 엔드포인트 ────────────────────────────────────────────────────
def get_fail_reason(url: str, review_count: int) -> str | None:
    """리뷰 수집 실패 이유를 반환합니다. 성공 시 None."""
    if review_count > 0:
        return None
    # URL 패턴으로 플랫폼 감지
    if extract_prod_idx(url):
        return "imweb 쇼핑몰에서 리뷰를 찾을 수 없습니다. 리뷰가 없거나 비공개 상태일 수 있습니다."
    if extract_cafe24_product_no(url):
        return "카페24 쇼핑몰의 리뷰는 외부 위젯(Crema 등)을 사용하여 수집할 수 없습니다."
    return "이 쇼핑몰의 리뷰 구조를 지원하지 않거나 리뷰가 존재하지 않습니다."


@app.post("/analyze", response_model=AnalysisResponse)
async def analyze(request: ItemRequest):
    """상품 URL을 받아 상품정보 크롤링 + 리뷰 수집 + 감성 분석을 수행합니다."""
    product_name, original_price = crawl_product_info(request.url)
    reviews = crawl_reviews(request.url)
    sentiment = analyze_sentiment(reviews)
    review_count = len(reviews)
    fail_reason = get_fail_reason(request.url, review_count)

    return AnalysisResponse(
        product_name=product_name,
        original_price=original_price,
        sentiment=sentiment,
        review_count=review_count,
        review_fail_reason=fail_reason,
    )


# ── 서버 실행 ─────────────────────────────────────────────────────
if __name__ == "__main__":
    uvicorn.run("main:app", host="0.0.0.0", port=8000, reload=True)
