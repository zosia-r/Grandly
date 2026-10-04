// ============================================================
// GET /api/v1/seniors/{senior_id}/ml-reports?period=6m
// API zwraca dla serii czasowych tylko punkty brzegowe (przykład
// w kontrakcie ma po 2 punkty) — poniżej dociągnięte punkty pośrednie
// (interpolacja), żeby wykresy wyglądały tak jak w rzeczywistym
// raporcie z wieloma próbkami. Punkty początkowy/końcowy odpowiadają
// dokładnie wartościom z API.
// ============================================================

export type SummaryStatus = 'OK' | 'MONITOR' | 'WARNING';

export interface MlReportsSummary {
  nlpScore: { value: number; max: number; trend: number; status: SummaryStatus };
  behavioralDeviation: { value: number; unit: string; trend: number; status: SummaryStatus };
  modelConfidence: { value: number; unit: string; version: string };
  weeklyAnomalies: { value: number; total: number; trend: 'UP' | 'DOWN' | 'FLAT' };
}

export interface NlpDataPoint {
  date: string;
  nounPronounRatio: number;
  vocabularyRichness: number;
  pauseFrequency: number;
}

export interface TelemetryPoint {
  date: string;
  value: number;
  isAnomaly: boolean;
}

export const mlReportsSummary: MlReportsSummary = {
  nlpScore: { value: 38, max: 100, trend: -12, status: 'WARNING' },
  behavioralDeviation: { value: 34, unit: '%', trend: 8.3, status: 'MONITOR' },
  modelConfidence: { value: 94.2, unit: '%', version: 'v3.2.1' },
  weeklyAnomalies: { value: 6, total: 14, trend: 'UP' },
};

export const nlpAlertMessage =
  'Analiza ML: Wszystkie 3 wskaźniki NLP wykazują istotny spadek w ciągu 6 mies. Stosunek rz./zaim. obniżył się o 17.4%. Bogactwo słownikowe -12.7%. Pauzy akustyczne wzrosły do 5.9/min (+90%). Zalecane pogłębione testy neuropsychologiczne.';

export const telemetryAlertMessage =
  'Anomalie wykryte: Od tygodnia 20 lip czas reakcji przekroczył próg 450 ms (↑ 20.2%). Prędkość pisania spada liniowo — poniżej progu od 3 sie. Korelacja z wynikami NLP: r = 0.87.';

// Zakres: 2026-04-01 (82/65/85, zgodnie z API) → 2026-09-02 (32/28/15, zgodnie z API)
export const nlpTrendData: NlpDataPoint[] = [
  { date: '2026-04-01', nounPronounRatio: 82, vocabularyRichness: 65, pauseFrequency: 85 },
  { date: '2026-04-16', nounPronounRatio: 80, vocabularyRichness: 63, pauseFrequency: 82 },
  { date: '2026-05-01', nounPronounRatio: 76, vocabularyRichness: 60, pauseFrequency: 76 },
  { date: '2026-05-16', nounPronounRatio: 72, vocabularyRichness: 57, pauseFrequency: 70 },
  { date: '2026-06-01', nounPronounRatio: 67, vocabularyRichness: 54, pauseFrequency: 64 },
  { date: '2026-06-16', nounPronounRatio: 62, vocabularyRichness: 50, pauseFrequency: 57 },
  { date: '2026-07-01', nounPronounRatio: 56, vocabularyRichness: 46, pauseFrequency: 49 },
  { date: '2026-07-16', nounPronounRatio: 50, vocabularyRichness: 41, pauseFrequency: 40 },
  { date: '2026-08-01', nounPronounRatio: 44, vocabularyRichness: 37, pauseFrequency: 32 },
  { date: '2026-08-16', nounPronounRatio: 39, vocabularyRichness: 33, pauseFrequency: 24 },
  { date: '2026-09-02', nounPronounRatio: 32, vocabularyRichness: 28, pauseFrequency: 15 },
];

// Etykiety osi X pokazane na wykresie (reszta punktów rysuje tylko linię/kropkę)
export const nlpAxisTickDates = ['2026-04-01', '2026-05-01', '2026-06-01', '2026-07-01', '2026-08-01', '2026-09-02'];

export const nlpThreshold = 50;

export const reactionTimeThreshold = 450;
// Zakres: 2026-06-08 (415, false) → 2026-09-02 (520, true), zgodnie z API
export const reactionTimeData: TelemetryPoint[] = [
  { date: '2026-06-08', value: 415, isAnomaly: false },
  { date: '2026-06-15', value: 400, isAnomaly: false },
  { date: '2026-06-22', value: 392, isAnomaly: false },
  { date: '2026-06-29', value: 405, isAnomaly: false },
  { date: '2026-07-06', value: 398, isAnomaly: false },
  { date: '2026-07-13', value: 412, isAnomaly: false },
  { date: '2026-07-20', value: 462, isAnomaly: true },
  { date: '2026-07-27', value: 471, isAnomaly: true },
  { date: '2026-08-03', value: 484, isAnomaly: true },
  { date: '2026-08-10', value: 497, isAnomaly: true },
  { date: '2026-08-17', value: 506, isAnomaly: true },
  { date: '2026-09-02', value: 520, isAnomaly: true },
];

export const typingSpeedThreshold = 170;
// Zakres: 2026-06-08 (185, false) → 2026-09-02 (160, true), zgodnie z API
export const typingSpeedData: TelemetryPoint[] = [
  { date: '2026-06-08', value: 185, isAnomaly: false },
  { date: '2026-06-15', value: 182, isAnomaly: false },
  { date: '2026-06-22', value: 179, isAnomaly: false },
  { date: '2026-06-29', value: 181, isAnomaly: false },
  { date: '2026-07-06', value: 175, isAnomaly: false },
  { date: '2026-07-13', value: 178, isAnomaly: false },
  { date: '2026-07-20', value: 172, isAnomaly: false },
  { date: '2026-07-27', value: 171, isAnomaly: false },
  { date: '2026-08-03', value: 168, isAnomaly: true },
  { date: '2026-08-10', value: 163, isAnomaly: true },
  { date: '2026-08-17', value: 158, isAnomaly: true },
  { date: '2026-09-02', value: 160, isAnomaly: true },
];

// Panel "Wskaźnik Stabilności" — pochodna behavioralDeviation, z progami interwencji
export const stabilityDetails = {
  score: mlReportsSummary.behavioralDeviation.value,
  consultationThreshold: 50,
  modelConfidence: mlReportsSummary.modelConfidence.value,
  trend30d: mlReportsSummary.behavioralDeviation.trend,
  lastAnalysis: '2026-09-02T11:23:00Z',
};

export const formatShortDate = (iso: string) => {
  const d = new Date(iso);
  const months = ['sty', 'lut', 'mar', 'kwi', 'maj', 'cze', 'lip', 'sie', 'wrz', 'paź', 'lis', 'gru'];
  return `${d.getUTCDate()} ${months[d.getUTCMonth()]}`;
};
