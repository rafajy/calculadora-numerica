# Estudio de usabilidad — Calculadora Numérica 1.0.0

**Fecha:** 2026-12-02 · **Versión estudiada:** `master` `33bbd7c` (APK `medicion`) · **Dispositivo:** emulador `api37` (1080×2400, 420 dpi), instalación limpia, y emulador de la auditoría con datos.
**Capturas:** `auditoria/evidencias/usabilidad_20261202/` (`NN_nombre.png`; no van al repositorio).

## 1. Resumen

La app es **potente y rigurosa**: 77 módulos, 386 ejemplos con nombre, un veredicto honrado sobre cada resultado y una fase 29 que ya ordenó las pantallas de cálculo. Lo que le falta **no es contenido sino acogida, lenguaje y jerarquía visual**: está pensada para quien ya sabe qué método quiere. Quien la abre por primera vez ve un teclado de 42 teclas y 13 pestañas, una barra de 7 iconos y ninguna pista de lo que la app puede hacer por él.

**Los cinco problemas que más pesan:**
1. **Sin bienvenida ni punto de partida** (U1). La app abre en la calculadora; nada cuenta que detrás hay 77 herramientas.
2. **Habla en el idioma del método, no en el de la tarea** (U2). «Diferencias finitas, Richardson, jacobiano y hessiana», «Automático protegido», «Tolerancia absoluta 1e-12», «comprobado con Reevaluación de f(x)».
3. **Formularios con ruido** (U3). En Raíces, 5 bloques dicen «no se usa» y explican por qué.
4. **Jerarquía visual plana** (U4). Casi todo es texto en el mismo tono lavanda, con la tipografía por defecto, sin iconos (17 en toda la app, ninguno por módulo) ni imágenes.
5. **Lo útil está abajo** (U7, U9). Los ejemplos, lo primero que necesita un novato, están al final y plegados; en Raíces la primera gráfica es el residuo en escala logarítmica y la de la función, la intuitiva, tiene el nombre cortado.

**Lo que está bien y hay que conservar:** el armazón común (Calcular arriba y abajo, formulario que se pliega con «Cambiar los datos»), la banda de veredicto en color, los ejemplos con nombre y su «qué muestra», el historial por módulo, los errores precisos con propuesta, el contraste AA, la barra con la Calculadora siempre a mano y los toques de 48 dp.

## 2. Método

- **Evaluación heurística** (las 10 heurísticas de Nielsen y las pautas de Material 3) en dos recorridos:
  - **Persona A, nueva**: estudiante que quiere «resolver una ecuación» sin saber qué es Newton-Raphson. Instalación limpia, nivel Simple.
  - **Persona B, habitual**: docente o ingeniero que sabe el método y quiere ir rápido.
- **Tareas**: hacer una cuenta en la calculadora; encontrar cómo resolver una ecuación; resolverla con un ejemplo y entender el resultado; dibujar una función; guardar una variable; buscar ayuda; cambiar un ajuste.
- **Severidad** (de usabilidad, no de fallo): **Alta** = un novato se atasca o abandona; **Media** = cuesta o confunde, pero se sale; **Baja** = pulido.

## 3. Hallazgos

