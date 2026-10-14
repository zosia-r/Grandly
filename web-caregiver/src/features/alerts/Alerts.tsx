import { useMemo, useState } from 'react';
import { Dropdown, PrimaryButton, AlertListRow, PageContainer, Pill } from '../../components/ui';
import { mockAlerts, alertIcon, formatAlertTime, type SeverityFilter, type DateFilter,
  severityOptions, dateOptions, filterAlerts, groupAlertsByDate, MOCK_TODAY } from './alerts-data';
import { AlertList } from './AlertList';

export const Alerts = () => {
  const [alerts, setAlerts] = useState(mockAlerts);
  const [severityFilter, setSeverityFilter] = useState<SeverityFilter>('ALL');
  const [dateFilter, setDateFilter] = useState<DateFilter>('ALL');

  const unreadCount = alerts.filter((a) => !a.isRead).length;
  const filtered = useMemo(() => filterAlerts(alerts, severityFilter, dateFilter, MOCK_TODAY), [alerts, severityFilter, dateFilter]);
  const groups = useMemo(() => groupAlertsByDate(filtered, MOCK_TODAY), [filtered]);
  const markAllAsRead = () => setAlerts((prev) => prev.map((a) => ({ ...a, isRead: true })));

  return (
    <PageContainer>
      {/* HEADING */}
      <div className="flex flex-col lg:flex-row lg:items-center lg:justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold text-gray-800">Powiadomienia</h1>
          <p className="text-gray-500 mt-1">
            {unreadCount}{' '}
            {unreadCount === 1 || ([2, 3, 4].includes(unreadCount % 10) && ![12, 13, 14].includes(unreadCount % 100))
              ? 'nieprzeczytane'
              : 'nieprzeczytanych'}
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-3">
          <Dropdown value={dateFilter} onChange={(v) => setDateFilter(v as DateFilter)} options={dateOptions} />
          <Dropdown value={severityFilter} onChange={(v) => setSeverityFilter(v as SeverityFilter)} options={severityOptions} />
          <PrimaryButton onClick={markAllAsRead}>Oznacz jako przeczytane</PrimaryButton>
        </div>
      </div>

      {/* LISTA */}
      <div className="flex flex-col gap-6">
        {groups.length === 0 && (
          <p className="text-sm text-gray-400 py-10 text-center">Brak zdarzeń spełniających wybrane filtry.</p>
        )}

        {groups.map(([label, items]) => (
          <section key={label}>
            <div className="flex items-center gap-4 pb-3">
              <span className="text-xs font-semibold text-gray-400 tracking-wide">{label}</span>
              <div className="flex-1 h-px bg-gray-200" />
              <Pill tone="purple">
                {items.length} {items.length === 1 ? 'zdarzenie' : 'zdarzeń'}
              </Pill>
            </div>
            <AlertList alerts={items} />
          </section>
        ))}
      </div>
    </PageContainer>
  );
};