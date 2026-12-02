# Informe de auditoría funcional — Calculadora Numérica 1.0.0 (versionCode 1)

| Campo | Valor |
|---|---|
| Fecha | 2026-11-29 |
| Modalidad | Claude Code + emulador (parte automática ya ejecutada + prueba exploratoria) |
| Dispositivo(s) | Emulador `emulator-5558` sdk_gphone64_x86_64, Android 15 (API 35), 1080×2400 @ 420 dpi (411 dp de ancho). Prueba de humo en `emulator-5556`, Android 7 (API 24) |
| APK | `app-medicion.apk` (= release con R8, firma de depuración), versionName 1.0.0, versionCode 1, minSdk 24, targetSdk 37; commit f55fd4d |
| Especificaciones | `auditoria/especificaciones/ESPECIFICACIONES_BORRADOR.md` (borrador del 2026-11-28), `SPEC_original.md`, `PEDIDOS_CONVERSACION.md` |
| Sesión de evidencias | `auditoria/evidencias/20261129_043352_emulador/` (comprimida en `…_emulador.zip`) |

Todas las rutas de evidencia de este informe son relativas a la carpeta de la sesión.

## 1. Resumen ejecutivo
- **Estado general: Apta con reservas** (tras las correcciones del 2026-12-01, sin fallos abiertos; quedan los requisitos no verificados de la sección 7 y las pruebas instrumentadas). No hay cierres inesperados, ANR ni pérdidas de datos. Los flujos críticos (calculadora, persistencia, Raíces, proyectos y JSON, CSV → spline → calculadora, cálculo largo y cancelación, PDF, catálogo y búsqueda, giro, Atrás con teclado, división en los dos teclados) funcionan. Los fallos encontrados son de severidad media o baja.
- **Fallos:** Críticos 0 · Altos 1 · Medios 4 · Bajos 7. El alto (BUG-012, solo en Android 7) salió el 2026-12-02 en las pruebas instrumentadas de la API 24 y está corregido. Dudas de especificación: 7, resueltas el 2026-11-29; de ellas salen 3 cambios pendientes (CAMBIO-01 a 03, sección 6.1).
- **Requisitos** (177 filas de la matriz: REQ, RNF y flujos): antes de corregir, OK 45 · Fallo 3 · Parcial 39 · No probados 90. **Tras las correcciones del 2026-12-01: OK 49 · Fallo 0 · Parcial 38 · No probados 90.** Tras BUG-012 (2026-12-02), REQ-121 pasa de no probado a parcial: OK 49 · Fallo 0 · Parcial 39 · No probados 89. La mayoría de los no probados son los 50 módulos nuevos (REQ-110–163) y las funciones de la fase 19 (REQ-190–205).
- **Riesgos principales:**
  1. **Los ejemplos de EDO dejan de funcionar** en cuanto el proyecto tiene una variable con el nombre de un estado (`y`, `x`…), algo muy habitual tras usar la calculadora (BUG-001).
  2. **Con la letra del sistema al 200 %**, la barra superior y otros textos se cortan, y la app no reduce la escala ni lo avisa (BUG-002).
  3. **Un resultado correcto se presenta como «⚠ Sin confirmar»**, con un aviso falso de «integrando no suave», en el ejemplo de la bola en esféricas (BUG-003).
  4. **Al importar un JSON**, el diálogo afirma que el archivo es un proyecto válido antes de validarlo (BUG-004).
  5. **Muchos textos generados por el motor** usan punto decimal y `toString()` de Kotlin («1.0E-10», «x = 1.5707…»), en contra de la coma española de la interfaz (BUG-005).

## 2. Tabla de fallos
| ID | Título | Severidad | Requisito | Frecuencia | Confianza | Fichero:línea | Estado |
|---|---|---|---|---|---|---|---|
| BUG-001 | Los ejemplos de EDO fallan si existe una variable de sesión con el nombre del estado (`y`) | Media | REQ-069, REQ-084.4, REQ-100.2 | Siempre (6/6) | Reproducido | `core/…/ode/ParserSistema.kt:32` | Corregido y verificado (2026-12-01) |
| BUG-002 | Con la letra al 200 % se cortan la barra superior, «= Calcular», las pestañas y las etiquetas | Media | RNF-09, REQ-089 | Siempre (2/2) | Reproducido | `app/…/ui/componentes/BarraApp.kt:124` y `:203` | Corregido y verificado (2026-12-01) |
| BUG-003 | La bola en esféricas (4π/3 correcto) sale «⚠ Sin confirmar» con un aviso falso de integrando no suave | Media | REQ-055.2, REQ-003.3 | Siempre (determinista, 1/1) | Reproducido | `core/…/multi/GaussTensorial.kt:139-143` | Corregido y verificado (2026-12-01) |
| BUG-004 | Importar JSON: «El archivo es un proyecto válido» antes de validarlo; después, «el archivo no es un JSON válido» | Media | REQ-041.4 | Siempre (2/2) | Reproducido | `app/…/ui/proyectos/ProyectosScreen.kt:205` | Corregido y verificado (2026-12-01) |
| BUG-005 | Punto decimal y notación de Kotlin en mensajes, avisos y tablas generados (no coma española) | Baja | §0 de la especificación, REQ-038, REQ-002 | Siempre | Reproducido | `core/…/common/ErrorNumerico.kt:37`, `app/…/ui/enteros/EnterosScreen.kt:263` y otros | Corregido y verificado (2026-12-01) |
| BUG-006 | `_c*2{s}` muestra «599584916 m/s·s» en lugar de «m» (unidades sin simplificar) | Baja | REQ-037 | Siempre (1/1) | Reproducido | `core/…/expr/Magnitudes.kt:144` | Corregido y verificado (2026-12-01) |
| BUG-007 | Enteros exactos ≥ 10¹⁵ y números pequeños con `Double.toString` (`nCr(60,30)` → «1,18264581564861424E17», `sin(1e-20)` → «1,0E-20») | Baja | REQ-020 | Siempre (2/2) | Reproducido | `app/…/dominio/FormatoNumeros.kt:54` | Corregido y verificado (2026-12-01) |
| BUG-008 | «Hay 1 resultados más en niveles por encima de Simple» (plural incorrecto) | Baja | REQ-002, REQ-080.5 | Siempre (3/3) | Reproducido | `app/src/main/res/values/strings.xml:2039` | Corregido y verificado (2026-12-01) |
| BUG-009 | «La función: falta escribirlo» (concordancia de género) | Baja | REQ-002 | Siempre (2/2) | Reproducido | `app/src/main/res/values/strings.xml:446` | Corregido y verificado (2026-12-01) |
| BUG-010 | En «Importar CSV», tocar el texto «La primera fila es la cabecera» no marca la casilla | Baja | REQ-089, REQ-043 | Siempre (2/2) | Reproducido | `app/…/ui/csv/DialogosCsv.kt:65-67` | Corregido y verificado (2026-12-01) |
| BUG-011 | Raíces: la banda dice «iteraciones: 4» y la tabla, «5 iteraciones» (cuenta la fila inicial) | Baja | REQ-004 | Siempre (2/2) | Reproducido | `app/…/ui/componentes/TablaTraza.kt:84-87` | Corregido y verificado (2026-12-01) |
| BUG-012 | Android 7: el diagrama de bifurcación (40 000 puntos) bloquea el hilo principal entre 9 y 38 s cada vez que se redibuja (desplazar, cambiar de pestaña) | Alta | RNF-04, REQ-121, REQ-005.3 | Siempre en API 24 (3/3 con la prueba, 1/1 a mano); no pasa en API 35 ni 37 | Reproducido | `app/…/ui/graficos/RenderizadorEscena.kt:126-132` | Corregido y verificado (2026-12-02) |

