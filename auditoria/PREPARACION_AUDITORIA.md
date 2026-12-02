# Preparación de la auditoría funcional

**Calculadora Numérica**, `es.rafael.calcnumerica.nativa`, commit f55fd4d. Preparado el 2026-11-28 siguiendo `auditoria.txt` y `auditoria/CLAUDE_AUDITORIA.md`.

**Aún no se ha auditado nada.** El código de la app no se ha tocado. Solo se han reunido, generado y comprobado los ficheros.

## 1. Ficheros necesarios

| Fichero | Estado | Ruta | Observaciones |
|---|---|---|---|
| Script del modo chat | OK | `auditoria/auditar_chat.sh` | Ejecutable |
| Script del modo emulador | OK | `auditoria/auditar_emulador.sh` | Ejecutable |
| Script del modo USB | OK | `auditoria/auditar_usb.sh` | Ejecutable. **Ver los avisos de la sección 4.3** |
| Scripts auxiliares | OK | `auditoria/scripts/` | 19 scripts, más `comun.sh` y `lib_modos.sh` |
| Prompts | OK | `auditoria/prompts/` | `PROMPT_1` a `PROMPT_4` |
| Permisos de Claude Code | OK | `.claude/settings.json` | Listas allow/ask/deny del kit. No existe `.claude/settings.auditoria.json`, así que no había nada que fusionar ni borrar |
| Skills | OK | `.claude/skills/` | `auditar-apk` y `verificar-correcciones` |
| Importación en `CLAUDE.md` | GENERADO | `CLAUDE.md` (al final) | Se añadió la sección «Auditoría funcional» con `@auditoria/CLAUDE_AUDITORIA.md`. No se borró nada |
| `.gitignore` | GENERADO | `.gitignore` (al final) | Se añadieron `auditoria/evidencias/`, `auditoria/paquete_chat/` y `auditoria/config/auditoria.env` |
| Configuración | GENERADO | `auditoria/config/auditoria.env` | Hecha a partir del `.ejemplo`, con los valores de la tabla siguiente. Ignorada por git |
| APK a auditar | OK (compilada hoy) | `app/build/outputs/apk/medicion/app-medicion.apk` | 6,8 MB. Variante `medicion`: R8 y reducción de recursos como release, con firma de depuración. Es la que tienes en el móvil |
| Mapping de R8 | OK | `app/build/outputs/mapping/medicion/mapping.txt` | 114 MB. Sirve para desofuscar trazas con `retrace` |
| APK de depuración | OK (compilada hoy) | `app/build/outputs/apk/debug/app-debug.apk` | Sin R8. La usan los tests del kit |
| Especificaciones (borrador) | GENERADO | `auditoria/especificaciones/ESPECIFICACIONES_BORRADOR.md` | 149 requisitos (REQ-001 a REQ-205), 13 flujos y 15 RNF, con fallos conocidos y datos de prueba. **Hay que validarlo** (sección 2) |
| SPEC original | GENERADO (copia) | `auditoria/especificaciones/SPEC_original.md` | Copia literal de `SPEC.md` |
| Pedidos de la conversación | GENERADO | `auditoria/especificaciones/PEDIDOS_CONVERSACION.md` | Tus 299 mensajes, numerados como en el borrador («msj. N»); el 20 fue una interrupción |
| Datos de prueba | GENERADO | `auditoria/especificaciones/datos_prueba/` | 6 CSV, 1 TXT de expresiones, `bcsstk01.mtx` y un `LEEME.md`. Están dentro de `especificaciones/` para que también entren en el paquete del chat |
| Proyecto JSON de prueba | PENDIENTE | — | Se exporta desde la propia app en el FLUJO-04; no conviene fabricarlo a mano |
| Ficheros de prueba dentro del dispositivo | PENDIENTE | `/sdcard/Download/auditoria/` | Hace falta `adb push`, que el kit pide confirmar |
| Flujos de Maestro | PENDIENTE (opcional) | `auditoria/maestro/` | Maestro no está instalado. `00_arranque_limpio.yaml` es genérico y **borra los datos de la app** (`clearState`) |
| Plantillas de informe y matriz | OK | `auditoria/plantillas/` | Se rellenan durante la auditoría |

**Valores de `auditoria.env`:**

