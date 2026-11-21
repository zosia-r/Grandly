// ============================================================
// TYPES
// ============================================================

export type Trend = 'UP' | 'FLAT' | 'DOWN';

// Labels in dashboard:trend.<value>
// Behavioral analysis has no backend endpoint yet, so it is still mocked (see dashboard-mock.ts)
export interface DashboardSummary {
  behavioralAnalysis: {
    stabilityScore: number;
    metrics: { label: string; trend: Trend }[];
  };
}
