# Formato obligatorio de las respuestas

El trabajo tiene tres momentos y cada uno tiene su formato:

- **Parte A**: ronda 1, las 4 propuestas.
- **Parte B**: cada ronda de ajuste.
- **Parte C**: el paquete final, que solo se entrega cuando el dueño escribe `PAQUETE FINAL`.

Escribe en español. `<PREFIJO>` es la letra que te ha dado el dueño (por ejemplo `A`). Las partes A y B las lee una persona. La parte C se
procesa de forma semiautomática: en ella, **respeta los encabezados, los nombres de los campos y los valores permitidos al pie de la letra**.

## Las pantallas que hay que retratar

Las cuatro propuestas retratan **las mismas pantallas**, para poder compararlas una a una con la versión actual. Están en
`pantallas_de_referencia/` con su número delante (`P07_raices_al_abrir.jpg`…). Las 10 primeras son **obligatorias** y las dos últimas,
**muy recomendables**.

| Nº | Pantalla | Qué debe verse | Captura actual | Árbol |
|---|---|---|---|---|
| P01 | Calculadora vacía | barra, pantalla de la calculadora, pestañas de funciones y teclado completo | `g01_calculadora_vacia_p01.jpg` | `g01_calculadora_vacia.txt` |
| P02 | Calculadora con historial | una operación hecha, su resultado y el historial | `g04_calculadora_con_historial_p01.jpg` | `g04_calculadora_con_historial.txt` |
| P03 | Menú «Más» | el menú desplegado con todas sus entradas | `g05_menu_mas.jpg` | — |
| P04 | Inicio | la pantalla de Inicio desde arriba | `g07_inicio_p01.jpg` | `g07_inicio.txt` |
| P05 | Catálogo de módulos | el principio del catálogo en nivel Avanzado | `g09_catalogo_avanzado_p01.jpg` | `g09_catalogo_avanzado.txt` |
| P06 | Buscar | la búsqueda «raíz» con sus resultados | `g12_busqueda_raiz_p01.jpg` | `g12_busqueda_raiz.txt` |
| P07 | Módulo al abrir | Raíces de una ecuación, vacío, con su formulario | `m01_raices_1_al_abrir_p01.jpg` | `m01_raices_1_al_abrir.txt` |
| P08 | Módulo con resultado | Raíces tras calcular: cifra principal, veredicto, precisión y acciones | `m01_raices_2_resultado_p01.jpg` | `m01_raices_2_resultado.txt` |
| P09 | Resultado con gráfica | EDO de valor inicial: veredicto, gráfica y tabla | `m20_edo_2_resultado_p02.jpg` | `m20_edo_2_resultado.txt` |
| P10 | Ajustes | el principio de Ajustes | `g16_ajustes_p01.jpg` | `g16_ajustes.txt` |
| P11 | ¿Qué hago aquí? | la ayuda de la Calculadora abierta | `g06_que_hago_aqui_calculadora.jpg` | — |
| P12 | Tema oscuro | Integrales en tema oscuro | `t05_oscuro_integrales_p01.jpg` | `t05_oscuro_integrales.txt` |

Una pantalla de módulo (P07, P08 y P09) vale para los 82 módulos, que comparten el mismo armazón. Dibújala de forma que se vea cómo quedaría
en cualquiera de ellos.

## Cómo deben ser las imágenes (en todas las partes)

- **Cada pantalla**: PNG en vertical, proporción de móvil 9:20. Mejor a **1080 × 2400 px** (360 × 800 dp a 3×); como mínimo 720 × 1600 px.
  Incluye la barra superior de la app. La barra de estado de Android es opcional.
- **Contenido real**: los textos de la app (`textos/strings.xml` y árboles) y los mismos datos que en la captura de referencia. Nada de
  «Lorem ipsum» ni de cifras inventadas.
- **Si la pantalla no cabe en una imagen** (por ejemplo, un resultado largo), retrata lo que se ve al abrirla y, si hace falta, una segunda
  imagen con lo que se ve al bajar (`…_b.png`).
