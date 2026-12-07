// Las pruebas de interfaz de la web: la app descarga sus letras de «fuentes/» (en la página real, junto a index.html). Aquí Karma las sirve
// desde la carpeta que genera :web:generarRecursos, y les da tiempo (los 71 módulos tardan).
const fs = require('fs');
const path = require('path');
let raiz = __dirname;
while (!fs.existsSync(path.join(raiz, 'settings.gradle.kts')) && path.dirname(raiz) !== raiz) raiz = path.dirname(raiz);
const fuentes = path.join(raiz, 'web/build/generated/recursos/resources/fuentes');
config.files.push({ pattern: fuentes + '/*', included: false, served: true, watched: false, nocache: true });
config.proxies = Object.assign(config.proxies || {}, { '/fuentes/': '/absolute' + fuentes + '/' });
config.browserNoActivityTimeout = 1200000;
config.browserDisconnectTimeout = 1200000;
config.captureTimeout = 300000;
config.client = Object.assign(config.client || {}, { mocha: { timeout: 1200000 } });
