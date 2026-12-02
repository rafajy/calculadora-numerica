# PROMPT 2 — Auditoría con Claude Code y emulador

> Cómo usarlo: `bash auditoria/auditar_emulador.sh` lo hace todo y abre Claude Code con este
> prompt (indicándole que la parte automática ya está hecha). A mano: `claude` y `/auditar-apk emulador`.

---

Audita la app Android de este proyecto en un emulador, contra las especificaciones de
`auditoria/especificaciones/`. Sigue las reglas de `auditoria/CLAUDE_AUDITORIA.md`. No modifiques
código fuente durante la auditoría.

FASE 0 — Preparación
1. `bash auditoria/scripts/00_comprobar_entorno.sh`. Si falta algo obligatorio, dime qué instalar y para.
2. Lee la configuración (`auditoria/config/auditoria.env`) y TODAS las especificaciones. Construye la
   lista de requisitos y flujos críticos. Si algo es ambiguo, anótalo como DUDA (pregunta al final o
   antes, si bloquea).
3. Lee el código lo suficiente para entender la arquitectura, las pantallas y la navegación. Anota los
   puntos de riesgo que veas (los comprobarás en el dispositivo).
4. Si no hay emulador creado: `bash auditoria/scripts/10_crear_emulador.sh`. Arráncalo con
   `bash auditoria/scripts/11_arrancar_emulador.sh --limpio`.

FASE 1 — Parte automática
5. `bash auditoria/scripts/ejecutar_auditoria_automatica.sh emulador --no-arrancar`
   (compila, tests, lint, análisis estático, instalación, permisos, ciclo de vida, rendimiento, monkey,
   Maestro y logcat). Tarda varios minutos.
6. Lee `INDICE.md` de la sesión de evidencias y revisa: tests y lint fallidos, hallazgos estáticos,
   `ciclo_vida/resultados.txt` (mira las capturas antes/después con Read: datos perdidos, textos
   cortados, pantallas en blanco), `logs/resumen_errores.txt`, `monkey/`, `rendimiento/`.
   Cada problema confirmado es un BUG con su evidencia.

FASE 2 — Prueba exploratoria guiada por las especificaciones (lo más importante)
7. `bash auditoria/scripts/33_logcat.sh iniciar`. Antes de empezar, publica en el chat un PLAN DE TIEMPOS:
   tabla requisito | complejidad (pasos y caminos alternativos) | tiempo estimado, con el total y la hora
   aproximada de fin. Usa como referencia los tiempos reales de tiempos.txt de la parte automática.
   Mide el tiempo real de cada requisito (`date +%s` al empezar y al terminar) y añádelo a
   `<sesión>/tiempos_exploratoria.tsv` (requisito, estimado_s, real_s, resultado). Si un requisito
   supera el doble de lo estimado, dilo y explica por qué antes de seguir.
8. Para CADA requisito y flujo crítico, en orden de prioridad:
   a. Lleva la app al punto de partida (`30_instalar_lanzar.sh --no-instalar`, o `--limpio` si el
      requisito trata del primer uso).
   b. Ejecuta el camino feliz con `32_interactuar.sh` y mira la pantalla con `31_capturar_estado.sh`
      tras cada paso. Compara con el criterio de aceptación literal.
   c. Ejecuta los caminos alternativos y de error: campos vacíos, datos inválidos y límite, texto muy
      largo, doble pulsación rápida, botón Atrás a mitad del flujo, rotación a mitad del flujo
      (`34_ciclo_vida.sh rotacion`), muerte del proceso a mitad (`34_ciclo_vida.sh muerte`), sin red a
      mitad (`34_ciclo_vida.sh red`), permisos denegados en la función que los usa (`35_permisos.sh`).
   d. Verifica la persistencia: cierra la app (`adb shell am force-stop`), vuelve a abrirla y comprueba
      que los datos siguen ahí.
   e. Si encuentras un fallo: reprodúcelo otra vez, guarda la evidencia, consulta
      `33_logcat.sh errores`, localiza la causa en el código (fichero:línea) y sigue con el siguiente.
   f. Marca el resultado del requisito en la matriz.
9. Accesibilidad básica: elementos tocables sin texto ni content-desc (columna vacía en la tabla de
   31_capturar_estado), tamaños táctiles menores de 48 dp, textos cortados con letra al 200 %.
10. Si la especificación incluye una versión mínima de Android, repite los flujos críticos en un segundo
    emulador con esa versión: `10_crear_emulador.sh <API> auditoria_api<API>` y
    `11_arrancar_emulador.sh auditoria_api<API>` (define DEVICE_SERIAL si hay dos abiertos).
11. `bash auditoria/scripts/33_logcat.sh parar` y revisa el resumen: cualquier excepción o error de la
    app que no hayas visto en pantalla es también un hallazgo.

FASE 3 — Tests automáticos que faltan
12. Para los flujos críticos sin test, crea flujos Maestro en `auditoria/maestro/` (usa las plantillas
    de `auditoria/maestro/plantillas/` y los textos/ids reales que has visto) y ejecútalos con
    `39_maestro.sh`. Esto no es código de la app: sí puedes crearlos.

FASE 4 — Informe
13. `bash auditoria/scripts/40_recoger_evidencias.sh --zip`
14. Escribe `auditoria/INFORME_AUDITORIA.md` (plantilla en `auditoria/plantillas/`) y
    `auditoria/MATRIZ_TRAZABILIDAD.csv` (con tiempo estimado y real por requisito). Incluye la sección
    "Tiempos" del informe: parte automática (tiempos.txt) y exploratoria, estimado frente a real. Cada fallo: ID, severidad, requisito, pasos exactos,
    esperado/obtenido, evidencias (rutas), causa raíz (fichero:línea), corrección propuesta, test de
    regresión propuesto.
15. Dame en el chat un resumen: nº de fallos por severidad, los críticos y altos en una línea cada uno,
    requisitos no verificados y por qué, y pregúntame si quiero que los corrija
    (`/verificar-correcciones`).
