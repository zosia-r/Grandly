import { Modal, IconTile } from '../../components/ui';
import { getTone } from '../../components/tone';
import { alertAccentTone, alertIcon, type AlertItem } from './alerts-data';

export const AlertDetailsModal = ({ alert, onClose }: { alert: AlertItem; onClose: () => void }) => {
  const tone = alertAccentTone(alert.severity);

  return (
    <Modal onClose={onClose}>
      <div className="flex items-start gap-4">
        <IconTile tone={tone}>{alertIcon[alert.type]}</IconTile>
        <div className="min-w-0">
          <span className={`text-xs font-semibold tracking-wide ${getTone(tone).softText}`}>{alert.categoryLabel}</span>
          <p className="text-sm mt-1 text-gray-700 font-medium">{alert.title}</p>
        </div>
      </div>
    </Modal>
  );
};
