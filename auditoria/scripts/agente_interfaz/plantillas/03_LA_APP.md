# La app: Calculadora numérica (Android)

> Documento para el agente que va a proponer mejoras de la interfaz. Léelo entero antes de mirar las capturas. Los datos exactos de cada pantalla
> están en `arboles/` (texto) y `capturas/` (imagen); la lista completa de módulos, en `inventario/modulos.md`.

Versión retratada: **__VERSION__** (commit `__COMMIT__`, __FECHA__). Capturas en un emulador Android 17 (API 37) de 1080×2400 px a 420 dpi,
es decir **411×914 dp**, salvo que el nombre de la captura diga otra cosa. El móvil real del dueño tiene 375 dp de ancho: lo que aquí cabe justo,
allí no cabe.

## 1. Qué es y para quién

- Calculadora científica **y numérica** para Android, **100 % sin conexión** (no tiene permiso de Internet), sin anuncios ni analítica, en español.
- Público: estudiantes de ciencias e ingeniería, docentes e ingenieros. Desde «hacer una cuenta» hasta EDP, elementos finitos o Schrödinger.
- Es **rigurosa**: todo resultado numérico dice su valor, su error estimado, el residuo, las iteraciones, el criterio de parada y los avisos, y
  lleva un **veredicto** (✓ correcto / ⚠ con reservas / ✗ no fiable). Nunca presenta como válido un resultado que no convergió.
- Tiene **82 entradas de catálogo** agrupadas en **21 campos** (Números, Cálculo, Álgebra lineal, EDO, Física, Química, Poblaciones…), con
  cerca de **386 ejemplos con nombre**. Cada módulo implementa varios métodos (bisección, Newton, Brent, Simpson, Gauss-Kronrod, RK45, BDF2…).
- Especificación funcional completa: `documentos/SPEC.md`.

## 2. Principios que el dueño ha fijado (ver también `04_REGLAS_Y_DECISIONES.md`)

1. **No se quita nada.** Ninguna capacidad, módulo, método, opción, dato del resultado ni ajuste puede desaparecer. Se puede mover, plegar,
   reordenar o resumir, siempre con el camino para llegar a ello.
2. **Lenguaje de tarea y de método juntos.** «Encuentra dónde una función vale cero · bisección, Newton, Brent…»; «Precisión alta: tolerancia
   1e-12». El sentido llano **acompaña** al dato técnico, nunca lo sustituye.
3. **Interfaz tranquila.** Las ayudas que se mueven o calculan solas (vista previa, minigráfica) van **apagadas por omisión** y se activan en
   Ajustes. Lo opcional va plegado. Nada de controles a medio ver que obliguen a deslizar a lo ancho.
4. **Igual en todos los módulos.** Lo que se mejora en uno debe valer para todos (por eso existen componentes comunes).

## 3. Estructura general

### 3.1 Barra superior (siempre visible)
De izquierda a derecha, con icono y nombre debajo: **Inicio · Calc. · Variables · Func. · Módulos · Buscar · [nivel] · Más (⋮)**.
- «[nivel]» es un círculo con la inicial del nivel de uso (S/I/A) y su nombre; cambia el nivel del proyecto.
- «Más» abre el menú: ¿Qué hago aquí? · Inicio · Recientes · Ayuda · Ajustes · perfiles de teclado.
- Ajuste **«Barra compacta»**: Inicio · Calculadora · Módulos · Mis datos · Más.
- En una pantalla de módulo, la barra conserva la Calculadora a un toque y añade «Volver», el título del módulo y «Calcular».
- Los nombres bajo los iconos salen en todos los tamaños de interfaz; la letra se encoge hasta 7 sp si no caben.

### 3.2 Pantallas generales
| Pantalla | Qué hace | Capturas |
|---|---|---|
| **Calculadora** (la app abre aquí) | Editor de expresiones con cursor, teclado propio de 7 filas con 13 «familias» de teclas en pestañas (Trig, Hiperb., Pot/Log, Compl., Enteros, Teoría, Estad., Matrices, Polin., Mis f/x, Mis var, ABC, Todas f(x)), teclas con alternativa pequeña arriba (⇧), Rad/Grad, Historial (interruptor), deshacer/rehacer, teclado de Android a petición, resultado grande, historial de sesión e1, e2… pulsable, «Guardar en variable» | `g01`–`g04` |
| **Inicio** | Buscador «¿Qué quieres calcular?», tareas frecuentes en tarjetas con icono, «Seguir donde lo dejé», favoritos, tarjeta diaria «Prueba esto» | `g07` |
| **Mis datos** (Variables y Funciones) | Variables con nombre (escalares, vectores, matrices, tablas) y funciones de usuario f(x)=…; importar CSV; proyectos | `g08` |
| **Catálogo (Módulos)** | Tarjetas con icono y color del campo: nombre, tarea en llano y métodos. Buscador, favoritos (☆), vista compacta en rejilla, orden por niveles o por campos | `g09`, `g10`, `t01` |
| **Buscar** | Búsqueda global (módulos, métodos, funciones, tareas, ejemplos) con sugerencias | `g11`, `g12` |
| **Recientes** | Últimos módulos y cálculos | `g13` |
| **Ayuda** | Buscador, índice de secciones en chips, secciones plegables, ayuda de cada módulo, bienvenida y recorrido | `g14`, `g15` |
| **Ajustes** | 7 secciones con icono e índice: Uso (nivel, módulos activos), Aspecto (tema, paleta, escala, Lectura fácil, barra compacta), Resultados (cifras, formato, carrusel…), Ayudas (vista previa, minigráfica, fórmula bonita…), Teclado, Límites (tiempo, evaluaciones), La app y este móvil (versión) | `g16` |
| **¿Qué hago aquí?** (⋮) | Diálogo de 3 pasos con un dibujo sencillo para la pantalla actual, y enlace a la Ayuda | `g06`, `mNN_0_que_hago_aqui` |
| **Bienvenida** | 3 pantallas la primera vez (qué es, cómo se lee un resultado, nivel de uso); se puede volver a ver desde Ayuda | (no retratada: no sale en pruebas) |
| **Recorrido con globos** | 11 pasos que señalan elementos reales de la pantalla | `r01`–`r12` |
| **Widget** de la pantalla de inicio de Android | Calculadora mínima (dígitos, + − × ÷, coma, borrar, C, =) y hasta 3 módulos favoritos | `w01` |

