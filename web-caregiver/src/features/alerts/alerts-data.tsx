import React from 'react';
import type { Tone } from '../../components/tone';
import { AlertTriangle, CalendarX, Clock, Sunrise } from 'lucide-react';
import type { AlertOccurrence, AlertResponse, AlertType } from '../../api/alerts';
import { dateKeyInZone, timeInZone, todayKeyInZone } from '../../utils/time-zone';
import { i18n } from '../../i18n';
import { formatDate } from '../../i18n/format';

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
  timestamp: string; // ISO 8601
  isRead: boolean;
  occurrence: AlertOccurrence | null;
}

export const toAlertItem = (alert: AlertResponse): AlertItem => ({
  id: alert.id,
  seniorId: alert.senior.id,
  type: alert.type,
  severity: alert.type === 'SOS' ? 'CRITICAL' : 'WARNING',
  timestamp: alert.created_at,
  isRead: alert.read_at !== null,
  occurrence: alert.occurrence,
});

// Texts are resolved on render (not stored in AlertItem), so the cached alerts follow a language change.
// Keep in sync with describeAlert in public/sw.js
export const alertCategoryLabel = (alert: AlertItem): string => i18n.t(`alerts:types.${alert.type}.label`);

export const alertTitle = (alert: AlertItem): string =>
  i18n.t(`alerts:types.${alert.type}.title`, { task: alert.occurrence?.title ?? '' });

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

// Labels in alerts:filters.severity.<value> and alerts:filters.date.<value>
export const SEVERITY_FILTERS: SeverityFilter[] = ['ALL', 'CRITICAL', 'WARNING'];
export const DATE_FILTERS: DateFilter[] = ['ALL', 'TODAY', 'YESTERDAY'];

export const formatAlertTime = (iso: string, timeZone: string) => timeInZone(iso, timeZone);

const DAY_MS = 86400000;

const daysAgo = (dateIso: string, referenceDateIso: string) =>
  Math.round((new Date(referenceDateIso).getTime() - new Date(dateIso).getTime()) / DAY_MS);

// "Today, 20:30", "Yesterday, 20:30" or "12 Dec, 20:30": for lists not grouped by day, where two
// alerts of the same daily task would otherwise look like duplicates
export const formatAlertDateTime = (iso: string, timeZone: string, todayKey: string = todayKeyInZone(timeZone)) => {
  const time = timeInZone(iso, timeZone);
  const diff = daysAgo(dateKeyInZone(iso, timeZone), todayKey);
  if (diff === 0) return `${i18n.t('today')}, ${time}`;
  if (diff === 1) return `${i18n.t('yesterday')}, ${time}`;
  return `${formatDate(new Date(iso), { day: 'numeric', month: 'short', timeZone })}, ${time}`;
};

const alertDaysAgo = (alert: AlertItem, referenceDateIso: string, timeZone: string) =>
  daysAgo(dateKeyInZone(alert.timestamp, timeZone), referenceDateIso);

export const formatGroupLabel = (dateIso: string, referenceDateIso: string) => {
  const diff = daysAgo(dateIso, referenceDateIso);
  if (diff === 0) return i18n.t('today').toUpperCase();
  if (diff === 1) return i18n.t('yesterday').toUpperCase();
  return formatDate(new Date(dateIso), { day: 'numeric', month: 'long' }).toUpperCase();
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
