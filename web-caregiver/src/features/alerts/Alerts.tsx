import { useState } from 'react';
import { BellOff } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { Dropdown, PrimaryButton, SecondaryButton, PageContainer, PageHeader, Pill, EmptyState, ErrorBanner, LoadingState } from '../../components/ui';
import { type SeverityFilter, type DateFilter, SEVERITY_FILTERS, DATE_FILTERS, filterAlerts, groupAlertsByDate } from './alerts-data';
import { AlertList } from './AlertList';
import { useAlerts } from './alerts-context';
import { useSeniors } from '../seniors/seniors-context';
import { todayKeyInZone } from '../seniors/senior-time';

export const Alerts = () => {
  const { t } = useTranslation(['alerts', 'common', 'layout']);
  const { alerts, unreadCount, loading, error, hasMore, loadingMore, loadMore, reload, markAllAsRead } = useAlerts();
  const { selectedSenior, isLoading: seniorLoading } = useSeniors();
  const [severityFilter, setSeverityFilter] = useState<SeverityFilter>('ALL');
  const [dateFilter, setDateFilter] = useState<DateFilter>('ALL');

  const timeZone = selectedSenior?.timezone ?? 'UTC';
  const todayKey = todayKeyInZone(timeZone);
  const filtered = filterAlerts(alerts, severityFilter, dateFilter, todayKey, timeZone);
  const groups = groupAlertsByDate(filtered, todayKey, timeZone);
  const dateOptions = DATE_FILTERS.map((value) => ({ value, label: t(`filters.date.${value}`) }));
  const severityOptions = SEVERITY_FILTERS.map((value) => ({ value, label: t(`filters.severity.${value}`) }));

  return (
    <PageContainer>
      {/* HEADING */}
      <PageHeader
        title={t('layout:routes.alerts')}
        subtitle={t('unreadCount', { count: unreadCount })}
      >
        <Dropdown value={dateFilter} onChange={setDateFilter} options={dateOptions} />
        <Dropdown value={severityFilter} onChange={setSeverityFilter} options={severityOptions} />
        <PrimaryButton onClick={markAllAsRead} disabled={unreadCount === 0}>{t('markAllAsRead')}</PrimaryButton>
      </PageHeader>

      {/* LISTA */}
      <div className="flex flex-col gap-6">
        {error ? (
          <ErrorBanner message={error} onRetry={reload} />
        ) : !selectedSenior && !seniorLoading ? (
          <EmptyState icon={<BellOff size={32} />} text={t('common:selectOrAddSenior')} />
        ) : loading || seniorLoading ? (
          <LoadingState text={t('loading')} />
        ) : groups.length === 0 ? (
          <p className="text-sm text-gray-400 py-10 text-center">{t('noMatches')}</p>
        ) : (
          groups.map(([label, items]) => (
            <section key={label}>
              <div className="flex items-center gap-4 pb-3">
                <span className="text-xs font-semibold text-gray-400 tracking-wide">{label}</span>
                <div className="flex-1 h-px bg-gray-200" />
                <Pill tone="purple">
                  {t('eventCount', { count: items.length })}
                </Pill>
              </div>
              <AlertList alerts={items} />
            </section>
          ))
        )}
        {!error && !loading && hasMore && (
          <div className="flex justify-center">
            <SecondaryButton onClick={loadingMore ? undefined : loadMore}>
              {loadingMore ? t('common:loading') : t('loadMore')}
            </SecondaryButton>
          </div>
        )}
      </div>
    </PageContainer>
  );
};
