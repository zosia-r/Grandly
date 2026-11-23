import { deletePushSubscription, savePushSubscription } from '../../api/push-subscriptions';

const VAPID_PUBLIC_KEY: string = import.meta.env.VITE_VAPID_PUBLIC_KEY ?? '';

// False also on an insecure origin (e.g. http://192.168.x.x), where browsers hide the service worker API
export const isPushSupported = (): boolean =>
  'serviceWorker' in navigator && 'PushManager' in window && 'Notification' in window;

// VAPID keys are distributed in the URL-safe Base64 alphabet, usually without padding
export const urlBase64ToUint8Array = (base64Url: string): Uint8Array<ArrayBuffer> => {
  const padded = base64Url.padEnd(Math.ceil(base64Url.length / 4) * 4, '=');
  const raw = atob(padded.replace(/-/g, '+').replace(/_/g, '/'));
  return Uint8Array.from(raw, (char) => char.charCodeAt(0));
};

export const subscribeToPush = async (): Promise<NotificationPermission> => {
  if (!VAPID_PUBLIC_KEY) {
    throw new Error('VITE_VAPID_PUBLIC_KEY is not set');
  }

  const permission =
    Notification.permission === 'default' ? await Notification.requestPermission() : Notification.permission;
  if (permission !== 'granted') return permission;

  await navigator.serviceWorker.register('/sw.js');
  const { pushManager } = await navigator.serviceWorker.ready;

  const subscription =
    (await pushManager.getSubscription()) ??
    (await pushManager.subscribe({
      userVisibleOnly: true,
      applicationServerKey: urlBase64ToUint8Array(VAPID_PUBLIC_KEY),
    }));

  await savePushSubscription(subscription);
  return permission;
};

const getBrowserSubscription = async (): Promise<PushSubscription | null> => {
  const registration = await navigator.serviceWorker.getRegistration();
  return (await registration?.pushManager.getSubscription()) ?? null;
};

export const hasPushSubscription = async (): Promise<boolean> =>
  isPushSupported() && (await getBrowserSubscription()) !== null;

export const unsubscribeFromPush = async ({ forget = false } = {}): Promise<void> => {
  if (!isPushSupported()) return;

  try {
    const subscription = await getBrowserSubscription();
    if (!subscription) return;
    await deletePushSubscription(subscription.endpoint);
    if (forget) await subscription.unsubscribe();
  } catch (err) {
    console.error('Could not remove the push subscription:', err);
  }
};
