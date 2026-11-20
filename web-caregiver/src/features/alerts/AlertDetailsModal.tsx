import { Modal, IconTile } from '../../components/ui';
import { useTranslation } from 'react-i18next';
import { getTone } from '../../components/tone';
import { alertAccentTone, alertCategoryLabel, alertIcon, alertTitle, type AlertItem } from './alerts-data';
import { i18n } from '../../i18n';
import { dateKeyInZone, timeInZone } from '../seniors/senior-time';

const formatDateTime = (iso: string, timeZone: string) => {
  const [year, month, day] = dateKeyInZone(iso, timeZone).split('-');
  return `${day}.${month}.${year}, ${timeInZone(iso, timeZone)}`;
};

// The list title with the task's planned time
const alertDescription = (alert: AlertItem, timeZone: string) => {
  const { occurrence } = alert;
  if (!occurrence) return alertTitle(alert);

  const key = alert.type === 'LATE_COMPLETION' ? 'details.late' : 'details.missed';
  return i18n.t(`alerts:${key}`, { task: occurrence.title, time: timeInZone(occurrence.scheduled_at, timeZone) });
};

export const AlertDetailsModal = ({
  alert,
  timeZone,
  onClose,
}: {
  alert: AlertItem;
  timeZone: string;
  onClose: () => void;
}) => {
  const { t } = useTranslation('alerts');
  const tone = alertAccentTone(alert.severity);
  const { occurrence } = alert;

  return (
    <Modal onClose={onClose}>
      <div className="flex items-start gap-4">
        <IconTile tone={tone}>{alertIcon[alert.type]}</IconTile>
        <div className="min-w-0 flex-1">
          <div className="flex items-baseline justify-between gap-4">
            <span className={`text-xs font-semibold tracking-wide ${getTone(tone).softText}`}>{alertCategoryLabel(alert)}</span>
            <span className="text-xs text-gray-400 italic flex-shrink-0">{formatDateTime(alert.timestamp, timeZone)}</span>
          </div>
          <p className="text-sm mt-3 text-gray-700 font-medium">{alertDescription(alert, timeZone)}</p>

          {occurrence && (
            <div className="mt-4 text-sm text-gray-700 font-medium flex flex-col gap-1">
              <p>
                {t('details.scheduledAt', { time: formatDateTime(occurrence.scheduled_at, timeZone) })}
              </p>
              {occurrence.completed_at && (
                <p>
                  {t('details.completedAt', { time: formatDateTime(occurrence.completed_at, timeZone) })}
                </p>
              )}
            </div>
          )}
        </div>
      </div>
    </Modal>
  );
};