| ID | Dónde | Problema | Severidad | Evidencia |
|---|---|---|---|---|
| U1 | Arranque | Abre en la calculadora: no hay bienvenida, ni inicio, ni «¿qué quieres hacer?». Los 77 módulos solo se descubren tocando «Módulos» | **Alta** | `01_primera_apertura` |
| U2 | Todo | Lenguaje de método en lugar de tarea: catálogo, nombres de opciones, veredicto, interpretación («residuo», «cifras correctas según el error estimado») | **Alta** | `05_catalogo`, `09_raices_vacio`, `13_raices_resultado` |
| U3 | Formularios | Campos que el método no usa se muestran con «no se usa» y su porqué (Raíces: x₁, f′, f″, m, y a, b tras un ejemplo de Newton). La alternativa «intervalo o punto inicial» no se elige: se adivina | **Alta** | `09`, `10`, `12_raices_kepler_relleno` |
| U4 | Todo | Jerarquía plana: tarjetas del mismo lavanda, tipografía por defecto, números en monoespaciada, sin iconos por módulo ni campo, catálogo de solo texto | **Alta** | `05`, `13`, `21_catalogo_campos` |
| U5 | Calculadora | Resultado pequeño y a la derecha («e1 = 2,828…»), sin vista previa al escribir; expresión en notación de programador (`2*sin(pi/4)+sqrt(2)`); «e1» sin explicar; dos «= Calcular»; «Hist.» tachado para decir «apagado»; 13 pestañas en dos filas | Media | `01`, `03_calc_ok` |
| U6 | Navegación | 7 entradas en la barra: Variables y Funciones abren la misma pantalla; «Buscar» repite el buscador del catálogo; el nivel está en la barra, en el catálogo y en Ajustes; «Más» mezcla Ajustes y Ayuda con «Perfil general/álgebra/complejos/Ciencias» (son perfiles de teclado, sin explicación) | Media | `07_menu_nivel`, `08_menu_mas`, `16`, `17` |
| U7 | Módulos | Con el formulario vacío, los ejemplos están al final y plegados; un novato no los ve sin desplazarse | **Alta** | `09`, `10`, `11_raices_ejemplos` |
| U8 | Ayuda | Un muro de texto («Primeros pasos» describe 13 pestañas y las teclas alternativas en un párrafo) | Media | `19_ayuda` |
| U9 | Gráficas | En Raíces, la primera gráfica es el residuo (log) y la intuitiva («La función y las iteraciones (la línea verde es…») tiene el nombre cortado; las pestañas van apiladas. Gráficos 2D abre con un lienzo vacío | Media | `14`, `22_graficos` |
| U10 | Resultado | La cifra principal lleva 17 cifras (1,2880913132118377) aunque solo ~10 son fiables; abruma y no se lee | Media | `13` |
| U11 | Estados vacíos | Variables, Funciones y Buscar: solo una frase, sin un botón de ejemplo ni sugerencias | Media | `16`, `17`, `18_buscar` |
| U12 | Ajustes | El nivel se explica con un párrafo que enumera ~40 módulos; la pantalla es una lista larga sin secciones visuales | Baja | `20_ajustes` |
| U13 | Formularios | Etiquetas cortadas a letra 100 % («a (extremo izquierd…») | Baja | `09` |
| U14 | Resultado | Acciones (Guardar, Informe PDF, Copiar, Abrir en…) como enlaces de texto pequeños, sin iconos | Baja | `15_raices_resultado_3` |
| U15 | Calculadora | Un error de sintaxis dice dónde está, pero no ofrece arreglarlo («Cerrar el paréntesis») aunque el arreglo es evidente | Baja | `02_calc_resultado` |

## 4. Propuestas

### 4.1 Una entrada amable (U1, U6, U11)
- **Pantalla de Inicio** (nueva, primera de la barra) con:
  - un buscador grande: «¿Qué quieres calcular?» (módulos, métodos, conceptos y tareas: «resolver una ecuación», «área bajo una curva»…);
  - **tareas frecuentes en tarjetas con icono**: Hacer una cuenta · Resolver una ecuación · Dibujar una función · Derivar o integrar · Matrices y sistemas · Estadística · Ecuaciones diferenciales · Ver todo;
  - «Seguir donde lo dejé» (últimos módulos y cálculos) y favoritos.
- **Bienvenida la primera vez** (3 pantallas, saltable): qué es la app, cómo se lee un resultado (veredicto ✓ / ⚠ / ✗), y el nivel de uso con su efecto. Se puede volver a ver desde Ayuda.
- **Barra de 5 en lugar de 7**: Inicio · Calculadora · Módulos · Mis datos (variables, funciones y proyectos) · Más. El buscador vive en Inicio y en Módulos; el nivel, en un solo sitio (la cabecera de Módulos, y Ajustes). La calculadora sigue a un toque desde cualquier pantalla.
- **Estados vacíos útiles**: icono, una frase y un botón («Crear a = 3 de ejemplo», «Probar f(x) = x² − 2»); en Buscar, búsquedas sugeridas en chips.

### 4.2 Lenguaje de tarea, con el técnico a un toque (U2, U12)
- **Cada módulo con dos líneas**: qué hace en palabras llanas («Encuentra dónde una función vale cero») y, debajo y más pequeño, los métodos («Bisección, Newton, Brent…»).
- **Glosario tocable**: los términos técnicos (residuo, tolerancia, iteración, convergencia, error estimado…) van subrayados con puntos; al tocarlos sale una explicación de dos líneas con un ejemplo.
- **Interpretación en llano primero**: «La ecuación se cumple en x ≈ 1,288091313. Es fiable: unas 10 cifras correctas.» El detalle técnico sigue en «¿Cuánto me fío?».
- **Veredicto sin jerga**: «✓ Correcto · comprobado sustituyendo en f(x)» en lugar de «comprobado con Reevaluación de f(x)».
- **Opciones con nombre llano y valor técnico juntos** (decidido el 2026-12-02): el valor técnico **no se quita nunca**; se le antepone su sentido. Por ejemplo, «Precisión alta: tolerancia 1e-12» (y, al desplegar, «tolerancia absoluta 1e-12 · relativa 1e-12», editables como ahora).

### 4.3 Formularios que solo piden lo necesario (U3, U7, U13)
- **Ocultar lo que el método no usa** (no mostrar «no se usa»). Si el usuario cambia de método, aparecen los campos nuevos con una animación breve.
- **Alternativas explícitas**: «Buscar la raíz: ◉ entre dos valores ○ cerca de un valor».
- **Con el formulario vacío, los ejemplos arriba**: 2–3 tarjetas destacadas («Empieza con un ejemplo») y «Ver los 8»; con datos, vuelven a su sitio de ahora.
- **Etiquetas cortas** («a», «b», «x₀») con el texto de apoyo debajo («extremo izquierdo»), para que no se corten.
- **Vista previa de f(x)** bajo el campo de la función (una minigráfica) en Raíces, Derivadas, Integrales y Optimización: ayuda a elegir el intervalo.

### 4.4 Un sistema visual con carácter (U4, U10, U14)
- **Iconos por campo y por módulo** (21 campos, 77 módulos), en el color del campo: en el catálogo, en Inicio y en la cabecera del módulo.
- **Tipografía con escala clara**: títulos con más peso, cuerpo legible y **números en una fuente proporcional con cifras tabulares** (la monoespaciada solo en tablas y en el editor).
- **Tarjetas con jerarquía**: la cifra principal grande sobre blanco con el acento del campo; las secundarias, más discretas; menos lavanda repetido.
- **Cifras fiables por defecto**: la cifra principal muestra las cifras que avala el error estimado (1,288091313) y un toque muestra todas; lo que se copia o se guarda conserva la precisión completa.
- **Acciones con icono**: Guardar, Copiar, PDF, CSV y Abrir en…, en botones tonales con icono y texto.
- **Microanimaciones** sobrias: el formulario que se pliega, el veredicto que aparece y los campos que entran al cambiar de método.

### 4.5 Calculadora más clara (U5, U15) — *ver la decisión D1*
- **Resultado grande** bajo la expresión y **vista previa en vivo** mientras se escribe («= 2,828427…» en gris).
- **Expresión bonita** en el historial: 2·sin(π/4) + √2 (lo que se edita sigue siendo texto).
- **«e1» explicado**: «e1 = 2,828…» con un pie la primera vez («puedes usar e1 en otra cuenta»).
- **Un solo Calcular** (el de abajo, o la tecla «=»), «Historial» como interruptor con texto, y las pestañas del teclado en una fila deslizable con las 5 más usadas y «Más».
- **Arreglos evidentes con botón**: «Cerrar el paréntesis», «Añadir ×».

### 4.6 Gráficas y ayuda (U8, U9)
- **La gráfica intuitiva primero** (la función con la raíz marcada); el residuo, segunda. Pestañas cortas en una fila deslizable.
- **Gráficos 2D abre con una curva de ejemplo** y chips de sugerencias (sin x, x², e^x…).
- **Ayuda por pantalla**: «¿Qué hago aquí?» en 3 pasos con un dibujo sencillo; la ayuda larga queda como referencia, con índice y buscador.

## 5. Cómo no perder lo hecho

- **Ninguna información desaparece**: lo técnico se mueve a «¿Cuánto me fío?», a los detalles o a un toque, como en la fase 29.
- **Se conservan las etiquetas de prueba** (las 569 pruebas instrumentadas y las 3548 JVM siguen valiendo y detectan regresiones). Cada cambio, con su prueba antes.
- **Nivel Avanzado = densidad de ahora** si se prefiere: el lenguaje llano y los ejemplos arriba pueden limitarse a Simple e Intermedio.
- **Piloto primero**, como la 29A: se rediseñan dos o tres pantallas, lo pruebas en el móvil y solo entonces se extiende.
- Sin permiso INTERNET ni librerías nuevas salvo que lo apruebes (decisiones D2 y D3).

## 6. Plan por fases (actualizado con las respuestas: 7 fases, ≈ 110–140 h)

| Fase | Contenido | Horas | Resultado que verás |
|---|---|---|---|
| **30A · Piloto** | Fuente e iconos; sistema visual (tipografía, tarjetas, color del campo); Inicio (primera pestaña) y bienvenida de 3 pantallas; **calculadora mejorada** (resultado grande, vista previa, fórmula bonita, un Calcular, pestañas en una fila, vibración); **Raíces con todo** (tarea · método, campos no usados plegados, ejemplos arriba si está vacío, minigráfica con [a, b], cifras dudosas en gris, glosario, errores en tres partes, «Paso a paso» y «Cómo funciona») | 22–28 | Lo pruebas en el móvil y decides antes de extender |
| 30B · Entrada y navegación | Inicio completo («Seguir donde lo dejé», favoritos, «Prueba esto»), «Mis datos», ajuste «Barra compacta», estados vacíos con dibujos, recorrido con globos | 10–14 | La app se descubre sola |
| 30C · Lenguaje y catálogo | Tarea · método en los 77 módulos; catálogo en tarjetas con icono y color (y rejilla de iconos); glosario en toda la app; interpretación y veredicto en llano con lo técnico; «Precisión alta: tolerancia 1e-12» | 16–20 | Se entiende sin saber el método, y lo técnico sigue a la vista |
| 30D · Formularios de todos los módulos | Campos no usados plegados, alternativas explícitas, ejemplos arriba si está vacío, etiquetas cortas, fórmula bonita en los campos de función, minigráfica en Derivadas, Integrales y Optimización, errores en tres partes | 20–26 | Formularios cortos y claros en toda la app |
| 30E · Resultados y gráficas de todos los módulos | Cifras dudosas en gris (y su ajuste), gráfica intuitiva primero, pestañas en fila, acciones con icono, animaciones | 12–16 | Resultados que se leen de un vistazo |
| 30F · Explicar los métodos | «Cómo funciona este método» con dibujo para cada método; «Paso a paso» en los métodos iterativos (raíces, optimización, sistemas iterativos, EDO, interpolación…) | 18–24 | La app enseña además de calcular |
| 30G · Ayuda, Ajustes, Lectura fácil y widget | «¿Qué hago aquí?» por pantalla, ayuda con índice y buscador, Ajustes por secciones con iconos, ajuste «Lectura fácil», widget de pantalla de inicio | 12–16 | Ayuda que se usa y acceso rápido desde el móvil |

Cada fase se verifica como hasta ahora: prueba antes del código, `:core:test`, JVM de la app, lint, las instrumentadas en API 24 y 37 y una pasada en el móvil. Tras la 30A se para para que lo pruebes.

## 7. Decisiones que necesito

- **D1 · Calculadora.** En la fase 29 acordamos que «la Calculadora no cambia de manejo». ¿Se mantiene, o se le aplican las mejoras de 4.5 (resultado grande, vista previa, un solo Calcular, pestañas en una fila)?
- **D2 · Iconos.** Dibujarlos en el propio código (sin librerías, más trabajo) o añadir `material-icons-extended` (necesita tu permiso; R8 elimina los que no se usan).
- **D3 · Tipografía.** La del sistema con más jerarquía, o incluir una fuente libre (por ejemplo, Atkinson Hyperlegible o Inter, licencia OFL) como recurso de la app.
- **D4 · Inicio.** ¿La app abre en Inicio (recomendado para novatos) o sigue abriendo en la calculadora, con Inicio como primera pestaña?
- **D5 · Alcance del lenguaje llano.** ¿En todos los niveles o solo en Simple e Intermedio (Avanzado queda como ahora)?

**Decidido el 2026-12-02:** el lenguaje llano **acompaña** al técnico, no lo sustituye: «Precisión alta: tolerancia 1e-12», no solo «Precisión alta».

### Respuestas (2026-12-02)
| Decisión | Respuesta |
|---|---|
| D1 · Calculadora | **Mejorarla**: resultado grande, vista previa en vivo, notación matemática (√2, π), un solo Calcular y las pestañas del teclado en una fila deslizable |
| D4 · Inicio | **Inicio como primera pestaña de la barra, pero la app sigue abriendo en la Calculadora**. Bienvenida la primera vez |
| D2 y D3 · Iconos y fuente | **Permiso para `material-icons-extended`** y para incluir **una fuente libre (OFL)** como recurso de la app |
| D5 · Lenguaje | **En todos los niveles**, siempre con el lenguaje de **tarea y el de método juntos**: «Encuentra dónde una función vale cero · bisección, Newton, Brent…», «Precisión alta: tolerancia 1e-12». Lo técnico nunca se quita |
| 5 · Barra | **Las 7 entradas de ahora más Inicio** por omisión. **Ajuste opcional** «Barra compacta»: Inicio · Calculadora · Módulos · Mis datos · Más (Buscar en Inicio y Módulos; el nivel en la cabecera de Módulos) |
| 6 · Campos no usados | **Ocultos**, con una línea plegada «Otros datos de otros métodos (N) ▾» que los muestra con su «no se usa» y su porqué |
| 7 · Cifra principal | **Por omisión, todas las cifras con las no fiables en gris** (según el error estimado). **Ajuste** «Cifras del resultado»: todas con las dudosas en gris · solo las fiables, con «+N cifras» al tocar · todas iguales (como ahora). Lo que se copia o guarda va siempre completo |
| 8 · Vista previa de f(x) | **Minigráfica en vivo** bajo el campo de la función en Raíces, Derivadas, Integrales y Optimización; en Raíces marca el intervalo [a, b]. **Ajuste** para quitarla |
| 9 · Explicación del método | **Las dos**: modo «Paso a paso» opcional en el resultado (cada iteración en palabras con la gráfica de ese paso) y ficha fija «Cómo funciona este método» con su dibujo |
| 10 · Glosario | **Término subrayado con puntos**; al tocarlo, explicación de dos líneas con ejemplo |
| 11 · Bienvenida | **Las dos**: tres pantallas con dibujos la primera vez y, después, un recorrido opcional con globos sobre la pantalla real |
| 12 · Ilustraciones | **Dibujos vectoriales sencillos**, del color del tema, en la bienvenida, los estados vacíos y «¿Qué hago aquí?» |
| 13 · Sensación | **Animaciones breves y sobrias** y **vibración suave** en las teclas de la calculadora, que se puede quitar en Ajustes |
| 14 · Catálogo | **Tarjetas con el icono del módulo y el color de su campo**: lista de dos líneas (tarea · métodos) y, en la vista compacta, rejilla de iconos |
| 15 · Fórmula bonita | **Notación matemática real encima del campo** (fracciones apiladas, raíces, exponentes, π, ·) en la calculadora y en los campos de función; lo que se edita sigue siendo texto. **Ajuste** para quitarla |
| 16 · Compartir | **No**: bastan PDF, CSV y Copiar |
| 17 · Errores | **Tres partes**: qué ha pasado · por qué · qué puedes hacer, con botón cuando el arreglo es evidente |
| 18 · Inicio | Tareas frecuentes, «Seguir donde lo dejé», favoritos y la tarjeta diaria **«Prueba esto»** (uno de los 386 ejemplos) |
| 19 · Accesibilidad | Ajuste **«Lectura fácil»**: letra algo mayor, más espacio y, en la tarjeta, solo cifra, frase y veredicto (lo demás plegado) |
| 20 · Acceso rápido | **Widget** de pantalla de inicio de Android: calculadora mínima y favoritos |
