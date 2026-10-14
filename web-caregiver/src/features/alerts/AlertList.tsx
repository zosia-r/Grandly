import { AlertListRow } from '../../components/ui';
import { alertIcon, formatAlertTime, type AlertItem } from './alerts-data';

export const AlertList = ({ alerts }: { alerts: AlertItem[] }) => (
  <div className="flex flex-col gap-3">
    {alerts.map((alert) => (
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
);