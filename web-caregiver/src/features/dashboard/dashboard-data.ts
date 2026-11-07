// ============================================================
// TYPES
// ============================================================

export type Trend = 'UP' | 'FLAT' | 'DOWN';

export const trendLabel: Record<Trend, string> = {
  UP: 'Wzrost',
  DOWN: 'Spadek',
  FLAT: 'Stabilnie',
};

// Behavioral analysis has no backend endpoint yet, so it is still mocked (see dashboard-mock.ts)
export interface DashboardSummary {
  behavioralAnalysis: {
    stabilityScore: number;
    metrics: { label: string; trend: Trend }[];
  };
}
