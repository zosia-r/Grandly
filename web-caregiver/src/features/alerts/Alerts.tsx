import { useState } from 'react';
import { Dropdown, PrimaryButton, SecondaryButton, PageContainer, PageHeader, Pill } from '../../components/ui';
import { type SeverityFilter, type DateFilter, severityOptions, dateOptions, filterAlerts, groupAlertsByDate, pluralizePl } from './alerts-data';
import { MOCK_TODAY } from './alerts-mock';
import { AlertList } from './AlertList';
import { useAlerts } from './alerts-context';

export const Alerts = () => {
  const { alerts, markAllAsRead, pushStatus, enablePush } = useAlerts();
  const [severityFilter, setSeverityFilter] = useState<SeverityFilter>('ALL');
  const [dateFilter, setDateFilter] = useState<DateFilter>('ALL');

  const unreadCount = alerts.filter((a) => !a.isRead).length;
  const filtered = filterAlerts(alerts, severityFilter, dateFilter, MOCK_TODAY);
  const groups = groupAlertsByDate(filtered, MOCK_TODAY);

  return (
    <PageContainer>
      {/* HEADING */}
      <PageHeader
        title="Powiadomienia"
        subtitle={`${unreadCount} ${pluralizePl(unreadCount, 'nieprzeczytane', 'nieprzeczytane', 'nieprzeczytanych')}`}
      >
        <Dropdown value={dateFilter} onChange={setDateFilter} options={dateOptions} />
        <Dropdown value={severityFilter} onChange={setSeverityFilter} options={severityOptions} />
        {(pushStatus === 'default' || pushStatus === 'failed') && (
          <SecondaryButton onClick={enablePush}>
            {pushStatus === 'failed' ? 'Nie udało się włączyć powiadomień. Spróbuj ponownie' : 'Włącz powiadomienia'}
          </SecondaryButton>
        )}
        <PrimaryButton onClick={markAllAsRead}>Oznacz jako przeczytane</PrimaryButton>
      </PageHeader>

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