## 3. Fichas de fallo

### BUG-001 — Los ejemplos de EDO fallan si el proyecto tiene una variable `y`
- **Severidad:** Media · **Requisito:** REQ-069; REQ-084.4 («los ejemplos… terminan con resultado»); REQ-100.2 · **Frecuencia:** 6/6. En el lote fallaron los 5 primeros ejemplos de EDO y una vez más a mano.
- **Entorno:** emulador API 35, «Proyecto 1», nivel Intermedio, con variables `x = 4` e `y = 2` definidas antes en la calculadora.
- **Pasos para reproducir:**
  1. Calculadora: escribir `y=2` y pulsar «= Calcular».
  2. Módulos → «Ecuaciones diferenciales (EDO)» → «Ejemplos para probar» → «Crecimiento y′ = y».
  3. Pulsar «Calcular».
- **Resultado esperado:** el ejemplo termina con resultado (REQ-084.4/REQ-100.2) y da y(1) = e con el evento en t = ln 2 (REQ-069.1).
- **Resultado obtenido:** el formulario se queda abierto con el error «Ecuaciones: línea 1: «y» ya es una variable o función de la sesión; usa otro nombre para el estado». Con nombres tan comunes como `x` o `y`, cualquier usuario que haya usado la calculadora pierde todos los ejemplos de EDO (y los de los módulos que usan el mismo analizador).
- **Evidencias:** `capturas/525_edo2.png`, `capturas/526_edo3.png` (el mensaje), `ui/526_edo3.xml`; lote en el borrador del auditor (salidas vacías de los 5 ejemplos de EDO).
- **Causa raíz:** `core/src/main/kotlin/es/rafael/calcnumerica/core/ode/ParserSistema.kt:32` rechaza un nombre de estado que coincida con una definición pública de la sesión (`contexto.esDefinidoPublico(nombre)`). Es la decisión 10A.7 del PLAN, pero choca con los ejemplos fijos, que usan `y`, `x`, `x′`…
- **Corrección propuesta** (cualquiera de las dos):
  1. Que el estado tape a la variable de sesión dentro de la EDO, como ya hace el índice ligado de `sum` y `integral` (decisión 17D.3).
  2. Al tocar un ejemplo, si choca con la sesión, avisar y ofrecer otro nombre o un contexto limpio, como hace el modo docente.
  ```diff
  - if (contexto.esDefinidoPublico(nombre)) return error("línea ${i + 1}: «$nombre» ya es una variable …")
  + // el estado es local a la EDO: tapa a la variable de la sesión (con un aviso, no un error)
  + if (contexto.esDefinidoPublico(nombre)) avisos += "«$nombre» tapa a la variable de la sesión dentro de la EDO"
  ```
- **Test de regresión propuesto:** prueba JVM de `ParserSistema` con un contexto que define `y = 2`: `y' = y` debe compilar. Prueba de ViewModel que define `x` e `y` y ejecuta los 9 ejemplos de EDO (como `EjemplosTodosTest`, pero con la sesión «sucia»).

### BUG-002 — Textos cortados con la letra del sistema al 200 %
- **Severidad:** Media · **Requisito:** RNF-09 («con la fuente del sistema al 200 % los textos no se cortan … o la app reduce la escala y lo dice»), REQ-089 · **Frecuencia:** 2/2 (parte automática y exploratoria).
- **Pasos para reproducir:**
  1. Ajustes de Android → Tamaño de la fuente al máximo (`settings put system font_scale 2.0`).
  2. Abrir la app (calculadora) y después Módulos → Raíces.
