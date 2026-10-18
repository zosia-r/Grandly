import { useState } from 'react';
import { IconTile, getTone, type Tone } from '../../components/ui';
import { alertAccentTone, alertIcon, formatAlertTime, type AlertItem } from './alerts-data';
import { useAlerts } from './alerts-context';
import { AlertDetailsModal } from './AlertDetailsModal';

const AlertListRow = ({ alert, onClick }: { alert: AlertItem; onClick: () => void }) => {
  const accent = alertAccentTone(alert.severity);
  const tone: Tone = alert.isRead ? 'gray' : accent;

  return (
    <div
      role="button"
      tabIndex={0}
      onClick={onClick}
      onKeyDown={(e) => e.key === 'Enter' && onClick()}
      className="relative flex items-center gap-4 pl-6 pr-5 py-4 rounded-xl overflow-hidden transition-colors bg-white shadow-sm border border-transparent cursor-pointer hover:border-[#E3DEF0]"
    >
      {!alert.isRead && <span className={`absolute left-0 inset-y-0 w-1 ${getTone(accent).solidBg}`} />}

      <IconTile tone={tone}>{alertIcon[alert.type]}</IconTile>

      <div className="flex-1 min-w-0">
        <span className={`text-xs font-semibold tracking-wide ${alert.isRead ? 'text-gray-400' : getTone(tone).softText}`}>
          {alert.categoryLabel}
        </span>
        <p className="text-sm mt-0.5 text-gray-700 font-medium">{alert.title}</p>
      </div>

      <span className="text-xs text-gray-400 italic flex-shrink-0">{formatAlertTime(alert.timestamp)}</span>
    </div>
  );
};

export const AlertList = ({ alerts }: { alerts: AlertItem[] }) => {
  const { alerts: allAlerts, markAsRead } = useAlerts();
  const [selectedId, setSelectedId] = useState<string | null>(null);

  const selected = allAlerts.find((a) => a.id === selectedId);

  const openAlert = (alert: AlertItem) => {
    setSelectedId(alert.id);
    if (!alert.isRead) markAsRead(alert.id);
  };

  return (
    <>
      <div className="flex flex-col gap-3">
        {alerts.map((alert) => (
          <AlertListRow key={alert.id} alert={alert} onClick={() => openAlert(alert)} />
        ))}
      </div>

      {selected && <AlertDetailsModal alert={selected} onClose={() => setSelectedId(null)} />}
    </>
  );
};
