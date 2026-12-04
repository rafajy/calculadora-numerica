# Paquete para que un agente externo proponga mejoras de la interfaz

Generado el __FECHA__ a partir de la versión __VERSION__ (commit `__COMMIT__`).
Carpeta: `__CARPETA__`

**El encargo al agente es solo de interfaz y usabilidad**: que la app sea más atractiva a la vista y más fácil de usar, sin quitar nada de lo
que se puede hacer y sin añadir funciones.

## 1. Qué hay aquí

| Fichero / carpeta | Para quién | Qué es |
|---|---|---|
| `00_LEEME_PRIMERO.md` | tú | Este documento: cómo usar el paquete y cómo volver atrás |
| `01_PROMPT_PARA_EL_AGENTE.md` | el agente | **El prompt que hay que pegarle** (cambiando `<PREFIJO>`) y los mensajes para las rondas siguientes |
| `02_FORMATO_DE_RESPUESTA.md` | el agente | Formato de sus respuestas: A (las 4 propuestas), B (cada ajuste) y C (el paquete final, el que yo leo para aplicar) |
| `03_LA_APP.md` | el agente | Descripción completa de la app y de su interfaz |
| `04_REGLAS_Y_DECISIONES.md` | el agente | Lo que no se puede hacer (no quitar nada, solo interfaz, sin Internet…) y tus decisiones anteriores |
| `05_INDICE_DE_CAPTURAS.md` | el agente | Lista de todas las capturas, agrupadas por pantalla, con su árbol de texto |
| `pantallas_de_referencia/` | los dos | **Las 12 pantallas que el agente debe rediseñar** (P01–P12), tal como están hoy, y sus mosaicos `actual_1.jpg` y `actual_2.jpg` |
| `inventario/` | el agente | Módulos (82), campos (21), componentes comunes, pantallas, ajustes y textos de ayuda, sacados del código |
| `capturas/` | el agente | __N_CAPTURAS__ capturas (JPEG, 1080×2400) de todas las pantallas y módulos, vacíos y con resultado |
| `arboles/` | el agente | Para cada pantalla, sus elementos en texto: etiqueta, texto, estado y medidas en dp |
| `mosaicos/` | el agente | Una imagen por pantalla o módulo con todas sus capturas en miniatura (__N_MOSAICOS__) |
| `textos/strings.xml` | el agente | Todos los textos de la interfaz (__N_TEXTOS__) |
| `documentos/` | el agente | `SPEC.md` (especificación), `ESTUDIO_USABILIDAD.md` (estudio de la fase 30) y la historia de las fases 29–30 del plan |
| `codigo_referencia/` | el agente | Tema visual (colores, tipografía), catálogo, campos y ajustes (Kotlin) |
| `codigo_ui.zip` | el agente (opcional) | El código de la app (`app/src/main`), para agentes que sepan leer Kotlin/Compose |
| `paquete_completo.zip` | el agente | Todo lo anterior en un solo fichero (__TAM_COMPLETO__) |
| `paquete_ligero.zip` / `ligero/` | el agente | Versión reducida (__TAM_LIGERO__): documentos, inventario, árboles, pantallas de referencia y unos 20 mosaicos |
| `respuestas/` | tú → yo | **Aquí guardas lo que te devuelva cada agente** |
| `version_actual/` | tú | El APK de la versión actual, para reinstalarla si algo no te gusta |

## 2. Cómo usarlo, paso a paso

### Preparar

1. **Elige el agente** y el paquete según lo que admita. Conviene que **sepa generar imágenes** (o dibujarlas con código y convertirlas en
   PNG):
   - **Agentes que abren .zip, analizan muchos ficheros y crean imágenes** (ChatGPT con análisis de datos e imágenes, Claude con Claude Code
     o con ejecución de código, Gemini en AI Studio…): sube `paquete_completo.zip`. Si además sabe leer código, sube también `codigo_ui.zip`.
   - **Chats con límite de ficheros o de tamaño**: sube `paquete_ligero.zip`. Si tampoco admite .zip, sube los `.md` de `ligero/`, los dos
     mosaicos de `pantallas_de_referencia/` y las imágenes de `ligero/mosaicos/` que te deje.
2. **Abre `01_PROMPT_PARA_EL_AGENTE.md`**, copia el texto entre las dos líneas, cambia `<PREFIJO>` por una letra (A para el primer agente, B
   para el segundo…) y pégalo como primer mensaje junto con el paquete.

### Ronda 1: las 4 propuestas

3. El agente te devuelve **4 propuestas de interfaz** distintas. Cada una tiene su descripción (idea, colores, tipografía, cambios de
   usabilidad, ventajas, inconvenientes) y **dos mosaicos** con 12 pantallas (al menos 10), 6 por mosaico. Así puedes compararlas con
   `pantallas_de_referencia/actual_1.jpg` y `actual_2.jpg`, que retratan las mismas pantallas tal como están hoy.
4. **Opcional:** si quieres mi opinión antes de elegir, guarda su respuesta y sus imágenes en `respuestas/<PREFIJO>/ronda_1/` (el texto como
   `propuestas.md`) y dime «Revisa la ronda 1 de `respuestas/<PREFIJO>/`». Te diré qué veo bien, qué choca con las reglas o con el código y
   cuánto costaría cada propuesta, sin tocar nada.

### Rondas de ajuste

