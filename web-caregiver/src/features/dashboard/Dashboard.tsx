import { Check, AlertTriangle, BellOff, CalendarX } from 'lucide-react';
import { Card, SectionHeader, Pill as PillBadge, SoftPill, IconTile, AlertListRow, PageContainer, EmptyState, ShowAllLink } from '../../components/ui';
import { mockAlerts, alertIcon, formatAlertTime } from '../alerts/alerts-data.tsx';
import { mockDashboardSummary, mockUpcomingRemindersEmpty, mockDashboardSummaryInactive, reminderIcon, TrendIcon, trendLabel, formatTime} from './dashboard-data.tsx';
import { getListPreview } from './dashboard-utils.tsx';
import { ROUTES } from '../../routes';

export const Dashboard = () => {
  const data = mockDashboardSummary;

  const unreadAlerts = mockAlerts.filter((a) => !a.isRead);
  const alertsPreview = getListPreview(unreadAlerts, 4);

  const todayReminders = data.upcomingReminders.filter((r) => r.isToday);

  return (
    <PageContainer>
      {/* HEADING */}
      <div>
        <h1 className="text-2xl font-bold text-gray-800">Dzień dobry, Opiekunie</h1>
        <p className="text-gray-600 mt-1">Przegląd stanu</p>
      </div>

      {/* MAIN GRID */}
      <div className="grid grid-cols-1 min-[1100px]:grid-cols-3 gap-6">

        {/* ROW 1 */}
        {/* ACTIVITY STATUS */}
        <Card className="min-[1100px]:col-span-2">
          <SectionHeader
            title="STATUS AKTYWNOŚCI"
            badge={
              data.status.isActive ? (
                <SoftPill tone="green">Aktywny</SoftPill>
              ) : (
                <SoftPill tone="red">Nieaktywny</SoftPill>
              )
            }
          />
          <div className="flex items-center gap-4">
            <IconTile tone={data.status.isActive ? 'green' : 'red'}>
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
          <SectionHeader
            title="POWIADOMIENIA I ALERTY"
            badge={<PillBadge tone="purple">{unreadAlerts.length} nowe</PillBadge>}
          />
          {alertsPreview.visible.length === 0 ? (
            <EmptyState icon={<BellOff size={32} />} text="Brak nowych powiadomień" />
          ) : (
            <>
              <div className="max-h-[400px] overflow-y-auto pr-1 flex flex-col gap-1">
                {alertsPreview.visible.map((alert) => (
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
              {alertsPreview.remainingCount > 0 && (
                <ShowAllLink to={ROUTES.alerts} count={alertsPreview.remainingCount} />
              )}
            </>
          )}
        </Card>

        {/* REMINDERS */}
        <Card className="min-[1100px]:col-span-1 h-fit">
          <SectionHeader
            title="NAJBLIŻSZE PRZYPOMNIENIA"
            badge={<PillBadge tone="purple">{todayReminders.length} dziś</PillBadge>}
          />
          {todayReminders.length === 0 ? (
            <EmptyState icon={<CalendarX size={32} />} text="Brak przypomnień na dziś" />
          ) : (
            <div className="max-h-[400px] overflow-y-auto pr-1 flex flex-col gap-3">
              {todayReminders.map((reminder) => (
                <div key={reminder.id} className="flex items-center gap-3 p-3 rounded-xl bg-gray-50">
                  <IconTile tone="purple">{reminderIcon[reminder.type]}</IconTile>
                  <div className="flex-1 min-w-0">
                    <p className="font-semibold text-sm text-gray-800 truncate">{reminder.title}</p>
                    <p className="text-xs text-gray-500">{formatTime(reminder.scheduledFor)}</p>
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