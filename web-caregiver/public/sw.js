const ICON = '/logo.png';
const DEFAULT_URL = '/powiadomienia';
const DEFAULT_PAYLOAD = { title: 'Grandly', body: 'Masz nowe powiadomienie.' };

// A new worker takes over right away, so clients.navigate() works on tabs opened before it
self.addEventListener('install', () => self.skipWaiting());
self.addEventListener('activate', (event) => event.waitUntil(self.clients.claim()));

// A push may arrive without data or with plain text instead of JSON
const readPayload = (event) => {
  try {
    return { ...DEFAULT_PAYLOAD, ...event.data?.json() };
  } catch {
    return DEFAULT_PAYLOAD;
  }
};

const windowClients = () => self.clients.matchAll({ type: 'window', includeUncontrolled: true });

const handlePush = async (payload) => {
  await self.registration.showNotification(payload.title, {
    body: payload.body,
    icon: ICON,
    data: { url: payload.url ?? DEFAULT_URL },
  });

  const clients = await windowClients();
  clients.forEach((client) => client.postMessage({ type: 'NEW_NOTIFICATION', payload }));
};

self.addEventListener('push', (event) => {
  event.waitUntil(handlePush(readPayload(event)));
});

const openUrl = async (url) => {
  const target = new URL(url, self.location.origin).href;
  const clients = await windowClients();

  const sameUrl = clients.find((client) => client.url === target);
  if (sameUrl) return sameUrl.focus();

  const [client] = clients;
  if (!client) return self.clients.openWindow(target);

  await client.focus();
  return client.navigate(target);
};

self.addEventListener('notificationclick', (event) => {
  event.notification.close();
  event.waitUntil(openUrl(event.notification.data?.url ?? DEFAULT_URL));
});
