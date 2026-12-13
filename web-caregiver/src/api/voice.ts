import { apiFetch } from "./client";

// Caregiver's report of the voice exercises, see ml/reports/caregiver_indicators.md

export type VoiceTaskCode = "SFT" | "PFT" | "CTD";
export type VoiceConsentState = "NONE" | "ACTIVE" | "EXPIRED" | "WITHDRAWN";
export type VoiceSessionStatus = "QUEUED" | "PROCESSING" | "DONE" | "FAILED";
// CALIBRATING: still learning the senior's usual level, nothing is judged
export type NormState = "CALIBRATING" | "USUAL" | "LOWER";

export type VoiceMetricKey = "OVERALL.index" | "SFT.correct_words" | "PFT.correct_words" | "CTD.info_units" | "CTD.speech_share";

// One indicator in one session, in what the caregiver sees for that variant (higher = better)
export interface VoiceMetricValue {
  key: VoiceMetricKey;
  value: number;
  // 100 for the overall index, the picture's information units, 1 for the speech share; null for the words
  max: number | null;
  state: NormState;
  // The senior's usual level and its band; null while calibrating
  usual: number | null;
  low: number | null;
  high: number | null;
}

export interface VoiceReportTask {
  task: VoiceTaskCode;
  variant_code: string; // e.g. PFT_L
  // null while processing; BAD recordings have no metrics
  quality_status: "OK" | "BAD" | null;
  metrics: VoiceMetricValue[];
}

export interface VoiceReportSession {
  id: string;
  status: VoiceSessionStatus;
  completed_at: string; // ISO date-time, UTC
  // The main indicator; null without the model's result for the session
  overall: VoiceMetricValue | null;
  tasks: VoiceReportTask[];
}

export interface VoiceMetricSummary {
  key: VoiceMetricKey;
  task: VoiceTaskCode | null;
  // From the senior's newest valid value
  state: NormState;
  sessions_to_calibrate: number;
}

export interface VoiceReport {
  consent: VoiceConsentState;
  // The main indicator first, then the tasks' ones
  summary: VoiceMetricSummary[];
  // Oldest first
  sessions: VoiceReportSession[];
}

// Sessions completed on days from `from` on ('YYYY-MM-DD' in the senior's zone); the norm uses the whole history
export const getSeniorVoiceReport = (seniorId: string, from: string): Promise<VoiceReport> => {
  const query = from ? `?${new URLSearchParams({ from })}` : '';
  return apiFetch<VoiceReport>(`/api/v1/seniors/${encodeURIComponent(seniorId)}/voice/report${query}`);
};
