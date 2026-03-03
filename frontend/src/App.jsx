import { useState } from 'react';
import { Doughnut } from 'react-chartjs-2';
import { Chart as ChartJS, ArcElement, Tooltip, Legend } from 'chart.js';
import { ClipLoader } from 'react-spinners';
import apiClient from './api/axios';
import './App.css';

// Chart.js 필수 컴포넌트 등록
ChartJS.register(ArcElement, Tooltip, Legend);

// ── 차트 데이터 생성 헬퍼 ─────────────────────────────────────────
function makeDoughnutData(positive, negative) {
  return {
    labels: ['긍정', '부정'],
    datasets: [{
      data: [positive, negative],
      backgroundColor: ['#3B82F6', '#EF4444'],
      borderWidth: 0,
    }],
  };
}

const CHART_OPTIONS = {
  plugins: { legend: { position: 'bottom' } },
  cutout: '65%',
};

// ── 메인 컴포넌트 ─────────────────────────────────────────────────
export default function App() {
  const [url,     setUrl]     = useState('');
  const [loading, setLoading] = useState(false);
  const [result,  setResult]  = useState(null);   // 백엔드 응답 전체
  const [error,   setError]   = useState(null);
  const [history, setHistory] = useState([]);

  // ── 분석 시작 ───────────────────────────────────────────────────
  const handleAnalyze = async () => {
    if (!url.trim()) return;

    setLoading(true);
    setError(null);

    try {
      // POST /api/test/full-process
      const { data } = await apiClient.post('/test/full-process', { url });

      setResult(data);

      // 이력 추가 (중복 URL 제외)
      setHistory((prev) => {
        const exists = prev.some((h) => h.url === url);
        if (exists) return prev;
        return [{ id: data.productId, name: data.productName, url }, ...prev].slice(0, 10);
      });

    } catch (err) {
      const msg = err.response?.data?.message ?? err.message ?? '알 수 없는 오류가 발생했습니다.';
      setError(msg);
      alert(`❌ 분석 실패: ${msg}`);
    } finally {
      setLoading(false);
    }
  };

  // ── 이력 클릭 시 URL 복원 ───────────────────────────────────────
  const handleHistoryClick = (item) => setUrl(item.url);

  // ── 차트에 사용할 감성 수치 (결과 있을 때만 사용) ───────────────
  const ra = result?.reviewAnalysis;

  // 카테고리별로 값이 null이면 측정불가로 처리
  const toSentimentItem = (pos, neg) =>
    pos != null && neg != null ? { positive: pos, negative: neg } : null;

  const sentiment = ra && (ra.deliveryPositive != null || ra.qualityPositive != null || ra.pricePositive != null)
    ? {
        delivery: toSentimentItem(ra.deliveryPositive, ra.deliveryNegative),
        quality:  toSentimentItem(ra.qualityPositive,  ra.qualityNegative),
        price:    toSentimentItem(ra.pricePositive,    ra.priceNegative),
      }
    : null;

  const productName  = result?.productName;
  const productPrice = result?.originalPrice != null
    ? `${result.originalPrice.toLocaleString()}원`
    : null;
  const summaryText  = result?.summaryText  ?? 'URL을 입력하고 [분석 시작]을 눌러주세요.';

  return (
    <div className="flex h-screen overflow-hidden font-sans">

      {/* ── 좌측 패널 (25%) ── 입력 & 이력 ───────────────────────── */}
      <aside className="w-1/4 bg-gray-900 text-white flex flex-col p-5 gap-6">

        {/* 로고 */}
        <div className="pt-2">
          <h1 className="text-2xl font-bold tracking-tight">🛒 K-Deal</h1>
          <p className="text-xs text-gray-400 mt-1">리뷰 분석 AI 플랫폼</p>
        </div>

        {/* URL 입력 & 분석 버튼 */}
        <div className="flex flex-col gap-3">
          <label className="text-sm text-gray-300 font-medium">상품 URL 입력</label>
          <input
            type="text"
            value={url}
            onChange={(e) => setUrl(e.target.value)}
            onKeyDown={(e) => e.key === 'Enter' && handleAnalyze()}
            placeholder="https://..."
            className="w-full rounded-lg px-3 py-2 text-sm bg-gray-800 text-white
                       placeholder-gray-500 border border-gray-700
                       focus:outline-none focus:ring-2 focus:ring-blue-500"
          />
          <button
            onClick={handleAnalyze}
            disabled={loading}
            className="w-full py-2 rounded-lg bg-blue-600 hover:bg-blue-500
                       text-white font-semibold text-sm transition-colors
                       disabled:opacity-50 disabled:cursor-not-allowed
                       flex items-center justify-center gap-2"
          >
            {loading
              ? <><ClipLoader size={14} color="#fff" /> 분석 중...</>
              : '🔍 분석 시작'}
          </button>
          {error && (
            <p className="text-xs text-red-400 break-words">{error}</p>
          )}
        </div>

        {/* 분석 이력 */}
        <div className="flex-1 overflow-y-auto">
          <p className="text-xs text-gray-400 font-semibold mb-2 uppercase tracking-widest">
            최근 분석
          </p>
          {history.length === 0
            ? <p className="text-xs text-gray-600">아직 분석 이력이 없습니다.</p>
            : (
              <ul className="flex flex-col gap-2">
                {history.map((item) => (
                  <li
                    key={item.id}
                    onClick={() => handleHistoryClick(item)}
                    className="bg-gray-800 rounded-lg px-3 py-2 cursor-pointer
                               hover:bg-gray-700 transition-colors"
                  >
                    <p className="text-sm font-medium truncate">{item.name}</p>
                    <p className="text-xs text-gray-500 truncate">{item.url}</p>
                  </li>
                ))}
              </ul>
            )}
        </div>
      </aside>

      {/* ── 중앙 패널 (50%) ── 데이터 시각화 ─────────────────────── */}
      <main className="w-1/2 bg-gray-100 flex flex-col p-6 gap-6 overflow-y-auto">

        {loading ? (
          /* 로딩 UI */
          <div className="flex-1 flex flex-col items-center justify-center gap-4">
            <ClipLoader size={48} color="#3B82F6" />
            <p className="text-gray-500 font-medium">AI 에이전트가 분석 중입니다...</p>
            <p className="text-xs text-gray-400">Python 크롤링 → DB 저장 → Ollama 요약</p>
          </div>
        ) : !result ? (
          /* 초기 안내 화면 */
          <div className="flex-1 flex flex-col items-center justify-center gap-3 text-center">
            <span className="text-5xl">🔍</span>
            <p className="text-lg font-semibold text-gray-500">분석할 상품 URL을 입력하세요</p>
            <p className="text-sm text-gray-400">좌측에 쿠팡·루나랩 등 상품 URL을 붙여넣고<br/>분석 시작 버튼을 눌러주세요.</p>
          </div>
        ) : (
          <>
            {/* 상품명 & 가격 */}
            <div className="bg-white rounded-2xl shadow-sm px-6 py-5">
              <h2 className="text-2xl font-bold text-gray-800">{productName}</h2>
              <p className="text-xl text-blue-600 font-semibold mt-1">{productPrice}</p>
            </div>

            {/* 리뷰 수집 실패 배너 */}
            {result.reviewAnalysis?.reviewFailReason && (
              <div className="bg-yellow-50 border border-yellow-200 rounded-2xl px-5 py-4 flex gap-3 items-start">
                <span className="text-xl mt-0.5">⚠️</span>
                <div>
                  <p className="text-sm font-semibold text-yellow-800">리뷰 수집 불가</p>
                  <p className="text-xs text-yellow-700 mt-1">{result.reviewAnalysis.reviewFailReason}</p>
                </div>
              </div>
            )}

            {/* Doughnut 차트 3개 — 수집 성공 시에만 표시 */}
            {sentiment ? (
              <>
                <div className="grid grid-cols-3 gap-4">
                  {[
                    { label: '🚚 배송', key: 'delivery' },
                    { label: '⭐ 품질', key: 'quality'  },
                    { label: '💰 가격', key: 'price'    },
                  ].map(({ label, key }) => (
                    <div
                      key={key}
                      className="bg-white rounded-2xl shadow-sm p-4 flex flex-col items-center gap-2"
                    >
                      <p className="text-sm font-semibold text-gray-600">{label}</p>
                      {sentiment[key] ? (
                        <>
                          <Doughnut
                            data={makeDoughnutData(
                              sentiment[key].positive,
                              sentiment[key].negative,
                            )}
                            options={CHART_OPTIONS}
                          />
                          <p className="text-xs text-gray-400">
                            긍정 {sentiment[key].positive}% / 부정 {sentiment[key].negative}%
                          </p>
                        </>
                      ) : (
                        <div className="flex flex-col items-center justify-center gap-1 py-8 text-center">
                          <span className="text-2xl">❓</span>
                          <p className="text-xs text-gray-400">키워드 언급 없음</p>
                          <p className="text-xs text-gray-300">측정불가</p>
                        </div>
                      )}
                    </div>
                  ))}
                </div>

                {/* 수치 요약 카드 */}
                <div className="bg-white rounded-2xl shadow-sm px-6 py-4">
                  <p className="text-sm font-semibold text-gray-500 mb-3">
                    수치 요약
                    <span className="ml-2 text-xs text-gray-400 font-normal">
                      (리뷰 {result.reviewAnalysis?.reviewCount ?? 0}개 분석)
                    </span>
                  </p>
                  <div className="grid grid-cols-3 gap-4 text-center">
                    {[
                      { label: '배송 긍정', value: sentiment.delivery?.positive },
                      { label: '품질 긍정', value: sentiment.quality?.positive  },
                      { label: '가격 긍정', value: sentiment.price?.positive    },
                    ].map(({ label, value }) => (
                      <div key={label}>
                        {value != null
                          ? <p className="text-3xl font-bold text-blue-500">{value}%</p>
                          : <p className="text-2xl font-bold text-gray-300">-</p>
                        }
                        <p className="text-xs text-gray-400 mt-1">{label}</p>
                      </div>
                    ))}
                  </div>
                </div>
              </>
            ) : (
              /* 측정 불가 안내 카드 */
              <div className="bg-white rounded-2xl shadow-sm px-6 py-8 flex flex-col items-center gap-3 text-center">
                <span className="text-4xl">📊</span>
                <p className="text-base font-semibold text-gray-500">감성 분석 측정 불가</p>
                <p className="text-xs text-gray-400 leading-relaxed max-w-xs">
                  리뷰 데이터를 수집하지 못해 배송·품질·가격 수치를 측정할 수 없습니다.<br/>
                  AI 요약 보고서를 참고해 주세요.
                </p>
              </div>
            )}
          </>
        )}
      </main>

      {/* ── 우측 패널 (25%) ── AI 보고서 ──────────────────────────── */}
      <aside className="w-1/4 bg-white border-l border-gray-200
                        flex flex-col p-5 gap-4 overflow-y-auto">
        <div className="flex items-center gap-2 border-b border-gray-100 pb-4">
          <span className="text-xl">🤖</span>
          <h2 className="text-lg font-bold text-gray-800">AI 요약 보고서</h2>
        </div>

        <div className="bg-gray-50 rounded-2xl p-4 flex-1">
          {loading
            ? (
              <div className="flex items-center justify-center h-full">
                <ClipLoader size={24} color="#9CA3AF" />
              </div>
            )
            : (
              <p className="text-sm text-gray-700 leading-relaxed whitespace-pre-line">
                {summaryText}
              </p>
            )}
        </div>

        <div className="text-xs text-gray-400 text-right">
          Powered by llama3.2 · Ollama
        </div>
      </aside>

    </div>
  );
}
