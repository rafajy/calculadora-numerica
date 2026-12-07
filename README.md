# Calculadora Numérica

Calculadora científica y de métodos numéricos, con gráficas 2D y 3D, informes en PDF y más de 70 herramientas de matemáticas, física,
química y biología: raíces, derivadas, integrales, matrices, sistemas, interpolación, ecuaciones diferenciales (ordinarias, en derivadas
parciales, de contorno), Fourier y Laplace, optimización, estadística, finanzas, circuitos, óptica, cinética química, epidemias…

Cada resultado dice cómo se ha obtenido: valor, error estimado, residuo, iteraciones y criterio de parada. Si un método no converge, lo dice
en lugar de dar un número falso. Todo funciona **sin Internet**: la app no tiene permiso de red.

## Descargar

En [Releases](../../releases) está la última versión en tres formas:

| Archivo | Para | Cómo se usa |
|---|---|---|
| `calculadora-numerica-<versión>.apk` | Android 7.0 o posterior | Ábrelo en el móvil y acepta instalar apps de este origen. |
| `calculadora-numerica_<versión>_amd64.deb` | Linux (Debian, Ubuntu, Mint…) de 64 bits | `sudo apt install ./calculadora-numerica_<versión>_amd64.deb` |
| `calculadora-numerica-<versión>.html` | Cualquier ordenador con un navegador actual | Ábrelo con doble clic. No necesita servidor ni instalación. |

El archivo `.html` necesita Chrome, Edge u Opera 119 o posterior, Firefox 120 o posterior, o Safari 18.2 o posterior (WebAssembly con
recolección de memoria). Guarda los datos en el navegador (IndexedDB). En Ajustes → «La app y este navegador» → «Tus datos» se pueden
guardar también en un archivo propio: en Chrome, Edge y Opera se reescribe solo tras cada cambio, y en cualquier navegador se puede
descargar y cargar una copia.

`SHA256SUMS.txt` tiene las sumas de comprobación: `sha256sum -c SHA256SUMS.txt`.

## Compilar

Hace falta el JDK 21. Android necesita además el SDK de Android, con su ruta en `local.properties` (`sdk.dir=…`).

```bash
./gradlew :core:test          # pruebas del motor numérico
./gradlew test                # todas las pruebas en la JVM
./gradlew assembleDebug       # APK de depuración: app/build/outputs/apk/debug/
./gradlew :escritorio:run     # la versión de ordenador
web/servir.sh                 # la versión web en http://localhost:8080
./gradlew versiones           # las tres versiones de publicación en versiones/<versión>/
```

La APK de publicación se firma con los datos de `keystore.properties`, que no está en el repositorio; el modelo es
`keystore.properties.ejemplo`. Sin ese archivo, la APK de publicación sale sin firmar (`app-release-unsigned.apk`) y `./gradlew versiones` se detiene. El número de versión está en
`gradle.properties` (`calculadora.version` y `calculadora.codigo`) y es el mismo para las tres versiones.

## Estructura

| Carpeta | Contenido |
|---|---|
| `core/` | El motor: todos los métodos numéricos, en Kotlin puro (sin Android), con sus pruebas. |
| `app/` | La app de Android (Jetpack Compose, Material 3). Su interfaz es también la de ordenador y la web. |
| `escritorio/` | La versión de ordenador (Compose Multiplatform): compila la interfaz de `app/` y genera el `.deb`. |
| `core-web/`, `web/` | La versión web (Kotlin/Wasm): el motor y la interfaz compilados para el navegador. |
| `flujo/` | Pruebas de caja negra de la APK optimizada (UiAutomator): la manejan como una persona desde otro proceso. |
| `auditoria/` | Especificaciones (`REQ-xxx`), guiones de prueba en dispositivo y matriz de trazabilidad. |
| `tools/` | Valores de referencia de alta precisión (mpmath) para las pruebas. |

`SPEC.md` es la especificación funcional y `PLAN.md`, el plan por fases con lo hecho en cada una.

## Licencias de terceros

- Kotlin, kotlinx (coroutines, serialization), AndroidX (Compose, Room, Navigation, Lifecycle) y Compose Multiplatform: Apache 2.0.
- Apache PDFBox (versión de ordenador) y kotlin-multiplatform-bignum (versión web): Apache 2.0.
- Letras Inter: SIL Open Font License 1.1. Letras DejaVu: licencia de Bitstream Vera y dominio público.
  Sus textos van con la app (`app/src/main/assets/licencias/`, `escritorio/src/main/resources/fuentes-pdf/`).

## Licencia

[Creative Commons Reconocimiento-NoComercial 4.0 (CC BY-NC 4.0)](LICENSE)
([en español](https://creativecommons.org/licenses/by-nc/4.0/legalcode.es)):

- **Se puede** usar, copiar, modificar y compartir, también modificada.
- **No se puede vender** ni usar con fines comerciales.
- **Siempre hay que citar al autor**: «Calculadora Numérica, de Rafael Yáñez (https://github.com/rafajy/calculadora-numerica)», con la
  licencia y su enlace, e indicando si se ha modificado.

Las bibliotecas y letras de terceros conservan sus licencias (véase [NOTICE](NOTICE)).
