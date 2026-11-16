import { useCallback, useEffect, useMemo, type ReactNode } from 'react';
import { markAlertRead, markAllAlertsRead } from '../../api/alerts';
import { AlertsContext } from './alerts-context';
import { toAlertItem, type NewAlertMessage } from './alerts-data';
import { usePushNotifications } from './usePushNotifications';
import { useSeniorAlerts } from './useSeniorAlerts';
import { useSeniors } from '../seniors/seniors-context';

// Mounted inside SeniorsProvider: shows the alerts of the selected senior
export const AlertsProvider = ({ children }: { children: ReactNode }) => {
  const { selectedSenior } = useSeniors();
  const seniorId = selectedSenior?.id ?? null;
  const { alerts, loading, error, reload, update } = useSeniorAlerts();
  const { status: pushStatus, enable: enablePush } = usePushNotifications();

  // Listens here, not in the Alerts view, so a push arriving on any other page still reaches the list.
  // Alerts of another senior are fetched when that senior is selected
  useEffect(() => {
    if (!('serviceWorker' in navigator)) return;

    const handleMessage = (event: MessageEvent<NewAlertMessage>) => {
      if (event.data?.type !== 'NEW_ALERT') return;
      const alert = toAlertItem(event.data.alert);
      update(alert.seniorId, (prev) => (prev.some((a) => a.id === alert.id) ? prev : [alert, ...prev]));
    };

    navigator.serviceWorker.addEventListener('message', handleMessage);
    return () => navigator.serviceWorker.removeEventListener('message', handleMessage);
  }, [update]);

  // Marked as read right away; a failed request brings back what the backend has
  const markAsRead = useCallback(
    (id: string) => {
      if (!seniorId) return;
      update(seniorId, (prev) => prev.map((a) => (a.id === id ? { ...a, isRead: true } : a)));
      markAlertRead(id).catch((err) => {
        console.error('Failed to mark the alert as read:', err);
        reload();
      });
    },
    [seniorId, update, reload]
  );

  const markAllAsRead = useCallback(() => {
    if (!seniorId) return;
    update(seniorId, (prev) => prev.map((a) => ({ ...a, isRead: true })));
    markAllAlertsRead(seniorId).catch((err) => {
      console.error('Failed to mark the alerts as read:', err);
      reload();
    });
  }, [seniorId, update, reload]);

  const value = useMemo(
    () => ({ alerts, loading, error, reload, markAsRead, markAllAsRead, pushStatus, enablePush }),
    [alerts, loading, error, reload, markAsRead, markAllAsRead, pushStatus, enablePush]
  );

  return <AlertsContext.Provider value={value}>{children}</AlertsContext.Provider>;
};