- **Resultado esperado:** ningún texto cortado, o la app reduce la escala y lo avisa.
- **Resultado obtenido:**
  - los nombres de la barra superior salen cortados por la mitad («Calc. Vari Fun Mód Bus Sim Más») y el círculo del nivel se sale;
  - el botón superior «= Calcular» muestra solo «=»;
  - las pestañas «Matrice:» y «Todas f(x)» se cortan;
  - las etiquetas vacías «a (extremo izquierdo)» y «b (extremo derecho)» quedan en «a (extremo».

  No hay ningún aviso.
- **Evidencias:** `capturas/012_fuente_200.png` (calculadora, parte automática), `capturas/244_fuente200_raices.png` (Raíces, tema oscuro), `capturas/242_oscuro_raices.png` (etiqueta cortada también al 100 %).
- **Causa raíz:** `app/…/ui/componentes/BarraApp.kt:124`. La fila tiene una altura fija en dp (`height(if (conNombres) 54.dp …)`) y la etiqueta (`:203`) usa `fontSize = 10.sp`, que crece con la letra del sistema. En la calculadora, el botón superior tiene altura fija con texto en sp.
- **Corrección propuesta:** usar `heightIn(min = …)` en lugar de `height(...)`, o un tamaño que no escale para la etiqueta (`10.dp.toSp()` o `LocalDensity` con `fontScale` acotado). Si `fontScale` > 1,3, ocultar los nombres de la barra (solo iconos, como en horizontal) y avisarlo en Ajustes.
- **Test de regresión propuesto:** prueba de diseño con `Density(fontScale = 2f)` en 360×780 que exija que ningún nodo de texto de la barra quede recortado (`hasVisualOverflow`) ni salga de su contenedor.

### BUG-003 — Integral correcta marcada «⚠ Sin confirmar» (bola en esféricas)
- **Severidad:** Media · **Requisito:** REQ-055.2 (bola → 4π/3); REQ-003.3/REQ-004 (la banda debe reflejar la confianza real) · **Frecuencia:** determinista (1/1).
- **Pasos para reproducir:** Módulos → Integrales múltiples → Ejemplos → «Bola (esféricas)» → Calcular.
- **Resultado esperado:** 4π/3 = 4,18879020478639 con «✓ Correcto».
- **Resultado obtenido:** 4,188790204786542 (error ≈ 1,5e-13, correcto) pero con «⚠ Sin confirmar · no confirmado con la misma malla con Gauss-Legendre de 3 puntos» y el aviso «con la regla de 3 puntos la integral cambia 4.98093e-7, más que el error estimado: el integrando o los límites no son suaves». El aviso es falso: ρ²·sin φ es analítico.
- **Evidencias:** `capturas/519_ejr_Bolaesfricas.png`, `ui/519_ejr_Bolaesfricas.xml`.
- **Causa raíz:** `core/…/multi/GaussTensorial.kt:139-143`. La comprobación evalúa la regla de 3 puntos en la MISMA malla final de la de 5 puntos (`malla(f, …, otra, k, …)`) y exige `discrepancia <= 10*dif`, siendo `dif` la diferencia entre las dos últimas mallas de 5 puntos (1,66e-10). La regla de 3 puntos con k = 4 tiene un error de orden 1e-7, así que la comprobación falla con cualquier integrando suave que converja deprisa. Es el mismo defecto que el PLAN corrigió en la 25B solo para Cálculo vectorial («la de la 12A no se ha tocado»).
- **Corrección propuesta:** comparar con la regla de 3 puntos en su propia malla refinada hasta la misma tolerancia (como en la 25B), o usar como umbral el error propio de la regla de 3 puntos (diferencia entre sus dos últimas mallas), no el de la de 5. Además, el texto del aviso no debe afirmar que el integrando no es suave.
- **Test de regresión propuesto:** prueba JVM: la bola en esféricas, xy en [0,1]² y el cilindro deben dar `comprobacion.superada == true`.

### BUG-004 — Importar JSON dice «proyecto válido» antes de validarlo
- **Severidad:** Media · **Requisito:** REQ-041.4 («un JSON mal formado… se rechaza con un mensaje claro») · **Frecuencia:** 2/2 (`roto.json` y `ciclo.json`).
- **Pasos para reproducir:**
  1. Poner en Descargas un archivo `roto.json` con el contenido `{ esto no es json`.
  2. Módulos → Proyectos → Importar JSON → elegir `roto.json`.
- **Resultado esperado:** el mensaje de rechazo, sin preguntar qué hacer con el proyecto.
- **Resultado obtenido:** primero el diálogo «Importar proyecto. **El archivo es un proyecto válido.** ¿Qué quieres hacer con él?» (Crear un proyecto nuevo / Fusionar en el abierto). Después de elegir, «el archivo no es un JSON válido» (en minúscula). Con `ciclo.json` ocurre lo mismo: «no se pueden leer o forman un ciclo: a, b». No se cambia nada, que es lo correcto.
- **Evidencias:** `capturas/265_roto.png` (el diálogo falso), `capturas/266_roto2.png` (el error), `capturas/267_ciclo.png`.
- **Causa raíz:** `app/…/ui/proyectos/ProyectosScreen.kt:205` muestra `proy_importar_texto` en cuanto se lee el texto del archivo; el análisis y la validación se hacen después, en `importarComoNuevo` o en la fusión.
- **Corrección propuesta:** analizar y validar el JSON al elegir el archivo (las mismas comprobaciones de `ExportImportJson`), y mostrar el diálogo solo si es válido; si no, mostrar el error directamente, con mayúscula inicial.
- **Test de regresión propuesto:** prueba de ViewModel: elegir un texto no JSON no deja `importado != null` y sí deja el mensaje de error.

### BUG-005 — Punto decimal y formato de Kotlin en textos generados
- **Severidad:** Baja · **Requisito:** §0 de la especificación («en pantalla los números usan coma decimal»), REQ-038 (separador elegido), REQ-002 · **Frecuencia:** siempre.
- **Ejemplos observados:**
  - Raíces, tan x: «x = 1.570796326793586 no es una raíz verificada (|f(x)| = 7.630276533937319E11)» (`capturas/142_rz_tan.png`).
  - x²+1: «No hay cambio de signo en [-1.0, 1.0] (f(a) = 2.0, f(b) = 2.0)» (`capturas/191_rz_x2.png`).
  - Raíces: «residuo relativo 7.8e-13».
  - Derivadas: «h = 7.62939453125E-6», «κ2 = 6.166».
  - Diagnóstico: «Se superó el límite de tiempo (2.0 s)» (`capturas/216_lim.png`).
  - Autoverificación: «Tiempo (s): 10.3» (`capturas/240_autov.png`).
  - Enteros, convergentes: «≈ 3.0», «≈ 3.142857142857143» (`capturas/116_fr_res.png`).
  - PDF: «Criterio de parada: Tolerancia combinada (abs 0.0, rel 1.0E-10)» (`pdf/pag-1.png`).
  - Integrales múltiples: «cambia 4.98093e-7».
- **Causa raíz:** los mensajes de `:core` interpolan `Double` con `toString()`, por ejemplo `core/…/common/ErrorNumerico.kt:37` (`"x = $x … (|f(x)| = $residuo)"`). En la app, `EnterosScreen.kt:263` (`${d.aDouble()}`) y los textos de tiempo y límite.
- **Corrección propuesta:** dar formato a los números de los mensajes en la capa de presentación (`FormatoNumeros`), por ejemplo marcando en `ErrorNumerico` los números como parámetros y no como texto, o reemplazar con una función `fmt()` que respete la coma.
- **Test de regresión propuesto:** prueba JVM que recorra los mensajes de `ErrorNumerico` y avisos frecuentes con valores no enteros y exija que no contengan `\d\.\d` ni `E-?\d` cuando el separador es la coma.

### BUG-006 — Unidades sin simplificar en un producto
- **Severidad:** Baja · **Requisito:** REQ-037 (`_c * 2{s}` → 599584916 m) · **Frecuencia:** 1/1 (determinista).
- **Pasos:** Calculadora: `_c*2{s}` → «= Calcular».
- **Esperado:** «599584916 m». **Obtenido:** «599584916 m/s·s» (`capturas/077_calc_c2s.png`).
- **Causa raíz:** `core/…/expr/Magnitudes.kt:144` compone el texto como `"${ua.texto}·${ub.texto}"` sin reducir la dimensión resultante a un nombre conocido.
- **Corrección propuesta:** si la dimensión del producto coincide con una unidad base o derivada (m, J, N…) y el factor es 1, mostrarla; si no, simplificar los exponentes de los símbolos que se repiten.
- **Test de regresión:** `MagnitudesTest`: `_c*2{s}` debe mostrar la unidad «m».

### BUG-007 — Enteros grandes exactos y números pequeños en notación E
- **Severidad:** Baja · **Requisito:** REQ-020 (`nCr(60,30)` → 118264581564861424) · **Frecuencia:** 2/2.
- **Obtenido:**
  - `nCr(60,30)` → «1,18264581564861424E17», sin la línea «Exacto» (`capturas/056_calc_nCr6030.png`);
  - `sin(1e-20)` → «1,0E-20».
- **Causa raíz:** `app/…/dominio/FormatoNumeros.kt:54`. Con el formato por omisión, los enteros ≥ 10¹⁵ y los no enteros pasan por `Double.toString()`, que da notación E desde 10⁷ y el «,0» sobrante.
- **Corrección propuesta:** si el valor lleva etiqueta exacta entera, mostrar el `BigInteger`; en el resto, usar el formateador propio también con el formato por omisión. Hay que mantener las pruebas que dependen del formato antiguo.
- **Test de regresión:** prueba de la calculadora que exija «118264581564861424» para `nCr(60,30)`.

### BUG-008 — Plural «Hay 1 resultados más»
- **Severidad:** Baja · **Requisito:** REQ-002 · **Evidencia:** `capturas/228_bu3.png` (Buscar «rk45», «black scholes» y «dogleg» en nivel Simple).
- **Causa raíz:** `strings.xml:2039` (`bus_mas_niveles`) es un `string`, no un `plurals`.
- **Corrección:** convertirlo en `<plurals>` («Hay 1 resultado más…» / «Hay %d resultados más…»).

### BUG-009 — «La función: falta escribirlo»
- **Severidad:** Baja · **Requisito:** REQ-002 · **Evidencia:** `capturas/243_vacio.png`, `capturas/244_fuente200_raices.png` (Raíces y también Integrales con la función vacía).
- **Causa raíz:** `strings.xml:446` (`rz_falta` = «falta escribirlo») se combina con nombres de campo femeninos.
- **Corrección:** «falta escribirla» con los femeninos, o una forma neutra («está vacío» → «La función: está vacía» / «hay que escribirla»), o el mensaje completo por campo.

### BUG-010 — La etiqueta de «La primera fila es la cabecera» no es pulsable
- **Severidad:** Baja · **Requisito:** REQ-089 (tamaños de toque), REQ-043 · **Frecuencia:** 2/2.
- **Pasos:** Variables y funciones → Importar CSV → `csv_erroneo.csv` → tocar el texto «La primera fila es la cabecera».
- **Obtenido:** no cambia nada; solo responde el cuadro (126 px). Evidencias: `capturas/278_csverr3.png`, `capturas/280_csverr4.png`; con el toque en la casilla, `capturas/281_csverr5.png`.
- **Causa raíz:** `app/…/ui/csv/DialogosCsv.kt:65-67`: el `Checkbox` y el `Text` van en una `Row` sin `toggleable`.
- **Corrección:** `Row(Modifier.toggleable(value = opciones.cabecera, role = Role.Checkbox) { … })` y `onCheckedChange = null` en la casilla.

### BUG-011 — Número de iteraciones contradictorio en Raíces
- **Severidad:** Baja · **Requisito:** REQ-004 · **Evidencia:** `capturas/130_kep_det.png`. En el ejemplo de Kepler, «Iteraciones · evaluaciones: 4 · 10» y «Tabla de iteraciones — 5 iteraciones»; en tan x, «iteraciones: 51» y «52 iteraciones».
- **Causa raíz:** `app/…/ui/componentes/TablaTraza.kt:84-87` titula con el número de FILAS (incluye la fila k = 0, el punto inicial) usando el plural «iteraciones».
- **Corrección:** restar la fila inicial o titular «N filas».

### BUG-012 — Android 7: el diagrama de bifurcación bloquea la interfaz
- **Severidad:** Alta (pantalla bloqueada durante segundos; con un toque en ese tiempo, Android puede mostrar «La aplicación no responde») · **Requisito:** RNF-04 (sin bloqueos), REQ-121, REQ-005.3 · **Dispositivo:** AVD `api24` (Android 7.0, el minSdk de la app). En API 35 y 37 no pasa.
- **Cómo salió:** en las pruebas instrumentadas del 2026-12-02, `IteracionesUiTest.elDiagramaDeBifurcacionDiceDondeCambiaElPeriodoYPideElParametro` falla en la API 24 con `ComposeNotIdleException` (3 de 3 veces, también con el código anterior a las correcciones, `f55fd4d`).
- **Pasos:** nivel Avanzado → Iteraciones → «Diagrama de bifurcación» → función `r*x*(1-x)` (r de 2,5 a 4, 400 valores, 100 puntos: 40 000 puntos) → Calcular → desplazar hacia las gráficas.
- **Obtenido:** el desplazamiento no responde; `uiautomator dump` devuelve «null root node» y `dumpsys gfxinfo`, «Failure while dumping the app». Logcat: `Choreographer: Skipped 2310 frames` (unos 38 s), luego 539 y 1451. Evidencias: `capturas/635_it24_res.png` y `capturas/637_it24_graf2.png` (la pantalla no se mueve tras el gesto).
- **Esperado:** desplazarse y cambiar de pestaña sin esperas (RNF-04).
- **Causa raíz:** `app/…/ui/graficos/RenderizadorEscena.kt:126-132` dibujaba cada punto de una nube con su propio `drawCircle` con antialiasing: 40 000 operaciones por fotograma. En el motor gráfico de Android 7 eso tarda segundos, y el hilo principal espera al de dibujo.
- **Corrección:** toda la nube en una sola llamada a `drawPoints`, con `strokeCap = ROUND` y grosor igual al diámetro (cada punto sigue siendo el mismo círculo). Sirve para todas las gráficas de puntos de la app (pantalla, PNG y PDF), porque comparten el renderizador.

## 4. Resultados de las pruebas automáticas
| Prueba | Resultado | Observaciones |
|---|---|---|
| Compilación, tests y lint (parte automática) | **No ejecutados** (FALLO de entorno) | `tests/gradle_*.txt`: «Toolchain installation '/usr/lib/jvm/java-21-openjdk-amd64' does not provide the required capabilities: [JAVA_COMPILER]»: el sistema solo tiene el JRE. No es un fallo de la app |
| Tests JVM y lint (repetidos en la exploratoria con el JDK Temurin 21) | OK | `tests/gradle_jvm_con_jdk.txt`: BUILD SUCCESSFUL; `:core` 2755 pruebas y `:app` 783, 0 fallos; lint «No issues found». Las tareas estaban al día (mismo commit), así que Gradle reutilizó los resultados |
| Tests instrumentados | No ejecutados | Fallaron por el mismo problema de JDK y no se repitieron: ocupan el emulador más de 2 h. Su equivalente parcial en el dispositivo es «Comprobar este móvil»: **668 de 668** (`capturas/240_autov.png`) |
| Análisis estático | OK | Sin INTERNET ni permisos peligrosos; solo el permiso de firma de AndroidX; `allowBackup=false`, `dataExtractionRules`; exportados solo `MainActivity` (LAUNCHER) y `ProfileInstallReceiver` (protegido por DUMP). El intent de acceso directo se valida contra el catálogo (`plataforma/Atajos.kt:24-29`). No hay `Log.*` en el código de la app. Firma de depuración (esperado en `medicion`). Los 435 usos de `!!` no han dado ningún NPE en monkey ni en la exploratoria |
| Ciclo de vida | OK con 1 hallazgo | Rotación, fondo, muerte del proceso, oscuro, red, doze y pantalla sin cierres. Letra al 200 %: BUG-002 |
| Permisos denegados | No aplica | La app no pide permisos peligrosos |
| Monkey (5000 eventos, semilla 12345) | OK | 0 cierres, 0 ANR (`monkey/monkey_12345_5000.txt`) |
| Rendimiento | OK | Arranque en frío: media de 435 ms (máximo 515); en caliente, 53 ms; PSS 35 MB |
| Flujos Maestro | OK | 4 de 4: `00_arranque_limpio` (automático) y los nuevos `01_calculadora_lenguaje`, `03_raices_kepler` y `12_atras_teclado` |
| Logcat (exploratoria, 7 h) | OK | 0 FATAL, 0 ANR, 0 tombstones. Las 1209 violaciones de StrictMode son de otros procesos (system_server, búsqueda de Google, Mensajes), no de la app. De la app solo hay avisos de IME (`FrameTracker … IME_INSETS_*`), sin impacto |

## 5. Tiempos
**Parte automática** (`tiempos.txt`): estimado 32 min 04 s, real **8 min 46 s** (−73 %). La mayor desviación es el monkey (4 min 37 s frente a 23 min 10 s estimados). La compilación tardó 21 s porque falló enseguida por el JDK.

**Exploratoria** (`tiempos_exploratoria.tsv`; tiempos activos, sin las pausas):

| Fase / prueba | Estimado | Real | Desviación | Observaciones |
|---|---|---|---|---|
| G01 REQ-001/045, RNF-12 | 4 min | 1 min | −75 % | Manifiesto ya analizado |
| G02 REQ-007/008, FLUJO-12 | 10 min | 1 min 38 s | −84 % | |
| G03 REQ-020/022/023/024/037 | 15 min | 6 min 55 s | −54 % | |
| G04 REQ-025/026/027/030 | 10 min | 1 min | −90 % | |
| G05 REQ-032/035, FLUJO-02 | 8 min | 53 s | −89 % | |
| G13 REQ-031/113, FLUJO-13 | 5 min | 2 min 36 s | −48 % | |
| G08 REQ-050/003/004/085/086, FLUJO-03 | 12 min | 7 min 50 s | −35 % | |
| G09 REQ-009/010, FLUJO-11 | 6 min | 1 min 03 s | −83 % | |
| G10 REQ-005/006, FLUJO-07 | 8 min | 1 min 51 s | −77 % | |
| G11 REQ-080–083/044, FLUJO-09/10 | 14 min | 2 min 47 s | −80 % | |
| G18 REQ-011/091, RNF-09/10 | 10 min | 16 min 17 s | +63 % | Autoverificación y cambios de tema y paleta, ida y vuelta |
| G12 REQ-040/041/042, FLUJO-04 | 12 min | 8 min 40 s | −28 % | Sin la espera de permisos |
| G06 REQ-033/034/043, FLUJO-05 | 12 min | 5 min 06 s | −58 % | |
| G14 Módulos de SPEC por muestreo | 30 min | 36 min 24 s | +21 % | Lote automatizado de unos 35 ejemplos |
| G16 REQ-074, FLUJO-08 | 6 min | 2 min 19 s | −61 % | |
| G15 REQ-056 (deslizadores) | 10 min | 1 min 15 s | −88 % | PNG y explorador no probados |
| G19 RNF-02 (API 24, humo) | 10 min | 37 s | −94 % | |
| G20 Logcat y Maestro | 15 min | 7 min | −53 % | |
| G07 y G17 | 38 min | 0 | — | No ejecutados (ver la sección 7) |
| **Total exploratoria** | **3 h 55 min** | **1 h 45 min** | −55 % | |

- **Duración total de la auditoría:** de 04:44 a 11:52 (7 h 08 min de reloj). De ellas:
  - unas 3 h (05:06–08:05) sin actividad: el equipo anfitrión y el emulador estaban parados;
  - 2 h 29 min (08:31–11:00) esperando la confirmación de una orden `adb push`.

  Tiempo efectivo: unas 1 h 45 min de exploratoria más 9 min de automática.
- **Ningún requisito superó el doble de lo estimado.** Las desviaciones al alza fueron G18 (+63 %, la autoverificación y la ida y vuelta de los ajustes) y G14 (+21 %, cada ejemplo con su espera de cálculo y la lectura de pantalla).

## 6. Dudas sobre las especificaciones (resueltas el 2026-11-29)
Las respuestas ya están aplicadas en `especificaciones/ESPECIFICACIONES_BORRADOR.md` (cada criterio cambiado lleva la etiqueta `[respuesta del 2026-11-29, DUDA-nn]`).

| ID | Requisito | Duda | Decisión | Efecto |
|---|---|---|---|---|
| DUDA-01 | REQ-024 | `0.1+0.2` → 0,3 frente a 0,30000000000000004 | Dejarlo así: valor IEEE y «Exacto: 3/10» | Solo la especificación. REQ-024 queda OK |
| DUDA-02 | REQ-020 | ¿Cuándo sugerir `x*y`? | Solo si existen `x` e `y` | Solo la especificación |
| DUDA-03 | REQ-056.5 | Deslizadores tapados por variables del proyecto | Mantener la prioridad de las variables, con un aviso que ofrezca convertirlas en deslizadores | **CAMBIO-01** en la app |
| DUDA-04 | REQ-070.1 | El ejemplo con diferencias da 0,70711249… | El ejemplo usa disparo (0,7071067812 a 1e-8); otro ejemplo con diferencias enseña el error de malla | **CAMBIO-03** en la app |
| DUDA-05 | REQ-050.2 | La bisección da …412025 | Corregir el criterio: Brent, TOMS 748 o el automático dan …423265; la bisección, dentro de su tolerancia | Solo la especificación. REQ-050 queda OK |
| DUDA-06 | REQ-025.3 | Familia «Combin.» | La especificación lista las 13 pestañas actuales | Solo la especificación |
| DUDA-07 | REQ-026 | ¿Recordar el modo Historial? | Recordarlo como ajuste de la app | **CAMBIO-02** en la app |

### 6.1 Cambios que salen de las respuestas (hechos y verificados el 2026-12-01, ver la sección 9)
| ID | Requisito | Cambio | Dónde | Prueba de regresión propuesta |
|---|---|---|---|---|
| CAMBIO-01 | REQ-056.5 | Si un parámetro libre de una curva es una variable del proyecto, mostrar bajo la gráfica «a y b usan su valor del proyecto» con un botón que las añade a «Con deslizador aunque ya sean variables» y vuelve a graficar | `app/…/ui/graficos/GraficosViewModel.kt` y `GraficosScreen.kt` | JVM: con `a = 3`, `a*sin(b*x)` → deslizador de `b`, aviso sobre `a`; tras la acción, deslizadores de `a` y `b` |
| CAMBIO-02 | REQ-026.6 | Guardar el modo de la calculadora (Simple o Historial) en los ajustes de la app y restaurarlo al abrir; las `eN` siguen sin persistir | `app/…/datos/AjustesApp` y `CalculadoraViewModel` | JVM de ajustes (ida y vuelta) e interfaz: Historial → `force-stop` → sigue en Historial y vacío |
| CAMBIO-03 | REQ-070.1 | El ejemplo «y″ = −y, y(0) = 0, y(π/2) = 1» pasa a usar el disparo; se añade «… (diferencias finitas)» para enseñar el error de malla | `app/…/ui/contorno/ContornoViewModel.kt` (lista de ejemplos) | `EjemplosTodosTest`: el ejemplo da 0,7071067812 a 1e-8 |

## 7. Requisitos no verificados
| Requisito | Motivo | Cómo verificarlo |
|---|---|---|
| REQ-110–163, salvo 113 (módulos nuevos) y REQ-100 completo | No dio tiempo. Están cubiertos por `ArmazonTodosTest` y `EjemplosTodosTest`, pero en esta sesión no se ejecutaron los instrumentados | Instalar un JDK (`sudo apt install openjdk-21-jdk` o `JAVA_HOME` Temurin) y repetir `38_tests_gradle.sh instrumentados`; repetir el lote de ejemplos con una sesión sin variables y con `x`, `y` definidas (para BUG-001) |
| REQ-057, 058, 060–062, 065, 066, 068, 071–073, 075–077, 090, 190–205 | Prioridad media; no dio tiempo | Exploratoria con los ejemplos de cada módulo |
| REQ-061/063 en la pantalla | El módulo Sistemas no tiene la lista «Ejemplos para probar» que esperaba el lote (usa el editor de matrices) | Rellenar a mano la matriz del criterio |
| REQ-012 (rectángulos en los índices) | Depende de las fuentes del Xiaomi (MiSans); el emulador tiene Roboto | Probar en el móvil físico (`auditar_usb.sh`) |
| RNF-03 (320×640 dp), RNF-13 (pantalla dividida) | El emulador es de 411 dp; el kit no cambia la densidad | `adb shell wm size 640x1280; wm density 320` y restaurar, o las pruebas `*DisenoTest` |
| RNF-14 (Basilea en ≈ 3,1–3,5 s en el Xiaomi) | Necesita el móvil | `auditar_usb.sh` |
| RNF-11, RNF-15 | Sin tiempo | Kronecker enorme y malla 3D de 60×60 |
| FLUJO-06 (PNG y explorador), FLUJO-07 (copia del multinicio) | Sin tiempo | Exploratoria |
| REQ-027.1 (80 pasos de deshacer), REQ-028.2 (teclear deprisa) | Difícil de automatizar con adb | Ya los cubren pruebas JVM y de interfaz |

## 8. Recomendaciones (no son fallos)
- **Kit de auditoría:**
  - `ejecutar_auditoria_automatica.sh` debería usar el `JAVA_HOME` del proyecto (Temurin en `~/.local/share/jdks/`), o avisar de que falta `javac` antes de empezar.
  - `39_maestro.sh` informa «Todos los flujos Maestro pasaron» cuando la ruta del flujo no existe: se ejecuta desde la carpeta de la sesión y una ruta relativa no se encuentra.
- **Raíces:** cuando la bisección no puede empezar (x²+1 sin cambio de signo, 0 iteraciones), mostrar «Última aproximación (NO es un resultado): 1» confunde. Mejor no mostrar ninguna aproximación si no hubo iteraciones.
- **PDF:** el título de sección «Gráficas» queda solo al pie de la página 1 y la gráfica pasa a la 2 (`pdf/pag-1.png`).
- **Catálogo:** el texto del buscador se conserva entre visitas («diagn» seguía escrito). Un aviso de que un módulo existe en otro nivel («Diagnóstico está en Avanzado») ayudaría.
- **Formularios:** al entrar de nuevo en un módulo desde el catálogo el formulario empieza vacío, y el historial «Últimos cálculos» sí lo conserva. Sería coherente ofrecer «rellenar con el último cálculo» al volver.
- **Mensajes de error** en minúscula inicial («el archivo no es un JSON válido», «no se pueden leer o forman un ciclo: a, b»): empezar con mayúscula.
- **Pruebas:** se añadieron los flujos Maestro `01_calculadora_lenguaje.yaml`, `03_raices_kepler.yaml` y `12_atras_teclado.yaml`; no borran datos (no usan `clearState`).

## 9. Correcciones (2026-12-01)
Se corrigieron los 11 fallos y se hicieron los 3 cambios de la sección 6.1. Cada corrección tiene una prueba que fallaba antes y pasa después, y se repitieron sus pasos en el emulador con la APK `medicion` corregida (`emulator-5554`, `auditoria_api35`, Android 15, con los datos de la auditoría conservados). El 2026-12-02 se hicieron los commits, uno por corrección, en la rama `correcciones-auditoria` (ver «Commits» al final de esta sección).

| ID | Corrección | Ficheros | Prueba de regresión | Verificación en el emulador (`capturas/`) |
|---|---|---|---|---|
| BUG-001 | Un estado de la EDO con el nombre de una variable de la sesión la TAPA dentro de la EDO (los nombres locales ya mandan en el compilador) y se avisa, en lugar de rechazar el sistema | `core/…/ode/ParserSistema.kt`, `SistemaEdo.kt` (`tapadas`), `Integrador.kt` (`avisoTapadas`), `common/Resultado.kt` (`conAviso`) | `EdoTest`: «un estado tapa a una variable de la sesión…»; Maestro `20_bug001_edo_con_variable_y.yaml` | `fix_bug001`: con `y = 2`, el ejemplo da y(1) = 2,71828182856485 y «⚠ «y» es un estado de la EDO y tapa…» |
| BUG-002 | La letra del sistema se limita a 130 % dentro de la app y Ajustes lo dice; la etiqueta de un campo vacío lleva «…» si no cabe; la letra del círculo del nivel, en dp | `ui/EscalaInterfaz.kt` (`EscalaUi.letra`, `LETRA_MAXIMA`), `ui/ajustes/AjustesScreen.kt`, `ui/componentes/CampoTexto.kt`, `BarraApp.kt`, `strings.xml` (`aj_letra_limitada`) | `EscalaUiTest.laLetraDelSistemaSeLimitaA130PorCiento` | `fix_bug002_calc` y `fix_bug002_final` (200 %: barra, «= Calcular» y pestañas enteras), `628b_circulo_zoom` (letra del nivel centrada); `fix_bug002_aj` («La letra de Android está al 200 %; en esta app se limita al 130 %…») |
| BUG-003 | La comprobación con la otra regla la refina en SU PROPIA malla hasta la misma tolerancia (como la 25B) y compara con la suma de los dos errores | `core/…/multi/GaussTensorial.kt` (`cerrar`) | `IntegralMultipleTest`: «los integrandos suaves quedan confirmados…» (bola, cilindro, disco, eˣ⁺ʸ) | `fix_bug003`: 4,188790204786542 «✓ Correcto · comprobado con Gauss-Legendre de 3 puntos con su propia malla» |
| BUG-004 | El JSON se valida al elegirlo (formato, versión, nombres, ciclos) y solo si vale se pregunta qué hacer; los errores empiezan con mayúscula | `ui/proyectos/ProyectosViewModel.kt` (`validarImportacion`), `ProyectosScreen.kt` | `ProyectosViewModelTest`: «un archivo no válido se rechaza al elegirlo…» | `fix_bug004` («El archivo no es un JSON válido», sin diálogo), `fix_bug004b` (ciclo), `fix_bug004c` (P2.json válido sí pregunta) |
| BUG-005 | Los mensajes, avisos, criterios y comprobaciones del motor se muestran con el formato de Ajustes (`FormatoNumeros.numerosDelMotor`: números decimales con el separador elegido y sin «.0»; lo citado entre «…» no cambia); convergentes y tiempos de la autoverificación con coma | `dominio/FormatoNumeros.kt`, `ui/FormatoNumero.kt` (`delMotor`), `ResultadoModulo.kt`, `ResultadoCard.kt`, `TablaComparacion.kt`, `informes/ConstructorInforme.kt`, `InformeAutoverificacion.kt`, `AutoverificacionScreen.kt`, `EnterosScreen.kt` | `FormatoNumerosTest`: «los números de los mensajes del motor siguen el formato de Ajustes» | `fix_bug005_tan` («x = 1,570796326793586 … 7,630276533937319E11»), `fix_bug005_x2` («[-1, 1] (f(a) = 2…»), `fix_bug005_lim` («(2 s)»), `fix_bug005_aut` («Tiempo (s): 10,2», 668 de 668) |
| BUG-006 | Un producto o cociente en unidades SI coherentes se escribe con su nombre SI si es más corto (m/s·s → m, kg·m/s² → N); kW·h y m·s no cambian | `core/…/expr/Magnitudes.kt` (`simplificada`) | `MagnitudesTest`: aritmética con dimensiones | calculadora: `599584916 m`, `6 kW·h`, `6 m·s` |
| BUG-007 | `nCr` y `nPr` llevan su etiqueta entera exacta (si cabe en 64 bits) y un entero exacto ≥ 10¹⁵ se escribe entero; sin «,0» antes de la E | `core/…/expr/Matematicas.kt` (`combinacionesExactas`, `variacionesExactas`), `Funciones.kt` (`enteraExacta`), `dominio/FormatoNumeros.kt`, `ui/FormatoNumero.kt` | `FormatoNumeroTest`: «un entero grande con etiqueta exacta…»; `FormatoNumerosTest` | calculadora: `nCr(60,30)` → `118264581564861424`, `sin(1e-20)` → `1E-20` |
| BUG-008 | `bus_mas_niveles` es un `<plurals>` | `strings.xml`, `ui/busqueda/BusquedaScreen.kt` | `TextosTest`: «los avisos de búsqueda tienen plural…» | `fix_bug008`: «Hay 1 resultado más en niveles por encima de Simple.» |
| BUG-009 | «sin escribir» (neutro) | `strings.xml` (`rz_falta`) | `TextosTest` | `fix_bug009`: «La función: sin escribir» |
| BUG-010 | Toda la fila (casilla y texto) cambia la opción, en «La primera fila es la cabecera» y en «BOM» | `ui/csv/DialogosCsv.kt` | `DialogosCsvTest` (instrumentada, sin cambios: las etiquetas siguen) | `fix_bug010`: al tocar el texto, el error pasa a «abc» (fila 5, columna 2) |
| BUG-011 | La tabla se titula con «filas» (la fila 0 es el punto inicial) | `strings.xml` (`rz_traza_filas`) | `TextosTest` | `fix_bug011`: «Tabla de iteraciones — 5 filas» |
| BUG-012 | Las nubes de puntos se dibujan con una sola llamada a `drawPoints` (extremo redondo, grosor = diámetro) en lugar de un `drawCircle` por punto | `ui/graficos/RenderizadorEscena.kt` | `RenderizadorEscenaTest.unaNubeDePuntosSeDibujaDeUnaVezYSiguenSiendoCirculos` (nueva; fallaba con 40 000 `drawCircle`) e `IteracionesUiTest.elDiagramaDeBifurcacion…` (fallaba en API 24) | AVD `api24`: `fix_bug012_api24` y `fix_bug012_api24_tabs`: se desplaza y cambia de pestaña con 0 fotogramas perdidos (antes, 539–2310); el diagrama se ve igual |
| CAMBIO-01 | Aviso de las variables del proyecto que tapan un parámetro de la curva y botón «Convertir en deslizadores» | `core/…/plot/ParametrosLibres.kt` (`tapados`), `ui/graficos/GraficosViewModel.kt` (`tapados`, `deslizarTapados`), `GraficosScreen.kt`, `strings.xml` (`gr_tapados`) | `GraficosViewModelTest`: «las variables del proyecto que tapan un parámetro…» | `fix_cambio01`: ««a», «b» son variables del proyecto…» y, tras el botón, «a, b» y sus deslizadores |
| CAMBIO-02 | El modo Simple/Historial es un ajuste de la app (`calculadora_modo`) y se restaura al abrir; «Restablecer» no lo toca | `datos/AjustesApp.kt`, `ui/calculadora/CalculadoraViewModel.kt`, `ui/ajustes/AjustesViewModel.kt` | `CalculadoraViewModelTest`: «el modo de la calculadora se guarda…»; Maestro `21_cambio02_modo_historial.yaml` | Maestro 21: Historial → cerrar → abrir → sigue en Historial |
| CAMBIO-03 | El ejemplo del seno usa el disparo; nuevo ejemplo «y″ = −y con diferencias finitas» | `ui/contorno/ContornoViewModel.kt`, `strings.xml` | `ContornoViewModelTest`: «el ejemplo del seno usa el disparo…» (y la de errores de entrada pasa a usar el de diferencias) | `fix_cambio03`: disparo 0,7071067812498488; `fix_cambio03b`: diferencias 0,7071124909841321 (error ≈ 5,77e-6) |

### Verificación
- JVM (Temurin 21): `:core:test` 2757 pruebas y `:app` 791 (`test`), 0 fallos; `lint` «No issues found»; `assembleMedicion` correcto. En la primera pasada, `MonteCarloFisicoTest` agotó su límite de 30 s por la carga de la máquina; repetida aislada, 9 de 9 (no depende de estos cambios).
- Flujos Maestro en el emulador: `01_calculadora_lenguaje`, `03_raices_kepler`, `12_atras_teclado`, `20_bug001_edo_con_variable_y` y `21_cambio02_modo_historial`: 5 de 5.
- **Pruebas instrumentadas (2026-12-02)**, `connectedDebugAndroidTest` en los AVD del proyecto (el de la auditoría, apagado mientras tanto, para que Gradle no desinstalara la app con sus datos). Registros en `evidencias/20261129_043352_emulador/instrumentadas_api24_api37.log` e `instrumentadas_api24.log`; resultados de la API 24 en `instrumentadas_api24_resultados/`.
  - **API 37** (`api37`, 2 h 26 min): 569 pruebas, 4 fallos, los cuatro por BUG-009. `DerivadasUiTest`, `IntegralesUiTest`, `LaboratorioUiTest` y `RaicesUiTest` buscaban el texto antiguo «falta», que ahora es «sin escribir». Se actualizaron (incluidas en el commit de BUG-009) y, repetidas, pasan 4 de 4.
  - **API 24** (`api24`, 2 h 09 min, ya con esas cuatro corregidas): 569 pruebas, 564 correctas y 4 omitidas a propósito en API 24 (`trasCalcularElFormularioSigueVisibleNoLoTapaElGrafico`). Hubo 1 fallo anterior a las correcciones: `IteracionesUiTest.elDiagramaDeBifurcacion…` (`ComposeNotIdleException`, 3 de 3 veces, también con el código de `f55fd4d`). Investigado, resultó ser un fallo real de la app en Android 7: **BUG-012** (ficha en la sección 3), corregido el 2026-12-02.
  - **Tras BUG-012** se repitieron las 9 clases de gráficos, PNG, PDF, renderizador e Iteraciones (43 pruebas): 43 de 43 en API 24 y 43 de 43 en API 37. También `:core:test` (2757), `:app:testDebugUnitTest` (791) y `lint` («No issues found").
  - Primera tanda en la API 24: no llegó a ejecutarse porque Android 7 no reinstala encima de una versión anterior (`INSTALL_FAILED_ALREADY_EXISTS`); la segunda ya instaló bien.

### Commits (rama `correcciones-auditoria`, desde `f55fd4d`)
Uno por corrección, en este orden (BUG-007 va antes que BUG-005 porque la prueba de BUG-005 cuenta con que ya no salga el «,0» antes de la E):

| Commit | Mensaje |
|---|---|
| `b0abe05` | fix(BUG-001): un estado de la EDO tapa a la variable de la sesión con su nombre, con aviso |
| `bc14f5c` | fix(BUG-002): limitar la letra del sistema a 130 % y avisarlo en Ajustes |
| `55f09db` | fix(BUG-003): comprobar las integrales múltiples con la otra regla en su propia malla |
| `5916d4c` | fix(BUG-004): validar el JSON al elegirlo, antes de preguntar qué hacer con él |
| `607e6c1` | fix(BUG-006): simplificar las unidades compuestas coherentes con el SI |
| `993ab4d` | fix(BUG-007): nCr y nPr exactos y enteros grandes sin notación E |
| `bf55766` | fix(BUG-005): números de los mensajes del motor con el formato de Ajustes |
| `cdea8e3` | fix(BUG-008): plural en «Hay N resultados más» |
| `9819f76` | fix(BUG-009): «sin escribir» en lugar de «falta escribirlo» (incluye las 4 pruebas instrumentadas actualizadas) |
| `2b029a8` | fix(BUG-010): toda la fila de las casillas del CSV es pulsable |
| `c395ddb` | fix(BUG-011): la tabla de iteraciones cuenta filas |
| `7d8cb62` | feat(CAMBIO-01): aviso de parámetros de la curva tapados por variables del proyecto |
| `b8b99d9` | feat(CAMBIO-02): la calculadora recuerda el modo Simple o Historial |
| `e1c94b4` | feat(CAMBIO-03): el ejemplo del seno en Contorno usa el disparo |
| `04421b6` | fix(BUG-012): dibujar las nubes de puntos de una vez para no bloquear Android 7 |

Los flujos Maestro de regresión (`maestro/20_…` y `maestro/21_…`) van en los commits de BUG-001 y CAMBIO-02. Quedan fuera de los commits `.gitignore` y `CLAUDE.md` (cambios del kit de auditoría) y el resto de `auditoria/`.

