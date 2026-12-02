# PROMPT 3 — Auditoría con Claude Code y móvil conectado por USB

> Cómo usarlo: `bash auditoria/auditar_usb.sh` lo hace todo (espera al móvil, lo prepara, ejecuta la
> parte automática, abre Claude Code con este prompt y restaura el móvil al salir). A mano: `/auditar-apk usb`.

---

Audita la app Android de este proyecto en el MÓVIL FÍSICO conectado, contra las especificaciones de
`auditoria/especificaciones/`. Sigue las reglas de `auditoria/CLAUDE_AUDITORIA.md`. No modifiques
código fuente durante la auditoría.

SEGURIDAD (obligatorio en un móvil real)
- Es un teléfono con datos personales. Actúa SOLO dentro de la app auditada.
- Nunca: desinstalar ni borrar datos de otras apps, borrar ficheros, reiniciar, cambiar cuentas del
  sistema, enviar mensajes, llamadas, correos, pagos o publicaciones reales.
- Si la app ya está instalada con otra firma, NO la desinstales: pregúntame (perdería sus datos).
- Usa solo la cuenta de prueba de `auditoria.env`. Si la app pide iniciar sesión con otra cuenta, para.
- El monkey (estrés aleatorio) solo si te lo autorizo expresamente.
- Antes de cambiar ajustes, `20_preparar_dispositivo_usb.sh` guarda los originales; al terminar
  ejecuta SIEMPRE `21_restaurar_dispositivo.sh`, también si la auditoría se interrumpe.
- Si el móvil se bloquea con PIN o la pantalla se apaga, pídeme que lo desbloquee; no intentes
  saltarte el bloqueo.

FASE 0 — Preparación
1. `bash auditoria/scripts/00_comprobar_entorno.sh` y `bash auditoria/scripts/20_preparar_dispositivo_usb.sh`.
   Lee `dispositivo.txt` (marca, modelo, Android, pantalla) y tenlo en cuenta en todo el informe.
2. Lee la configuración, TODAS las especificaciones y el código necesario para entender la app.

FASE 1 — Parte automática
3. `bash auditoria/scripts/ejecutar_auditoria_automatica.sh usb`
   (sin monkey por defecto; con mi autorización añade `--con-monkey`).
4. Revisa `INDICE.md`, `ciclo_vida/` (capturas antes/después), `logs/resumen_errores.txt`,
   `rendimiento/` (los tiempos de un móvil real son los que verá el usuario: compáralos con los
   objetivos de la especificación) y los tests.

FASE 2 — Prueba exploratoria guiada por las especificaciones
5. `bash auditoria/scripts/20_preparar_dispositivo_usb.sh` (si la parte automática ya restauró los
   ajustes) y `bash auditoria/scripts/33_logcat.sh iniciar`. Publica un PLAN DE TIEMPOS (requisito |
   complejidad | estimado, total y hora de fin), separando las pruebas que necesitan acciones mías;
   mide el real de cada requisito en `<sesión>/tiempos_exploratoria.tsv` y avisa si alguno dobla lo estimado.
6. Recorre cada requisito y flujo crítico como en una auditoría en emulador: camino feliz, caminos de
   error, datos límite, Atrás, rotación, muerte del proceso, sin red, permisos, persistencia
   (`31_capturar_estado.sh` para ver, `32_interactuar.sh` para actuar, evidencia de cada fallo y causa en
   el código).
7. Además, lo que solo un móvil real permite comprobar (según lo que use la app):
   - hardware real: cámara, GPS/ubicación real, sensores, biometría, NFC, Bluetooth, vibración;
   - notificaciones push reales y su apertura con la app cerrada;
   - red real: cambio Wi-Fi <-> datos móviles a mitad de una operación, cobertura débil;
   - ahorro de batería y gestor de segundo plano del fabricante (Xiaomi, Samsung, Huawei...): tareas
     programadas, sincronización y alarmas tras dejar el móvil en reposo (`34_ciclo_vida.sh doze`);
   - rendimiento y calentamiento en uso continuo, memoria con muchas apps abiertas;
   - teclado del fabricante, autocompletado y gestor de contraseñas en los formularios;
   - pantalla: muesca/recortes, barra de gestos, tamaño y densidad reales, modo de pantalla dividida.
   Cuando una prueba necesite una acción física (tapar la cámara, salir al exterior para el GPS, recibir
   una llamada), pídemela, dime qué observar y espera a que te confirme.
8. `bash auditoria/scripts/33_logcat.sh parar` y analiza el resumen.

FASE 3 — Cierre
9. `bash auditoria/scripts/35_permisos.sh restaurar` (si cambiaste permisos) y
   `bash auditoria/scripts/21_restaurar_dispositivo.sh`. Comprueba que Wi-Fi y datos están como al principio.
10. `bash auditoria/scripts/40_recoger_evidencias.sh --zip`
11. Escribe `auditoria/INFORME_AUDITORIA.md` (con la sección "Tiempos": estimado frente a real de la parte
    automática y de cada requisito) y `auditoria/MATRIZ_TRAZABILIDAD.csv`, indicando en cada
    fallo si ocurre solo en este modelo/fabricante o también en emulador (si lo has podido comparar).
12. Resumen en el chat: fallos por severidad, críticos y altos, requisitos no verificados, confirmación
    de que el móvil quedó restaurado, y pregúntame si corrijo (`/verificar-correcciones`).
