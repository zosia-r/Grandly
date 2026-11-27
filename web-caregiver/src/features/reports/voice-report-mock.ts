import type { NormState, VoiceMetricKey, VoiceMetricValue, VoiceReport, VoiceReportSession, VoiceTaskCode } from "../../api/voice";

// ============================================================
// MOCK – a weekly voice exercise, in the shape of GET /seniors/{id}/voice/report.
// VITE_VOICE_REPORT_MOCK picks the scenario (true = usual); anything else uses the backend.
// The norm is a simplified copy of backend/app/services/voice_norm.py
// ============================================================

const SCENARIOS = {
  // Half a year, everything as usual
  usual: { sessions: 26, drop: 0, pending: false },
  // 3 sessions: the usual level is still being learned
  calibrating: { sessions: 3, drop: 0, pending: false },
  // Half a year, the last weeks lower than usual
  lower: { sessions: 26, drop: 0.25, pending: false },
  // Half a year, the newest session still being processed
  processing: { sessions: 26, drop: 0, pending: true },
  // No sessions yet
  empty: { sessions: 0, drop: 0, pending: false },
} as const;
type Scenario = keyof typeof SCENARIOS;

const env = import.meta.env.VITE_VOICE_REPORT_MOCK as string | undefined;
const scenario: Scenario | null = env === "true" ? "usual" : env && env in SCENARIOS ? (env as Scenario) : null;
export const USE_VOICE_REPORT_MOCK = scenario !== null;

const CALIBRATION_SESSIONS = 5;
const WINDOW = 15;
const EWMA_ALPHA = 0.4;
const LOWER_SPREADS = 1.5;
const LOWER_STREAK = 3;
// Sessions at the end that get the drop of the `lower` scenario
const DROPPED_SESSIONS = 6;

// Five variants of every task, used in turns; yield / information units make the variants comparable
const SFT = [["SFT_ANIMALS", 1], ["SFT_CLOTHES", 0.9], ["SFT_FRUIT", 0.95], ["SFT_CITIES", 0.86], ["SFT_TOOLS", 0.8]] as const;
const PFT = [["PFT_K", 1], ["PFT_L", 0.87], ["PFT_M", 0.9], ["PFT_P", 0.95], ["PFT_Z", 0.75]] as const;
const CTD = [["CTD_COOKIE_THEFT", 22], ["CTD_BROKEN_WINDOW", 14], ["CTD_PICNIC", 21], ["CTD_KITCHEN", 18], ["CTD_CAT_RESCUE", 12]] as const;

// Repeatable noise in [-1, 1]
const noise = (i: number, seed: number) => Math.sin(i * 12.9898 + seed * 78.233) * 0.5 + Math.sin(i * 4.1 + seed) * 0.5;

const median = (xs: number[]) => {
  const s = [...xs].sort((a, b) => a - b);
  const mid = Math.floor(s.length / 2);
  return s.length % 2 ? s[mid] : (s[mid - 1] + s[mid]) / 2;
};

const round = (x: number) => Math.round(x * 10000) / 10000;

// One indicator over all sessions: `raw` as the caregiver sees it, `scale` of the session's variant to the norm scale
const series = (key: VoiceMetricKey, raw: number[], scale: (i: number) => number, max: (i: number) => number | null) => {
  const normalized = raw.map((value, i) => value / scale(i));
  let ewma = 0;
  let streak = 0;
  return normalized.map((value, i): VoiceMetricValue => {
    const shown = (x: number) => {
      const m = max(i);
      return round(Math.min(Math.max(0, x * scale(i)), m ?? Infinity));
    };
    ewma = i === 0 ? value : EWMA_ALPHA * value + (1 - EWMA_ALPHA) * ewma;
    if (i < CALIBRATION_SESSIONS) {
      return { key, value: shown(value), max: max(i), state: "CALIBRATING", usual: null, low: null, high: null };
    }
    const history = normalized.slice(Math.max(0, i - WINDOW), i);
    const center = median(history);
    const spread = Math.max(1.4826 * median(history.map((v) => Math.abs(v - center))), 0.1 * center);
    const low = center - LOWER_SPREADS * spread;
    streak = ewma < low ? streak + 1 : 0;
    return {
      key,
      value: shown(value),
      max: max(i),
      state: streak >= LOWER_STREAK ? "LOWER" : "USUAL",
      usual: shown(center),
      low: shown(low),
      high: shown(center + LOWER_SPREADS * spread),
    };
  });
};

