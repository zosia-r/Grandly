// MOCK DATA for the dashboard. The status and behavioral analysis have no backend yet.
// Not used for the reminders list, which comes from the API.
import type { DashboardSummary } from './dashboard-data';

export const mockDashboardSummary: DashboardSummary = {
  status: {
    isActive: true,
    message: 'Senior jest aktywny. Poranne przywitanie odebrane o 08:30.',
    lastActivityMinutesAgo: 15,
  },
  behavioralAnalysis: {
    stabilityScore: 92,
    metrics: [
      { label: 'Czas reakcji UI', trend: 'UP' },
      { label: 'Szybkość pisania', trend: 'FLAT' },
      { label: 'Analiza głosu', trend: 'DOWN' },
    ],
  },
};

export const mockDashboardSummaryInactive: DashboardSummary = {
  ...mockDashboardSummary,
  status: {
    isActive: false,
    message: 'Senior nieaktywny. Brak ruchu w aplikacji od ponad 3 godzin.',
    lastActivityMinutesAgo: 185,
  },
};
