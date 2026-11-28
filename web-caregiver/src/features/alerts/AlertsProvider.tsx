import { useCallback, useEffect, useMemo, type ReactNode } from 'react';
import { markAlertRead, markAllAlertsRead } from '../../api/alerts';
import { AlertsContext } from './alerts-context';
import { toAlertItem, type AlertItem, type NewAlertMessage } from './alerts-data';
import { usePushNotifications } from './usePushNotifications';
import { useSeniorAlerts, type AlertsData } from './useSeniorAlerts';
import { useSeniors } from '../seniors/seniors-context';

// Applies `change` to every loaded alert and moves the total unread count by `unreadDelta`
const mapAlerts = (data: AlertsData, change: (alert: AlertItem) => AlertItem, unreadDelta: (data: AlertsData) => number): AlertsData => {
  const delta = unreadDelta(data);
  return {
    ...data,
    pages: data.pages.map((page) => ({
      ...page,
      items: page.items.map(change),
      unreadCount: Math.max(0, page.unreadCount + delta),
    })),
  };
};

// Mounted inside SeniorsProvider: shows the alerts of the selected senior
export const AlertsProvider = ({ children }: { children: ReactNode }) => {
  const { selectedSenior } = useSeniors();
  const seniorId = selectedSenior?.id ?? null;
  const { alerts, unreadCount, loading, error, hasMore, loadingMore, loadMore, reload, update } = useSeniorAlerts();
  const { status: pushStatus, enable: enablePush, disable: disablePush } = usePushNotifications();

  useEffect(() => {
    if (!('serviceWorker' in navigator)) return;

    const handleMessage = (event: MessageEvent<NewAlertMessage>) => {
      if (event.data?.type !== 'NEW_ALERT') return;
      const alert = toAlertItem(event.data.alert);
      update(alert.seniorId, (data) => {
        if (data.pages.some((page) => page.items.some((a) => a.id === alert.id))) return data;
        const [first, ...rest] = data.pages;
        const bump = alert.isRead ? 0 : 1;
        return {
          ...data,
          pages: [
            { ...first, items: [alert, ...first.items], unreadCount: first.unreadCount + bump },
            ...rest.map((page) => ({ ...page, unreadCount: page.unreadCount + bump })),
          ],
        };
      });
    };

    navigator.serviceWorker.addEventListener('message', handleMessage);
    return () => navigator.serviceWorker.removeEventListener('message', handleMessage);
  }, [update]);

  const markAsRead = useCallback(
    (id: string) => {
      if (!seniorId) return;
      update(seniorId, (data) =>
        mapAlerts(
          data,
          (a) => (a.id === id ? { ...a, isRead: true } : a),
          (d) => (d.pages.some((page) => page.items.some((a) => a.id === id && !a.isRead)) ? -1 : 0)
        )
      );
      markAlertRead(id).catch((err) => {
        console.error('Failed to mark the alert as read:', err);
        reload();
      });
    },
    [seniorId, update, reload]
  );

  const markAllAsRead = useCallback(() => {
    if (!seniorId) return;
    update(seniorId, (data) => mapAlerts(data, (a) => ({ ...a, isRead: true }), (d) => -(d.pages[0]?.unreadCount ?? 0)));
    markAllAlertsRead(seniorId).catch((err) => {
      console.error('Failed to mark the alerts as read:', err);
      reload();
    });
  }, [seniorId, update, reload]);

  const value = useMemo(
    () => ({
      alerts,
      unreadCount,
      loading,
      error,
      hasMore,
      loadingMore,
      loadMore,
      reload,
      markAsRead,
      markAllAsRead,
      pushStatus,
      enablePush,
      disablePush,
    }),
    [alerts, unreadCount, loading, error, hasMore, loadingMore, loadMore, reload, markAsRead, markAllAsRead, pushStatus, enablePush, disablePush]
  );

  return <AlertsContext.Provider value={value}>{children}</AlertsContext.Provider>;
};
