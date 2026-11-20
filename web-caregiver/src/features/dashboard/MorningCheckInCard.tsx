import { useEffect, useState } from 'react';
import { Check, AlertTriangle, Clock } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { Card, SectionHeader, Pill, IconTile, ErrorBanner, LoadingState } from '../../components/ui';
import { useSeniorWakeUp } from '../seniors/useSeniorWakeUp';
import { timeInZone, zonedDateTimeToIso } from '../seniors/senior-time';

// Today's morning check-in of the selected senior; shown only when the senior has a wake-up alert set
export const MorningCheckInCard = ({
  todayKey,
  timeZone,
  alertTime,
  className = '',
}: {
  todayKey: string;
  timeZone: string;
  alertTime: string;
  className?: string;
}) => {
  const { t } = useTranslation(['dashboard', 'common']);
  const { wakeUp, loading, error, reload } = useSeniorWakeUp(todayKey);

  // Ticks every minute, so the card turns to "missing" once the alert time passes
  const [now, setNow] = useState(() => Date.now());
  useEffect(() => {
    const id = window.setInterval(() => setNow(Date.now()), 60_000);
    return () => window.clearInterval(id);
  }, []);
  const alertTimePassed = now >= Date.parse(zonedDateTimeToIso(todayKey, alertTime, timeZone));

  return (
    <Card className={`flex flex-col ${className}`}>
      <SectionHeader
        title={t('morning.title')}
        badge={
          loading || error || wakeUp ? undefined : alertTimePassed ? (
            <Pill tone="red">{t('morning.missing')}</Pill>
          ) : (
            <Pill tone="gray">{t('morning.waiting')}</Pill>
          )
        }
      />
      <div className="flex-1 flex flex-col justify-center">
        {error ? (
          <ErrorBanner message={error} onRetry={reload} />
        ) : loading ? (
          <LoadingState text={t('common:loading')} />
        ) : wakeUp ? (
          <div className="flex items-center gap-4">
            <IconTile tone="purple"><Check size={20} /></IconTile>
            <p className="text-sm font-medium text-gray-700">
              {t('morning.received', { time: timeInZone(wakeUp.woke_up_at, timeZone) })}
            </p>
          </div>
        ) : alertTimePassed ? (
          <div className="flex items-center gap-4">
            <IconTile tone="red"><AlertTriangle size={20} /></IconTile>
            <p className="text-sm font-medium text-gray-700">{t('morning.missingUntil', { time: alertTime })}</p>
          </div>
        ) : (
          <div className="flex items-center gap-4">
            <IconTile tone="gray"><Clock size={20} /></IconTile>
            <p className="text-sm font-medium text-gray-700">{t('morning.pending', { time: alertTime })}</p>
          </div>
        )}
      </div>
    </Card>
  );
};