### 3.3 Niveles de uso (por proyecto, reversibles)
- **Sencillo** (el de una instalación nueva): calculadora, variables y funciones, raíces, derivadas, integrales, gráficos, matrices, sistemas,
  interpolación, explorador, conversor y algunos más (ver `inventario/modulos.md`, columna Nivel).
- **Intermedio**: añade optimización, EDO, contorno, integrales múltiples, series, Fourier, física, poblaciones, proyectos, cuaderno…
- **Avanzado**: todo (EDP, elementos finitos, Schrödinger, caos, álgebra dispersa, laboratorios, modo docente, diagnóstico…).
- El nivel decide qué módulos y qué métodos dentro de cada módulo se ofrecen. Las capturas de módulos están en **Avanzado** (se ve todo); las
  de nivel Sencillo, en `t01` y `t02`.

## 4. Anatomía de una pantalla de módulo (el «armazón común», `PantallaModulo`)

Los ~75 módulos de cálculo comparten la misma estructura. Entenderla es la clave para proponer mejoras que valgan para todos.

**Al abrir (formulario):**
1. Cabecera: Volver · título · ⓘ ayuda · **Calcular** (también arriba, para no tener que bajar).
2. **Línea de tarea** (`TareaModulo`): qué hace en llano y, debajo y más pequeño, los métodos. Los términos técnicos van subrayados con puntos
   (glosario: al tocarlos, explicación de dos líneas).
3. **Ejemplos arriba** al abrir el módulo y mientras no se toque nada: «Ejemplos para probar (N) ▾», plegados en una línea.
4. **Selector de método** (desplegable) con «Ficha del método», «Cómo funciona» y, en algunos, «¿Qué método uso?» (asistente).
5. **Campos** (`CampoTexto`): etiqueta corta con texto de apoyo debajo, fórmula bonita encima de los campos de función, ✕ para borrar,
   errores en tres partes (qué ha pasado · por qué · qué puedes hacer) con botón cuando el arreglo es evidente.
   - Los campos que el método elegido no usa están **ocultos** en «Otros datos de otros métodos (N) ▾».
   - Las alternativas excluyentes se eligen explícitamente («◉ entre dos valores ○ cerca de un valor»).
   - Opciones técnicas con nombre llano y valor: «Precisión alta: tolerancia 1e-12», editables.
6. **Calcular** grande (▶), con progreso y **Cancelar** en los cálculos largos.

**Tras calcular (resultado, `ResultadoModulo`):**
1. El formulario se **pliega** en una línea «Datos del cálculo: …; …» con «Cambiar los datos».
2. **Tarjeta de resultado**:
   - **cifra principal** grande (las cifras no fiables, en gris, según el error estimado; ajuste «Cifras del resultado»);
   - **frase** en llano («La ecuación se cumple en x ≈ 1,2880913. Es fiable: unas 10 cifras correctas.»);
   - **banda de veredicto** en color (✓ / ⚠ / ✗) con cómo se comprobó;
   - **losetas** con los valores secundarios (error estimado, residuo, iteraciones…); listas largas compactas con «Ver la lista completa».
3. **Carrusel de gráficas** (una a la vista, pestañas para cambiar, «Ampliar»); ajuste para verlas una debajo de otra.
4. **Acciones** con icono: Guardar (en variable) · Copiar · Informe PDF · Exportar CSV (con menú si hay varias tablas) · Abrir en… (otro módulo).
5. **Secciones plegables**: ¿Cuánto me fío? · Paso a paso (cada iteración con su gráfica, alto fijo) · Cómo funciona este método (dibujo) ·
   Detalles / tablas · Avisos.
6. **Historial del módulo** y los ejemplos, al final.
7. Con **«Lectura fácil»** (ajuste): letra mayor, más interlineado y la tarjeta solo con cifra, frase y veredicto; lo demás, en «Más datos del
   resultado».

