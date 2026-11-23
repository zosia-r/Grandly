import { formatDate } from '../../i18n/format';

// ============================================================
// MOCK – one entry per voice exercise session (voice.scores + the word counts of its recordings),
// until the backend exposes GET /api/v1/seniors/{senior_id}/voice/reports
// ============================================================

export type VoiceTaskCode = 'SFT' | 'PFT' | 'CTD';

export interface VoiceSessionReport {
  date: string;
  // The model's result for the session (voice.scores.probability), 0–1, lower = better
  probability: number;
  // Words spoken per task
  words: Record<VoiceTaskCode, number>;
}

export const VOICE_TASKS: VoiceTaskCode[] = ['SFT', 'PFT', 'CTD'];

export type ReportPeriod = '1m' | '3m' | '6m';
// Labels in reports:period.<value>
export const REPORT_PERIODS: ReportPeriod[] = ['1m', '3m', '6m'];
export const DEFAULT_REPORT_PERIOD: ReportPeriod = '3m';
const PERIOD_MONTHS: Record<ReportPeriod, number> = { '1m': 1, '3m': 3, '6m': 6 };

export const RISK_THRESHOLD = 50;

export const voiceSessions: VoiceSessionReport[] = [
  { date: '2026-06-01', probability: 0.22, words: { SFT: 18, PFT: 12, CTD: 96 } },
  { date: '2026-06-15', probability: 0.25, words: { SFT: 17, PFT: 11, CTD: 92 } },
  { date: '2026-06-29', probability: 0.24, words: { SFT: 17, PFT: 12, CTD: 94 } },
  { date: '2026-07-13', probability: 0.28, words: { SFT: 16, PFT: 11, CTD: 89 } },
  { date: '2026-07-27', probability: 0.31, words: { SFT: 15, PFT: 10, CTD: 86 } },
  { date: '2026-08-10', probability: 0.33, words: { SFT: 15, PFT: 10, CTD: 84 } },
  { date: '2026-08-24', probability: 0.32, words: { SFT: 15, PFT: 11, CTD: 87 } },
  { date: '2026-09-07', probability: 0.29, words: { SFT: 16, PFT: 11, CTD: 90 } },
  { date: '2026-09-21', probability: 0.30, words: { SFT: 17, PFT: 10, CTD: 93 } },
  { date: '2026-10-05', probability: 0.26, words: { SFT: 18, PFT: 11, CTD: 97 } },
  { date: '2026-10-19', probability: 0.25, words: { SFT: 18, PFT: 12, CTD: 99 } },
  { date: '2026-11-02', probability: 0.23, words: { SFT: 19, PFT: 11, CTD: 102 } },
  { date: '2026-11-16', probability: 0.21, words: { SFT: 20, PFT: 10, CTD: 105 } },
];

export const filterByPeriod = (sessions: VoiceSessionReport[], period: ReportPeriod) => {
  if (sessions.length === 0) return sessions;
  const from = new Date(sessions[sessions.length - 1].date);
  from.setMonth(from.getMonth() - PERIOD_MONTHS[period]);
  return sessions.filter((s) => new Date(s.date) >= from);
};

export interface ChartPoint {
  date: string;
  score: number;
  trend: number;
}

// The session score in % with a least-squares trend line over the session index
export const toChartPoints = (sessions: VoiceSessionReport[]): ChartPoint[] => {
  const ys = sessions.map((s) => Math.round(s.probability * 100));
  const n = ys.length;
  const meanX = (n - 1) / 2;
  const meanY = ys.reduce((a, b) => a + b, 0) / (n || 1);
  const sxx = ys.reduce((acc, _, x) => acc + (x - meanX) ** 2, 0);
  const slope = sxx ? ys.reduce((acc, y, x) => acc + (x - meanX) * (y - meanY), 0) / sxx : 0;
  return sessions.map((s, x) => ({
    date: s.date,
    score: ys[x],
    trend: Math.round((meanY + slope * (x - meanX)) * 10) / 10,
  }));
};

// Latest session against the first one of the period
export const summarizeSessions = (sessions: VoiceSessionReport[]) => {
  const points = toChartPoints(sessions);
  const first = sessions[0];
  const last = sessions[sessions.length - 1];
  const latestScore = points[points.length - 1]?.score ?? 0;
  return {
    points,
    last,
    latestScore,
    scoreChange: points.length ? latestScore - points[0].score : 0,
    wordChange: (task: VoiceTaskCode) => (last && first ? last.words[task] - first.words[task] : 0),
  };
};

export const signed = (value: number) => (value > 0 ? `+${value}` : `${value}`);
export const trendArrow = (value: number) => (value > 0 ? '↑' : value < 0 ? '↓' : '→');

export const formatShortDate = (iso: string) => formatDate(new Date(iso), { day: 'numeric', month: 'short' });
