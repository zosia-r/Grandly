const ICON = '/icons/icon-192.png';
const ALERTS_URL = '/powiadomienia';

// The page stores the chosen language here (src/i18n/service-worker-language.ts); the worker has no i18next.
// Texts mirror the alerts namespace of src/i18n/locales
const SETTINGS_CACHE = 'grandly-settings';
const LANGUAGE_ENTRY = '/__language';
const DEFAULT_LANGUAGE = 'pl';

const TEXTS = {
  pl: {
    default: { title: 'Grandly', body: 'Masz nowe powiadomienie.' },
    sos: (name) => ({ title: `SOS - ${name}`, body: 'Senior potrzebuje pomocy. Sprawdź, co się dzieje.' }),
    missedTask: (name, task) => ({ title: 'Niewykonane zadanie', body: `${name}: „${task}” nie zostało potwierdzone.` }),
    lateCompletion: (name, task) => ({ title: 'Zadanie wykonane po czasie', body: `${name}: „${task}” potwierdzono z opóźnieniem.` }),
    noWakeUp: (name) => ({ title: 'Brak porannego przywitania', body: `${name}: brak potwierdzenia, że senior się obudził.` }),
    offline: { title: 'Grandly - brak połączenia', heading: 'Brak połączenia z internetem', text: 'Sprawdź połączenie i spróbuj ponownie.', reload: 'Odśwież' },
  },
  en: {
    default: { title: 'Grandly', body: 'You have a new notification.' },
    sos: (name) => ({ title: `SOS - ${name}`, body: 'The senior needs help. Check what is happening.' }),
    missedTask: (name, task) => ({ title: 'Missed task', body: `${name}: “${task}” was not confirmed.` }),
    lateCompletion: (name, task) => ({ title: 'Task completed late', body: `${name}: “${task}” was confirmed late.` }),
    noWakeUp: (name) => ({ title: 'No morning check-in', body: `${name}: no confirmation that the senior has woken up.` }),
    offline: { title: 'Grandly - no connection', heading: 'No internet connection', text: 'Check your connection and try again.', reload: 'Reload' },
  },
};

const readLanguage = async () => {
  try {
    const cache = await caches.open(SETTINGS_CACHE);
    const language = await (await cache.match(LANGUAGE_ENTRY))?.text();
    return language in TEXTS ? language : DEFAULT_LANGUAGE;
  } catch {
    return DEFAULT_LANGUAGE;
  }
};

self.addEventListener('install', () => self.skipWaiting());
self.addEventListener('activate', (event) => event.waitUntil(self.clients.claim()));

// The installed app (PWA) shows this page instead of the browser's error when there is no network;
// everything else goes straight to the network, so the panel's data is never served stale
const offlinePage = (language) => {
  const text = TEXTS[language].offline;
  return `<!doctype html><html lang="${language}"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1"><title>${text.title}</title></head>
<body style="margin:0;min-height:100vh;display:flex;align-items:center;justify-content:center;font-family:system-ui,sans-serif;background:#F5F5F9;color:#3A1A5C;text-align:center;padding:16px;box-sizing:border-box">
<div><h1 style="font-size:1.4rem">${text.heading}</h1><p>${text.text}</p>
<button onclick="location.reload()" style="margin-top:8px;padding:10px 20px;border:0;border-radius:8px;background:#4A2470;color:#fff;font-size:1rem">${text.reload}</button></div>
</body></html>`;
};

self.addEventListener('fetch', (event) => {
  if (event.request.mode !== 'navigate') return;

  event.respondWith(
    fetch(event.request).catch(
      async () => new Response(offlinePage(await readLanguage()), { headers: { 'Content-Type': 'text/html; charset=utf-8' } }),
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
const describeAlert = (alert, texts) => {
  const name = seniorName(alert);
  const task = alert.occurrence?.title;

  switch (alert.type) {
    case 'SOS':
      return texts.sos(name);
    case 'MISSED_TASK':
      return texts.missedTask(name, task);
    case 'LATE_COMPLETION':
      return texts.lateCompletion(name, task);
    case 'NO_WAKE_UP':
      return texts.noWakeUp(name);
    default:
      return texts.default;
  }
};

const windowClients = () => self.clients.matchAll({ type: 'window', includeUncontrolled: true });

const handlePush = async (alert) => {
  const texts = TEXTS[await readLanguage()];
  const { title, body } = alert ? describeAlert(alert, texts) : texts.default;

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