| Variable | Valor | De dónde sale |
|---|---|---|
| `APP_ID` | `es.rafael.calcnumerica.nativa` | `app/build.gradle.kts`, sin sufijo en ninguna variante |
| `MAIN_ACTIVITY` | vacío | La de LAUNCHER es `.MainActivity` y el kit la detecta sola |
| `GRADLE_MODULE` / `GRADLE_VARIANT` | `app` / `Debug` | `testMedicionUnitTest` y `connectedMedicionAndroidTest` no existen; con `Medicion`, los tests del kit fallarían |
| `APK_PATH` | `app/build/outputs/apk/medicion/app-medicion.apk` | Así se audita la APK con R8. **Con `APK_PATH`, el kit no recompila** (sección 4) |
| `AVD_NAME` / `AVD_API` | `api37` / `37` | El emulador que ya tienes (targetSdk 37). Con otro nombre, el kit crearía otro AVD y descargaría 1–2 GB |
| `JAVA_HOME` | `~/.local/share/jdks/temurin-21.0.13+9` | `/usr/bin/java` es solo un JRE y `./gradlew` falla sin esto (lo comprobé). `comun.sh` carga el `.env`, así que todos los scripts lo heredan |
| `TEST_USER` / `TEST_PASSWORD` / `BACKEND_PRUEBAS` | vacíos (**NO APLICA**) | No hay inicio de sesión ni backend. Busqué en el README (no existe), en `docs/` (no existe), en los `.md`, en los ficheros de entorno y en BuildConfig: no hay URL ni credenciales |
| `DEVICE_SERIAL` | vacío | Con varios dispositivos conectados, usa `--serial` en el modo USB |

**Datos de la APK** (aapt2 y apksigner):

| Dato | Valor |
|---|---|
| minSdk / targetSdk / compileSdk | 24 / 37 / 37 |
| versionName / versionCode | 1.0.0 / 1 |
| Permisos | Solo `es.rafael.calcnumerica.nativa.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`, de nivel firma, que añade AndroidX. Sin `INTERNET` ni permisos peligrosos |
| Componentes exportados | `MainActivity` (MAIN/LAUNCHER) y `androidx.profileinstaller.ProfileInstallReceiver` (protegido por `android.permission.DUMP`) |
| Componentes no exportados | `androidx.startup.InitializationProvider` y `androidx.room.MultiInstanceInvalidationService` |
| Otros | `allowBackup=false`. Firma v2 con el certificado de depuración (`CN=Android Debug`). Código nativo para las 4 ABI (de AndroidX) |

## 2. Datos que necesito que me des o valides

**Credenciales:** ninguna. **Confirmado el 2026-11-28: no hay cuentas.**

**APK:** se audita la `medicion`. La `release` firmada se pedirá cuando la `medicion` esté auditada (decidido el 2026-11-28).

**Antes de auditar, valida el borrador de especificaciones.** Va por orden de importancia:

1. **Los 9 puntos marcados `[DUDA]`:**

   | Punto | Requisito | Lo que hay que decidir |
   |---|---|---|
   | 1 | REQ-009 | «320 px» de SPEC, leído como 320 dp |
   | 2 | REQ-024 | `0.1+0.2` = 0,30000000000000004 |
   | 3 | REQ-032 | Variables «vivas» (si cambia `a`, cambia `b`) |
   | 4 | REQ-035 | «Guardar en variable» en los 81 módulos |
   | 5 | REQ-082 | La vista por campo pone toda la app en Avanzado |
   | 6 | FC-01 | El botón de rotación sugerida del POCO |
   | 7 | FC-09 | `matnorm(A, 0)` como norma ∞ |
   | 8 | FC-10 | versionCode 1 sin cambiar |
   | 9 | — | Cualquier otro punto que veas dudoso |

2. **`[PLAN — aprobado por silencio, msj. 46]`:** decisiones mías del `PLAN.md` que diste por buenas con tu regla del silencio. Son los límites de 30 s y 10⁷ evaluaciones, `allowBackup=false`, las propuestas en los errores, el historial de 5 cálculos, los tamaños de toque, etc. Si alguna no te vale, la auditoría la daría por correcta.
3. **`[DEDUCIDO DEL CÓDIGO – VALIDAR]`:** el inventario de pantallas y algunos detalles (el interruptor «Hist.», «Abrir en…», los accesos directos y la versión).
4. **`[criterios: PLAN — VALIDAR]`:** los 54 módulos de las fases 17 a 28 (REQ-110 a REQ-163). Cada uno tiene ya sus propios criterios de aceptación (de 2 a 5, con los valores esperados), tomados de los casos de referencia de su fase, además del criterio común REQ-100. La fase 28 sale de la sección «OPCIONAL» de `modulos_nuevos.txt` (msj. 248).
5. **`[PROPUESTO – VALIDAR]`:** los RNF que nadie pidió. Arranque en frío < 2 s en el Xiaomi, proceso muerto, cancelar el selector, fuente al 200 % y seguridad en logcat.

## 3. Herramientas que faltan

`00_comprobar_entorno.sh` da «Entorno listo para auditar». Obligatorias: todas presentes (adb y java). Del SDK: emulator, sdkmanager, avdmanager, apkanalyzer, aapt2 y apksigner. También zip y python3. Hay 2 AVD (api24 y api37) con sus imágenes. Están conectados el móvil BQNNJF5PBIHQCY4L y los emuladores 5554 y 5556.

