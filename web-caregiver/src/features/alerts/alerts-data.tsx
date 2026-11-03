import React from 'react';
import type { Option } from '../../components/ui';
import type { Tone } from '../../components/tone';
import { AlertTriangle, CalendarX, Clock, Sunrise } from 'lucide-react';
import type { AlertOccurrence, AlertResponse, AlertType } from '../../api/alerts';
import { dateKeyInZone, timeInZone } from '../seniors/senior-time';

export type { AlertType };

export type Severity = 'CRITICAL' | 'WARNING';

export const alertAccentTone = (severity: Severity): Tone => (severity === 'CRITICAL' ? 'red' : 'purple');

export type SeverityFilter = 'ALL' | Severity;
export type DateFilter = 'ALL' | 'TODAY' | 'YESTERDAY';

export interface AlertItem {
  id: string;
  seniorId: string;
  type: AlertType;
  severity: Severity;
  categoryLabel: string;
  title: string;
  timestamp: string; // ISO 8601
  isRead: boolean;
  occurrence: AlertOccurrence | null;
}

// Keep in sync with describeAlert in public/sw.js
const alertTexts: Record<AlertType, { label: string; title: (task: string) => string }> = {
  SOS: { label: 'PILNE - SOS', title: () => 'Naciśnięto przycisk SOS. Sprawdź, co się dzieje.' },
  MISSED_TASK: { label: 'ZADANIE - NIEWYKONANE', title: (task) => `„${task}” nie zostało potwierdzone.` },
  LATE_COMPLETION: { label: 'ZADANIE - PO CZASIE', title: (task) => `„${task}” potwierdzono z opóźnieniem.` },
  NO_WAKE_UP: { label: 'PORANNA AKTYWNOŚĆ', title: () => 'Brak potwierdzenia porannej aktywności.' },
};

export const toAlertItem = (alert: AlertResponse): AlertItem => ({
  id: alert.id,
  seniorId: alert.senior.id,
  type: alert.type,
  severity: alert.type === 'SOS' ? 'CRITICAL' : 'WARNING',
  categoryLabel: alertTexts[alert.type].label,
  title: alertTexts[alert.type].title(alert.occurrence?.title ?? ''),
  timestamp: alert.created_at,
  isRead: alert.read_at !== null,
  occurrence: alert.occurrence,
});

// Web Push message, forwarded by public/sw.js

export interface NewAlertMessage {
  type: 'NEW_ALERT';
  alert: AlertResponse;
}

export const alertIcon: Record<AlertType, React.ReactNode> = {
  SOS: <AlertTriangle size={16} />,
  MISSED_TASK: <CalendarX size={16} />,
  LATE_COMPLETION: <Clock size={16} />,
  NO_WAKE_UP: <Sunrise size={16} />,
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

export const formatAlertTime = (iso: string, timeZone: string) => timeInZone(iso, timeZone);

const DAY_MS = 86400000;

const daysAgo = (dateIso: string, referenceDateIso: string) =>
  Math.round((new Date(referenceDateIso).getTime() - new Date(dateIso).getTime()) / DAY_MS);

const alertDaysAgo = (alert: AlertItem, referenceDateIso: string, timeZone: string) =>
  daysAgo(dateKeyInZone(alert.timestamp, timeZone), referenceDateIso);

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
  referenceDate: string,
  timeZone: string
) =>
  alerts.filter((a) => {
    if (severityFilter !== 'ALL' && a.severity !== severityFilter) return false;
    if (dateFilter !== 'ALL' && alertDaysAgo(a, referenceDate, timeZone) !== dateFilterDays[dateFilter]) return false;
    return true;
  });

export const groupAlertsByDate = (filteredAlerts: AlertItem[], referenceDate: string, timeZone: string) => {
  const map = new Map<string, AlertItem[]>();
  for (const alert of filteredAlerts) {
    const label = formatGroupLabel(dateKeyInZone(alert.timestamp, timeZone), referenceDate);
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
