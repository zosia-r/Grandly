import { useCallback, useEffect, useMemo, type ReactNode } from 'react';
import { mockAlerts } from './alerts-mock';
import { AlertsContext } from './alerts-context';
import { alertFromPush, type AlertItem, type NewNotificationMessage } from './alerts-data';
import { usePushNotifications } from './usePushNotifications';
import { useSeniorScopedState } from '../seniors/useSeniorScopedState';

// Mounted inside SeniorsProvider: each senior has their own alerts, purged when the senior is deleted
export const AlertsProvider = ({ children }: { children: ReactNode }) => {
  const [alerts, setAlerts, setAlertsFor] = useSeniorScopedState(() => mockAlerts);
  const { status: pushStatus, enable: enablePush } = usePushNotifications();

  // Listens here, not in the Alerts view, so a push arriving on any other page still reaches the list
  useEffect(() => {
    if (!('serviceWorker' in navigator)) return;

    const handleMessage = (event: MessageEvent<NewNotificationMessage>) => {
      if (event.data?.type !== 'NEW_NOTIFICATION') return;
      const { payload } = event.data;
      console.log('New push notification:', payload);

      const alert = alertFromPush(payload);
      const add = (prev: AlertItem[]) => (prev.some((a) => a.id === alert.id) ? prev : [alert, ...prev]);
      if (payload.seniorId) {
        setAlertsFor(payload.seniorId, add);
      } else {
        setAlerts(add);
      }
    };

    navigator.serviceWorker.addEventListener('message', handleMessage);
    return () => navigator.serviceWorker.removeEventListener('message', handleMessage);
  }, [setAlerts, setAlertsFor]);

  const markAsRead = useCallback(
    (id: string) => setAlerts((prev) => prev.map((a) => (a.id === id ? { ...a, isRead: true } : a))),
    [setAlerts]
  );
  const markAllAsRead = useCallback(() => setAlerts((prev) => prev.map((a) => ({ ...a, isRead: true }))), [setAlerts]);

  const value = useMemo(
    () => ({ alerts, markAsRead, markAllAsRead, pushStatus, enablePush }),
    [alerts, markAsRead, markAllAsRead, pushStatus, enablePush]
  );

  return <AlertsContext.Provider value={value}>{children}</AlertsContext.Provider>;
};