- **Mosaicos**: imágenes apaisadas con **6 pantallas como mucho**, preferiblemente en 3 columnas × 2 filas, sobre fondo gris claro. Cada
  pantalla lleva encima un rótulo legible: `<PREFIJO> · Propuesta N · P07 Módulo al abrir`.
- **Si el texto sale deformado** (pasa con los modelos de imágenes), escribe el texto correcto en la descripción. Lo escrito manda sobre la
  imagen.

---

# Parte A · Ronda 1: las 4 propuestas

Un documento (o un mensaje) con esta estructura, más las imágenes:

```
# Propuestas de interfaz · <PREFIJO> · ronda 1 · <nombre del agente o modelo> · <fecha AAAA-MM-DD>

## Resumen
<5–10 líneas: los problemas de interfaz y de usabilidad más importantes que has visto, con las capturas que los muestran.
 Si algún fichero no se abría o te faltaba información, dilo aquí.>

## Propuesta 1 · <nombre corto y evocador>
### Idea
<2–4 líneas: el concepto y el carácter visual>
### Para quién
<qué tipo de usuario sale más beneficiado, y qué pasa con los demás>
### Problemas que resuelve
<lista: problema → cómo lo resuelve, citando capturas («m01_raices_2_resultado_p01.jpg»)>
### Sistema visual
<tabla con los colores principales en hexadecimal, en claro y en oscuro: primario, fondo, superficies, texto, contorno, error, éxito y aviso;
 tipografía (familia, tamaños de título, cuerpo y cifra principal); formas (radios de las esquinas); iconos (estilo); densidad; movimiento>
### Cambios de usabilidad
<lista numerada: qué cambia, en qué pantallas y dónde queda todo lo que se mueve o se pliega (y con cuántos toques se llega)>
### Pantallas
| Nº | Qué cambia respecto a la versión actual |
|---|---|
| P01 | … |
…
### Imágenes
<los nombres de los mosaicos: <PREFIJO>_r1_propuesta1_mosaico1.png (P01–P06) y <PREFIJO>_r1_propuesta1_mosaico2.png (P07–P12)>
### Ventajas
### Inconvenientes
### Esfuerzo
<S (unas horas) | M (uno o dos días) | L (varios días), y qué es lo más costoso>
### Reglas
<«Cumple R-0 a R-14», o qué regla podría rozar y por qué>

## Propuesta 2 · …
## Propuesta 3 · …
## Propuesta 4 · …

## Comparación
| Criterio | Propuesta 1 | Propuesta 2 | Propuesta 3 | Propuesta 4 |
|---|---|---|---|---|
| Atractivo visual | | | | |
| Facilidad para quien empieza | | | | |
| Rapidez para el experto | | | | |
| 320 dp y 130 % | | | | |
| Tema oscuro | | | | |
| Accesibilidad | | | | |
| Esfuerzo | | | | |
| Riesgo de que no guste | | | | |

## Recomendación
<cuál recomiendas, por qué, y qué partes de las otras se podrían combinar con ella>

## Fallos vistos
<opcional: lo que parezca un fallo en las capturas (texto cortado, solapes…), con la captura y una línea>
```

Imágenes de la ronda 1: **dos mosaicos por propuesta** (P01–P06 y P07–P12), 8 en total, con los nombres
`<PREFIJO>_r1_propuesta<N>_mosaico<1|2>.png`. Si solo haces las 10 obligatorias, el segundo mosaico lleva P07–P10.

---

# Parte B · Rondas de ajuste

En cada ronda, un documento (o un mensaje) con esta estructura, más las imágenes:

```
# Propuesta revisada · <PREFIJO> · ronda <N> · <fecha AAAA-MM-DD>

## Qué me has pedido
<lista, con tus palabras, de lo que ha pedido el dueño>

## Qué he cambiado
<lista: cada petición → qué has hecho. Si algo no lo has hecho (porque rompe una regla o choca con otra petición), dilo y ofrece la
 alternativa>

## Sistema visual
<solo si ha cambiado: la tabla completa, no solo lo que cambia>

## Pantallas
| Nº | Qué cambia respecto a la ronda anterior |
|---|---|

## Imágenes
<los nombres de los mosaicos: <PREFIJO>_r<N>_mosaico<k>.png, 6 pantallas como mucho en cada uno>
```

