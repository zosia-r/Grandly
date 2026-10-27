import { useCallback, useMemo, type ReactNode } from 'react';
import { mockAlerts } from './alerts-mock';
import { AlertsContext } from './alerts-context';
import { useSeniorScopedState } from '../seniors/useSeniorScopedState';

// Mounted inside SeniorsProvider: each senior has their own alerts, purged when the senior is deleted
export const AlertsProvider = ({ children }: { children: ReactNode }) => {
  const [alerts, setAlerts] = useSeniorScopedState(() => mockAlerts);

  const markAsRead = useCallback(
    (id: string) => setAlerts((prev) => prev.map((a) => (a.id === id ? { ...a, isRead: true } : a))),
    [setAlerts]
  );
  const markAllAsRead = useCallback(() => setAlerts((prev) => prev.map((a) => ({ ...a, isRead: true }))), [setAlerts]);

  const value = useMemo(() => ({ alerts, markAsRead, markAllAsRead }), [alerts, markAsRead, markAllAsRead]);

  return <AlertsContext.Provider value={value}>{children}</AlertsContext.Provider>;
};
