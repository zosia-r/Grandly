import React from 'react';
import type { Option } from '../../components/ui';
import type { Tone } from '../../components/tone';
import { AlertTriangle, Clock, Pill, MapPin, BatteryLow, Smartphone, Activity, Footprints, CheckCircle2 } from 'lucide-react';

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

export type Severity = 'CRITICAL' | 'WARNING';

export const alertAccentTone = (severity: Severity): Tone => (severity === 'CRITICAL' ? 'red' : 'purple');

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

// ============================================================
// Web Push payload, forwarded by public/sw.js as NEW_NOTIFICATION
// ============================================================

export interface PushPayload {
  title: string;
  body: string;
  url?: string;
  id?: string;
  seniorId?: string;
  type?: AlertType;
  severity?: Severity;
  categoryLabel?: string;
  timestamp?: string; // ISO 8601
}

export interface NewNotificationMessage {
  type: 'NEW_NOTIFICATION';
  payload: PushPayload;
}

export const alertFromPush = (payload: PushPayload): AlertItem => ({
  id: payload.id ?? crypto.randomUUID(),
  type: payload.type ?? 'ROUTINE',
  severity: payload.severity ?? 'WARNING',
  categoryLabel: payload.categoryLabel ?? payload.title,
  title: payload.body,
  timestamp: payload.timestamp ?? new Date().toISOString(),
  isRead: false,
});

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

export const severityOptions: Option<SeverityFilter>[] = [
  { value: 'ALL', label: 'Wszystkie priorytety' },
  { value: 'CRITICAL', label: 'Pilne' },
  { value: 'WARNING', label: 'Ostrzeżenia' },
];

export const dateOptions: Option<DateFilter>[] = [
  { value: 'ALL', label: 'Wszystkie daty' },
  { value: 'TODAY', label: 'Dziś' },
  { value: 'YESTERDAY', label: 'Wczoraj' },
];

export const formatAlertTime = (iso: string) => iso.slice(11, 16);

const DAY_MS = 86400000;

const daysAgo = (dateIso: string, referenceDateIso: string) =>
  Math.round((new Date(referenceDateIso).getTime() - new Date(dateIso).getTime()) / DAY_MS);

const alertDaysAgo = (alert: AlertItem, referenceDateIso: string) =>
  daysAgo(alert.timestamp.slice(0, 10), referenceDateIso);

export const formatGroupLabel = (dateIso: string, referenceDateIso: string) => {
  const diff = daysAgo(dateIso, referenceDateIso);
  if (diff === 0) return 'DZIŚ';
  if (diff === 1) return 'WCZORAJ';
  return new Date(dateIso)
    .toLocaleDateString('pl-PL', { day: 'numeric', month: 'long' })
    .toUpperCase();
};

const dateFilterDays: Record<Exclude<DateFilter, 'ALL'>, number> = { TODAY: 0, YESTERDAY: 1 };

export const filterAlerts = (
  alerts: AlertItem[],
  severityFilter: SeverityFilter,
  dateFilter: DateFilter,
  referenceDate: string
) =>
  alerts.filter((a) => {
    if (severityFilter !== 'ALL' && a.severity !== severityFilter) return false;
    if (dateFilter !== 'ALL' && alertDaysAgo(a, referenceDate) !== dateFilterDays[dateFilter]) return false;
    return true;
  });

export const groupAlertsByDate = (filteredAlerts: AlertItem[], referenceDate: string) => {
  const map = new Map<string, AlertItem[]>();
  for (const alert of filteredAlerts) {
    const label = formatGroupLabel(alert.timestamp.slice(0, 10), referenceDate);
    if (!map.has(label)) map.set(label, []);
    map.get(label)!.push(alert);
  }
  return Array.from(map.entries());
};

export const pluralizePl = (n: number, one: string, few: string, many: string) => {
  if (n === 1) return one;
  const lastTwo = n % 100;
  const last = n % 10;
  return last >= 2 && last <= 4 && !(lastTwo >= 12 && lastTwo <= 14) ? few : many;
};