5. **Dile al agente** cuál o cuáles te gustan, qué combinar, qué cambiar y qué descartar. Tienes ejemplos de mensajes al final de
   `01_PROMPT_PARA_EL_AGENTE.md`. Te devolverá la propuesta revisada con sus imágenes. Repite cuantas veces quieras. Si quieres ver más
   pantallas (otro módulo, el nivel Sencillo, el tema oscuro, 130 %, horizontal…), pídeselas.

### Paquete final

6. Cuando estés conforme, escríbele el mensaje de **`PAQUETE FINAL`** (también al final de `01_PROMPT_PARA_EL_AGENTE.md`). Te dará
   `entrega_<PREFIJO>.zip` (o los ficheros por separado) con:
   - `cambios_<PREFIJO>.md`: la versión acordada, partida en cambios pequeños (`A-001`, `A-002`…), cada uno con su ficha e imágenes;
   - `tokens_<PREFIJO>.yaml`: colores, tipografía, formas e iconos exactos;
   - `imagenes/`: cada pantalla suelta y en mosaicos.
7. **Guárdalo** descomprimido en `respuestas/<PREFIJO>/entrega/`, así:
   ```
   respuestas/A/entrega/cambios_A.md
   respuestas/A/entrega/tokens_A.yaml
   respuestas/A/entrega/imagenes/pantallas/P01_calculadora_vacia.png …
   ```
   Si te lo dio como texto en el chat, copia cada bloque en su fichero y guarda las imágenes en `imagenes/pantallas/` con el nombre que te
   indicó.
8. **Dime**: «Revisa la entrega de `respuestas/A/`». Yo:
   - compruebo que cumple las reglas (sobre todo que no quita nada) y que encaja con el código;
   - comparo sus imágenes con las capturas actuales para ver todo lo que cambia, y te aviso si alguna imagen enseña algo que no está escrito;
   - te doy una tabla con cada cambio, mi opinión, el esfuerzo real y los que recomiendo, **sin tocar todavía el código**.
9. **Elige** cuáles aplico («aplícalos todos», «aplica A-001, A-004…» o «aplica el lote 1»). Los aplico por lotes, como ves en el punto 3.
10. **Pruebas en el móvil** y me dices con cuáles te quedas.

Puedes hacer todo esto con varios agentes, cada uno con su letra, y luego pedirme que combine cambios de varias entregas.

## 3. Cómo son reversibles los cambios

Tu versión actual **no se toca** hasta que tú lo digas:

- **Punto de partida marcado.** Antes de aplicar nada, creo la etiqueta `git` `ui-antes-propuestas` en el commit actual, y en
  `version_actual/` está el APK de esta versión.
- **Rama aparte.** Los cambios van a una rama `propuestas-ui`, nunca directamente a `master`.
- **Un commit por cambio.** Cada uno en su commit, `ui(A-004): <título>`, con sus pruebas. Así cada uno se puede quitar o quedarse solo.
- **El aspecto nuevo, como una opción más.** El sistema visual (`A-001`) entra como una paleta o un estilo nuevo en Ajustes, junto a las 6
  paletas actuales. Puedes cambiar entre el aspecto de ahora y el nuevo sin reinstalar, y quedarte con el aspecto nuevo sin los cambios de
  disposición, o al revés.
- **Las dos versiones a la vez en el móvil.** Te daré un APK de prueba con otro nombre («Calculadora (propuestas)») que se instala **junto a**
  la actual, sin sustituirla: puedes compararlas lado a lado. Los datos de una no se mezclan con los de la otra.
- **Lo que es cuestión de gusto, como ajuste.** Si un cambio lo permite, lo dejo como interruptor en Ajustes, para que lo pruebes encendido y
  apagado sin reinstalar.
- **Registro.** Llevo `respuestas/ESTADO.md` con cada cambio: pendiente, aplicado (con su commit), descartado o aceptado.

Y después:

| Quieres… | Me dices… | Qué hago |
|---|---|---|
| quedarte con **todos** | «Pasa los cambios a master» | Uno la rama con `master` |
| quedarte con **unos pocos** | «Quédate con A-001, A-004 y B-002» | Llevo solo esos commits a `master`; el resto se queda en la rama, por si cambias de idea |
| quitar **uno** ya aplicado | «Quita A-004» | Deshago su commit (`git revert`), sin tocar los demás |
| volver a **la versión de ahora** | «Vuelve a la versión anterior» | `master` sigue igual; si ya habíamos pasado algo, vuelvo a `ui-antes-propuestas`. En el móvil, basta desinstalar el APK de prueba (o reinstalar `version_actual/`) |

## 4. Cómo volver a generar el paquete

Si cambia la app y quieres capturas nuevas:

```
bash auditoria/scripts/agente_interfaz/50_paquete_agente_interfaz.sh --capturar
```

Hace falta un emulador Android 8 o posterior encendido (por omisión `emulator-5562`; otro con `ANDROID_SERIAL=…`). Tarda unos 20–30 minutos:
recorre la app con una prueba instrumentada (`CapturasParaAgenteTest`, que en las pruebas normales se omite). Sin `--capturar`, rehace los
documentos con las últimas capturas. Lo que hayas guardado en `respuestas/` y `version_actual/` no se borra.

## 5. Privacidad

El paquete solo contiene la app: capturas de un emulador con una instalación limpia (sin tus datos), los textos y el código. No incluye
claves de firma, ni datos personales, ni tu correo. Al subirlo a un servicio externo, ese servicio lo podrá guardar según sus condiciones.
