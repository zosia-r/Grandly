import React from 'react';
import { AlertTriangle, Clock, Pill, MapPin, BatteryLow, Smartphone, Activity, Footprints, CheckCircle2 } from 'lucide-react';
import { type Severity } from '../../components/ui';

// ============================================================
// GET /api/v1/seniors/{senior_id}/alerts
// ============================================================

export type AlertType =
  | 'SOS'
  | 'INACTIVITY'
  | 'MEDICATION'
  | 'LOCATION'
  | 'DEVICE_BATTERY'
  | 'APP_USAGE'
  | 'VITALS'
  | 'ACTIVITY'
  | 'ROUTINE';

export type SeverityFilter = 'ALL' | Severity;
export type DateFilter = 'ALL' | 'TODAY' | 'YESTERDAY';

export interface AlertItem {
  id: string;
  type: AlertType;
  severity: Severity;
  categoryLabel: string;
  title: string;
  timestamp: string; // ISO 8601
  isRead: boolean;
}

export const alertIcon: Record<AlertType, React.ReactNode> = {
  SOS: <AlertTriangle size={16} />,
  INACTIVITY: <Clock size={16} />,
  MEDICATION: <Pill size={16} />,
  LOCATION: <MapPin size={16} />,
  DEVICE_BATTERY: <BatteryLow size={16} />,
  APP_USAGE: <Smartphone size={16} />,
  VITALS: <Activity size={16} />,
  ACTIVITY: <Footprints size={16} />,
  ROUTINE: <CheckCircle2 size={16} />,
};

export const severityOptions: { value: SeverityFilter; label: string }[] = [
  { value: 'ALL', label: 'Wszystkie priorytety' },
  { value: 'CRITICAL', label: 'Pilne' },
  { value: 'WARNING', label: 'Ostrzeżenia' },
  { value: 'INFO', label: 'Informacyjne' },
  { value: 'SUCCESS', label: 'Pozytywne' },
];

export const dateOptions: { value: DateFilter; label: string }[] = [
  { value: 'ALL', label: 'Wszystkie daty' },
  { value: 'TODAY', label: 'Dziś' },
  { value: 'YESTERDAY', label: 'Wczoraj' },
];

// Data odniesienia dla grupowania "DZIŚ" / "WCZORAJ" w mocku
export const MOCK_TODAY = '2026-09-18';