Retrata de nuevo **todas las pantallas a las que afecte el cambio** (si cambia el sistema visual, las 12). Si el dueño pide pantallas nuevas,
rotúlalas con el nombre de su captura (por ejemplo `t07_escala130_raices`).

---

# Parte C · Paquete final (solo con `PAQUETE FINAL`)

## Estructura

```
entrega_<PREFIJO>/
├── cambios_<PREFIJO>.md           los cambios, uno por ficha (ver abajo)
├── tokens_<PREFIJO>.yaml          el sistema visual completo (ver abajo)
├── imagenes/
│   ├── pantallas/                 cada pantalla suelta, 1080 × 2400 px (mínimo 720 × 1600)
│   │   ├── P01_calculadora_vacia.png
│   │   ├── …                      P01–P12 con su nombre de pantallas_de_referencia/ y extensión .png
│   │   ├── P08_raices_resultado_b.png       (si hace falta una segunda imagen al bajar)
│   │   └── t07_escala130_raices.png         (las pantallas extra, con el nombre de su captura sin _pNN)
│   ├── mosaicos/                  mosaico_01.png, mosaico_02.png…, 6 pantallas como mucho
│   └── detalles/                  opcional: un componente ampliado con sus medidas acotadas, <ID>_<qué>.png
└── fuentes/                       opcional: HTML, SVG o código con que dibujaste las imágenes
```

Comprímelo en `entrega_<PREFIJO>.zip` si puedes crear ficheros. Si no puedes, escribe `cambios_<PREFIJO>.md` y `tokens_<PREFIJO>.yaml` en tu
respuesta, cada uno en su propio bloque de código, y da las imágenes una a una con su nombre de fichero.

## `cambios_<PREFIJO>.md`

La versión acordada, **partida en cambios pequeños e independientes**: el dueño puede quedarse solo con algunos y cada uno se aplica y se
deshace por separado.

```
# Cambios de interfaz · <PREFIJO> · <nombre del agente o modelo> · <fecha AAAA-MM-DD>

## Versión acordada
<3–8 líneas: de qué propuesta sale y qué se combinó o ajustó en las rondas>

## Índice
| ID | Título | Tipo | Alcance | Prioridad | Esfuerzo | Depende de | Imágenes |
|---|---|---|---|---|---|---|---|
| A-001 | Aplicar el sistema visual «<nombre>» | visual | global | alta | M | — | todas |
…

## Orden de aplicación
<lotes de 3–8 cambios para probarlos en el móvil por tandas, en qué orden y por qué>

## A-001 · <título corto en imperativo>
<bloque yaml con la ficha, ver abajo>
### Problema
### Propuesta
### Imágenes
### Textos
### Dónde queda cada cosa
### Criterios de aceptación
### Riesgos y alternativas

## A-002 · …
```

**El primer cambio (`A-001`) es siempre el sistema visual** (`tokens_<PREFIJO>.yaml`), solo con colores, tipografía, formas e iconos, sin
mover nada de sitio. Así el dueño puede quedarse con el aspecto nuevo sin los cambios de disposición, o al revés. El resto de cambios no deben
depender de él, salvo que sea inevitable (decláralo en `depende_de`).

### La ficha (bloque `yaml`, obligatorio en cada cambio)