const buildReport = ({ sessions: count, drop, pending }: (typeof SCENARIOS)[Scenario]): VoiceReport => {
  const range = Array.from({ length: count }, (_, i) => i);
  const variant = <T>(list: readonly T[], i: number) => list[i % list.length];
  // 1 before the drop, then down to 1 - drop
  const level = (i: number) => (i >= count - DROPPED_SESSIONS ? 1 - drop : 1);

  const overall = series("OVERALL.index", range.map((i) => (72 + i * 0.25 + noise(i, 1) * 4) * level(i)), () => 1, () => 100);
  const sftYield = (i: number) => variant(SFT, i)[1];
  const pftYield = (i: number) => variant(PFT, i)[1];
  const units = (i: number) => variant(CTD, i)[1];
  const sft = series("SFT.correct_words", range.map((i) => Math.round((18 + noise(i, 2) * 1.5) * sftYield(i) * level(i))), sftYield, () => null);
  const pft = series("PFT.correct_words", range.map((i) => Math.round((12 + noise(i, 3)) * pftYield(i) * level(i))), pftYield, () => null);
  const ctdUnits = series("CTD.info_units", range.map((i) => Math.round((0.68 + noise(i, 4) * 0.06) * units(i) * level(i))), units, units);
  const ctdSpeech = series("CTD.speech_share", range.map((i) => (0.74 + noise(i, 5) * 0.04) * level(i)), () => 1, () => 1);

  // Weekly, the newest three days ago
  const now = Date.now();
  const sessions = range.map((i): VoiceReportSession => {
    // The processed results are not there yet for the pending session
    const waiting = pending && i === count - 1;
    const task = (code: VoiceTaskCode, variantCode: string, metrics: VoiceMetricValue[]) => ({
      task: code,
      variant_code: variantCode,
      quality_status: waiting ? null : ("OK" as const),
      metrics: waiting ? [] : metrics,
    });
    return {
      id: `mock-${i}`,
      status: waiting ? "PROCESSING" : "DONE",
      completed_at: new Date(now - ((count - 1 - i) * 7 + 3) * 86_400_000).toISOString(),
      overall: waiting ? null : overall[i],
      tasks: [
        task("SFT", variant(SFT, i)[0], [sft[i]]),
        task("PFT", variant(PFT, i)[0], [pft[i]]),
        task("CTD", variant(CTD, i)[0], [ctdUnits[i], ctdSpeech[i]]),
      ],
    };
  });

  const keys: VoiceMetricKey[] = ["OVERALL.index", "SFT.correct_words", "PFT.correct_words", "CTD.info_units", "CTD.speech_share"];
  const valid = pending ? Math.max(0, count - 1) : count;
  const summary = [overall, sft, pft, ctdUnits, ctdSpeech].map((values, k) => ({
    key: keys[k],
    task: keys[k] === "OVERALL.index" ? null : (keys[k].split(".")[0] as VoiceTaskCode),
    state: (values[valid - 1]?.state ?? "CALIBRATING") as NormState,
    sessions_to_calibrate: Math.max(0, CALIBRATION_SESSIONS - valid),
  }));

  return { consent: "ACTIVE", summary, sessions };
};

// Sessions completed from the `from` day on, like the backend's filter
export const getMockVoiceReport = async (from: string): Promise<VoiceReport> => {
  const report = buildReport(SCENARIOS[scenario ?? "usual"]);
  return { ...report, sessions: report.sessions.filter((s) => s.completed_at.slice(0, 10) >= from) };
};
