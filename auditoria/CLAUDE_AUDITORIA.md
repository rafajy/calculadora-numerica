# Instrucciones de auditoría funcional (para Claude Code)

Este proyecto contiene un kit de auditoría en `auditoria/`. Cuando se te pida auditar,
probar o verificar la app, sigue estas reglas.

## Fuentes de verdad
- Especificaciones: `auditoria/especificaciones/` (requisitos con ID `REQ-xxx`). Son la referencia:
  todo lo que contradiga una especificación es un fallo, aunque "funcione".
- Configuración: `auditoria/config/auditoria.env` (APP_ID, APK, variante, emulador, datos de prueba).
- Si una especificación es ambigua o contradice el código, anótalo como **DUDA** y pregunta; no inventes el comportamiento esperado.

## Cómo ves y manejas el dispositivo
- **Ver**: `bash auditoria/scripts/31_capturar_estado.sh <etiqueta>` → imprime la actividad visible y una
  tabla de elementos con su centro `x,y`. Abre el PNG que indica con la herramienta Read para mirarlo.
- **Actuar**: `bash auditoria/scripts/32_interactuar.sh <accion> ...` (texto | id | desc | xy | largo |
  escribir | borrar | tecla | deslizar | esperar | abrir | enlace). Añade `--captura` para ver el resultado.
- Prefiere tocar por `texto`, `id` o `desc`. Usa `xy` solo si no hay jerarquía (Flutter, juegos, WebView),
  calculando coordenadas en píxeles reales (`wm size`), no en los de la imagen reducida.
- Después de CADA acción relevante comprueba: app viva, pantalla esperada, sin diálogos de error.
- `adb shell input text` no admite ñ ni tildes: usa datos de prueba ASCII o ADBKeyBoard.

## Scripts disponibles
Scripts de modo (en `auditoria/`, los lanza el usuario; encadenan los demás y te abren con la parte
automática ya hecha): `auditar_chat.sh`, `auditar_emulador.sh`, `auditar_usb.sh`.
Si el mensaje inicial te dice que la parte automática ya se ejecutó y dónde están las evidencias,
no la repitas. Auxiliares (en `auditoria/scripts/`):

| Script | Uso |
|---|---|
| 00_comprobar_entorno.sh | herramientas y dispositivos |
| 02_analisis_estatico.sh | manifest, permisos, firma, patrones de riesgo |
| 10/11 crear/arrancar emulador | `11_arrancar_emulador.sh [avd] [--limpio] [--sin-ventana]` |
| 20/21 preparar/restaurar móvil USB | guardan y devuelven los ajustes originales |
| 30_instalar_lanzar.sh | `[--limpio] [--conceder-permisos] [--no-instalar]` |
| 31_capturar_estado.sh / 32_interactuar.sh | ojos y manos |
| 33_logcat.sh | `iniciar` / `parar` / `errores` |
| 34_ciclo_vida.sh | rotacion fondo muerte oscuro fuente red pantalla doze todas |
| 35_permisos.sh | listar / probar-denegacion / restaurar / revocar / conceder |
| 36_monkey.sh | estrés aleatorio `[eventos] [semilla] [--si]` |
| 37_rendimiento.sh | arranque, fluidez, memoria |
| 38_tests_gradle.sh | compilar / unit / lint / instrumentados / todos |
| 39_maestro.sh | flujos E2E en `auditoria/maestro/` |
| 40_recoger_evidencias.sh | índice final `[--bugreport] [--zip]` |
| ejecutar_auditoria_automatica.sh | todo lo automático: `emulador` o `usb` |

## Reglas de trabajo
1. **Fase de auditoría = solo lectura del código.** No modifiques código fuente hasta que el usuario
   apruebe el informe, salvo que pida expresamente "audita y corrige".
2. **Graba logcat** (`33_logcat.sh iniciar`) antes de probar y páralo al final.
3. **Un fallo solo cuenta si lo has reproducido** (idealmente 2 veces) y tiene evidencia: captura,
   fragmento de logcat o salida de comando. Si no se reproduce, clasifícalo como "intermitente".
4. **Busca la causa raíz en el código** (fichero:línea) para cada fallo y propón la corrección mínima.
5. **No toques nada fuera de la app**: nunca desinstales otras apps, no borres ficheros del dispositivo,
   no cambies ajustes sin restaurarlos (`21_restaurar_dispositivo.sh`), no uses `adb reboot`.
6. **Móvil físico**: solo cuentas de prueba; no envíes mensajes, pagos, publicaciones ni correos reales;
   el monkey solo con permiso explícito.
7. Si la app no compila o no instala, detente, informa y propón cómo resolverlo antes de seguir.

## Severidad
- **Crítica**: cierre inesperado, pérdida o corrupción de datos, fallo de seguridad, flujo principal imposible.
- **Alta**: requisito incumplido sin alternativa, ANR, pantalla bloqueada, datos incorrectos mostrados.
- **Media**: requisito cumplido parcialmente, error recuperable, rendimiento fuera de objetivo, estado perdido al rotar/volver.
- **Baja**: texto cortado, estilo, accesibilidad menor, mensaje poco claro.

## Entregables
- Informe: `auditoria/INFORME_AUDITORIA.md` siguiendo `auditoria/plantillas/INFORME_FALLOS_PLANTILLA.md`.
- Matriz: `auditoria/MATRIZ_TRAZABILIDAD.csv` (cada REQ con su resultado: OK / FALLO / BLOQUEADO / NO PROBADO).
- IDs de fallo: `BUG-001`, `BUG-002`… Referencia siempre las evidencias por su ruta.
- **Tiempos**: antes de la prueba exploratoria, publica un plan con el tiempo estimado por requisito y el
  total; mide el real (`date +%s`) en `<sesión>/tiempos_exploratoria.tsv`; el informe incluye la sección
  "Tiempos" (parte automática según `<sesión>/tiempos.txt` y exploratoria, estimado frente a real).
  Para estimar, usa como referencia los tiempos reales de sesiones anteriores en `auditoria/evidencias/`.

## Corrección (cuando se pida)
- Una rama o commit por fallo, mensaje `fix(BUG-00X): ...`.
- Añade un test que falle antes y pase después (unitario, instrumentado o flujo Maestro).
- Recompila (`38_tests_gradle.sh compilar`), reinstala (`30_instalar_lanzar.sh`), repite los pasos del fallo
  y una regresión rápida de los flujos críticos. Actualiza el estado en el informe a "Corregido y verificado".
