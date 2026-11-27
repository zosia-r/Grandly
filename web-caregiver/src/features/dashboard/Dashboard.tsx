import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { BellOff, CalendarX, Mic } from 'lucide-react';
import { CategoryIcon } from '../../components/CategoryIcon';
import { Card, SectionHeader, Pill as PillBadge, IconTile, PageContainer, PageHeader, EmptyState, ErrorBanner, LoadingState, ShowAllLink } from '../../components/ui';
import { useAlerts } from '../alerts/alerts-context';
import { useAuth } from '../../auth/auth-context';
import { useSeniors } from '../seniors/seniors-context';
import { useSeniorOccurrences } from '../seniors/useSeniorOccurrences';
import { timeInZone, todayKeyInZone } from '../seniors/senior-time';
import { SummaryRow, TrendValue } from '../reports/reports-ui';
import { DEFAULT_REPORT_PERIOD, VOICE_TASKS, TASK_METRIC, SPEECH_SHARE_KEY, summarizeSessions, signed } from '../reports/ml-reports-data';
import { useVoiceReport } from '../reports/useVoiceReport';
import { getListPreview } from './dashboard-utils';
import { ROUTES } from '../../routes';
import { AlertList } from '../alerts/AlertList';
import { MorningCheckInCard } from './MorningCheckInCard';

export const Dashboard = () => {
  const { t } = useTranslation(['dashboard', 'alerts', 'calendar', 'common', 'reports']);
  const { report, loading: voiceLoading, error: voiceError, reload: reloadVoice } = useVoiceReport(DEFAULT_REPORT_PERIOD);
  const voice = summarizeSessions(report?.sessions ?? []);
  const speechShareChange = voice.metricChange(SPEECH_SHARE_KEY);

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

  const { alerts, unreadCount, loading: alertsLoading, error: alertsError, reload: reloadAlerts } = useAlerts();
  const unreadAlerts = alerts.filter((a) => !a.isRead);
  const alertsPreview = getListPreview(unreadAlerts, 4);
  // Unread alerts can also sit on pages of the list that are not loaded yet
  const remainingUnread = Math.max(alertsPreview.remainingCount, unreadCount - alertsPreview.visible.length);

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
        {/* VOICE ANALYSIS AI */}
        <Card className={showMorning ? 'min-[1100px]:col-span-2' : 'min-[1100px]:col-span-3'}>
          <Link to={ROUTES.reports} className="block hover:opacity-80 transition-opacity">
            <SectionHeader title={`${t('voiceAnalysis')} – ${t(`reports:period.${DEFAULT_REPORT_PERIOD}`)}`} />
          </Link>
          {voiceError ? (
            <ErrorBanner message={voiceError} onRetry={reloadVoice} />
          ) : voiceLoading ? (
            <LoadingState text={t('reports:loading')} />
          ) : !voice.last ? (
            <EmptyState icon={<Mic size={32} />} text={t('reports:empty')} />
          ) : (
            <div className="flex flex-col gap-3">
              <SummaryRow label={t('reports:score.title')}>
                <TrendValue change={voice.scoreChange} tone={voice.scoreChange < 0 ? 'red' : 'green'}>
                  {t('reports:summary.points', { value: signed(voice.scoreChange) })}
                </TrendValue>
              </SummaryRow>
              {VOICE_TASKS.map((task) => {
                const change = voice.metricChange(TASK_METRIC[task]);
                return (
                  <SummaryRow key={task} label={t(`reports:tasks.${task}`)}>
                    <TrendValue change={change} tone={change < 0 ? 'red' : 'purple'}>
                      {t(task === 'CTD' ? 'voiceUnits' : 'voiceWords', { count: Math.abs(change), value: signed(change) })}
                    </TrendValue>
                  </SummaryRow>
                );
              })}
              <SummaryRow label={t('reports:speechShare')}>
                <TrendValue change={speechShareChange} tone={speechShareChange < 0 ? 'red' : 'purple'}>
                  {t('reports:summary.points', { value: signed(speechShareChange) })}
                </TrendValue>
              </SummaryRow>
            </div>
          )}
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
          {remainingUnread > 0 && (
            <ShowAllLink to={ROUTES.alerts} count={remainingUnread} />
          )}
        </Card>

        {/* REMINDERS */}
        <Card className="min-[1100px]:col-span-1 h-fit">
          <Link to={ROUTES.calendar} className="block hover:opacity-80 transition-opacity">
            <SectionHeader
              title={t('calendar:dayPlan')}
              badge={<PillBadge tone="purple">{t('todayCount', { count: todayReminders.length })}</PillBadge>}
            />
          </Link>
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
