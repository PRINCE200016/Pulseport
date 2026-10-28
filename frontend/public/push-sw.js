/*
 * Web push (#16): imported into the generated service worker (workbox importScripts in
 * vite.config.ts). Shows the notification the server sent and opens its in-app link on click.
 * The payload is JSON: { title, body, url, tag }. Only same-origin paths are opened.
 */
const PUSH_ICON = '/icons/icon-192.png';

const safePath = (url) => {
  try {
    const target = new URL(url || '/', self.location.origin);
    return target.origin === self.location.origin ? target.pathname + target.search + target.hash : '/';
  } catch {
    return '/';
  }
};

self.addEventListener('push', (event) => {
  let data = {};
  try {
    data = event.data ? event.data.json() : {};
  } catch {
    data = { body: event.data ? event.data.text() : '' };
  }
  const title = data.title || 'SYNO';
  event.waitUntil(
    self.registration.showNotification(title, {
      body: data.body || '',
      icon: PUSH_ICON,
      badge: PUSH_ICON,
      tag: data.tag || undefined,
      data: { url: safePath(data.url) },
    }),
  );
});

self.addEventListener('notificationclick', (event) => {
  event.notification.close();
  const path = safePath(event.notification.data && event.notification.data.url);
  event.waitUntil(
    self.clients.matchAll({ type: 'window', includeUncontrolled: true }).then((windows) => {
      const open = windows.find((w) => new URL(w.url).origin === self.location.origin);
      if (open) return open.focus().then((w) => (w || open).navigate(path));
      return self.clients.openWindow(path);
    }),
  );
});
