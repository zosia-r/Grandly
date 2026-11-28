import { createContext, useContext } from 'react';
import type { AlertItem } from './alerts-data';
import type { PushStatus } from './usePushNotifications';

interface AlertsContextValue {
  alerts: AlertItem[];
  // Unread alerts in total, also those on pages that are not loaded yet
  unreadCount: number;
  loading: boolean;
  error: string | null;
  hasMore: boolean;
  loadingMore: boolean;
  loadMore: () => void;
  reload: () => void;
  markAsRead: (id: string) => void;
  markAllAsRead: () => void;
  pushStatus: PushStatus;
  enablePush: () => Promise<void>;
  disablePush: () => Promise<void>;
}

export const AlertsContext = createContext<AlertsContextValue | null>(null);

export const useAlerts = () => {
  const ctx = useContext(AlertsContext);
  if (!ctx) throw new Error('useAlerts must be used within AlertsProvider');
  return ctx;
};
