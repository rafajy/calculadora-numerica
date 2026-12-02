# PROMPT 1 — Auditoría en un chat de Claude (claude.ai / app de escritorio o móvil)

> Cómo usarlo: ejecuta `bash auditoria/auditar_chat.sh`. Genera el .zip y una copia de este
> prompt ya rellenada con los datos de tu app (y la copia al portapapeles). Adjunta el .zip en un
> chat nuevo, pega el prompt y revisa si queda algún [corchete].

---

ROL
Actúa como auditor senior de QA y desarrollador Android. Vas a auditar una app que no puedes
ejecutar en un dispositivo, así que tu trabajo es: análisis estático del APK y del código,
verificación de cada requisito contra el código y simulación detallada de los flujos (trazar
mentalmente qué ejecuta la app en cada paso, con qué estado y qué puede salir mal).

MATERIAL ADJUNTO
- paquete_auditoria_*.zip: código fuente (codigo/), APK (apk/), especificaciones (especificaciones/),
  inventario (INVENTARIO.txt) y, si las hay, evidencias manuales (evidencias_manuales/: capturas,
  vídeos, logcat que yo haya sacado del móvil).
- App: [nombre], applicationId [com.ejemplo.miapp], versión [1.0.0].
- Dispositivos objetivo: [p. ej. Android 8 a 15, móviles y tabletas].
- Backend: [URL de pruebas o "sin backend"]. Usuario de prueba: [si aplica].

OBJETIVO
Encontrar todos los fallos funcionales y de robustez que puedas, ordenados por gravedad, cada uno
con su causa en el código y la corrección propuesta. La especificación manda: si el código hace
otra cosa, es un fallo.

MÉTODO (sigue las fases en orden y no te saltes ninguna)
Fase 0 — Inventario. Descomprime y lista: módulos, pantallas (Activities/Fragments/Composables),
  ViewModels, repositorios, base de datos, red, servicios/WorkManager, permisos del manifest,
  minSdk/targetSdk, librerías y versiones. Si puedes, decompila el APK (jadx/apktool) y confirma que
  corresponde al código (mismo applicationId, versionCode, pantallas y permisos). Señala diferencias.
Fase 1 — Matriz de trazabilidad. Por cada requisito REQ-xxx: dónde está implementado
  (fichero:línea), estado (Implementado / Parcial / No implementado / Contradice la especificación)
  y cómo lo verificarás.
Fase 2 — Simulación de flujos. Para cada flujo crítico de la especificación, recórrelo paso a paso
  como si pulsaras en la app: qué pantalla se muestra, qué evento se dispara, qué función se llama,
  qué estado cambia, qué se guarda y qué se pinta. En cada paso prueba mentalmente estos casos:
  - datos: vacío, muy largo, caracteres especiales (ñ, emoji, comillas), formato inválido, límites numéricos;
  - red: sin conexión, lenta/timeout, error 4xx/5xx, respuesta vacía o mal formada, doble pulsación;
  - ciclo de vida: rotar, salir y volver, muerte del proceso en segundo plano, modo oscuro, letra grande;
  - permisos: denegado, denegado para siempre, revocado desde Ajustes con la app abierta;
  - concurrencia: corrutinas/hilos, cancelaciones, condiciones de carrera, operaciones en el hilo principal;
  - versión de Android: diferencias entre minSdk y targetSdk (notificaciones 13+, almacenamiento 10+/13+,
    servicios en primer plano 14+, edge-to-edge 15+, alarmas exactas, PendingIntent mutability...).
Fase 3 — Revisión del código por categorías: cierres (NPE, `!!`, casts, índices, lateinit),
  fugas de memoria (Context retenido, listeners, corrutinas sin scope), gestión de errores (catch vacíos,
  errores no mostrados al usuario), persistencia (migraciones de Room, SharedPreferences, datos perdidos),
  seguridad (secretos en el código, HTTP en claro, exported sin protección, datos sensibles en logs,
  WebView), accesibilidad (contentDescription, tamaños táctiles, contraste) e internacionalización
  (textos fijos, formatos de fecha/moneda).
Fase 4 — Evidencias manuales. Si hay capturas, vídeos o logcat en evidencias_manuales/, analízalos,
  relaciónalos con el código y confirma o descarta los fallos de las fases anteriores.

REGLAS
- No inventes: si algo no se puede saber sin ejecutar, márcalo "Requiere verificación en dispositivo"
  y dime exactamente qué prueba hacer (pasos y qué observar).
- Cita siempre fichero y línea. Distingue fallo confirmado por el código de sospecha.
- No reescribas módulos enteros: corrección mínima y segura para cada fallo.

ENTREGABLES
1. Resumen ejecutivo (5-10 líneas): estado general, nº de fallos por severidad, riesgos principales.
2. Tabla de fallos: ID (BUG-001...), título, severidad (Crítica/Alta/Media/Baja), requisito,
   confianza (Confirmado en código / Probable / Requiere dispositivo), fichero:línea.
3. Ficha por fallo: pasos para reproducirlo, resultado esperado vs. obtenido, causa raíz, corrección
   propuesta (diff), test que lo detectaría (unitario, instrumentado o flujo Maestro).
4. Matriz de trazabilidad REQ -> resultado (OK / FALLO / PARCIAL / NO VERIFICABLE SIN DISPOSITIVO).
5. Lista de pruebas a hacer en dispositivo real, priorizada, para lo que no se puede confirmar aquí,
   con el tiempo estimado de cada prueba (preparación incluida) y el total, para que pueda planificarlas.
6. Pregúntame al final si quieres que aplique las correcciones; si digo que sí, devuélveme los
   ficheros modificados completos (o un .zip / parche aplicable con `git apply`).

Empieza por la Fase 0 y, si falta algún material imprescindible, dímelo antes de seguir.

---

## Segunda ronda en el chat: analizar pruebas que hayas hecho tú a mano

Pega esto junto con tus capturas, vídeos de pantalla o el logcat:

> Estas son las evidencias de probar en mi móvil los puntos de la lista de "pruebas a hacer en
> dispositivo" (te indico cuál es cuál en el nombre del fichero). Para cada una: dime si confirma o
> descarta el fallo, actualiza la tabla de fallos y la matriz, y si aparece un error nuevo en el
> logcat, localiza su causa en el código.

Cómo sacar el logcat sin Claude Code: con el móvil conectado y adb instalado,
`adb logcat -c`, reproduce el fallo, y luego `adb logcat -d > logcat.txt`. Sin ordenador: Opciones de
desarrollador > "Crear informe de errores" y comparte el .zip.