````
```yaml
id: A-002                       # <PREFIJO>-NNN, correlativo, sin huecos
titulo: Agrupar las acciones del resultado en una fila
tipo: disposicion               # uno: visual | disposicion | navegacion | texto | interaccion | accesibilidad | ayuda | coherencia
alcance: componente             # uno: global | componente | pantalla | modulo
componentes: [ResultadoModulo]  # nombres de inventario/componentes_comunes.md; [] si ninguno
pantallas: [modulos]            # de: calculadora, inicio, mis_datos, catalogo, buscar, recientes, ayuda, ajustes, que_hago_aqui, recorrido, widget, modulos, menu, barra
modulos: todos                  # «todos», «ninguno» o lista de IDs de inventario/modulos.md: [RAICES, INTEGRALES]
capturas: [m01_raices_2_resultado_p01.jpg]   # capturas actuales que muestran lo que cambia (al menos una)
imagenes: [P08_raices_resultado.png]         # imágenes de imagenes/ donde se ve el cambio (al menos una)
elementos: [boton_guardar_rz, boton_csv_rz]  # #etiquetas de arboles/*.txt afectadas, si las sabes
prioridad: alta                 # alta | media | baja
impacto: alto                   # alto | medio | bajo  (cuánto mejora la experiencia)
esfuerzo: S                     # S (< 2 h) | M (2–8 h) | L (> 8 h), a tu mejor estimación
nivel_de_uso: todos             # todos | sencillo | intermedio | avanzado  (en qué niveles se aplica)
depende_de: []                  # IDs de otros cambios tuyos que deben aplicarse antes
incompatible_con: []            # IDs que no pueden convivir con este
como_ajuste: no                 # no | opcional_nuevo_por_omision | opcional_actual_por_omision
nombre_del_ajuste: ""           # si como_ajuste ≠ no: texto del interruptor en Ajustes y en qué sección
elimina_algo: no                # SIEMPRE «no» (regla R-1). Lo que se mueva se explica en «Dónde queda cada cosa»
necesita_libreria: no           # no | nombre de la librería (regla R-4; da también la alternativa sin ella)
rompe_regla: no                 # no | R-x (solo si la rompes a sabiendas; argumenta en «Riesgos y alternativas»)
```
````

### Las secciones (todas obligatorias; si una no aplica, escribe «No aplica.»)

- **Problema**: qué se ve, dónde (captura y, si puedes, `#etiqueta`) y por qué molesta, a quién (novato / experto / con baja visión…). Datos
  medibles cuando los haya («la cifra principal queda a 1,6 pantallas del principio», «hay 7 botones con el mismo texto»).
- **Propuesta**: el comportamiento exacto que debe tener la app después. Concreto y sin ambigüedad: qué elemento, en qué orden, con qué tamaño
  (en dp y sp), con qué color (nombre del token de `tokens_<PREFIJO>.yaml`), qué pasa al tocar, en qué estados (vacío, calculando, error,
  resultado), en vertical y en horizontal, con la interfaz al 130 %, en tema oscuro. Si cambia un componente común, di qué parámetro o qué
  parte.
- **Imágenes**: las imágenes donde se ve el cambio, cada una con una línea de qué mirar en ella («P08: la fila de acciones bajo el veredicto»).
  Si ayuda a precisar medidas o el orden, añade un boceto ASCII o una imagen en `imagenes/detalles/`.
- **Textos**: cada texto nuevo o cambiado, con la clave de `textos/strings.xml` si existe (`clave_existente: «antes» → «después»`) o una clave
  nueva sugerida (`nueva: res_mas_acciones = «Más acciones»`). Plurales con sus formas («1 número» / «%d números»).
- **Dónde queda cada cosa**: lista de todo lo que se mueve, se pliega o cambia de aspecto, con su nuevo sitio y cuántos toques cuesta
  llegar («Informe PDF: en el menú ⋯ de la fila de acciones, 2 toques; antes 1»). Si no se mueve nada: «Nada se mueve.».
- **Criterios de aceptación**: 2–6 comprobaciones verificables, que se puedan convertir en pruebas automáticas o en un paso a mirar en el móvil.
  Por ejemplo: «En 320 dp de ancho, los tres botones caben en una fila sin cortar su texto», «TalkBack lee "Más acciones"», «Con
  Lectura fácil, la fila sigue visible».
- **Riesgos y alternativas**: qué podría salir mal o no gustar, y una alternativa más conservadora si la hay.

### Normas de estilo

- **Una idea por cambio.** Si un cambio tiene partes que se pueden querer por separado, divídelo en varios con `depende_de`.
- **Todo lo que se ve en las imágenes y difiere de la versión actual debe estar en algún cambio.** Si en una imagen hay algo que no está en
  ningún cambio, no se aplicará.