**En horizontal o a partir de 600 dp de ancho**: dos paneles (formulario a la izquierda, resultado a la derecha). Captura `t12`.

Algunas pantallas **no** usan el armazón porque son herramientas interactivas: Gráficos 2D (lienzo con zoom y pellizco), Gráficos 3D, Cuaderno,
Programas, Proyectos, Laboratorios, Modo docente, Prácticas, Conversor.

## 5. Sistema visual actual

- **Material 3** (Jetpack Compose, BOM 2026.09), sin vistas XML salvo el widget.
- **Tipografía**: Inter (OFL) en 4 pesos, con títulos y etiquetas en SemiBold; cifras destacadas en Inter con cifras tabulares; monoespaciada solo
  en tablas y en el editor de expresiones. Escala de la interfaz: 85 %, 100 %, 115 % y 130 % (ajuste), además de la letra del sistema.
- **Color**: paleta «azul pizarra» por omisión, otras paletas y la del sistema (Material You) en Android 12+. Tema claro, oscuro o del sistema.
  Cada uno de los 21 campos tiene su color de acento (`inventario/campos.md`). Contraste AA comprobado por pruebas.
- **Iconos**: `material-icons-extended` (aprobado), uno por módulo y por campo.
- **Toques**: todo lo pulsable mide al menos 48 dp; lo comprueban las pruebas.
- **Animaciones** breves y sobrias; vibración suave en las teclas (se puede quitar).
- Código del tema: `codigo_referencia/` (Color.kt, Type.kt, Theme.kt).

## 6. Historia reciente de la interfaz (para no proponer lo que ya se hizo o se descartó)

- **Fase 29** (2026-11): armazón común para todos los módulos, carrusel de gráficas, catálogo por campos, favoritos, búsqueda por método.
- **Fase 30** (2026-12, estudio de usabilidad en `documentos/ESTUDIO_USABILIDAD.md`):
  - 30A piloto: fuente Inter, iconos, Inicio, bienvenida, calculadora mejorada, Raíces completo.
  - 30B: Inicio completo, Mis datos, barra compacta, estados vacíos con dibujo, recorrido con globos.
  - 30C: tarea · método en todos los módulos, catálogo en tarjetas con icono y color, glosario, veredicto en llano.
  - 30D: formularios de todos los módulos (campos no usados ocultos, alternativas explícitas, ejemplos arriba, etiquetas cortas, minigráfica).
  - 30E: resultados y gráficas (cifras dudosas en gris, gráfica intuitiva primero, acciones con icono).
  - 30F: «Cómo funciona» con dibujo y «Paso a paso».
  - 30G: ¿Qué hago aquí?, Ayuda con buscador e índice, Ajustes por secciones, Lectura fácil, widget.
  - Correcciones tras probar en el móvil: «Datos del cálculo» con «;», un solo «Exportar CSV ▾», gráficas en el carrusel en todos los módulos,
    listas largas compactas, «Paso a paso» con la gráfica fija, ✕ en los campos, nombres de la barra siempre.
- **Lo que el dueño rechazó al probar** (no volver a proponerlo como opción por omisión):
  - pestañas del teclado en una fila que se desliza → las quiere **todas a la vista**;
  - vista previa del resultado y minigráfica **encendidas** de entrada → apagadas por omisión;
  - «Empieza con un ejemplo» desplegado de entrada → **plegado**;
  - sustituir la tolerancia por «cifras en gris» → la tolerancia y el error, **siempre con su número**;
  - un separador « · » en «Datos del cálculo» (parecía un producto) → «;»;
  - varios botones iguales sin nombre («Exportar CSV» ×7) → uno con menú que nombra cada opción.

## 7. Cosas que conviene saber al mirar las capturas

- La app usa la **coma decimal** (1,5) y «E» para el exponente en notación científica (1,5E-8).
- Los nombres de archivo de las capturas son `<grupo><nº>_<pantalla>_<estado>_pNN.jpg`; `pNN` es la página al ir bajando por la pantalla (con
  solape). Índice completo: `05_INDICE_DE_CAPTURAS.md`.
- Cada captura tiene su **árbol de elementos** en `arboles/<nombre>.txt`: cada línea es un elemento con su `#etiqueta` (identificador estable),
  su `[papel]`, su «texto», su estado y su posición `@(x,y) ancho×alto dp`. Incluye lo que queda fuera de la vista. Sirve para citar
  elementos exactos en las propuestas y para medir (alturas, márgenes, cuántos elementos hay).
- Las capturas de módulos muestran el **primer ejemplo** del módulo calculado. En 7 módulos de muestra (Raíces, Integrales, Optimización, EDO,
  Matrices, Estadística, Sistemas) hay además `…_3_secciones_abiertas`, con todas las secciones del resultado desplegadas.
- Variantes: `t03`–`t05` tema oscuro; `t06`–`t08` escalas 130 % y 85 %; `t09` Lectura fácil; `t10` gráficas apiladas; `t11`–`t12` horizontal.
- Si una captura falta o se ve mal, `fallos_captura.txt` dice qué no se pudo retratar.
