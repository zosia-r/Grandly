import { useState } from 'react';
import { Dropdown, PrimaryButton, PageContainer, Pill } from '../../components/ui';
import { type SeverityFilter, type DateFilter, severityOptions, dateOptions, filterAlerts, groupAlertsByDate, pluralizePl } from './alerts-data';
import { MOCK_TODAY } from './alerts-mock';
import { AlertList } from './AlertList';
import { useAlerts } from './alerts-context';
import { useSeniors } from '../seniors/seniors-context';
import { getSeniorFullName } from '../seniors/seniors-data';

export const Alerts = () => {
  const { alerts, markAllAsRead } = useAlerts();
  const { selectedSenior } = useSeniors();
  const [severityFilter, setSeverityFilter] = useState<SeverityFilter>('ALL');
  const [dateFilter, setDateFilter] = useState<DateFilter>('ALL');

  const unreadCount = alerts.filter((a) => !a.isRead).length;
  const filtered = filterAlerts(alerts, severityFilter, dateFilter, MOCK_TODAY);
  const groups = groupAlertsByDate(filtered, MOCK_TODAY);

  return (
    <PageContainer>
      {/* HEADING */}
      <div className="flex flex-col lg:flex-row lg:items-center lg:justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold text-gray-800">Powiadomienia</h1>
          {selectedSenior && (
            <p className="text-[#6B4D8C] font-medium mt-1">{getSeniorFullName(selectedSenior)}</p>
          )}
          <p className="text-gray-500 mt-1">
            {unreadCount} {pluralizePl(unreadCount, 'nieprzeczytane', 'nieprzeczytane', 'nieprzeczytanych')}
          </p>
        </div>

        <div className="flex flex-wrap items-center justify-end gap-3">
          <Dropdown value={dateFilter} onChange={setDateFilter} options={dateOptions} />
          <Dropdown value={severityFilter} onChange={setSeverityFilter} options={severityOptions} />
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
                {items.length} {pluralizePl(items.length, 'zdarzenie', 'zdarzenia', 'zdarzeń')}
              </Pill>
            </div>
            <AlertList alerts={items} />
          </section>
        ))}
      </div>
    </PageContainer>
  );
};