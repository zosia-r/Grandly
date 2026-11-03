import { Modal, IconTile } from '../../components/ui';
import { getTone } from '../../components/tone';
import { alertAccentTone, alertIcon, type AlertItem } from './alerts-data';
import { dateKeyInZone, timeInZone } from '../seniors/senior-time';

const formatDateTime = (iso: string, timeZone: string) => {
  const [year, month, day] = dateKeyInZone(iso, timeZone).split('-');
  return `${day}.${month}.${year}, ${timeInZone(iso, timeZone)}`;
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
        <div className="min-w-0">
          <span className={`text-xs font-semibold tracking-wide ${getTone(tone).softText}`}>{alert.categoryLabel}</span>
          <p className="text-sm mt-1 text-gray-700 font-medium">{alert.title}</p>
          <p className="text-xs mt-2 text-gray-400">{formatDateTime(alert.timestamp, timeZone)}</p>

          {occurrence && (
            <div className="mt-4 text-sm text-gray-600 flex flex-col gap-1">
              <p>
                Zaplanowane na: <span className="font-medium">{formatDateTime(occurrence.scheduled_at, timeZone)}</span>
              </p>
              {occurrence.completed_at && (
                <p>
                  Potwierdzone: <span className="font-medium">{formatDateTime(occurrence.completed_at, timeZone)}</span>
                </p>
              )}
            </div>
          )}
        </div>
      </div>
    </Modal>
  );
};
