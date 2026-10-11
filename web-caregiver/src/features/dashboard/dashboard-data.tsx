import React from 'react';
import { ArrowUp, ArrowRight, ArrowDown, Stethoscope, Pill, Footprints } from 'lucide-react';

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
  if (trend === 'UP') return <ArrowUp size={14} className="text-emerald-500" />;
  if (trend === 'DOWN') return <ArrowDown size={14} className="text-rose-500" />;
  return <ArrowRight size={14} className="text-gray-400" />;
};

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
  upcomingReminders: {
    id: string;
    type: 'MEDICAL_VISIT' | 'MEDICATION' | 'ACTIVITY';
    title: string;
    scheduledFor: string;
    isToday: boolean;
  }[];
}

// ============================================================
// MOCK DATA
// ============================================================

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
  upcomingReminders: [
    { id: 'a1b2c3d4', type: 'MEDICAL_VISIT', title: 'Wizyta u kardiologa', scheduledFor: '2026-09-02T14:00:00Z', isToday: true },
    { id: 'e5f6g7h8', type: 'MEDICATION', title: 'Leki wieczorne', scheduledFor: '2026-09-02T18:00:00Z', isToday: true },
    { id: 'i9j0k1l2', type: 'ACTIVITY', title: 'Spacer popołudniowy', scheduledFor: '2026-09-02T16:00:00Z', isToday: true },
  ],
};

export const mockDashboardSummaryInactive: DashboardSummary = {
  ...mockDashboardSummary,
  status: {
    isActive: false,
    message: 'Senior nieaktywny. Brak ruchu w aplikacji od ponad 3 godzin.',
    lastActivityMinutesAgo: 185,
  },
};

export const mockUpcomingRemindersEmpty: DashboardSummary['upcomingReminders'] = [];

export const reminderIcon: Record<DashboardSummary['upcomingReminders'][number]['type'], React.ReactNode> = {
  MEDICAL_VISIT: <Stethoscope size={18} />,
  MEDICATION: <Pill size={18} />,
  ACTIVITY: <Footprints size={18} />,
};

export const formatTime = (iso: string) =>
  new Date(iso).toLocaleTimeString('pl-PL', { hour: '2-digit', minute: '2-digit' });