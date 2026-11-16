import { useCallback, useEffect, useState } from 'react';
import { isPushSupported, subscribeToPush } from './push-subscription';

export type PushStatus = 'unsupported' | 'default' | 'denied' | 'enabled' | 'failed';

const statusOf = (permission: NotificationPermission): PushStatus =>
  permission === 'granted' ? 'enabled' : permission;

const subscribe = async (): Promise<PushStatus> => {
  try {
    return statusOf(await subscribeToPush());
  } catch (err) {
    console.error('Could not enable push notifications:', err);
    return 'failed';
  }
};

export const usePushNotifications = () => {
  const [status, setStatus] = useState<PushStatus>(() =>
    isPushSupported() ? statusOf(Notification.permission) : 'unsupported'
  );

  const enable = useCallback(async () => setStatus(await subscribe()), []);

  useEffect(() => {
    if (isPushSupported() && Notification.permission === 'granted') {
      void subscribe().then(setStatus);
    }
  }, []);

  return { status, enable };
};
