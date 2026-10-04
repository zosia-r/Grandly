import React, { useMemo, useState } from 'react';
import { Card, FilterSelect, PrimaryButton, AlertListRow, type Severity} from '../../components/ui';
import { mockAlerts, alertIcon, formatAlertTime, formatGroupLabel, MOCK_TODAY } from './alerts-data';

type SeverityFilter = 'ALL' | Severity;
type DateFilter = 'ALL' | 'TODAY' | 'YESTERDAY';

const severityOptions: { value: SeverityFilter; label: string }[] = [
  { value: 'ALL', label: 'Wszystkie priorytety' },
  { value: 'CRITICAL', label: 'Pilne' },
  { value: 'WARNING', label: 'Ostrzeżenia' },
  { value: 'INFO', label: 'Informacyjne' },
  { value: 'SUCCESS', label: 'Pozytywne' },
];

const dateOptions: { value: DateFilter; label: string }[] = [
  { value: 'ALL', label: 'Wszystkie daty' },
  { value: 'TODAY', label: 'Dziś' },
  { value: 'YESTERDAY', label: 'Wczoraj' },
];

export const Alerts = () => {
  const [alerts, setAlerts] = useState(mockAlerts);
  const [severityFilter, setSeverityFilter] = useState<SeverityFilter>('ALL');
  const [dateFilter, setDateFilter] = useState<DateFilter>('ALL');

  const unreadCount = alerts.filter((a) => !a.isRead).length;

  const filtered = useMemo(() => {
    return alerts.filter((a) => {
      if (severityFilter !== 'ALL' && a.severity !== severityFilter) return false;
      if (dateFilter !== 'ALL') {
        const label = formatGroupLabel(a.timestamp.slice(0, 10), MOCK_TODAY);
        if (dateFilter === 'TODAY' && label !== 'DZIŚ') return false;
        if (dateFilter === 'YESTERDAY' && label !== 'WCZORAJ') return false;
      }
      return true;
    });
  }, [alerts, severityFilter, dateFilter]);

  // Grupowanie przefiltrowanej listy wg dnia, z zachowaniem kolejności
  const groups = useMemo(() => {
    const map = new Map<string, typeof filtered>();
    for (const alert of filtered) {
      const label = formatGroupLabel(alert.timestamp.slice(0, 10), MOCK_TODAY);
      if (!map.has(label)) map.set(label, []);
      map.get(label)!.push(alert);
    }
    return Array.from(map.entries());
  }, [filtered]);

  const markAllAsRead = () => setAlerts((prev) => prev.map((a) => ({ ...a, isRead: true })));

  return (
    <div className="max-w-7xl mx-auto flex flex-col gap-6">
      {/* HEADING */}
      <div className="flex flex-col lg:flex-row lg:items-center lg:justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold text-gray-800">Powiadomienia i Alerty</h1>
          <p className="text-gray-500 mt-1">
            {alerts.length} zdarzeń systemowych — {unreadCount} nieprzeczytanych
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-3">
          <FilterSelect value={dateFilter} onChange={(v) => setDateFilter(v as DateFilter)} options={dateOptions} />
          <FilterSelect
            value={severityFilter}
            onChange={(v) => setSeverityFilter(v as SeverityFilter)}
            options={severityOptions}
          />
          <PrimaryButton onClick={markAllAsRead}>Oznacz jako przeczytane</PrimaryButton>
        </div>
      </div>

      {/* LISTA */}
      <Card className="p-0 overflow-hidden">
        <div className="flex items-center justify-between px-6 py-4 border-b border-gray-100">
          <span className="text-xs font-semibold text-gray-400 tracking-wide">ZDARZENIE / KATEGORIA</span>
          <span className="text-xs font-semibold text-gray-400 tracking-wide">CZAS</span>
        </div>

        {groups.length === 0 && (
          <p className="text-sm text-gray-400 px-6 py-10 text-center">Brak zdarzeń spełniających wybrane filtry.</p>
        )}

        {groups.map(([label, items]) => (
          <div key={label}>
            <div className="flex items-center gap-4 px-6 pt-5 pb-2">
              <span className="text-xs font-semibold text-gray-400 tracking-wide">{label}</span>
              <div className="flex-1 h-px bg-gray-100" />
              <span className="text-xs font-semibold text-purple-600 bg-purple-50 px-2.5 py-1 rounded-full">
                {items.length} {items.length === 1 ? 'zdarzenie' : 'zdarzeń'}
              </span>
            </div>
            <div className="flex flex-col gap-1 px-3 pb-3">
              {items.map((alert) => (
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
          </div>
        ))}
      </Card>
    </div>
  );
};
