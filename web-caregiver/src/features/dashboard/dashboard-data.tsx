import { ArrowUp, ArrowRight, ArrowDown } from 'lucide-react';
import { timeInZone } from '../seniors/senior-time';

// ============================================================
// TYPES
// ============================================================

export type Trend = 'UP' | 'FLAT' | 'DOWN';

export const trendLabel: Record<Trend, string> = {
  UP: 'Wzrost',
  DOWN: 'Spadek',
  FLAT: 'Stabilnie',
};

export const TrendIcon = ({ trend }: { trend: Trend }) => {
  if (trend === 'UP') return <ArrowUp size={14} className="text-purple-900" />;
  if (trend === 'DOWN') return <ArrowDown size={14} className="text-rose-500" />;
  return <ArrowRight size={14} className="text-gray-400" />;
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

// ============================================================
// HELPERS
// ============================================================

export const formatTime = (iso: string, timeZone: string) => timeInZone(iso, timeZone);
