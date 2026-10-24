// ============================================================
// TYPES
// ============================================================

export type Trend = 'UP' | 'FLAT' | 'DOWN';

export const trendLabel: Record<Trend, string> = {
  UP: 'Wzrost',
  DOWN: 'Spadek',
  FLAT: 'Stabilnie',
};

// Status and behavioral analysis have no backend endpoint yet, so they are still mocked (see dashboard-mock.ts)
export interface DashboardSummary {
  status: {
    isActive: boolean;
    message: string;
    lastActivityMinutesAgo: number;
  };
  behavioralAnalysis: {
    stabilityScore: number;
    metrics: { label: string; trend: Trend }[];
  };
}
