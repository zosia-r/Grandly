import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { BellOff, CalendarX, ArrowUp, ArrowRight, ArrowDown } from 'lucide-react';
import { CategoryIcon } from '../../components/CategoryIcon';
import { Card, SectionHeader, Pill as PillBadge, IconTile, PageContainer, PageHeader, EmptyState, ErrorBanner, LoadingState, ShowAllLink } from '../../components/ui';
import { useAlerts } from '../alerts/alerts-context';
import { useAuth } from '../../auth/auth-context';
import { useSeniors } from '../seniors/seniors-context';
import { useSeniorOccurrences } from '../seniors/useSeniorOccurrences';
import { timeInZone, todayKeyInZone } from '../seniors/senior-time';
import { mockDashboardSummary } from './dashboard-mock';
import type { Trend } from './dashboard-data';
import { getListPreview } from './dashboard-utils';
import { ROUTES } from '../../routes';
import { AlertList } from '../alerts/AlertList';
import { MorningCheckInCard } from './MorningCheckInCard';

const TrendIcon = ({ trend }: { trend: Trend }) => {
  if (trend === 'UP') return <ArrowUp size={14} className="text-purple-900" />;
  if (trend === 'DOWN') return <ArrowDown size={14} className="text-rose-500" />;
  return <ArrowRight size={14} className="text-gray-400" />;
};

export const Dashboard = () => {
  const { t } = useTranslation(['dashboard', 'alerts', 'calendar', 'common']);
  const data = mockDashboardSummary;

  const { caregiver } = useAuth();
  const { selectedSenior, isLoading: seniorLoading } = useSeniors();

  const timeZone = selectedSenior?.timezone ?? null;
  const todayKey = timeZone ? todayKeyInZone(timeZone) : '';
  const { occurrences, loading: remindersLoading, error: remindersError, reload } = useSeniorOccurrences(
    todayKey,
    todayKey
  );
  const todayReminders = occurrences
    .filter((o) => o.status === 'PENDING')
    .sort((a, b) => a.scheduled_at.localeCompare(b.scheduled_at));

  const alertTime = selectedSenior?.wake_up_alert_time ?? null;
  const showMorning = Boolean(timeZone && alertTime);

  const { alerts, loading: alertsLoading, error: alertsError, reload: reloadAlerts } = useAlerts();
  const unreadAlerts = alerts.filter((a) => !a.isRead);
  const alertsPreview = getListPreview(unreadAlerts, 4);

  return (
    <PageContainer>
      {/* HEADING */}
      <PageHeader
        title={caregiver?.first_name ? t('greeting', { name: caregiver.first_name }) : t('greetingFallback')}
        subtitle={t('subtitle')}
      />

      {/* MAIN GRID */}
      <div className="grid grid-cols-1 min-[1100px]:grid-cols-3 gap-6">

        {/* ROW 1 */}
        {/* BEHAVIORAL ANALYSIS AI */}
        <Card className={showMorning ? 'min-[1100px]:col-span-2' : 'min-[1100px]:col-span-3'}>
          <SectionHeader title={t('behavioralAnalysis')} />
          <div className="flex flex-col gap-3">
            {data.behavioralAnalysis.metrics.map((metric) => (
              <div key={metric.label} className="flex items-center justify-between">
                <span className="text-sm text-gray-700">{metric.label}</span>
                <span className="flex items-center gap-1 text-sm font-semibold text-gray-500">
                  {t(`trend.${metric.trend}`)}
                  <TrendIcon trend={metric.trend} />
                </span>
              </div>
            ))}
          </div>
        </Card>

        {/* MORNING CHECK-IN */}
        {showMorning && timeZone && alertTime && (
          <MorningCheckInCard
            todayKey={todayKey}
            timeZone={timeZone}
            alertTime={alertTime}
            className="min-[1100px]:col-span-1"
          />
        )}

        {/* ROW 2 */}
        {/* ALERTS SHORTCUT */}
        <Card className="min-[1100px]:col-span-2 h-fit">
          <Link to={ROUTES.alerts} className="block hover:opacity-80 transition-opacity">
            <SectionHeader
              title={t('alertsTitle')}
              badge={<PillBadge tone="purple">{t('newCount', { count: unreadAlerts.length })}</PillBadge>}
            />
          </Link>
          {alertsError ? (
            <ErrorBanner message={alertsError} onRetry={reloadAlerts} />
          ) : alertsLoading ? (
            <LoadingState text={t('alerts:loading')} />
          ) : (
            alertsPreview.visible.length === 0 && (
              <EmptyState icon={<BellOff size={32} />} text={t('noNewAlerts')} />
            )
          )}
          <div className="max-h-[400px] overflow-y-auto p-1 -m-1">
            <AlertList alerts={alertsPreview.visible} />
          </div>
          {alertsPreview.remainingCount > 0 && (
            <ShowAllLink to={ROUTES.alerts} count={alertsPreview.remainingCount} />
          )}
        </Card>

        {/* REMINDERS */}
        <Card className="min-[1100px]:col-span-1 h-fit">
          <SectionHeader
            title={t('calendar:dayPlan')}
            badge={<PillBadge tone="purple">{t('todayCount', { count: todayReminders.length })}</PillBadge>}
          />
          {remindersError ? (
            <ErrorBanner message={remindersError} onRetry={reload} />
          ) : !selectedSenior && !seniorLoading ? (
            <EmptyState icon={<CalendarX size={32} />} text={t('common:selectOrAddSenior')} />
          ) : remindersLoading || seniorLoading ? (
            <LoadingState text={t('loadingReminders')} />
          ) : todayReminders.length === 0 ? (
            <EmptyState icon={<CalendarX size={32} />} text={t('noRemindersToday')} />
          ) : (
            <div className="max-h-[400px] overflow-y-auto pr-1 flex flex-col gap-3">
              {todayReminders.map((reminder) => (
                <div key={`${reminder.reminder_id}-${reminder.original_scheduled_at}`} className="flex items-center gap-3 p-3 rounded-xl bg-gray-50">
                  <IconTile tone="purple"><CategoryIcon code={reminder.category.code} /></IconTile>
                  <div className="flex-1 min-w-0">
                    <p className="font-semibold text-sm text-gray-800 truncate">{reminder.title}</p>
                    <p className="text-xs text-gray-500">{timeInZone(reminder.scheduled_at, timeZone ?? 'UTC')}</p>
                  </div>
                </div>
              ))}
            </div>
          )}
        </Card>

      </div>
    </PageContainer>
  );
};
