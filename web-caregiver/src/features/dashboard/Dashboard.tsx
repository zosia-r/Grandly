import { Link } from 'react-router-dom';
import { Check, AlertTriangle, BellOff, CalendarX } from 'lucide-react';
import { CategoryIcon } from '../../components/CategoryIcon';
import { Card, SectionHeader, Pill as PillBadge, IconTile, PageContainer, EmptyState, ShowAllLink, PrimaryButton } from '../../components/ui';
import { useAlerts } from '../alerts/alerts-context';
import { useAuth } from '../../auth/AuthContext';
import { useSenior } from '../senior/senior-context';
import { useSeniorOccurrences } from '../senior/useSeniorOccurrences';
import { todayKeyInZone } from '../senior/senior-time';
import { mockDashboardSummary } from './dashboard-mock';
import { trendLabel, TrendIcon, formatTime } from './dashboard-data.tsx';
import { getListPreview } from './dashboard-utils.tsx';
import { ROUTES } from '../../routes';
import { AlertList } from '../alerts/AlertList.tsx';

export const Dashboard = () => {
  const data = mockDashboardSummary;

  const { caregiver } = useAuth();
  const { senior, loading: seniorLoading, error: seniorError, retry: retrySenior } = useSenior();

  // "Today" is the senior's day, so the reminders match what the senior sees on the phone
  const timeZone = senior?.timezone ?? null;
  const todayKey = timeZone ? todayKeyInZone(timeZone) : '';
  const { occurrences, loading: remindersLoading, error: remindersError, reload } = useSeniorOccurrences(
    todayKey,
    todayKey
  );
  const todayReminders = occurrences
    .filter((o) => o.status === 'PENDING')
    .sort((a, b) => a.scheduled_at.localeCompare(b.scheduled_at));

  const { alerts } = useAlerts();
  const unreadAlerts = alerts.filter((a) => !a.isRead);
  const alertsPreview = getListPreview(unreadAlerts, 4);

  return (
    <PageContainer>
      {/* HEADING */}
      <div>
        <h1 className="text-2xl font-bold text-gray-800">Dzień dobry, {caregiver?.first_name ?? 'Opiekunie'}</h1>
        <p className="text-gray-600 mt-1">Przegląd stanu</p>
      </div>

      {seniorError && (
        <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-700">
          <span>{seniorError}</span>
          <button type="button" onClick={retrySenior} className="font-semibold underline underline-offset-2">
            Spróbuj ponownie
          </button>
        </div>
      )}

      {/* MAIN GRID */}
      <div className="grid grid-cols-1 min-[1100px]:grid-cols-3 gap-6">

        {/* ROW 1 */}
        {/* ACTIVITY STATUS */}
        <Card className="min-[1100px]:col-span-2">
          <SectionHeader
            title="STATUS AKTYWNOŚCI"
            badge={
              data.status.isActive ? (
                <PillBadge tone="purple">Aktywny</PillBadge>
              ) : (
                <PillBadge tone="red">Nieaktywny</PillBadge>
              )
            }
          />
          <div className="flex items-center gap-4">
            <IconTile tone={data.status.isActive ? 'purple' : 'red'}>
              {data.status.isActive ? <Check size={20} /> : <AlertTriangle size={20} />}
            </IconTile>
            <div className="min-w-0">
              <p className="font-semibold text-gray-800">{data.status.message}</p>
              <p className="text-sm text-gray-500 mt-1">
                Ostatnia aktywność w aplikacji:{' '}
                <strong className="text-gray-700">{data.status.lastActivityMinutesAgo} minut temu</strong>
              </p>
            </div>
          </div>
        </Card>

        {/* BEHAVIORAL ANALYSIS AI */}
        <Card className="min-[1100px]:col-span-1">
          <SectionHeader title="ANALIZA BEHAWIORALNA AI" />
          <div className="flex flex-col gap-3">
            {data.behavioralAnalysis.metrics.map((metric) => (
              <div key={metric.label} className="flex items-center justify-between">
                <span className="text-sm text-gray-700">{metric.label}</span>
                <span className={`flex items-center gap-1 text-sm font-semibold text-gray-500${metric.trend}`}>
                  {trendLabel[metric.trend]}
                  <TrendIcon trend={metric.trend} />
                </span>
              </div>
            ))}
          </div>
        </Card>

        {/* ROW 2 */}
        {/* ALERTS SHORTCUT */}
        <Card className="min-[1100px]:col-span-2 h-fit">
          <Link to={ROUTES.alerts} className="block hover:opacity-80 transition-opacity">
            <SectionHeader
              title="POWIADOMIENIA I ALERTY"
              badge={<PillBadge tone="purple">{unreadAlerts.length} nowe</PillBadge>}
            />
          </Link>
          {alertsPreview.visible.length === 0 && (
            <EmptyState icon={<BellOff size={32} />} text="Brak nowych powiadomień" />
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
            title="NAJBLIŻSZE PRZYPOMNIENIA"
            badge={<PillBadge tone="purple">{todayReminders.length} dziś</PillBadge>}
          />
          {remindersError ? (
            <div className="flex flex-col items-start gap-3 text-sm text-rose-700">
              <span>{remindersError}</span>
              <PrimaryButton onClick={reload}>Spróbuj ponownie</PrimaryButton>
            </div>
          ) : !senior && !seniorLoading ? (
            <EmptyState icon={<CalendarX size={32} />} text="Brak podopiecznego przypisanego do tego konta" />
          ) : remindersLoading || seniorLoading ? (
            <p className="text-sm text-gray-400 py-6 text-center">Ładowanie przypomnień…</p>
          ) : todayReminders.length === 0 ? (
            <EmptyState icon={<CalendarX size={32} />} text="Brak przypomnień na dziś" />
          ) : (
            <div className="max-h-[400px] overflow-y-auto pr-1 flex flex-col gap-3">
              {todayReminders.map((reminder) => (
                <div key={`${reminder.reminder_id}-${reminder.original_scheduled_at}`} className="flex items-center gap-3 p-3 rounded-xl bg-gray-50">
                  <IconTile tone="purple"><CategoryIcon code={reminder.category.code} /></IconTile>
                  <div className="flex-1 min-w-0">
                    <p className="font-semibold text-sm text-gray-800 truncate">{reminder.title}</p>
                    <p className="text-xs text-gray-500">{formatTime(reminder.scheduled_at, timeZone ?? 'UTC')}</p>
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
