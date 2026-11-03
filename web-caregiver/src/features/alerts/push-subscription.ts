import { deletePushSubscription, savePushSubscription } from '../../api/pushSubscriptions';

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

// Asks for permission (no prompt once decided), then subscribes this browser and saves the subscription.
// iOS shows the prompt only in an app added to the Home Screen and only after a user gesture.
export const subscribeToPush = async (): Promise<NotificationPermission> => {
  if (!VAPID_PUBLIC_KEY) {
    throw new Error('VITE_VAPID_PUBLIC_KEY is not set');
  }

  const permission = await Notification.requestPermission();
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

// Call before signing out (the request needs the token). The browser keeps its subscription,
// so the next login saves it again for whoever signs in. Never throws, so logout is not blocked
export const unsubscribeFromPush = async (): Promise<void> => {
  if (!isPushSupported()) return;

  try {
    const registration = await navigator.serviceWorker.getRegistration();
    const subscription = await registration?.pushManager.getSubscription();
    if (subscription) await deletePushSubscription(subscription.endpoint);
  } catch (err) {
    console.error('Could not remove the push subscription:', err);
  }
};