// Mock — GET /api/v1/seniors/{senior_id}/alerts (pagination.totalItems: 13, unreadCount: 2)
export const mockAlerts: AlertItem[] = [
  // DZIŚ — 18.09.2026 (7 zdarzeń)
  { id: 'alert-1', type: 'SOS', severity: 'CRITICAL', categoryLabel: 'PILNE — SOS', title: 'Naciśnięto przycisk SOS. Lokalizacja GPS wysłana do centrum alarmowego.', timestamp: '2026-09-18T09:12:00Z', isRead: false },
  { id: 'alert-2', type: 'INACTIVITY', severity: 'WARNING', categoryLabel: 'ALERT — RUTYNA', title: 'Rutyna poranna nieoznaczona jako wykonana przez ponad 30 minut.', timestamp: '2026-09-18T09:30:00Z', isRead: false },
  { id: 'alert-3', type: 'ACTIVITY', severity: 'SUCCESS', categoryLabel: 'AKTYWNOŚĆ — KROKI', title: 'Osiągnięto dzienny cel kroków: 2 000 kroków. Dobra robota!', timestamp: '2026-09-18T09:05:00Z', isRead: true },
  { id: 'alert-4', type: 'MEDICATION', severity: 'INFO', categoryLabel: 'INFORMACJA — LEKI', title: 'Leki zażyte: Dawka poranna (Lisinopril 10 mg, Metoprolol 25 mg).', timestamp: '2026-09-18T08:32:00Z', isRead: true },
  { id: 'alert-5', type: 'LOCATION', severity: 'SUCCESS', categoryLabel: 'BEZPIECZEŃSTWO — LOKALIZACJA', title: 'Bezpieczny powrót do domu potwierdzony przez GPS o godz. 10:15.', timestamp: '2026-09-18T10:15:00Z', isRead: true },
  { id: 'alert-6', type: 'DEVICE_BATTERY', severity: 'WARNING', categoryLabel: 'URZĄDZENIE — BATERIA', title: 'Niski poziom baterii opaski monitorującej (18%). Prosimy o naładowanie.', timestamp: '2026-09-18T10:45:00Z', isRead: true },
  { id: 'alert-7', type: 'APP_USAGE', severity: 'INFO', categoryLabel: 'AKTYWNOŚĆ — APLIKACJA', title: 'Senior korzystał aktywnie z aplikacji przez 12 minut. Brak anomalii.', timestamp: '2026-09-18T11:00:00Z', isRead: true },

  // WCZORAJ — 17.09.2026 (4 zdarzenia)
  { id: 'alert-8', type: 'MEDICATION', severity: 'INFO', categoryLabel: 'INFORMACJA — LEKI', title: 'Dawka wieczorna zażyta (Amlodipina 5 mg). Potwierdzenie z aplikacji.', timestamp: '2026-09-17T18:05:00Z', isRead: true },
  { id: 'alert-9', type: 'ROUTINE', severity: 'SUCCESS', categoryLabel: 'RUTYNA — WIECZORNA', title: 'Rutyna wieczorna oznaczona jako wykonana. Wszystkie kroki ukończone.', timestamp: '2026-09-17T21:30:00Z', isRead: true },
  { id: 'alert-10', type: 'VITALS', severity: 'WARNING', categoryLabel: 'ALERT — CIŚNIENIE', title: 'Ciśnienie krwi powyżej normy: 138/88 mmHg. Monitoruj stan seniora.', timestamp: '2026-09-17T19:15:00Z', isRead: true },
  { id: 'alert-11', type: 'ACTIVITY', severity: 'SUCCESS', categoryLabel: 'AKTYWNOŚĆ — SPACER', title: 'Spacer popołudniowy ukończony: 1.4 km, czas 25 min. Stan: dobry.', timestamp: '2026-09-17T16:22:00Z', isRead: true },

  // 16.09.2026 (2 zdarzenia)
  { id: 'alert-12', type: 'MEDICATION', severity: 'INFO', categoryLabel: 'INFORMACJA — LEKI', title: 'Leki zażyte: Dawka poranna (Lisinopril 10 mg, Metoprolol 25 mg).', timestamp: '2026-09-16T08:15:00Z', isRead: true },
  { id: 'alert-13', type: 'ACTIVITY', severity: 'SUCCESS', categoryLabel: 'AKTYWNOŚĆ — SPACER', title: 'Spacer poranny ukończony: 1.2 km, czas 20 min.', timestamp: '2026-09-16T07:40:00Z', isRead: true },
];

export const formatAlertTime = (iso: string) => iso.slice(11, 16);

export const formatGroupLabel = (dateIso: string, referenceDateIso: string) => {
  const diffDays = Math.round(
    (new Date(referenceDateIso).getTime() - new Date(dateIso).getTime()) / 86400000
  );
  if (diffDays === 0) return 'DZIŚ';
  if (diffDays === 1) return 'WCZORAJ';
  return new Date(dateIso)
    .toLocaleDateString('pl-PL', { day: 'numeric', month: 'long' })
    .toUpperCase();
};

export const filterAlerts = (
  alerts: AlertItem[],
  severityFilter: SeverityFilter,
  dateFilter: DateFilter,
  referenceDate: string
) => {
  return alerts.filter((a) => {
    if (severityFilter !== 'ALL' && a.severity !== severityFilter) return false;
    if (dateFilter !== 'ALL') {
      const label = formatGroupLabel(a.timestamp.slice(0, 10), referenceDate);
      if (dateFilter === 'TODAY' && label !== 'DZIŚ') return false;
      if (dateFilter === 'YESTERDAY' && label !== 'WCZORAJ') return false;
    }
    return true;
  });
};

export const groupAlertsByDate = (filteredAlerts: AlertItem[], referenceDate: string) => {
  const map = new Map<string, AlertItem[]>();
  for (const alert of filteredAlerts) {
    const label = formatGroupLabel(alert.timestamp.slice(0, 10), referenceDate);
    if (!map.has(label)) map.set(label, []);
    map.get(label)!.push(alert);
  }
  return Array.from(map.entries());
};
