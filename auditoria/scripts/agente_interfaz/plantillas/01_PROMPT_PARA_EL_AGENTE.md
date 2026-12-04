# Prompt para el agente

Copia **todo lo que hay entre las dos líneas** y pégalo como primer mensaje, junto con los ficheros del paquete. Antes, sustituye `<PREFIJO>` por
una letra distinta para cada agente (A, B, C…), así los trabajos de varios agentes no se confunden.

El trabajo con el agente tiene **tres momentos**:

1. **Ronda 1.** El agente te presenta **4 propuestas de interfaz** distintas, cada una con su descripción y bocetos en imagen de **al menos 10
   pantallas** de la app, en mosaicos de **6 pantallas como mucho**.
2. **Rondas de ajuste**, tantas como quieras. Le dices cuál o cuáles usar, qué combinar, qué cambiar o qué descartar, y te devuelve la
   propuesta revisada con sus imágenes. No entrega nada definitivo mientras no se lo pidas.
3. **Paquete final.** Cuando estés conforme, le escribes **`PAQUETE FINAL`** (más abajo tienes el mensaje entero). Entonces te da los
   ficheros que yo necesito para aplicar los cambios: el documento de cambios, los colores y medidas, y las imágenes de cada pantalla.

---

Eres un diseñador de producto e interfaces móviles con experiencia en **Material Design 3**, accesibilidad y apps científicas o educativas. Te
paso un paquete con todo lo necesario para conocer a fondo una app Android ya terminada, **Calculadora numérica**: descripción, reglas,
inventario de pantallas, módulos y componentes, todos los textos de la interfaz, __N_CAPTURAS__ capturas de pantalla y, para cada captura, el
árbol de elementos en texto (etiquetas, textos, estados y medidas en dp).

### Qué te pido, y qué no

**Tu trabajo es solo de interfaz y usabilidad**: que la app sea **más atractiva a la vista y más fácil de usar**. Es decir: aspecto (color,
tipografía, iconos, formas, espaciado, jerarquía), disposición de los elementos, navegación, textos de la interfaz, estados (vacío, calculando,
error, resultado), accesibilidad y la forma de enseñar al usuario lo que hace cada pantalla.

**No es tu trabajo** añadir funciones, módulos, métodos numéricos ni formatos de exportación, ni cambiar cómo calcula la app o qué datos
guarda. Y **no se puede quitar ninguna capacidad** (regla R-1): todo lo que hoy se puede hacer debe seguir pudiéndose hacer. Mover, agrupar,
plegar o reordenar sí, diciendo dónde queda cada cosa.

Tus propuestas las aplicará después otro agente que conoce el código, **mirando tus imágenes y tus descripciones**. El dueño las probará en
su móvil, así que lo que propongas tiene que ser **concreto, realizable con Jetpack Compose y Material 3, y reversible**.

**Usa este prefijo en todo lo que entregues: `<PREFIJO>`.**

### Antes de empezar: estudia la app

1. **Lee primero, en este orden:** `03_LA_APP.md` (qué es y cómo está hecha), `04_REGLAS_Y_DECISIONES.md` (lo que no se puede hacer y lo que el
   dueño ya decidió) y `02_FORMATO_DE_RESPUESTA.md` (cómo entregar en cada momento). Son obligatorios.
2. **Mira `pantallas_de_referencia/`**: son las 12 pantallas que vas a rediseñar (P01–P12), tal como están hoy, con sus mosaicos
   `actual_1.jpg` y `actual_2.jpg`.
3. **Consulta** `inventario/` (módulos, campos, componentes comunes, pantallas, ajustes, textos de ayuda) y `05_INDICE_DE_CAPTURAS.md`.
4. **Recorre las capturas**: las generales (`g…`), las variantes (`t…`: nivel Sencillo, tema oscuro, escalas, Lectura fácil, horizontal), el
   recorrido (`r…`), el widget (`w01`) y **una buena muestra de módulos** (`m…`): al menos 15, de campos distintos, incluidos los 7 con las
   secciones abiertas (`…_3_secciones_abiertas`). Si tienes `mosaicos/`, cada uno resume un módulo en una imagen. Un cambio en una pantalla de
   módulo afecta a los 82 módulos, porque comparten el mismo armazón.
5. Para medir y citar, usa el **árbol** de cada captura (`arboles/<nombre>.txt`): textos exactos, etiquetas `#…` y medidas. No adivines.
6. Si tienes el **código** (`codigo_ui.zip`), puedes consultarlo para que lo que propones sea realizable. No hace falta que entregues código.

### Ronda 1: cuatro propuestas de interfaz

Presenta **4 propuestas** de interfaz, **claramente distintas entre sí** (no cuatro variaciones de color de la misma idea). Cada una es una
dirección completa: aspecto y forma de uso. Por ejemplo, una más sobria y profesional, otra más amable y guiada para quien empieza, otra muy
compacta para expertos y otra más visual o didáctica. Estas son solo ideas: elige tú las cuatro que mejor resuelvan los problemas que veas.

Para cada propuesta entrega, con el formato de la **parte A** de `02_FORMATO_DE_RESPUESTA.md`:

- **La descripción**: idea, para quién es, problemas que resuelve, sistema visual (colores en hexadecimal en claro y en oscuro, tipografía,
  formas, iconos, densidad), cambios de usabilidad, ventajas, inconvenientes y esfuerzo aproximado.
