import React from 'react';
import { Check, ArrowUp, ArrowRight, ArrowDown, Stethoscope, Pill, Footprints, Plus } from 'lucide-react';
import { Card, SectionHeader, Pill as PillBadge, SoftPill, IconTile, PrimaryButton, AlertListRow } from '../../components/ui';
import { mockAlerts, alertIcon, formatAlertTime } from '../alerts/alerts-data.tsx';

// ============================================================
// MOCK DANYCH — GET /api/v1/seniors/{senior_id}/dashboard-summary
// ============================================================

type Trend = 'UP' | 'FLAT' | 'DOWN';

interface DashboardSummary {
  status: {
    isActive: boolean;
    message: string;
    lastActivityMinutesAgo: number;
  };
  vitals: {
    heartRate: number;
    bloodPressure: string;
    mood: string;
  };
  behavioralAnalysis: {
    stabilityScore: number;
    metrics: { label: string; status: string; trend: Trend }[];
  };
  upcomingReminders: {
    id: string;
    type: 'MEDICAL_VISIT' | 'MEDICATION' | 'ACTIVITY';
    title: string;
    scheduledFor: string;
    isToday: boolean;
  }[];
}

const mockDashboardSummary: DashboardSummary = {
  status: {
    isActive: true,
    message: 'Senior jest aktywny. Poranne przywitanie odebrane o 08:30.',
    lastActivityMinutesAgo: 15,
  },
  vitals: { heartRate: 72, bloodPressure: '118/76', mood: 'Dobry' },
  behavioralAnalysis: {
    stabilityScore: 92,
    metrics: [
      { label: 'Czas reakcji UI', status: 'W normie', trend: 'UP' },
      { label: 'Szybkość pisania', status: 'Bez zmian', trend: 'FLAT' },
      { label: 'Analiza głosu', status: 'Niski stres', trend: 'DOWN' },
    ],
  },
  upcomingReminders: [
    { id: 'a1b2c3d4', type: 'MEDICAL_VISIT', title: 'Wizyta u kardiologa', scheduledFor: '2026-09-02T14:00:00Z', isToday: true },
    { id: 'e5f6g7h8', type: 'MEDICATION', title: 'Leki wieczorne', scheduledFor: '2026-09-02T18:00:00Z', isToday: true },
    { id: 'i9j0k1l2', type: 'ACTIVITY', title: 'Spacer popołudniowy', scheduledFor: '2026-09-02T16:00:00Z', isToday: true },
  ],
};

const reminderIcon: Record<DashboardSummary['upcomingReminders'][number]['type'], React.ReactNode> = {
  MEDICAL_VISIT: <Stethoscope size={18} />,
  MEDICATION: <Pill size={18} />,
  ACTIVITY: <Footprints size={18} />,
};

const TrendIcon = ({ trend }: { trend: Trend }) => {
  if (trend === 'UP') return <ArrowUp size={14} className="text-emerald-500" />;
  if (trend === 'DOWN') return <ArrowDown size={14} className="text-emerald-500" />;
  return <ArrowRight size={14} className="text-gray-400" />;
};

const formatTime = (iso: string) =>
  new Date(iso).toLocaleTimeString('pl-PL', { hour: '2-digit', minute: '2-digit' });

