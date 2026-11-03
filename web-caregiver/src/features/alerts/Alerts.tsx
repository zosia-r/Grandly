import { useState } from 'react';
import { BellOff } from 'lucide-react';
import { Dropdown, PrimaryButton, SecondaryButton, PageContainer, PageHeader, Pill, EmptyState, ErrorBanner, LoadingState } from '../../components/ui';
import { type SeverityFilter, type DateFilter, severityOptions, dateOptions, filterAlerts, groupAlertsByDate, pluralizePl } from './alerts-data';
import { AlertList } from './AlertList';
import { useAlerts } from './alerts-context';
import type { PushStatus } from './usePushNotifications';
import { useSeniors } from '../seniors/seniors-context';
import { todayKeyInZone } from '../seniors/senior-time';

// Always shown, so the subscription can be retried (clicking again saves it once more)
const pushButtonLabels: Record<PushStatus, string> = {
  default: 'Włącz powiadomienia',
  enabled: 'Powiadomienia włączone (zapisz ponownie)',
  denied: 'Powiadomienia zablokowane w przeglądarce. Spróbuj ponownie',
  unsupported: 'Ta przeglądarka nie obsługuje powiadomień. Spróbuj ponownie',
  failed: 'Nie udało się włączyć powiadomień. Spróbuj ponownie',
};

export const Alerts = () => {
  const { alerts, loading, error, reload, markAllAsRead, pushStatus, enablePush } = useAlerts();
  const { selectedSenior, isLoading: seniorLoading } = useSeniors();
  const [severityFilter, setSeverityFilter] = useState<SeverityFilter>('ALL');
  const [dateFilter, setDateFilter] = useState<DateFilter>('ALL');

  const timeZone = selectedSenior?.timezone ?? 'UTC';
  const todayKey = todayKeyInZone(timeZone);
  const unreadCount = alerts.filter((a) => !a.isRead).length;
  const filtered = filterAlerts(alerts, severityFilter, dateFilter, todayKey, timeZone);
  const groups = groupAlertsByDate(filtered, todayKey, timeZone);

  return (
    <PageContainer>
      {/* HEADING */}
      <PageHeader
        title="Powiadomienia"
        subtitle={`${unreadCount} ${pluralizePl(unreadCount, 'nieprzeczytane', 'nieprzeczytane', 'nieprzeczytanych')}`}
      >
        <Dropdown value={dateFilter} onChange={setDateFilter} options={dateOptions} />
        <Dropdown value={severityFilter} onChange={setSeverityFilter} options={severityOptions} />
        <SecondaryButton onClick={enablePush}>{pushButtonLabels[pushStatus]}</SecondaryButton>
        <PrimaryButton onClick={markAllAsRead} disabled={unreadCount === 0}>Oznacz jako przeczytane</PrimaryButton>
      </PageHeader>

      {/* LISTA */}
      <div className="flex flex-col gap-6">
        {error ? (
          <ErrorBanner message={error} onRetry={reload} />
        ) : !selectedSenior && !seniorLoading ? (
          <EmptyState icon={<BellOff size={32} />} text="Wybierz lub dodaj podopiecznego" />
        ) : loading || seniorLoading ? (
          <LoadingState text="Ładowanie powiadomień…" />
        ) : groups.length === 0 ? (
          <p className="text-sm text-gray-400 py-10 text-center">Brak zdarzeń spełniających wybrane filtry.</p>
        ) : (
          groups.map(([label, items]) => (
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
          ))
        )}
      </div>
    </PageContainer>
  );
};
