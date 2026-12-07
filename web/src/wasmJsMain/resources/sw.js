// Calculadora Numérica: la app sin conexión. La primera visita (con red) guarda en el navegador todo lo que la página descarga; después se
// abre también sin red. La página y su arranque (index.html, calculadora.js) se buscan primero en la red, para recibir las versiones nuevas;
// el resto (WebAssembly con nombre por contenido, letras, iconos) sale del almacén del navegador.
const ALMACEN = 'calculadora-v1';
const ESENCIALES = ['./', 'index.html', 'calculadora.js', 'manifest.webmanifest', 'iconos/icono-192.png', 'iconos/icono-512.png',
  'fuentes/inter_regular.otf', 'fuentes/inter_medium.otf', 'fuentes/inter_semibold.otf', 'fuentes/inter_bold.otf',
  'fuentes/DejaVuSans.ttf', 'fuentes/DejaVuSans-Bold.ttf', 'fuentes/DejaVuSansMono.ttf'];

self.addEventListener('install', (e) => {
  e.waitUntil(caches.open(ALMACEN).then((c) => c.addAll(ESENCIALES)).then(() => self.skipWaiting()));
});

self.addEventListener('activate', (e) => {
  e.waitUntil(caches.keys().then((ks) => Promise.all(ks.filter((k) => k !== ALMACEN).map((k) => caches.delete(k)))).then(() => self.clients.claim()));
});

function primeroRed(pedido) {
  return fetch(pedido).then((r) => {
    if (r.ok) { const copia = r.clone(); caches.open(ALMACEN).then((c) => c.put(pedido, copia)); }
    return r;
  }).catch(() => caches.match(pedido).then((r) => r || caches.match('index.html')));
}

function primeroAlmacen(pedido) {
  return caches.match(pedido).then((guardado) => guardado || fetch(pedido).then((r) => {
    if (r.ok) { const copia = r.clone(); caches.open(ALMACEN).then((c) => c.put(pedido, copia)); }
    return r;
  }));
}

self.addEventListener('fetch', (e) => {
  const url = new URL(e.request.url);
  if (e.request.method !== 'GET' || url.origin !== self.location.origin) return;
  const ruta = url.pathname;
  const arranque = e.request.mode === 'navigate' || ruta.endsWith('/') || ruta.endsWith('index.html') || ruta.endsWith('calculadora.js');
  e.respondWith(arranque ? primeroRed(e.request) : primeroAlmacen(e.request));
});
