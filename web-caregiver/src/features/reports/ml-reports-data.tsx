import { formatDate } from '../../i18n/format';
import type { VoiceMetricKey, VoiceReport, VoiceReportSession, VoiceTaskCode } from '../../api/voice';

// ============================================================
// GET /api/v1/seniors/{senior_id}/voice/report, see ml/reports/caregiver_indicators.md
// ============================================================

export const OVERALL_KEY = 'OVERALL.index' satisfies VoiceMetricKey;
export type TaskMetricKey = Exclude<VoiceMetricKey, typeof OVERALL_KEY>;

export const VOICE_TASKS: VoiceTaskCode[] = ['SFT', 'PFT', 'CTD'];
// The indicator shown for each task
export const TASK_METRIC: Record<VoiceTaskCode, TaskMetricKey> = {
  SFT: 'SFT.correct_words',
  PFT: 'PFT.correct_words',
  CTD: 'CTD.info_units',
};
// The second indicator of the picture description, not in the mock before
export const SPEECH_SHARE_KEY = 'CTD.speech_share' satisfies TaskMetricKey;

export type ReportPeriod = '1m' | '3m' | '6m';
// Labels in reports:period.<value>
export const REPORT_PERIODS: ReportPeriod[] = ['1m', '3m', '6m'];
export const DEFAULT_REPORT_PERIOD: ReportPeriod = '3m';
const PERIOD_MONTHS: Record<ReportPeriod, number> = { '1m': 1, '3m': 3, '6m': 6 };

// First day of the period, counted back from today's date key
export const periodStartKey = (todayKey: string, period: ReportPeriod): string => {
  const [y, m, d] = todayKey.split('-').map(Number);
  return new Date(Date.UTC(y, m - 1 - PERIOD_MONTHS[period], d)).toISOString().slice(0, 10);
};

export const isPending = (session: VoiceReportSession) => session.status === 'QUEUED' || session.status === 'PROCESSING';

export const findSummary = (report: VoiceReport, key: VoiceMetricKey) => report.summary.find((s) => s.key === key);

// The valid values of an indicator in the listed sessions, oldest first, as shown
// (the speech share is 0–1 in the API and shown in %)
const metricValues = (sessions: VoiceReportSession[], key: TaskMetricKey) =>
  sessions.flatMap((s) =>
    s.tasks.flatMap((task) =>
      task.metrics
        .filter((m) => m.key === key)
        .map((m) => ({ value: key === SPEECH_SHARE_KEY ? Math.round(m.value * 100) : m.value, max: m.max }))
    )
  );

export interface ChartPoint {
  date: string;
  // null = no valid overall index for the session: a gap in the line, not a zero
  score: number | null;
  trend: number | null;
  // The senior's usual level (the personal norm); null while calibrating
  usual: number | null;
}

// The overall index with a least-squares trend line over the session index
export const toChartPoints = (sessions: VoiceReportSession[]): ChartPoint[] => {
  const ys = sessions.map((s) => (s.overall ? Math.round(s.overall.value) : null));
  const valid = ys.flatMap((y, x) => (y === null ? [] : [{ x, y }]));
  const n = valid.length;
  const meanX = valid.reduce((a, p) => a + p.x, 0) / (n || 1);
  const meanY = valid.reduce((a, p) => a + p.y, 0) / (n || 1);
  const sxx = valid.reduce((a, p) => a + (p.x - meanX) ** 2, 0);
  const slope = sxx ? valid.reduce((a, p) => a + (p.x - meanX) * (p.y - meanY), 0) / sxx : 0;
  return sessions.map((s, x) => ({
    date: s.completed_at,
    score: ys[x],
    trend: n ? Math.round((meanY + slope * (x - meanX)) * 10) / 10 : null,
    usual: s.overall?.usual != null ? Math.round(s.overall.usual) : null,
  }));
};

// Latest values against the first ones of the period
export const summarizeSessions = (sessions: VoiceReportSession[]) => {
  const points = toChartPoints(sessions);
  const scores = points.flatMap((p) => (p.score === null ? [] : [p.score]));
  return {
    points,
    last: sessions[sessions.length - 1],
    latestScore: scores[scores.length - 1] ?? null,
    scoreChange: scores.length ? scores[scores.length - 1] - scores[0] : 0,
    latestMetric: (key: TaskMetricKey) => metricValues(sessions, key).at(-1) ?? null,
    metricChange: (key: TaskMetricKey) => {
      const values = metricValues(sessions, key);
      return values.length ? values[values.length - 1].value - values[0].value : 0;
    },
  };
};

export const signed = (value: number) => (value > 0 ? `+${value}` : `${value}`);
export const trendArrow = (value: number) => (value > 0 ? '↑' : value < 0 ? '↓' : '→');

export const formatShortDate = (iso: string) => formatDate(new Date(iso), { day: 'numeric', month: 'short' });