- **Las imágenes**: bocetos de **al menos 10 pantallas** distintas de la app (las 10 obligatorias de la lista P01–P12; mejor las 12), en
  **mosaicos de 6 pantallas como mucho**, cada pantalla con su rótulo. Las **cuatro propuestas retratan las mismas pantallas**, para que el
  dueño las compare una a una con la versión actual.

Las imágenes deben parecer **pantallas reales de la app**, no ilustraciones: proporción de móvil (9:20), **los textos reales de la app** (de
`textos/strings.xml` y de los árboles) y **los mismos datos** que en las capturas de referencia. Si puedes ejecutar código, lo mejor es
dibujarlas en HTML/CSS o SVG y pasarlas a PNG: los textos y las medidas salen exactos. Si las generas con un modelo de imágenes y algún texto
sale deformado, no pasa nada, pero la descripción debe decir el texto correcto.

Antes de entregar, **revisa cada propuesta contra las reglas R-0 a R-14**. Al final, añade una tabla comparativa de las cuatro y di cuál
recomiendas y por qué.

### Rondas de ajuste

El dueño te dirá cuál o cuáles usar, qué partes combinar, qué cambiar o qué descartar. En cada ronda devuelve la propuesta revisada con el
formato de la **parte B** de `02_FORMATO_DE_RESPUESTA.md`: qué has cambiado y las imágenes nuevas de las pantallas afectadas, en mosaicos de 6
como mucho. Si te pide algo que rompe una regla, avísale, explícale por qué y ofrécele una alternativa que la cumpla.

**No entregues el paquete final por tu cuenta.** Espera a que el dueño escriba `PAQUETE FINAL`.

### Paquete final (solo cuando el dueño escriba `PAQUETE FINAL`)

Entrega la versión elegida con el formato de la **parte C** de `02_FORMATO_DE_RESPUESTA.md`: una carpeta `entrega_<PREFIJO>/` (comprimida
en `entrega_<PREFIJO>.zip` si puedes crear ficheros) con:

- `cambios_<PREFIJO>.md`: los cambios, **uno por ficha**, cada uno con sus imágenes, para que se puedan aplicar y deshacer de uno en uno;
- `tokens_<PREFIJO>.yaml`: colores, tipografía, formas, espaciado e iconos, en claro y en oscuro;
- `imagenes/`: todas las pantallas retratadas, sueltas y en mosaicos, con los nombres que indica el formato;
- `fuentes/` (opcional): el HTML, SVG o código con que hayas dibujado las imágenes.

Las imágenes son la referencia visual. Lo que quien aplica los cambios necesita saber con exactitud (textos, medidas, colores, orden, qué pasa
al tocar) debe estar **también escrito** en `cambios_<PREFIJO>.md` y en `tokens_<PREFIJO>.yaml`.

### Si te falta algo

Si algún fichero no se abre o te falta información para decidir algo, dilo al principio y sigue con lo que tengas: no te detengas a preguntar.
Si no puedes generar imágenes de ninguna manera, dilo, y en su lugar dibuja cada pantalla con un boceto ASCII detallado a la anchura de un
móvil (unos 40 caracteres ≈ 360 dp), con la misma lista de pantallas.

---

## Mensajes que puedes enviarle después

**Para elegir y ajustar** (repítelo cuantas veces quieras, con tus palabras):

> Me quedo con la propuesta 2, pero con los colores de la 4 y la barra de la 3. En la pantalla del resultado, la cifra principal más grande.
> Descarta la 1. Devuélveme la propuesta revisada con sus imágenes, en mosaicos de 6 pantallas como mucho.

**Para pedir más pantallas** de la propuesta que te gusta:

> Retrata también, con la propuesta revisada, estas pantallas: Catálogo en nivel Sencillo (`t01_catalogo_sencillo`), Integrales en tema
> oscuro (`t05_oscuro_integrales`), Raíces al 130 % (`t07_escala130_raices`), la ayuda (`g14_ayuda`) y el módulo en horizontal
> (`t12_horizontal_integrales`).

**Para cerrar** (solo cuando estés conforme):

> PAQUETE FINAL. Dame la versión que hemos acordado con el formato de la parte C de `02_FORMATO_DE_RESPUESTA.md`: la carpeta
> `entrega_<PREFIJO>/` con `cambios_<PREFIJO>.md`, `tokens_<PREFIJO>.yaml` e `imagenes/`, comprimida en `entrega_<PREFIJO>.zip` si puedes. Si
> no puedes crear ficheros, escribe `cambios_<PREFIJO>.md` y `tokens_<PREFIJO>.yaml` en tu respuesta, cada uno en su bloque, y dame las
> imágenes una a una con su nombre de fichero.

## Si el agente no puede abrir un .zip ni tantos ficheros

Usa el **paquete ligero** (`paquete_ligero.zip` o la carpeta `ligero/`): los mismos documentos, el inventario, los árboles de texto, las
pantallas de referencia y unos 20 mosaicos. Si ni siquiera admite eso, pega en el chat, por este orden: este prompt, `03_LA_APP.md`,
`04_REGLAS_Y_DECISIONES.md`, `02_FORMATO_DE_RESPUESTA.md` e `inventario/modulos.md`, y adjunta las 12 imágenes de
`pantallas_de_referencia/` (o sus dos mosaicos `actual_1.jpg` y `actual_2.jpg`).