export const Dashboard = () => {
  const data = mockDashboardSummary;
  const dateLabel = new Date().toLocaleDateString('pl-PL', {
    weekday: 'long',
    day: 'numeric',
    month: 'long',
    year: 'numeric',
  });

  const latestAlerts = mockAlerts.slice(0, 4);
  const unreadCount = mockAlerts.filter((a) => !a.isRead).length;

  return (
    <div className="max-w-7xl mx-auto flex flex-col gap-6">
      {/* HEADING */}
      <div>
        <h1 className="text-2xl font-bold text-gray-800">Dzień dobry, Opiekunie</h1>
        <p className="text-gray-500 mt-1">Przegląd stanu Jana Kowalskiego — {dateLabel}</p>
      </div>

      {/* MAIN GRID */}
      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        {/* LEFT COLUMN */}
        <div className="lg:col-span-2 flex flex-col gap-6">
          {/* ACTIVITY STATUS */}
          <Card>
            <SectionHeader
              title="STATUS AKTYWNOŚCI"
              badge={data.status.isActive && <SoftPill tone="green">Aktywny</SoftPill>}
            />

            <div className="flex items-start gap-4 mb-6">
              <IconTile tone="green">
                <Check size={20} />
              </IconTile>
              <div>
                <p className="font-semibold text-gray-800">{data.status.message}</p>
                <p className="text-sm text-gray-400 mt-1">
                  Ostatnia aktywność w aplikacji:{' '}
                  <strong className="text-gray-600">{data.status.lastActivityMinutesAgo} minut temu</strong>
                </p>
              </div>
            </div>
          </Card>

          {/* ALERTS SHORTCUT */}
          <Card>
            <SectionHeader
              title="POWIADOMIENIA I ALERTY"
              badge={<PillBadge tone="purple">{unreadCount} nowe</PillBadge>}
            />
            <div className="flex flex-col gap-1">
              {latestAlerts.map((alert) => (
                <AlertListRow
                  key={alert.id}
                  icon={alertIcon[alert.type]}
                  severity={alert.severity}
                  categoryLabel={alert.categoryLabel}
                  title={alert.title}
                  time={formatAlertTime(alert.timestamp)}
                  isRead={alert.isRead}
                />
              ))}
            </div>
          </Card>
        </div>

        {/* RIGHT COLUMN */}
        <div className="lg:col-span-1 flex flex-col gap-6">
          {/* BEHAVIORAL ANALYSIS AI */}
          <Card>
            <SectionHeader
              title="ANALIZA BEHAWIORALNA AI"
              badge={<span className="text-xs font-bold text-purple-600 bg-purple-50 px-2 py-1 rounded-md">AI</span>}
            />

            <div className="flex flex-col items-center mb-6">
              <div className="relative w-32 h-32">
                <svg viewBox="0 0 120 120" className="w-full h-full -rotate-90">
                  <circle cx="60" cy="60" r="52" fill="none" stroke="#F1F5F9" strokeWidth="10" />
                  <circle
                    cx="60"
                    cy="60"
                    r="52"
                    fill="none"
                    stroke="#10B981"
                    strokeWidth="10"
                    strokeLinecap="round"
                    strokeDasharray={2 * Math.PI * 52}
                    strokeDashoffset={2 * Math.PI * 52 * (1 - data.behavioralAnalysis.stabilityScore / 100)}
                  />
                </svg>
                <div className="absolute inset-0 flex flex-col items-center justify-center">
                  <span className="text-2xl font-bold text-gray-800">{data.behavioralAnalysis.stabilityScore}%</span>
                </div>
              </div>
              <p className="text-sm text-gray-500 mt-2 text-center">Wskaźnik stabilności</p>
            </div>

            <div className="flex flex-col gap-3">
              {data.behavioralAnalysis.metrics.map((metric) => (
                <div key={metric.label} className="flex items-center justify-between">
                  <span className="text-sm text-gray-500">{metric.label}</span>
                  <span className="flex items-center gap-1 text-sm font-semibold text-gray-700">
                    {metric.status}
                    <TrendIcon trend={metric.trend} />
                  </span>
                </div>
              ))}
            </div>
          </Card>

          {/* REMINDERS */}
          <Card>
            <SectionHeader
              title="NAJBLIŻSZE PRZYPOMNIENIA"
              badge={<PillBadge tone="purple">{data.upcomingReminders.length} wrz</PillBadge>}
            />

            <div className="flex flex-col gap-3 mb-4">
              {data.upcomingReminders.map((reminder) => (
                <div key={reminder.id} className="flex items-center gap-3 p-3 rounded-xl bg-gray-50">
                  <IconTile tone="purple">{reminderIcon[reminder.type]}</IconTile>
                  <div className="flex-1 min-w-0">
                    <p className="font-semibold text-sm text-gray-800 truncate">{reminder.title}</p>
                    <p className="text-xs text-gray-400">
                      {formatTime(reminder.scheduledFor)} — {reminder.isToday ? 'dziś' : 'wkrótce'}
                    </p>
                  </div>
                  {reminder.isToday && <PillBadge tone="red">DZIŚ</PillBadge>}
                </div>
              ))}
            </div>

            <PrimaryButton className="w-full py-3" icon={<Plus size={16} />}>
              DODAJ PRZYPOMNIENIE
            </PrimaryButton>
          </Card>
        </div>
      </div>
    </div>
  );
};