| Herramienta | Estado | Para qué | Cómo instalarla |
|---|---|---|---|
| `jadx` | Falta (opcional) | Decompilar la APK en el análisis estático | `sudo apt install jadx` si tu Debian lo tiene; si no, el zip de https://github.com/skylot/jadx/releases descomprimido en `~/.local/opt/jadx` y su `bin` en el PATH |
| `maestro` | Falta (opcional) | Flujos E2E de `auditoria/maestro/` | `curl -fsSL https://get.maestro.mobile.dev \| bash` (necesita Java 17 o posterior; usa el `JAVA_HOME` de arriba). Antes, adapta `00_arranque_limpio.yaml` (sección 4.3) |
| JDK del sistema | Opcional | Para que `./gradlew` funcione sin `JAVA_HOME` | `sudo apt install openjdk-21-jdk` (el kit ya funciona con el `JAVA_HOME` del `.env`) |
| `claude` | OK | Los modos emulador y USB abren Claude Code | Versión 2.1.332 en `~/.local/bin/claude` |

## 4. Órdenes para lanzar cada modalidad

Todas se lanzan desde la raíz del proyecto (`cd ~/Documentos/calculadora-numerica`).

**Siempre antes:** como `APK_PATH` está fijado, recompila la APK si has cambiado algo:
```bash
export JAVA_HOME=~/.local/share/jdks/temurin-21.0.13+9 && ./gradlew :app:assembleMedicion
```

### 4.1 Chat (sin dispositivo)
```bash
bash auditoria/auditar_chat.sh
```
Prepara un `.zip` en `auditoria/paquete_chat/` con el código y la APK. Excluye `local.properties`, los keystores y `auditoria.env`. Incluye las especificaciones con los datos de prueba, y deja el prompt en el portapapeles. Unos 5 minutos. Si el zip pesa demasiado, añade `--sin-apk`.

### 4.2 Emulador
```bash
bash auditoria/auditar_emulador.sh --sin-gradle
```
- Usa el AVD `api37`, que ya está en marcha en `emulator-5554`.
- `--sin-gradle` evita repetir las 569 pruebas instrumentadas (unas 2 h). Pasaron hoy, 569/569, en API 37 y en API 24.
- Si quieres que el kit las repita, quita `--sin-gradle`.
- Parte automática: unos 30–45 minutos.
- Para repetir la parte automática en API 24 con tu AVD (sin crear otro): `AVD_NAME=api24 AVD_API=24 bash auditoria/auditar_emulador.sh --sin-gradle --solo-automatica`. No uses `--tambien-minsdk`: crearía `auditoria_api24` y descargaría otra imagen.

### 4.3 Móvil por USB
```bash
bash auditoria/auditar_usb.sh --serial BQNNJF5PBIHQCY4L --sin-gradle
```
**Avisos importantes. El móvil tiene tus datos reales de la app (proyectos, variables, funciones…):**
- **`--sin-gradle` es obligatorio.** Sin él, el kit ejecutaría las pruebas instrumentadas en tu móvil, y tu norma es no hacerlo nunca. Además, esas pruebas borran los datos de la app.
- **No uses `--limpio`** (hace `pm clear`: borra todos los datos de la app) **ni `--con-monkey`** (pulsa al azar y podría borrar proyectos).
- **Si instalas Maestro, no lo uses con el móvil** hasta cambiar `00_arranque_limpio.yaml`. Con Maestro instalado, el modo USB ejecuta ese flujo, que lleva `clearState: true` y borraría los datos.
- **Antes, exporta tus proyectos a JSON** desde la app (Proyectos → Exportar), como copia de seguridad.
- El kit guarda los ajustes de animaciones y de pantalla encendida, los pone a 0 y los restaura al salir (también con Ctrl+C).
- La prueba de «red» apaga y enciende la conexión del móvil un momento.

## 5. Comprobación de secretos

- **No hay keystores, `.env`, `.p12`, `.pem` ni `.key` en el proyecto.** `keystore.properties` no existe; solo `keystore.properties.ejemplo`, sin datos. La firma de publicación lee un fichero externo (`-PpropiedadesFirma`).
- **No hay claves ni contraseñas en el código.** Las coincidencias de «token» son del analizador de expresiones.
- Tu correo no aparece en ningún fichero que se vaya a compartir.
- `local.properties` solo tiene `sdk.dir`. `auditoria.env` no tiene datos sensibles. Los dos están ignorados por git y excluidos del paquete del chat.
- **Conclusión: no hay secretos de producción en lo que se va a compartir.**
- Nota: al comprobar el kit, `38_tests_gradle.sh compilar` dejó `auditoria/evidencias/20261128_141035_manual/` (783 pruebas unitarias, 0 fallos). Está ignorado por git y puedes borrarlo.
