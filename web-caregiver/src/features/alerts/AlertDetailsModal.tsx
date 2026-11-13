import { Modal, IconTile } from '../../components/ui';
import { getTone } from '../../components/tone';
import { alertAccentTone, alertIcon, type AlertItem } from './alerts-data';
import { dateKeyInZone, timeInZone } from '../seniors/senior-time';

const formatDateTime = (iso: string, timeZone: string) => {
  const [year, month, day] = dateKeyInZone(iso, timeZone).split('-');
  return `${day}.${month}.${year}, ${timeInZone(iso, timeZone)}`;
};

// sync with alertTexts
const alertDescription = (alert: AlertItem, timeZone: string) => {
  const { occurrence } = alert;
  if (!occurrence) return alert.title;

  const task = `Zadanie „${occurrence.title}” zaplanowane na ${timeInZone(occurrence.scheduled_at, timeZone)}`;
  return alert.type === 'LATE_COMPLETION'
    ? `${task} potwierdzono z opóźnieniem.`
    : `${task} nie zostało potwierdzone.`;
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
  const tone = alertAccentTone(alert.severity);
  const { occurrence } = alert;

  return (
    <Modal onClose={onClose}>
      <div className="flex items-start gap-4">
        <IconTile tone={tone}>{alertIcon[alert.type]}</IconTile>
        <div className="min-w-0 flex-1">
          <div className="flex items-baseline justify-between gap-4">
            <span className={`text-xs font-semibold tracking-wide ${getTone(tone).softText}`}>{alert.categoryLabel}</span>
            <span className="text-xs text-gray-400 italic flex-shrink-0">{formatDateTime(alert.timestamp, timeZone)}</span>
          </div>
          <p className="text-sm mt-3 text-gray-700 font-medium">{alertDescription(alert, timeZone)}</p>

          {occurrence && (
            <div className="mt-4 text-sm text-gray-700 font-medium flex flex-col gap-1">
              <p>
                Zaplanowane na: {formatDateTime(occurrence.scheduled_at, timeZone)}
              </p>
              {occurrence.completed_at && (
                <p>
                  Potwierdzone: {formatDateTime(occurrence.completed_at, timeZone)}
                </p>
              )}
            </div>
          )}
        </div>
      </div>
    </Modal>
  );
};
