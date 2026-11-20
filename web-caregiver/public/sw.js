const ICON = '/icons/icon-192.png';
const ALERTS_URL = '/powiadomienia';
const DEFAULT_TEXT = { title: 'Grandly', body: 'Masz nowe powiadomienie.' };

self.addEventListener('install', () => self.skipWaiting());
self.addEventListener('activate', (event) => event.waitUntil(self.clients.claim()));

// The installed app (PWA) shows this page instead of the browser's error when there is no network;
// everything else goes straight to the network, so the panel's data is never served stale
const OFFLINE_PAGE = `<!doctype html><html lang="pl"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1"><title>Grandly - brak połączenia</title></head>
<body style="margin:0;min-height:100vh;display:flex;align-items:center;justify-content:center;font-family:system-ui,sans-serif;background:#F5F5F9;color:#3A1A5C;text-align:center;padding:16px;box-sizing:border-box">
<div><h1 style="font-size:1.4rem">Brak połączenia z internetem</h1><p>Sprawdź połączenie i spróbuj ponownie.</p>
<button onclick="location.reload()" style="margin-top:8px;padding:10px 20px;border:0;border-radius:8px;background:#4A2470;color:#fff;font-size:1rem">Odśwież</button></div>
</body></html>`;

self.addEventListener('fetch', (event) => {
  if (event.request.mode !== 'navigate') return;

  event.respondWith(
    fetch(event.request).catch(
      () => new Response(OFFLINE_PAGE, { headers: { 'Content-Type': 'text/html; charset=utf-8' } }),
    ),
  );
});

const readAlert = (event) => {
  try {
    const alert = event.data?.json()?.alert;
    return alert?.id && alert?.type ? alert : null;
  } catch {
    return null;
  }
};

const seniorName = (alert) => [alert.senior?.first_name, alert.senior?.last_name].filter(Boolean).join(' ');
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
    tag: alert?.id,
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
