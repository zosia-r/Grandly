import { useCallback, useMemo, useState, type ReactNode } from 'react';
import { mockAlerts } from './alerts-mock';
import { AlertsContext } from './alerts-context';

export const AlertsProvider = ({ children }: { children: ReactNode }) => {
  const [alerts, setAlerts] = useState(mockAlerts);

  const markAsRead = useCallback(
    (id: string) => setAlerts((prev) => prev.map((a) => (a.id === id ? { ...a, isRead: true } : a))),
    []
  );
  const markAllAsRead = useCallback(() => setAlerts((prev) => prev.map((a) => ({ ...a, isRead: true }))), []);

  const value = useMemo(() => ({ alerts, markAsRead, markAllAsRead }), [alerts, markAsRead, markAllAsRead]);

  return <AlertsContext.Provider value={value}>{children}</AlertsContext.Provider>;
};
