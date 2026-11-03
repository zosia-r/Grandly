const ICON = '/logo.png';
const ALERTS_URL = '/powiadomienia';
const DEFAULT_TEXT = { title: 'Grandly', body: 'Masz nowe powiadomienie.' };

// A new worker takes over right away, so clients.navigate() works on tabs opened before it
self.addEventListener('install', () => self.skipWaiting());
self.addEventListener('activate', (event) => event.waitUntil(self.clients.claim()));

// The backend sends { alert } in the shape of GET /api/v1/alerts items; null when the push
// has no data, plain text or another shape
const readAlert = (event) => {
  try {
    const alert = event.data?.json()?.alert;
    return alert?.id && alert?.type ? alert : null;
  } catch {
    return null;
  }
};

const seniorName = (alert) => [alert.senior?.first_name, alert.senior?.last_name].filter(Boolean).join(' ');

// Keep in sync with alertTexts in src/features/alerts/alerts-data.tsx
const describeAlert = (alert) => {
  const name = seniorName(alert);
  const task = alert.occurrence?.title;

  switch (alert.type) {
    case 'SOS':
      return { title: `SOS - ${name}`, body: 'Senior potrzebuje pomocy. Sprawdź, co się dzieje.' };
    case 'MISSED_TASK':
      return { title: 'Niewykonane zadanie', body: `${name}: „${task}” nie zostało potwierdzone.` };
    case 'LATE_COMPLETION':
      return { title: 'Zadanie wykonane po czasie', body: `${name}: „${task}” potwierdzono z opóźnieniem.` };
    case 'NO_WAKE_UP':
      return { title: 'Brak porannego przywitania', body: `${name}: brak potwierdzenia, że senior się obudził.` };
    default:
      return DEFAULT_TEXT;
  }
};

const windowClients = () => self.clients.matchAll({ type: 'window', includeUncontrolled: true });

const handlePush = async (alert) => {
  const { title, body } = alert ? describeAlert(alert) : DEFAULT_TEXT;

  await self.registration.showNotification(title, {
    body,
    icon: ICON,
    // The same alert pushed twice (e.g. a retry) replaces its notification instead of adding another
    tag: alert?.id,
    // An SOS stays on screen until the caregiver reacts to it
    requireInteraction: alert?.type === 'SOS',
    data: { url: ALERTS_URL },
  });

  if (!alert) return;
  const clients = await windowClients();
  clients.forEach((client) => client.postMessage({ type: 'NEW_ALERT', alert }));
};

self.addEventListener('push', (event) => {
  event.waitUntil(handlePush(readAlert(event)));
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
  event.waitUntil(openUrl(event.notification.data?.url ?? ALERTS_URL));
});
