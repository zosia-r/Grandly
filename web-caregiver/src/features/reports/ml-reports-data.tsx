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

export type ReportPeriod = 'all' | '1m' | '3m' | '6m';
// Labels in reports:period.<value>
export const REPORT_PERIODS: ReportPeriod[] = ['all', '1m', '3m', '6m'];
export const DEFAULT_REPORT_PERIOD: ReportPeriod = 'all';
const PERIOD_MONTHS: Record<Exclude<ReportPeriod, 'all'>, number> = { '1m': 1, '3m': 3, '6m': 6 };

// First day of the period, counted back from today's date key
export const periodStartKey = (todayKey: string, period: ReportPeriod): string => {
  if (period === 'all') return '';
  const [y, m, d] = todayKey.split('-').map(Number);
  return new Date(Date.UTC(y, m - 1 - PERIOD_MONTHS[period], d)).toISOString().slice(0, 10);
};

export const isPending = (session: VoiceReportSession) => session.status === 'QUEUED' || session.status === 'PROCESSING';

export const findSummary = (report: VoiceReport, key: VoiceMetricKey) => report.summary.find((s) => s.key === key);

const toShown = (key: VoiceMetricKey, value: number) =>
  Math.round(key === SPEECH_SHARE_KEY ? value * 100 : value);

export interface ShownMetric {
  value: number;
  max: number | null;
  high: number | null;
}

const latestOf = (sessions: VoiceReportSession[], key: TaskMetricKey): ShownMetric | null => {
  for (let i = sessions.length - 1; i >= 0; i--) {
    for (const task of sessions[i].tasks) {
      const m = task.metrics.find((x) => x.key === key);
      if (m) return { value: toShown(key, m.value), max: m.max, high: m.high === null ? null : toShown(key, m.high) };
    }
  }
  return null;
};

export interface ChartPoint {
  date: string;
  // null = no valid overall index for the session: a gap in the line, not a zero
  score: number | null;
  // The senior's usual level (the personal norm); null while calibrating
  usual: number | null;
  band: [number, number] | null;
}

export const toChartPoints = (sessions: VoiceReportSession[]): ChartPoint[] =>
  sessions.map((s) => {
    const o = s.overall;
    return {
      date: s.completed_at,
      score: o ? Math.round(o.value) : null,
      usual: o?.usual != null ? Math.round(o.usual) : null,
      band: o?.low != null && o?.high != null ? [Math.round(o.low), Math.round(o.high)] : null,
    };
  });

export const summarizeReport = (report: VoiceReport | null) => {
  const sessions = report?.sessions ?? [];
  const scored = sessions.filter((s) => s.overall);
  const latestOverall = scored.at(-1)?.overall ?? null;
  return {
    sessions,
    points: toChartPoints(sessions),
    last: sessions.at(-1),
    latestScore: latestOverall ? Math.round(latestOverall.value) : null,
    usualScore: latestOverall?.usual != null ? Math.round(latestOverall.usual) : null,
    latestOverall: latestOverall
      ? { value: Math.round(latestOverall.value), high: latestOverall.high === null ? null : Math.round(latestOverall.high) }
      : null,
    latestMetric: (key: TaskMetricKey) => latestOf(sessions, key),
    summaryOf: (key: VoiceMetricKey) => (report ? findSummary(report, key) : undefined),
  };
};

export const consentProblem = (report: VoiceReport | null) =>
  report && report.consent !== 'ACTIVE' ? report.consent : null;

export const formatShortDate = (iso: string) => formatDate(new Date(iso), { day: 'numeric', month: 'short' });