- Cita capturas por su **nombre de archivo exacto** y elementos por su **`#etiqueta`** exacta del árbol.
- No describas cómo programarlo salvo que ayude (el que los aplica conoce el código). Sí di qué componente común tocar si lo sabes.
- No repitas lo que ya existe en la app ni lo que el dueño ya rechazó (ver `03_LA_APP.md` §6).
- Si algo de las capturas parece un **fallo** (texto cortado, solapes, algo que no se ve), añádelo al final en una sección
  `## Fallos vistos` con la captura y una línea; no hace falta ficha.

## `tokens_<PREFIJO>.yaml`

El sistema visual completo, con valores exactos. Usa los nombres de los roles de color de Material 3 (los mismos que en
`codigo_referencia/Color.kt`) más los propios de la app. Los colores, en `"#RRGGBB"`.

```yaml
nombre: "Aurora"                     # nombre corto del estilo, como aparecerá en Ajustes
como_ajuste: paleta_nueva            # paleta_nueva (se añade a las 6 paletas actuales) | estilo_nuevo (ajuste «Estilo: Actual / <nombre>»)
por_omision: no                      # si: pasa a ser el aspecto con el que se instala la app; no: hay que elegirlo en Ajustes
colores:
  claro:
    primary: "#……"
    onPrimary: "#……"
    primaryContainer: "#……"
    onPrimaryContainer: "#……"
    secondary: "#……"
    onSecondary: "#……"
    secondaryContainer: "#……"
    onSecondaryContainer: "#……"
    tertiary: "#……"
    onTertiary: "#……"
    tertiaryContainer: "#……"
    onTertiaryContainer: "#……"
    background: "#……"
    onBackground: "#……"
    surface: "#……"
    onSurface: "#……"
    surfaceVariant: "#……"
    onSurfaceVariant: "#……"
    surfaceContainerLowest: "#……"
    surfaceContainerLow: "#……"
    surfaceContainer: "#……"
    surfaceContainerHigh: "#……"
    surfaceContainerHighest: "#……"
    outline: "#……"
    outlineVariant: "#……"
    error: "#……"
    onError: "#……"
    errorContainer: "#……"
    onErrorContainer: "#……"
    inverseSurface: "#……"
    inverseOnSurface: "#……"
    inversePrimary: "#……"
    # propios de la app
    exito: "#……"
    contenedorExito: "#……"
    enContenedorExito: "#……"
    aviso: "#……"
    contenedorAviso: "#……"
    enContenedorAviso: "#……"
  oscuro:
    # los mismos nombres
tipografia:
  familia: Inter                     # Inter (aprobada) o «sistema»; ninguna otra sin permiso (R-4)
  roles:                             # los que cambien respecto a codigo_referencia/Type.kt; tamaño e interlineado en sp
    titleLarge:  { tamano: 22, interlineado: 28, peso: SemiBold, espaciado: 0 }
    bodyMedium:  { tamano: 14, interlineado: 20, peso: Normal, espaciado: 0.25 }
    # …
  cifra_principal: { tamano: 34, interlineado: 40, peso: Medium, cifras_tabulares: si }
formas:                              # radios de las esquinas en dp
  extraSmall: 4
  small: 8
  medium: 12
  large: 16
  extraLarge: 28
espaciado:                           # en dp
  margen_lateral: 16
  entre_secciones: 12
  dentro_de_tarjeta: 12
elevacion:                           # en dp, o «tono» si se usa color en vez de sombra
  tarjeta: 0
  barra_superior: 0
iconos:
  estilo: outlined                   # filled | outlined | rounded | sharp | twotone (todos en material-icons-extended)
  cambios:                           # solo los que cambian: dónde → nombre del icono de Material
    barra_inicio: Home
contraste:                           # pares texto/fondo comprobados, con su relación (mínimo 4,5:1 en texto normal)
  - { texto: onPrimary, fondo: primary, claro: 7.1, oscuro: 6.3 }
```
