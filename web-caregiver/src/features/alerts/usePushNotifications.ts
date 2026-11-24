import { useCallback, useEffect, useState } from 'react';
import { hasPushSubscription, isPushSupported, subscribeToPush, unsubscribeFromPush } from './push-subscription';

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

  const disable = useCallback(async () => {
    await unsubscribeFromPush({ forget: true });
    setStatus('default');
  }, []);

  useEffect(() => {
    if (isPushSupported() && Notification.permission === 'granted') {
      void hasPushSubscription().then((subscribed) => (subscribed ? subscribe() : 'default')).then(setStatus);
    }
  }, []);

  return { status, enable, disable };
};
