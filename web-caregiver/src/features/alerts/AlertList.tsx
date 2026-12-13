import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { IconTile } from '../../components/ui';
import { getTone, type Tone } from '../../components/tone';
import { alertAccentTone, alertCategoryLabel, alertIcon, alertTitle, formatAlertDateTime, formatAlertTime, type AlertItem } from './alerts-data';
import { useAlerts } from './alerts-context';
import { useSeniors } from '../seniors/seniors-context';
import { AlertDetailsModal } from './AlertDetailsModal';

const AlertListRow = ({
  alert,
  timeZone,
  withDate,
  onClick,
}: {
  alert: AlertItem;
  timeZone: string;
  withDate: boolean;
  onClick: () => void;
}) => {
  // Re-renders the texts on a language change
  useTranslation();
  const accent = alertAccentTone(alert.severity);
  const tone: Tone = alert.isRead ? 'gray' : accent;

  return (
    <button
      type="button"
      onClick={onClick}
      className="relative flex w-full items-center gap-4 pl-6 pr-5 py-4 rounded-xl overflow-hidden text-left transition-colors bg-white shadow-sm border border-transparent cursor-pointer hover:border-[#E3DEF0] focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-[#8873AD]/20"
    >
      {!alert.isRead && <span className={`absolute left-0 inset-y-0 w-1 ${getTone(accent).solidBg}`} />}

      <IconTile tone={tone}>{alertIcon[alert.type]}</IconTile>

      <span className="flex-1 min-w-0">
        <span className={`text-xs font-semibold tracking-wide ${alert.isRead ? 'text-gray-400' : getTone(tone).softText}`}>
          {alertCategoryLabel(alert)}
        </span>
        <span className="block text-sm mt-0.5 text-gray-700 font-medium">{alertTitle(alert)}</span>
      </span>

      <span className="text-xs text-gray-400 italic flex-shrink-0 text-right">
        {withDate ? formatAlertDateTime(alert.timestamp, timeZone) : formatAlertTime(alert.timestamp, timeZone)}
      </span>
    </button>
  );
};

// withDate: the list is not grouped by day (the dashboard), so each row says which day it is from
export const AlertList = ({ alerts, withDate = false }: { alerts: AlertItem[]; withDate?: boolean }) => {
  const { alerts: allAlerts, markAsRead } = useAlerts();
  const timeZone = useSeniors().selectedSenior?.timezone ?? 'UTC';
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
          <AlertListRow key={alert.id} alert={alert} timeZone={timeZone} withDate={withDate} onClick={() => openAlert(alert)} />
        ))}
      </div>

      {selected && <AlertDetailsModal alert={selected} timeZone={timeZone} onClose={() => setSelectedId(null)} />}
    </>
  );
};
