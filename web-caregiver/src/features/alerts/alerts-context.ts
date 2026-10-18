import { createContext, useContext } from 'react';
import type { AlertItem } from './alerts-data';

interface AlertsContextValue {
  alerts: AlertItem[];
  markAsRead: (id: string) => void;
  markAllAsRead: () => void;
}

export const AlertsContext = createContext<AlertsContextValue | null>(null);

export const useAlerts = () => {
  const ctx = useContext(AlertsContext);
  if (!ctx) throw new Error('useAlerts must be used within AlertsProvider');
  return ctx;
};
