# Reglas que toda propuesta debe cumplir

Una propuesta (o un cambio del paquete final) que incumpla una regla **obligatoria** se descartará sin aplicarla. Si crees que merece la pena romper una, no la escondas:
propónla aparte, marcada `rompe_regla: R-x` y con tu argumento, y el dueño decidirá.

## Obligatorias

| ID | Regla |
|---|---|
| R-0 | **Solo interfaz y usabilidad.** El objetivo es que la app sea más atractiva a la vista y más fácil de usar: aspecto, disposición, navegación, textos de la interfaz, estados, accesibilidad y ayudas. No se añaden funciones, módulos, métodos ni formatos de exportación, y no cambia cómo calcula la app ni qué datos guarda. |
| R-1 | **No se pierde ninguna capacidad.** Ningún módulo, método, opción, campo, dato del resultado, gráfica, tabla, exportación, ajuste ni atajo puede desaparecer. Mover, plegar, agrupar o reordenar sí, diciendo **dónde queda cada cosa** y con cuántos toques se llega. |
| R-2 | **Lo técnico nunca se sustituye por lo llano**: se acompañan. «Precisión alta: tolerancia 1e-12», no solo «Precisión alta». El error estimado, la tolerancia, el residuo y las iteraciones siguen con su número. |
| R-3 | **Sin Internet ni permisos peligrosos.** Nada que necesite red, cuentas, nube, analítica, anuncios ni compartir en redes. |
| R-4 | **Sin librerías nuevas** sin permiso expreso del dueño. Ya aprobadas: Jetpack Compose + Material 3, `material-icons-extended` y la fuente Inter. Si una propuesta necesita otra, dilo en `necesita_libreria` y ofrece una alternativa sin ella. |
| R-5 | **Android 7.0 (API 24) en adelante**, móviles desde **320 dp** de ancho y en horizontal. Nada que solo funcione en Android recientes, salvo con alternativa para los antiguos. |
| R-6 | **Toques de 48 dp como mínimo**, contraste AA (4,5:1 en texto normal), todo con nombre para TalkBack. |
| R-7 | **Textos en español** (de España), con coma decimal. Escribe el texto exacto que propones, no «un texto que explique…». |
| R-8 | **Igual en todos los módulos**: si algo se mejora en un módulo y el problema está en otros, la propuesta debe cubrirlos (idealmente cambiando un componente común de `inventario/componentes_comunes.md`). Si es solo para uno, di por qué. |
| R-9 | **Ayudas automáticas apagadas por omisión.** Lo que se mueve o calcula solo (vistas previas en vivo, animaciones largas, sugerencias emergentes) va apagado de entrada, con su ajuste. Nada intrusivo: sin ventanas que se abren solas salvo la bienvenida de la primera vez. |
| R-10 | **Nada a medio ver**: sin filas que obliguen a deslizar a lo ancho para descubrir controles (el dueño lo rechazó en el teclado). Lo que no cabe, se parte en líneas o se pliega con su número («Ejemplos (8) ▾»). |
| R-11 | **La app sigue abriendo en la Calculadora.** |
| R-12 | **Cada propuesta, reversible e independiente**: debe poder aplicarse o deshacerse sola. Si depende de otra, decláralo en `depende_de`. Si es cuestión de gusto (colores, densidad, orden), considera ofrecerla como **ajuste** con el comportamiento actual por omisión o con el nuevo, y dilo. |
| R-13 | **El aspecto nuevo se añade, no sustituye.** Las 6 paletas actuales, el tema claro y oscuro, Lectura fácil y la escala de la interfaz se conservan. Un aspecto nuevo entra como una paleta más o como un ajuste «Estilo», y puede proponerse como el de por omisión. Tiene que verse bien en claro y en oscuro, al 85 % y al 130 %, y con Lectura fácil. |
| R-14 | **Imágenes fieles y realizables.** Los bocetos muestran pantallas de esta app, con sus textos y datos reales, que se puedan construir con Jetpack Compose y Material 3 sin librerías nuevas. Lo que se vea en una imagen y no esté escrito en la descripción no se aplica; si imagen y texto no coinciden, manda el texto. |

## Decisiones del dueño que conviene respetar (no son prohibiciones, pero rebatirlas exige un buen argumento)

- Barra con 8 entradas por omisión; la compacta (5) es un ajuste.
- Teclado de la calculadora con **todas las pestañas a la vista** (dos filas) y 7 filas de teclas.
- Cifra principal con **todas las cifras y las dudosas en gris** por omisión (ajuste con otras dos opciones).
- Ejemplos **plegados** en una línea; arriba al abrir el módulo, abajo tras calcular.
- Campos que el método no usa, **ocultos** en «Otros datos de otros métodos (N) ▾».
- Gráficas en **carrusel** por omisión (ajuste: una debajo de otra).
- Explicación del método en dos formas: «Paso a paso» y «Cómo funciona».
- Errores en tres partes: qué ha pasado · por qué · qué puedes hacer.
- Interfaz sobria: animaciones breves, vibración suave (quitable), dibujos vectoriales sencillos del color del tema.
- Sin «Compartir»: bastan PDF, CSV y Copiar.

## Qué se valora más

1. Que **un novato** entienda qué hacer en cada pantalla sin leer la ayuda, y que **un experto** no vaya más lento que ahora.
2. Que la app sea **más atractiva**: una identidad visual cuidada y coherente, moderna sin ser recargada, apropiada para una herramienta
   científica y educativa.
3. **Menos desplazamiento** hasta lo importante: el resultado, el veredicto y el siguiente paso.
4. **Coherencia** entre los 82 módulos y entre pantallas.
5. **Jerarquía visual**: qué es lo principal y qué lo secundario, de un vistazo.
6. Que funcione **en 320–375 dp** de ancho, con la interfaz al 130 % y en tema oscuro.
7. En el paquete final, cambios **concretos y comprobables**: mejor muchos pequeños que pocos enormes.
