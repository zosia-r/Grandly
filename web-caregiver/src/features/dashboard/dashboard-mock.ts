// MOCK DATA for the dashboard. The behavioral analysis has no backend yet.
// Not used for the reminders list, which comes from the API.
import type { DashboardSummary } from './dashboard-data';

export const mockDashboardSummary: DashboardSummary = {
  behavioralAnalysis: {
    stabilityScore: 92,
    metrics: [
      { label: 'Czas reakcji UI', trend: 'UP' },
      { label: 'Szybkość pisania', trend: 'FLAT' },
      { label: 'Analiza głosu', trend: 'DOWN' },
    ],
  },
};
