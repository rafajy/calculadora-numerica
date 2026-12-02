# Especificaciones de Calculadora Numérica (borrador para la auditoría)

> **Borrador generado el 2026-11-28 para preparar la auditoría funcional. Hay que validarlo antes de auditar.**
> Describe lo que se pidió y lo que la app hace; no inventa lo que «debería» hacer.

## 0. Cómo leer este documento

**Etiquetas de origen.** Cada requisito lleva al menos una:

| Etiqueta | Significado |
|---|---|
| `[PEDIDO EN LA CONVERSACIÓN — msj. N]` | Lo pediste en la conversación en la que se construyó la app. El número remite a [PEDIDOS_CONVERSACION.md](PEDIDOS_CONVERSACION.md). |
| `[PEDIDO EN LA CONVERSACIÓN — SPEC §n]` | Está en `SPEC.md` ([copia](SPEC_original.md)), que es lo que pediste construir en el msj. 1. |
| `[PEDIDO EN LA CONVERSACIÓN — respuesta del AAAA-MM-DD]` | Lo elegiste al responder a una pregunta de opciones. |
| `[PLAN — aprobado por silencio, msj. 46]` | Lo propuse yo en `PLAN.md` y quedó aceptado por tu regla «si no te digo nada sobre una fase, todo va bien» (msj. 46). **Conviene validarlo.** |
| `[DEDUCIDO DEL CÓDIGO – VALIDAR]` | No lo hablamos: sale del código o de los textos de la app. |
| `[PROPUESTO – VALIDAR]` | Es un requisito no funcional razonable que nadie pidió. |
| `[DUDA]` | El comportamiento es ambiguo o podría ser un error: no hay que darlo por bueno. |

**Valores de referencia.** Los criterios con números salen de los casos de referencia de `PLAN.md`, calculados con soluciones analíticas, bibliografía o `mpmath`. En pantalla los números usan **coma decimal**; en lo que se escribe en los campos se usa el **punto**.

**Datos de prueba.** No hay cuentas ni backend: la app funciona sin conexión. Los ficheros de prueba están en `auditoria/especificaciones/datos_prueba/` (sección 10).

---

## 1. Identificación

| Campo | Valor |
|---|---|
| Nombre de la app | Calculadora Numérica |
| applicationId | `es.rafael.calcnumerica.nativa`. Convive con CalcNum (`es.rafael.calcnumerica`) `[PEDIDO EN LA CONVERSACIÓN — respuesta del 2026-11-05]` |
| Versión auditada | versionName 1.0.0 · versionCode 1. APK `medicion`: R8 y firma de depuración, compilada el 2026-11-28 desde el commit f55fd4d |
| Android mínimo / objetivo | minSdk 24 / targetSdk 37 (compileSdk 37) |
| Dispositivos objetivo | Móviles en vertical y horizontal, desde 320 dp de ancho; tabletas y pantalla dividida (dos paneles a partir de 600 dp). Móvil de pruebas: Xiaomi POCO 2412DPC0AG («rodin»), Android 16, arm64 |
| Idiomas | Solo español |
| Backend / entorno de pruebas | **Sin backend.** App 100 % sin conexión y sin permiso INTERNET |
| Permisos | Solo `…DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`, de nivel firma, que añade AndroidX. Ningún permiso peligroso |
| Componentes exportados | `MainActivity` (LAUNCHER) y `androidx.profileinstaller.ProfileInstallReceiver`, protegido por `android.permission.DUMP`. Proveedor y servicio no exportados |
| Copias de seguridad | `allowBackup=false` |

## 2. Usuarios y roles

| Rol | Qué puede hacer | Cuenta de prueba |
|---|---|---|
| Usuario único (estudiante, docente o ingeniero) | Todo. Lo que ve depende del **nivel de uso** (Simple, Intermedio o Avanzado), que se guarda en cada proyecto. | No aplica: no hay inicio de sesión (confirmado el 2026-11-28) |

## 3. Inventario de pantallas (81 módulos más Diagnóstico)

Se obtuvo de `app/src/main/kotlin/…/dominio/Catalogo.kt` y de los textos de `strings.xml` `[DEDUCIDO DEL CÓDIGO – VALIDAR]`. La columna «Origen» dice dónde se pidió cada módulo.

| # | Módulo (id) | Nombre visible | Nivel | Qué hace (texto de la app) | Origen |
|---|---|---|---|---|---|
| 1 | `CALCULADORA` | Calculadora | Simple | Expresiones, complejos, matrices, variables y funciones, con historial | SPEC.md §3 (msj. 1) |
| 2 | `VARIABLES_FUNCIONES` | Variables y funciones | Simple | Crear, editar, importar CSV y guardar variables y funciones | SPEC.md §3 (msj. 1) |
| 3 | `RAICES` | Raíces de ecuaciones | Simple | f(x) = 0 con bisección, Newton, Brent… y todas las raíces de un intervalo | SPEC.md §4 (msj. 1) |
| 4 | `DERIVADAS` | Derivadas | Simple | Diferencias finitas, Richardson, derivada de datos, jacobiano y hessiana | SPEC.md §5 (msj. 1) |
| 5 | `INTEGRALES` | Integrales 1D | Simple | Reglas compuestas, adaptativos, integrales impropias y función acumulada | SPEC.md §6 (msj. 1) |
| 6 | `GRAFICOS` | Gráficos | Simple | Curvas y = f(x) con zoom, deslizadores y exportación a PNG y CSV | SPEC.md §8 (msj. 1) |
| 7 | `MATRICES` | Matrices | Simple | Editor, determinante, inversa, LU, QR, Cholesky, SVD y valores propios | SPEC.md §9 (msj. 1) |
| 8 | `SISTEMAS` | Sistemas de ecuaciones | Simple | Sistemas lineales directos e iterativos, y sistemas no lineales | SPEC.md §10 (msj. 1) |
| 9 | `INTERPOLACION` | Interpolación y ajuste | Simple | Newton, Lagrange, Hermite, spline y ajuste por mínimos cuadrados | SPEC.md §12 (msj. 1) |
| 10 | `POLINOMIOS` | Polinomios | Simple | Todas las raíces (también complejas y múltiples), evaluar, derivar, integrar, sumar, multiplicar y dividir | Fase 17B (msj. 158–160) |
| 11 | `ESTADISTICA` | Estadística y probabilidad | Simple | Descriptiva e histograma, distribuciones, intervalos de confianza y contrastes t y χ² | Fase 17C (msj. 158–160) |
| 12 | `TABLA_VALORES` | Tabla de valores | Simple | Valores de hasta cuatro funciones de x, con un paso o un número de puntos; guardar, CSV, PDF y gráfica | Fase 19C (msj. 187–191) |
| 13 | `EXPLORADOR` | Explorador de raíces y extremos | Simple | En Gráficos: raíces, extremos e intersecciones de una curva | SPEC.md §2, §8 (msj. 1) |
| 14 | `CONVERSOR` | Conversor de unidades | Simple | 23 magnitudes, con expresiones en lugar de números | SPEC.md §15 (msj. 1) |
| 15 | `ENTEROS` | Números enteros | Simple | Factorización en primos paso a paso, Euclides fila a fila, fracciones continuas y bases de 2 a 36, con enteros de cualquier tamaño | Fase 21C (msj. 248, modulos_nuevos.txt) |
| 16 | `COMA_FLOTANTE` | Coma flotante | Simple | Los 64 bits de un double, su decimal exacto y ulp, sumas compensadas y el error de dos fórmulas equivalentes | Fase 21D (msj. 248, modulos_nuevos.txt) |
| 17 | `FINANZAS` | Finanzas | Simple | Préstamos con su cuadro de amortización, TIN y TAE, capitalización, rentas, VAN con todas las TIR y bonos | Fase 21F (msj. 248, modulos_nuevos.txt) |
| 18 | `APLICACIONES_INTEGRAL` | Aplicaciones de la integral | Simple | Área entre curvas, volúmenes de revolución con el sólido en 3D, longitud de arco, curvatura, centroides y sumas de Riemann | Fase 21G (msj. 248, modulos_nuevos.txt) |
| 19 | `ALGEBRA_EXACTA` | Álgebra exacta | Simple | Gauss–Jordan con fracciones paso a paso: escalonada reducida, rango, núcleo e imagen, inversa, solución general y Gram–Schmidt | Fase 21H (msj. 248, modulos_nuevos.txt) |
| 20 | `ESTEQUIOMETRIA` | Estequiometría | Simple | Ajuste de reacciones químicas con álgebra exacta, masas molares, reactivo limitante y rendimiento | Fase 21I (msj. 248, modulos_nuevos.txt) |
| 21 | `SIMPLIFICACION` | Simplificación | Intermedio | Simplifica, desarrolla o factoriza una expresión con racionales exactos, diciendo con qué condiciones vale cada paso | Fase 22B (msj. 248, modulos_nuevos.txt) |
| 22 | `OPTIMIZACION` | Optimización | Intermedio | Mínimos con y sin restricciones, multinicio y frente de Pareto | SPEC.md §11 (msj. 1) |
| 23 | `EDO` | Ecuaciones diferenciales (EDO) | Intermedio | Problemas de valor inicial: explícitos, implícitos, eventos y rigidez | SPEC.md §13 (msj. 1) |
| 24 | `CONTORNO` | Problemas de contorno | Intermedio | Disparo y diferencias finitas con Dirichlet, Neumann o Robin | SPEC.md §14 (msj. 1) |
| 25 | `INTEGRALES_MULTIPLES` | Integrales múltiples | Intermedio | Dobles y triples con límites variables y cambio de coordenadas | SPEC.md §7 (msj. 1) |
| 26 | `SERIES` | Series y límites | Intermedio | Sumas y productos, series infinitas aceleradas y límites, también laterales y en el infinito | Fase 17D (msj. 158–160) |
| 27 | `ITERACIONES` | Iteraciones | Intermedio | Sucesiones x → g(x): tabla, telaraña, puntos fijos y ciclos con su estabilidad, diagrama de bifurcación y exponente de Lyapunov | Fase 19H (msj. 187–191) |
| 28 | `APROXIMACION` | Aproximación de funciones | Intermedio | Polinomio de Taylor, interpolación de Chebyshev y aproximantes de Padé, con su error | Fase 17E (msj. 158–160) |
| 29 | `FOURIER` | Fourier y señales | Intermedio | Espectro de amplitud y fase con ventanas, transformada discreta y filtros paso bajo, alto y banda | Fase 17F (msj. 158–160) |
| 30 | `OSCILADORES` | Osciladores acoplados | Intermedio | Masas, resortes y amortiguadores: modos normales, respuesta temporal y resonancia | Fase 23E (msj. 248, modulos_nuevos.txt) |
| 31 | `ORBITAL` | Mecánica orbital | Intermedio | Gravitación de N cuerpos: órbitas, energía, momento angular, periastros y colisiones | Fase 23F (msj. 248, modulos_nuevos.txt) |
| 32 | `CIRCUITOS` | Circuitos | Intermedio | RLC y redes lineales: continua, alterna con fasores, diagrama de Bode y transitorio con balance de energía | Fase 24A (msj. 248, modulos_nuevos.txt) |
| 33 | `CALOR_FISICO` | Calor físico | Intermedio | Conducción en una barra con k, ρ y c, convección y radiación en los extremos, flujo de calor y balance de energía | Fase 24B (msj. 248, modulos_nuevos.txt) |
| 34 | `MECANICA` | Mecánica | Intermedio | Período exacto del péndulo, doble péndulo caótico y proyectiles con rozamiento con su ángulo óptimo | Fase 26D (msj. 277) |
| 35 | `ELECTROSTATICA` | Electrostática | Intermedio | Campos y potenciales de cargas, hilos y corrientes en el plano, líneas de campo, Gauss, Ampère y condensadores | Fase 26E (msj. 277) |
| 36 | `SCHRODINGER_TIEMPO` | Schrödinger en el tiempo | Avanzado | Paquetes de ondas en 1D: dispersión, efecto túnel, reflexión y transmisión, por Crank–Nicolson | Fase 26J (msj. 277) |
| 37 | `TUBERIAS` | Tuberías | Intermedio | Factor de fricción (Colebrook y Haaland), pérdida de carga, diagrama de Moody y redes de tuberías | Fase 26N (msj. 277) |
| 38 | `CRECIMIENTO` | Crecimiento poblacional | Intermedio | Exponencial, logístico, Gompertz y Richards: simulación, ajuste a datos con intervalos y elección por AIC y BIC | Fase 24C (msj. 248, modulos_nuevos.txt) |
| 39 | `ECOLOGIA` | Ecología | Intermedio | Depredador y presa, competencia y mutualismo: series, periodo, invariante, plano de fases y barrido de parámetros | Fase 24E (msj. 248, modulos_nuevos.txt) |
| 40 | `EPIDEMIAS` | Epidemias | Intermedio | SIR, SEIR y variantes: curvas, pico, tamaño final, R₀ y Rₜ, intervenciones, sensibilidad y versión estocástica | Fase 24F (msj. 248, modulos_nuevos.txt) |
| 41 | `GENETICA` | Genética de poblaciones | Intermedio | Hardy–Weinberg, selección y mutación, y deriva de Wright–Fisher con la probabilidad y el tiempo de fijación | Fase 26G (msj. 277) |
| 42 | `NEURONAS` | Neuronas | Avanzado | Hodgkin–Huxley y FitzHugh–Nagumo: potenciales de acción, umbral, plano de fases, curva f–I y bifurcación de Hopf | Fase 26H (msj. 277) |
| 43 | `ENZIMAS` | Cinética enzimática | Simple | Michaelis–Menten, inhibición, Hill y curvas dosis-respuesta con EC50, ajustadas con intervalos de confianza | Fase 26C (msj. 294) |
| 44 | `ACIDO_BASE` | Ácido-base | Intermedio | pH de ácidos, bases, sales y tampones por el balance de carga, especiación y curvas de valoración | Fase 26F (msj. 294) |
| 45 | `FARMACOCINETICA` | Farmacocinética | Intermedio | Uno y dos compartimentos, bolo, infusión y vía oral con dosis repetidas: Cmax, AUC, semivida, estado estacionario y ajuste a datos | Fase 26A (msj. 294) |
| 46 | `CINETICA_QUIMICA` | Cinética química | Avanzado | Mecanismos de reacción con implícitos y jacobiano exacto, estado estacionario, ajuste de constantes y pocas moléculas | Fase 26O (msj. 294) |
| 47 | `OPTICA` | Óptica | Intermedio | Lentes y espejos por matrices ABCD con su diagrama de rayos, ley de Snell y reflexión total, difracción de Fraunhofer y de Fresnel | Fase 26K (msj. 294) |
| 48 | `TERMODINAMICA` | Termodinámica | Intermedio | Gases ideales y reales (Van der Waals, Redlich–Kwong) con la regla de Maxwell, y los ciclos de Carnot, Otto, Diesel y Brayton | Fase 26L (msj. 294) |
| 49 | `REACCION_DIFUSION` | Reacción-difusión | Avanzado | Frentes de Fisher–KPP y patrones de Turing (Gray–Scott, Schnakenberg o escritos) en 1D y 2D animados, con la relación de dispersión | Fase 26I (msj. 294) |
| 50 | `FISICA_ESTADISTICA` | Física estadística | Avanzado | Modelo de Ising con Metropolis y Wolff (animación, M, C y χ frente a T), caminatas aleatorias y percolación con su umbral | Fase 26M (msj. 294) |
| 51 | `EDP` | Ecuaciones en derivadas parciales | Avanzado | Calor 1D (explícito, implícito y Crank–Nicolson), onda 1D (salto de rana) y Poisson o Laplace 2D, con animación y mapa de calor | Fase 17G (msj. 158–160) |
| 52 | `LAPLACE` | Transformada de Laplace | Avanzado | F(s) a partir de f(t) por cuadratura y f(t) a partir de F(s) con Talbot o Stehfest, en un punto o en tabla y gráfica | Fase 19L (msj. 187–191) |
| 53 | `STURM_LIOUVILLE` | Sturm–Liouville | Avanzado | Autovalores y autofunciones de −(p·y′)′ + q·y = λ·w·y con Dirichlet, Neumann o Robin | Fase 23B (msj. 248, modulos_nuevos.txt) |
| 54 | `SCHRODINGER` | Schrödinger 1D | Avanzado | Energías y funciones de onda de estados ligados en un potencial V(x) | Fase 23C (msj. 248, modulos_nuevos.txt) |
| 55 | `ELEMENTOS_FINITOS` | Elementos finitos | Avanzado | −∇·(k∇u) + c·u = f en 1D o en un polígono con agujeros: malla de calidad, solución, error y modos | Fase 23H (msj. 248, modulos_nuevos.txt) |
| 56 | `TEJIDO` | Autómatas y tejidos | Avanzado | Células en una rejilla que se dividen, mueren y migran según su adhesión; y autómatas como el juego de la vida, animados | Fase 24H (msj. 248, modulos_nuevos.txt) |
| 57 | `RETARDOS` | Retardos y EDE | Avanzado | Ecuaciones con retardo por el método de los pasos y ecuaciones estocásticas (Euler–Maruyama, Milstein) con trayectorias, bandas y órdenes | Fase 25F (msj. 248, modulos_nuevos.txt) |
| 58 | `CAOS` | Caos y fractales | Avanzado | Espectro de Lyapunov y secciones de Poincaré de una EDO, el mapa de Hénon, Mandelbrot, Julia y las cuencas de Newton | Fase 25G (msj. 248, modulos_nuevos.txt) |
| 59 | `COMPLEJA` | Variable compleja | Avanzado | Coloreado de dominio, integrales de contorno, residuos, ceros y polos por el principio del argumento e integrales reales por residuos | Fase 25C (msj. 248, modulos_nuevos.txt) |
| 60 | `QUE_NUMERO` | ¿Qué número es? | Intermedio | Reconoce formas cerradas sencillas (π²/6, √2, ln 2…) por fracciones continuas y PSLQ, con las cifras que explica cada una | Fase 25D (msj. 248, modulos_nuevos.txt) |
| 61 | `GRAFOS` | Grafos y Markov | Intermedio | Caminos mínimos, árbol mínimo, flujo máximo, componentes, PageRank y laplaciano; cadenas de Markov a n pasos, estacionaria, clases y absorción | Fase 25E (msj. 248, modulos_nuevos.txt) |
| 62 | `ALGEBRA_POLI` | Álgebra de polinomios | Intermedio | Factorización exacta sobre ℚ, fracciones simples, mcd y mcm, y raíces exactas con radicales | Fase 27A (msj. 248, modulos_nuevos.txt) |
| 63 | `PRIMITIVAS` | Primitivas | Avanzado | Integración simbólica con verificación: inmediatas, sustitución, partes, fracciones simples; integral definida por Barrow | Fase 27B (msj. 248, modulos_nuevos.txt) |
| 64 | `EDO_EXACTA` | EDO exactas | Avanzado | Solución simbólica de EDO lineales: coeficientes constantes, coeficientes indeterminados y factor integrante, comprobada al sustituirla | Fase 27C (msj. 248, modulos_nuevos.txt) |
| 65 | `EC_INTEGRAL` | Ecuaciones integrales | Avanzado | Fredholm y Volterra de segunda especie (Nyström, trapecio en marcha) y valores característicos de un núcleo | Fase 27D (msj. 248, modulos_nuevos.txt) |
| 66 | `MULTIVARIANTE` | Multivariante | Avanzado | Componentes principales, k-medias y superficies a partir de datos dispersos (Delaunay, placa delgada, regresión en x e y) | Fase 27E (msj. 248, modulos_nuevos.txt) |
| 67 | `COMBINATORIA` | Asignación y transporte | Avanzado | Algoritmo húngaro, problema de transporte, programas cuadráticos y NNLS con su certificado de optimalidad | Fase 27F (msj. 248, modulos_nuevos.txt) |
| 68 | `PROGRAMAS` | Programas | Avanzado | Funciones de varias líneas con si, mientras, para y devolver; se usan en la calculadora y en los módulos, con ejecución paso a paso | Fase 27J (msj. 248, modulos_nuevos.txt) |
| 69 | `VECTORIAL` | Cálculo vectorial | Intermedio | Gradiente, divergencia y rotacional, integrales de línea y de superficie, y los teoremas de Green, Stokes y Gauss | Fase 25B (msj. 248, modulos_nuevos.txt) |
| 70 | `GRAFICOS_AVANZADOS` | Gráficos avanzados | Intermedio | En Gráficos: paramétricas, polares, implícitas y curvas de nivel | SPEC.md §2, §8 (msj. 1) |
| 71 | `PROYECTOS` | Proyectos | Intermedio | Varios proyectos, cada uno con sus datos; exportar e importar JSON | SPEC.md §3 (msj. 1) |
| 72 | `CUADERNO` | Cuaderno | Intermedio | Celdas de expresiones y notas que se recalculan solas | SPEC.md §15 (msj. 1) |
| 73 | `PARAMETROS` | Parámetros | Intermedio | En Gráficos: deslizadores para los parámetros libres de una curva | SPEC.md §2 (msj. 1) |
| 74 | `COMPARACIONES` | Comparaciones y sensibilidad | Intermedio | Varios métodos lado a lado, sensibilidad y laboratorio de convergencia | SPEC.md §15 (msj. 1) |
| 75 | `LABORATORIOS` | Laboratorios 1D | Avanzado | Comparar métodos de raíces, regiones de atracción y sensibilidad | SPEC.md §2, §4 (msj. 1) |
| 76 | `ALGEBRA_MAS` | Álgebra + | Avanzado | Espacios fundamentales, proyección, norma mínima y perturbación | SPEC.md §9 (msj. 1) |
| 77 | `ALGEBRA_DISPERSA` | Álgebra dispersa | Avanzado | Matrices dispersas con CG, MINRES, GMRES y BiCGSTAB | SPEC.md §10 (msj. 1) |
| 78 | `GRAFICOS_3D` | Gráficos 3D | Avanzado | Superficies z = f(x, y) y curvas en el espacio, con giro y zoom | SPEC.md §8 (msj. 1) |
| 79 | `ESPECIALIZADOS` | Métodos especializados | Avanzado | TOMS 748, Filon, tanh-sinh, paso complejo, SQP, Pareto… | SPEC.md §2 (msj. 1) |
| 80 | `PRACTICAS` | Prácticas | Avanzado | Ejercicios con semilla, autocorrección, pistas y PDF | SPEC.md §15 (msj. 1) |
| 81 | `MODO_DOCENTE` | Modo docente | Avanzado | Ficha de cada método: fórmula, hipótesis, ejemplo y paso a paso | SPEC.md §15 (msj. 1) |
| 82 | `DIAGNOSTICO` | Diagnóstico | Avanzado | Pruebas del motor y datos del dispositivo | Fase 0 (pantalla de diagnóstico) [DEDUCIDO DEL CÓDIGO – VALIDAR] |

Pantallas que no son módulos: **catálogo de módulos**, **Buscar**, **Ajustes**, **Ayuda** y la **Barra de la app**. `Sistemas no lineales` no está en el catálogo: se abre desde *Sistemas de ecuaciones* y desde Buscar `[DEDUCIDO DEL CÓDIGO – VALIDAR]`.

---

## 4. Requisitos funcionales

### 4.1 Generales

### REQ-001 — App sin conexión y sin permisos peligrosos
- **Prioridad:** Alta · **Pantallas:** todas
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §1, §16; CLAUDE.md]`
- **Criterios de aceptación:**
  1. *Dado* el APK, *cuando* se examina el manifiesto, *entonces* no pide `INTERNET` ni ningún permiso peligroso.
  2. *Dado* el móvil en modo avión, *cuando* se usa cualquier módulo, *entonces* todo funciona igual que con conexión.
  3. No hay anuncios ni analítica.

### REQ-002 — Todo en español
- **Prioridad:** Alta · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §1]`
- **Criterios:**
  1. Todos los textos, avisos y errores de la interfaz están en español.
  2. Los errores de una expresión dicen la posición («carácter N») y marcan el carácter con «^».

### REQ-003 — Nunca se presenta como válido un resultado no convergido
- **Prioridad:** Alta · **Pantallas:** todos los módulos de cálculo
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §1]`
- **Criterios:**
  1. *Dado* Raíces con bisección, f = `x^2+1` en [0, 2], *cuando* se calcula, *entonces* sale «✗ Sin resultado» con el motivo (sin cambio de signo) y ningún número presentado como raíz.
  2. *Dado* un método que agota el máximo de iteraciones, *entonces* es un fallo. La última aproximación, si se muestra, va en un recuadro que dice «NO es un resultado».
  3. *Dado* un resultado cuya comprobación posterior no se supera, *entonces* la banda dice «⚠ Sin confirmar», no «✓ Correcto».
  4. Nunca aparece `NaN` ni `Infinity` como resultado.

### REQ-004 — Cada resultado da valor, error estimado, residuo, iteraciones y criterio de parada
- **Prioridad:** Alta · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §1]`
- **Criterios:**
  1. *Dado* cualquier resultado correcto, *cuando* se toca la banda del veredicto, *entonces* «¿Cuánto me fío?» muestra:
     - el error estimado (absoluto y relativo, con su origen);
     - el residuo (con su definición);
     - la comprobación;
     - las iteraciones y las evaluaciones;
     - el criterio de parada y el tiempo.
  2. Si un dato no existe, no se muestra (no sale un `NaN`).

### REQ-005 — Cálculos largos cancelables y con progreso
- **Prioridad:** Alta · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §1, msj. 6, msj. 8]`
- **Criterios:**
  1. *Dado* Diagnóstico → suma de Basilea con 10⁹ términos, *cuando* se lanza, *entonces* se ve el progreso, la interfaz responde y «Cancelar» lo detiene en menos de 0,5 s.
  2. *Dado* el APK `medicion` en el móvil, *entonces* la suma de 10⁹ términos tarda unos 3,1–3,5 s. Tus medidas del msj. 8: 3,54 / 3,52 / 3,10 / 3,12 s.
  3. Ningún cálculo bloquea la interfaz (sin ANR).

### REQ-006 — Límites de tiempo y de evaluaciones configurables
- **Prioridad:** Media · **Pantalla:** Ajustes → «Límites de cada cálculo»
- **Origen:** `[PLAN — aprobado por silencio, msj. 46]` (decisión por defecto 5)
- **Criterios:**
  1. Por omisión, un cálculo se corta a los 30 s o a 10⁷ evaluaciones.
  2. Al pasarse sale un fallo tipado con aviso (no se cuelga y no da un número).
  3. Los límites se cambian en Ajustes.

### REQ-007 — Pantalla principal y navegación
- **Prioridad:** Alta · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §2, msj. 244, msj. 282]`
- **Criterios:**
  1. Al abrir la app se ve la calculadora.
  2. **La barra superior es la misma en todas las páginas y módulos, e igual a la de la calculadora**: Calculadora · Variables · Funciones · Módulos · Buscar · nivel (msj. 244).
  3. **La Calculadora está siempre accesible desde la barra**, también dentro de un módulo y en horizontal (msj. 282).
  4. Desde la barra se llega a Módulos, Ajustes y Ayuda.

### REQ-008 — Botón Atrás coherente; con un teclado abierto, Atrás cierra el teclado
- **Prioridad:** Alta · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §16, msj. 207]`
- **Criterios:**
  1. *Dado* un módulo con el teclado de la app (de calculadora o ABC) o el de Android abierto sobre un campo, *cuando* se pulsa la flecha Atrás del sistema, *entonces* **se cierra el teclado y se sigue en el módulo** (msj. 207).
  2. *Dado* un módulo sin teclado abierto, *cuando* se pulsa Atrás, *entonces* se vuelve a donde se estaba.
  3. *Dado* la calculadora, que es la raíz, *cuando* se pulsa Atrás, *entonces* se sale de la app.
  4. Ir a una pantalla que ya está abierta debajo vuelve a ella, sin apilar otra copia `[PLAN 16A — aprobado por silencio, msj. 46]`.

### REQ-009 — 320 dp, horizontal y dos paneles
- **Prioridad:** Alta · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §2, §16, msj. 284, msj. 287]`
- **Criterios:**
  1. A 320 dp de ancho, en vertical y en horizontal, el teclado de la app no tapa ni desplaza teclas y las 42 teclas se ven enteras.
  2. En horizontal (≥ 600 dp) hay dos paneles: los datos a la izquierda y el resultado a la derecha.
  3. En horizontal la cabecera es una sola fila compacta (msj. 284, n.º 6).

### REQ-010 — Girar el móvil conserva el estado
- **Prioridad:** Media · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 287]`
- **Criterios:**
  1. *Dado* un módulo con el formulario plegado tras calcular, *cuando* se gira a horizontal, *entonces* el formulario se ve abierto a la izquierda. *Cuando* se vuelve a vertical, *entonces* vuelve a estar plegado.
  2. *Dado* el formulario abierto, *cuando* se gira y se vuelve, *entonces* sigue abierto. Si se editó un campo en horizontal, queda abierto.
  3. Lo escrito y el resultado no se pierden al girar.

### REQ-011 — Tema, escala y colores
- **Prioridad:** Media · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §2, msj. 280 (n.º 5), msj. 284 (n.º 8)]`
- **Criterios:**
  1. Ajustes → Tema: Sistema, Claro u Oscuro.
  2. Ajustes → Escala de la interfaz. Si con la escala pedida el teclado no cabe, la app lo dice y aplica la mayor que cabe.
  3. Ajustes → Colores ofrece seis paletas: Azul pizarra (por omisión), Verde petróleo, Tinta y ámbar, Granate, Violeta y Grafito. También «Del sistema», que necesita Android 12 o posterior; si no, la app lo dice.
  4. Texto y fondo con contraste AA (≥ 4,5:1) en todas las paletas, en claro y en oscuro `[PLAN 29E — aprobado por silencio, msj. 46]`.

### REQ-012 — Sin «rectángulos» en subíndices y superíndices
- **Prioridad:** Media · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 129, msj. 131]`
- **Criterios:**
  1. *Dado* el móvil Xiaomi, *cuando* se abre la ficha de RK4 en el modo docente, *entonces* se ven k₁, k₂, k₃ y k₄ con todos sus índices.
  2. Lo mismo en las fichas de Gauss-Seidel y de BFGS.
  3. En ninguna pantalla aparece un rectángulo en lugar de un carácter. Las letras-índice Unicode que no tiene la fuente del móvil se dibujan como índices.

### REQ-013 — Calculadora: solo cambios visuales en el rediseño
- **Prioridad:** Media · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 280]`
- **Criterios:**
  1. Tras el rediseño de la fase 29, la calculadora conserva su manejo: teclado, modos y barra. Solo cambian los colores.

### 4.2 Calculadora y lenguaje de expresiones

### REQ-020 — Reglas del lenguaje
- **Prioridad:** Alta · **Pantalla:** Calculadora
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §3; respuesta del 2026-11-05 «Convención matemática»]`
- **Criterios.** Al calcular cada expresión, el resultado es el indicado:
  - `2^3^2` → 512
  - `-2^2` → −4
  - `5!` → 120
  - `1/2x` con x = 4 → 2
  - `200*10%` → 20
  - `50+10%` → 50,1
  - `log(100)` → 2
  - `log(8,2)` → 3
  - `root(27,3)` → 3
  - `mod(-7,3)` → 2
  - `rem(-7,3)` → −1
  - `nCr(60,30)` → 118264581564861424
  - `xy`, sin variable `xy` definida y con `x` e `y` definidas → error que sugiere `x*y`. Si falta alguna de las dos, el error dice ««xy» no está definido», sin sugerencia `[respuesta del 2026-11-29, DUDA-02]`

### REQ-021 — Todas las funciones de SPEC §3 tienen tecla y funcionan
- **Prioridad:** Alta · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §3]`
- **Criterios:**
  1. Las 46 funciones de SPEC §3 (abs … trunc) y las constantes pi, e e i se escriben con el teclado propio y se evalúan.
  2. «Todas f(x)» muestra las 49 con su firma, su descripción y un ejemplo.

### REQ-022 — Complejos y unidades de ángulo
- **Prioridad:** Alta · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §3]`
- **Criterios:**
  - `sqrt(-4)` → 2i
  - `e^(i*pi)` → −1
  - En grados: `sin(30)` → 0,5
  - `tan(pi/2)` → error de polo, no un número enorme

### REQ-023 — Valores exactos demostrables, sin redondear «porque es pequeño»
- **Prioridad:** Alta · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §3]`
- **Criterios:**
  - `sin(pi)` → 0
  - `sin(2pi)` → 0
  - `cos(pi/2)` → 0
  - `atan(1)` → π/4, con línea «Exacto: π/4»
  - En grados, múltiplos de π/12: `sin(15)` da el valor exacto
  - `a=pi/2; cos(a)` → 0
  - `sin(1e-20)` → 1e-20, no 0
  - `cos(1.5707963267948966)` → 6,123…e-17, no 0

### REQ-024 — Aritmética IEEE en + − × ÷
- **Prioridad:** Media · **Origen:** `[PLAN — aprobado por silencio, msj. 46]` (decisión por defecto 3)
- **Criterio:** `0.1+0.2` → 0,30000000000000004, con la línea «Exacto: 3/10» debajo `[respuesta del 2026-11-29, DUDA-01]`.

### REQ-025 — Teclado de la calculadora: 7 filas × 6 columnas, con la tecla «e»
- **Prioridad:** Alta · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 19, msj. 21]`. Sustituye a las «35 teclas» de SPEC §3.
- **Criterios:**
  1. Hay 42 teclas en 7 filas y 6 columnas, todas visibles sin desplazar.
  2. La tecla `e` sirve para el número e, para los resultados `e1, e2…` y para la notación científica: `1e−1` = 0,1.
  3. **Todas las familias** (las 13 pestañas: Trig, Hiperb., Pot/Log, Compl., Enteros, Teoría, Estad., Matrices, Polin., Mis f/x, Mis var, ABC y «Todas f(x)»; fases 17C y 21C) **se ven a la vez en dos filas** `[respuesta del 2026-11-29, DUDA-06]`. No hay una fila desplazable (msj. 19).
  4. **No hay una línea con las salidas e1, e2…** (msj. 19).

### REQ-026 — Dos modos de cálculo: simple e historial
- **Prioridad:** Alta · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 19, msj. 23]`
- **Criterios:**
  1. **Simple.** Al calcular, la expresión desaparece y queda solo el resultado. Se actualiza `Ans`, pero no se consume ningún `eN`.
  2. **Historial.** Cada expresión calculada queda en una lista con `eN = resultado` debajo. Las salidas van **con el mismo tamaño de letra que las expresiones, y menor que en el modo simple** (msj. 23).
  3. *Dado* un resultado en el modo simple, *cuando* se pasa al historial, *entonces* ese resultado aparece como el siguiente `eN` libre, una sola vez.
  4. *Dado* el historial, *cuando* se pasa al modo simple, *entonces* la última salida aparece sin «e».
  5. Lo escrito en el editor se conserva al cambiar de modo.
  6. *Dado* el modo Historial, *cuando* se cierra la app (`am force-stop`) y se abre de nuevo, *entonces* sigue en Historial (vacío, porque `e1, e2…` no persisten). Es un ajuste de la app `[respuesta del 2026-11-29, DUDA-07]`.
- **[DEDUCIDO DEL CÓDIGO – VALIDAR]** El cambio de modo es el interruptor «Hist.» de la fila de «= Calcular» (fase 16A).

### REQ-027 — Edición
- **Prioridad:** Alta · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §3, msj. 256]`
- **Criterios:**
  1. Deshacer y rehacer guardan exactamente 80 pasos.
  2. Hay un botón «= Calcular» encima y otro debajo del teclado.
  3. **Mantener pulsada la tecla de borrar sigue borrando** mientras se pulsa. **Cualquier otra tecla mantenida da una sola pulsación** (msj. 256).
  4. Un toque en el texto coloca el cursor, que se ve siempre.

### REQ-028 — Teclado de Android solo a petición y sin perder pulsaciones
- **Prioridad:** Alta · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §3, msj. 62, msj. 171]`
- **Criterios:**
  1. El teclado de Android solo aparece al pedirlo con su botón, y sin mayúsculas automáticas.
  2. *Dado* el teclado de Android, *cuando* se escribe deprisa una función en un campo de un módulo, *entonces* entran todas las teclas a la primera (msj. 62).
  3. *Dado* el módulo Gráficos, *cuando* se toca el campo de la función con el teclado de Android elegido, *entonces* el teclado aparece y no se cierra solo (msj. 171).
  4. Ajustes → «Teclado en los módulos»: «El de la app» por omisión, o «El de Android» `[PEDIDO EN LA CONVERSACIÓN — respuesta del 2026-11-13]`.

### REQ-029 — Teclado ABC, símbolos de comparación y tecla prima
- **Prioridad:** Alta · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — respuesta del 2026-11-11, msj. 201, msj. 198, msj. 256]`
- **Criterios:**
  1. El teclado ABC tiene las 27 letras (con ñ), el guion bajo, mayúsculas, cifras y operadores a la vez (fase 18D, msj. 201). Así se escribe `precio_A = 4` sin el teclado de Android.
  2. **Los símbolos «<» y «>» están en el teclado de la calculadora y en el ABC** (msj. 256).
  3. **Hay una tecla prima (′)** en las EDO, en los problemas de contorno y en cualquier campo donde se escriba una derivada: `y′ = -y` (msj. 198).

### REQ-030 — Tecla ⇧ con funciones alternativas
- **Prioridad:** Media · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — respuesta del 2026-11-13, msj. 194, msj. 195]`
- **Criterios:**
  1. La tecla ⇧ ocupa el sitio de `%`. Cada tecla muestra su alternativa en pequeño (por ejemplo sin→asin, ln→exp).
  2. **No hay funciones repetidas entre el teclado normal y el alternativo** (msj. 194).
  3. Ajustes → «Tamaño de las alternativas» ofrece Pequeño (el original), Mediano y Grande. **El mediano es el de por omisión** (msj. 195).

### REQ-031 — El símbolo de división de los dos teclados funciona igual
- **Prioridad:** Alta · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 256]`
- **Criterios:**
  1. La fracción continua de `355/113` es `[3; 7, 16]`, tanto si la «/» se escribe con el teclado de Android como con el `÷` del teclado ABC o del de la calculadora.
  2. El resultado no puede ser del tipo `[3; 7, 16, 355846999634, 7]`, que delataba la diferencia.

### REQ-032 — Variables persistentes y vivas
- **Prioridad:** Alta · **Pantallas:** Calculadora, Variables y funciones
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §3]`; la semántica «viva» es `[PLAN 1A — aprobado por silencio, msj. 46]`
- **Criterios:**
  1. `a=3; b=a^2+1` → 10.
  2. Después, `a=4` hace que `b` valga 17: la variable es «viva».
  3. `a=b; b=a` → se rechaza por dependencia circular, con un mensaje claro.
  4. *Dado* `k = 0.1+0.2`, *cuando* se fuerza el cierre de la app y se abre de nuevo, *entonces* `k` sigue valiendo 0,30000000000000004 (los 17 dígitos).

### REQ-033 — Funciones de usuario y su editor
- **Prioridad:** Alta · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §3, msj. 244]`
- **Criterios:**
  1. `f(x)=x^2+1; f(3)` → 10. `g(x,y,a)` funciona con varios argumentos, y una función puede llamar a otra.
  2. El editor ofrece Insertar, Editar, Duplicar (`nombre_2`), Gráfica (abre Gráficos con la función) y Eliminar, con confirmación. Si otras definiciones la usan, explica que no se puede borrar.
  3. **La lista de funciones tiene un buscador** (msj. 244).

### REQ-034 — Funciones tabuladas desde CSV
- **Prioridad:** Alta · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §3]`
- **Criterios:**
  1. *Dado* el CSV `tabulada.csv` con (0,0), (1,2) y (3,3), importado como función tabulada `t`, *entonces* `t(2)` → 2,5.
  2. `t(4)` → error «fuera del dominio [0, 3]», no una extrapolación.
  3. Las abscisas no crecientes dan un error que dice la fila; no se reordenan en silencio.

### REQ-035 — Salidas reutilizables
- **Prioridad:** Alta · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §3]`
- **Criterios:**
  1. `Ans` y `e1, e2…` funcionan y **no** persisten al cerrar la app.
  2. Menú ⋮ → «Resultados recientes»: los 5 últimos. Los fijados no salen solos.
  3. **«Guardar en variable» está en CUALQUIER resultado de CUALQUIER módulo**: escalares, vectores, matrices y tablas, con la precisión completa.

### REQ-036 — Errores solo al calcular, y con propuesta
- **Prioridad:** Media · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §3]`; las propuestas son `[PLAN 29E — aprobado por silencio, msj. 46]`
- **Criterios:**
  1. Mientras se escribe no sale ningún aviso. Al calcular o guardar, el error dice la posición.
  2. *Dado* `xpi` en un campo, *cuando* se calcula, *entonces* el error ofrece el botón «Cambiar a «x*pi»».
  3. *Dado* `2,5`, *entonces* el error ofrece «2.5».

### REQ-037 — Unidades y constantes físicas en las expresiones
- **Prioridad:** Media · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 160, respuestas del 2026-11-12 y del 2026-11-13]`
- **Criterios:**
  - `3{km/h} → {m/s}` → 0,8333… m/s
  - `2{m}*3{s}` opera con unidades
  - `_c * 2{s}` → 599584916 m
  - `_h * 500{THz} → {eV}` → 2,0678 eV

### REQ-038 — Formato de los números
- **Prioridad:** Media · **Pantalla:** Ajustes → Números
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 160 (fase 17A), msj. 281]`
- **Criterios:**
  1. Se pueden elegir las cifras significativas, la notación (automática, normal, científica o ingeniería) y el separador (coma o punto).
  2. **Exponentes:** `1,5E-8` o `1,5×10⁻⁸`, a elección (msj. 281). Solo cambia lo que se ve: lo copiado, guardado o exportado no cambia.
  3. Por dentro se calcula siempre con toda la precisión.

### 4.3 Proyectos, datos y niveles

### REQ-040 — Proyectos independientes
- **Prioridad:** Alta · **Pantalla:** Módulos → Proyectos
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §3]`
- **Criterios:**
  1. Se puede crear, abrir, renombrar, duplicar y borrar, con confirmación. El último proyecto no se puede borrar.
  2. Cada proyecto tiene sus propias variables, funciones, recientes, unidad de ángulo, nivel, favoritos e historial.
  3. Al cambiar de proyecto, la calculadora empieza limpia y no muestra las variables del otro.
  4. La app recuerda el proyecto abierto.

### REQ-041 — Exportar e importar JSON, con fusión sin sobrescribir
- **Prioridad:** Alta · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §3]`
- **Criterios:**
  1. Exportar usa el selector de documentos del sistema, sin pedir permisos.
  2. Importar ofrece «Crear un proyecto nuevo» o «Fusionar en el abierto».
  3. *Dado* el proyecto abierto con `a = 1`, *cuando* se fusiona un JSON con `a = 5` y `b = a+1`, *entonces* queda `a_2 = 5` y `b = a_2+1`. La `a` original no se toca.
  4. Un JSON mal formado, de una versión futura o con un ciclo se rechaza con un mensaje claro y sin cambiar nada.
- **Datos:** un JSON exportado desde la propia app (**PENDIENTE**, ver la sección 10).

### REQ-042 — Copia de recuperación antes de cada cálculo largo
- **Prioridad:** Media · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §3]`
- **Criterios:**
  1. Antes de un cálculo largo (multinicio, barridos, 3D, cuaderno…) se guarda una copia del proyecto.
  2. Se conservan las 3 últimas.
  3. Proyectos las lista, y se restauran como un proyecto nuevo.

### REQ-043 — CSV configurable
- **Prioridad:** Alta · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §15]`
- **Criterios:**
  1. Al importar se detecta o elige el separador (`;`, `,`, tabulador o `|`) y el decimal (coma española o punto). Admite cabecera opcional y BOM.
  2. Hay vista previa en directo.
  3. Al exportar se eligen el separador, el decimal, la cabecera y el BOM.
  4. Un error de lectura dice la fila y la columna.

### REQ-044 — Niveles de uso reversibles, por proyecto
- **Prioridad:** Alta · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §2; respuesta del 2026-11-05 sobre el reparto de niveles]`
- **Criterios:**
  1. El nivel se cambia desde la barra (S, I o A) o en Ajustes.
  2. Simple muestra los módulos de SPEC §2 (Gráficos solo con cartesianas y explorador). Intermedio y Avanzado añaden lo acordado.
  3. *Dado* el nivel Simple con datos, *cuando* se pasa a Avanzado y se vuelve a Simple, *entonces* no se ha perdido ningún dato.
  4. El nivel es de cada proyecto.

### REQ-045 — Los datos solo salen del móvil por exportación explícita
- **Prioridad:** Media · **Origen:** `[PLAN — aprobado por silencio, msj. 46]` (decisión por defecto 12)
- **Criterios:**
  1. `allowBackup=false`, y la transferencia entre móviles excluye los datos (`dataExtractionRules`).

### 4.4 Módulos de SPEC.md (§4–§15)

### REQ-050 — Raíces de f(x) = 0
- **Prioridad:** Alta · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §4, msj. 33]`
- **Criterios:**
  1. Están los 12 métodos de SPEC §4 más «Todas las raíces».
  2. `x^3-2x-5` en [2, 3] → 2,0945514815423265 con Brent, TOMS 748 o el automático. Con bisección (tolerancia por omisión 1e-12), el valor queda dentro de esa tolerancia (p. ej. 2,0945514815412025) `[respuesta del 2026-11-29, DUDA-05]`.
  3. `cos(x)-x` en [0, 1] → 0,7390851332151607.
  4. *Dado* `tan(x)` en [1, 2] con Brent, *entonces* el polo se rechaza como discontinuidad y **la pantalla muestra el resultado (un fallo explicado), no se queda solo con el título** (msj. 33).
  5. Newton modificado con `(x-1)^3` → 1, con orden observado ≈ 2.
  6. Hay tabla de iteraciones, gráfica del residuo y orden de convergencia.

### REQ-051 — Todas las raíces y Laboratorios 1D
- **Prioridad:** Media · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §4, §2]`
- **Criterios:**
  1. `sin(x)` en [0, 10] → 0, π, 2π y 3π.
  2. `x^2` → raíz tangencial en 0.
  3. `1/x` en [−1, 2] → sin raíces.
  4. Laboratorio, regiones de atracción de `x^3-x` con Newton → tres raíces.
  5. Laboratorio, sensibilidad: √λ da una condición de ½.

### REQ-052 — Derivadas
- **Prioridad:** Alta · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §5]`
- **Criterios:**
  - sin′(0) = 1
  - (x³)″(2) = 12
  - (x⁴)⁗ = 24
  - (1/x)′(1e-3) = −1e6
  - `abs(x)` en 0 → esquina detectada, con derivadas laterales ±1
  - El paso complejo con `abs` → rechazado, nombrando `abs`
  - Hay barrido de h con tabla, derivada de datos CSV, jacobiano, hessiana y condición

### REQ-053 — Integración 1D
- **Prioridad:** Alta · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §6]`
- **Criterios:**
  1. `sin` en [0, π] → 2.
  2. `exp(-x^2)` en [0, 1] → 0,7468241328124270.
  3. `cos(100x)` en [0, 1] → sin(100)/100.
  4. `|x-1|` en [0, 2] → 1.
  5. Cada formulario habilita solo lo que usa el método elegido y explica por qué en una línea gris («n: no se usa» y el motivo).
  6. Reglas simples y compuestas separadas; tabla y curva de convergencia.

### REQ-054 — Integración 1D: casos especiales y función acumulada
- **Prioridad:** Alta · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §6]`
- **Criterios:**
  1. `1/sqrt(x)` en [0, 1] → 2.
  2. `ln(x)` en [0, 1] → −1. En API 24 se acepta −0,9999999999999999.
  3. `exp(-x^2)` en ℝ → √π.
  4. `1/(1+x^2)` en ℝ → π.
  5. `exp(-x)` en [0, ∞) → 1.
  6. Valor principal de `1/x` en [−1, 2] → ln 2.
  7. La acumulada F de `cos` coincide con `sin`. Se guarda como función tabulada y `F(1.5)` funciona en la calculadora.

### REQ-055 — Integrales múltiples
- **Prioridad:** Alta · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §7]`
- **Criterios:**
  1. `xy` en [0, 1]² → 0,25.
  2. 1 en la bola, en esféricas → 4π/3.
  3. ∫₀¹∫₀ˣ∫₀ʸ 1 → 1/6.
  4. El disco en polares → π.
  5. El cilindro r = 1, h = 2 → 2π.
  6. El error estimado sale de la diferencia entre mallas.

### REQ-056 — Gráficos 2D
- **Prioridad:** Alta · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §8, msj. 52, msj. 244]`
- **Criterios:**
  1. Tipos: cartesianas (hasta 6), paramétricas, polares, implícitas y contorno.
  2. Las asíntotas de `tan(x)` y `1/x` no se unen; `floor(x)` muestra saltos.
  3. `x^2+y^2=4` es una circunferencia. `r=cos(4t)` tiene 8 pétalos.
  4. Pellizco, arrastre, doble toque para ajustar, y coordenadas al tocar.
  5. *Dado* `a*sin(b*x)`, *entonces* **aparecen los deslizadores de a y de b**. *Dado* el ejemplo con `onda(x,a)`, *entonces* aparece el deslizador de a (msj. 52). *Dado* que `a` o `b` ya son variables del proyecto, *entonces* la curva usa su valor y aparece un aviso que lo dice y ofrece convertirlas en deslizadores con un toque (rellena «Con deslizador aunque ya sean variables») `[respuesta del 2026-11-29, DUDA-03]`.
  6. **Se puede fijar el intervalo de dibujo** (msj. 244).
  7. Exportar PNG y CSV con el selector.

### REQ-057 — Explorador de raíces, extremos e intersecciones
- **Prioridad:** Media · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §8]`
- **Criterios:**
  1. `(x-2)^2+1` en [0, 5] → mínimo en x = 2 con f = 1.
  2. `x^2` y `x+2` → se cortan en x = −1 y x = 2.
  3. `sin(x)` en [0, 2π] → máximo en π/2 y mínimo en 3π/2.
  4. Cada marcador lleva su residuo. Lo dudoso (un polo, una meseta) se descarta con un aviso.

### REQ-058 — Gráficos 3D
- **Prioridad:** Media · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §8]`
- **Criterios:**
  1. `z=sin(x)cos(y)`, `z=x^2-y^2` y la hélice `(cos t, sin t, t)` se dibujan.
  2. Arrastrar gira, pellizcar acerca y el doble toque vuelve a la vista inicial.
  3. Un nodo no definido deja un hueco: la semiesfera se ve solo sobre el disco.

### REQ-059 — Matrices
- **Prioridad:** Alta · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §9]`
- **Criterios:**
  1. `det([[1,2],[3,4]])` → −2 exacto. Su inversa → [[−2, 1], [1,5, −0,5]].
  2. `[[1,2],[2,4]]` → «la matriz no tiene inversa», con el motivo.
  3. Cholesky de una matriz no SPD → error con el motivo.
  4. `cond` de Hilbert 5 → 476607,25…
  5. `expm([[0,1],[0,0]])` → [[1,1],[0,1]].
  6. `rank(1e-8*A)` = `rank(A)`.
  7. Editor por celdas de hasta 10×10, generadores con semilla y guardado como variable.

### REQ-060 — Valores propios y Álgebra +
- **Prioridad:** Alta · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §9, msj. 67]`
- **Criterios:**
  1. *Dado* `[[2,1],[1,2]]` con «valores propios generales», *entonces* sale **1 y 3, sin «+0i»** (msj. 67).
  2. `[[4,1],[2,3]]` → 2 y 5.
  3. `[[0,-1],[1,0]]` → ±i.
  4. Álgebra +: espacios fundamentales ortogonales, proyección, norma mínima, perturbación, comparar descomposiciones, mapa de calor y patrón de dispersión.

### REQ-061 — Sistemas lineales
- **Prioridad:** Alta · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §10]`
- **Criterios:**
  1. `[[2,1,-1],[-3,-1,2],[-2,1,2]] x = [8,-11,-3]` → (2, 3, −1).
  2. `[[1,2],[2,4]] x = [1,2]` → error de matriz singular que remite a QR y a la norma mínima.
  3. El gradiente conjugado con una matriz no SPD → error.
  4. Hay recomendador, comparación y diagnóstico de una x dada.

### REQ-062 — Álgebra dispersa
- **Prioridad:** Media · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §10]`
- **Criterios:**
  1. Poisson 1D y 2D se resuelven con GMRES, BiCGSTAB, PCG y MINRES.
  2. IC(0) con una matriz no SPD → error.
  3. Entrada COO y tridiagonal.
  4. La app muestra n, nnz y la memoria frente a una matriz densa.

### REQ-063 — Sistemas no lineales
- **Prioridad:** Alta · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §10]`
- **Criterios:**
  1. `x^2+y^2=4; x=y` desde (1, 0,5) → (√2, √2).
  2. Rosenbrock como sistema → (1, 1).
  3. Continuación de `x^2-λ=0` con λ de 1 a 4 → x = 2.
  4. `x^2=0; y^2=0` → converge, pero con el aviso «el jacobiano singular no certifica la raíz» y la comprobación no superada.

### REQ-064 — Optimización sin restricciones
- **Prioridad:** Alta · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §11]`
- **Criterios:**
  1. Rosenbrock desde (−1,2, 1) → (1, 1) con f = 0, con todos los métodos nD.
  2. Siempre dice «mínimo local candidato». **Ninguna salida afirma que el mínimo sea global.**
  3. `-x^2-y^2` → fallo «la función parece no estar acotada inferiormente».
  4. Hay modo de una variable: sección áurea y Brent.

### REQ-065 — Optimización con restricciones
- **Prioridad:** Alta · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §11]`
- **Criterios:**
  1. `x^2+y^2` con `x+y=1` → (0,5, 0,5), f = 0,5.
  2. `(x-3)^2+(y+1)^2` en [0, 2]² → (2, 0), f = 2.
  3. `(x-1)^2+(y-2)^2` con `x+y≤2` y x, y ≥ 0 → (0,5, 1,5), f = 0,5.
  4. Restricciones contradictorias → error «el problema parece infactible».
  5. La línea KKT dice si se cumple.

### REQ-066 — Multinicio, Pareto, clasificación y sensibilidad
- **Prioridad:** Media · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §11]`
- **Criterios:**
  1. Himmelblau → 4 mínimos con f = 0.
  2. `x^2-y^2` en 0 → silla.
  3. `f1=x^2` y `f2=(x-2)^2` → frente con x = 2(1 − w).
  4. Curvas de nivel con la trayectoria de las iteraciones.

### REQ-067 — Interpolación
- **Prioridad:** Alta · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §12]`
- **Criterios:**
  1. (0,1), (1,3), (2,7) en 1,5 → 4,75 con Newton y con Lagrange.
  2. Los mismos puntos con el spline natural → 4,8125.
  3. Hermite de `x^3` con derivadas en {0, 1} → x³ exacto.
  4. El spline muestra el polinomio de cada tramo.
  5. «Copiar a precisión completa» y «Guardar como función»: la función guardada da los mismos valores que el módulo.

### REQ-068 — Regresión y ajuste no lineal
- **Prioridad:** Alta · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §12]`
- **Criterios:**
  1. t(0,975; 10) = 2,228 y t(0,995; 5) = 4,032.
  2. Wampler1 → coeficientes 1, 1, 1, 1, 1, 1.
  3. `y=2e^(0.5x)` sin ruido, con LM → (2, 0,5).
  4. IRLS con valores atípicos queda más cerca de la recta verdadera que MCO.
  5. Intervalos de confianza al 90, 95 y 99 %.

### REQ-069 — EDO de valor inicial
- **Prioridad:** Alta · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §13]`
- **Criterios:**
  1. `y' = y`, `y(0)=1` → e en t = 1, con error < 1e-8.
  2. `y'' = -y` → −1 en t = π.
  3. La rígida `y'=-1000y+3000-2000e^(-t)` → 2,26350 en t = 1 con los implícitos. Con RK45 aparece el aviso de rigidez.
  4. El evento `y'=y`, `g = y-2` → t = ln 2, con el residuo de g.
  5. Hay comparativa de 2 a 4 esquemas, diagrama de fases y «guardar como función tabulada».

### REQ-070 — Problemas de contorno, en una página propia
- **Prioridad:** Alta · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §14]`
- **Criterios:**
  1. `y''=-y`, `y(0)=0`, `y(π/2)=1` → 0,7071067812 en π/4 (a 1e-8): su ejemplo usa el método de disparo. Otro ejemplo con diferencias finitas muestra el error de malla (≈ 5,8e-6 con N = 100) dentro de su error estimado `[respuesta del 2026-11-29, DUDA-04]`.
  2. `y''=2`, `y'(0)=0`, `y(1)=1` → 0,25 en 0,5.
  3. `y''=0` con Robin `y(1)+y'(1)=2` → 0,5.
  4. `y''=1` con Neumann en los dos extremos → «incompatible».
  5. `y''=0` con Neumann en los dos extremos → «sin unicidad».
  6. El intervalo, los pasos y la tolerancia no se comparten con las EDO.

### REQ-071 — Conversor de unidades
- **Prioridad:** Media · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §15]`
- **Criterios:**
  1. Hay 23 magnitudes.
  2. 25 °C → 77 °F.
  3. 1 kWh → 3,6e6 J.
  4. Δ18 °F → Δ10 °C.
  5. 1 KiB → 1024 B y 1 kB → 1000 B.
  6. 1 mi → 1609,344 m y 1 atm → 101325 Pa.
  7. −300 °C → error (por debajo del cero absoluto).
  8. Admite expresiones.

### REQ-072 — Cuaderno
- **Prioridad:** Media · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §15]`
- **Criterios:**
  1. Admite hasta 250 celdas de expresiones y notas.
  2. Cambiar una celda recalcula solo las que dependen de ella.
  3. Los ciclos se rechazan.

### REQ-073 — Comparación, sensibilidad y laboratorio de convergencia
- **Prioridad:** Media · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §15]`
- **Criterios:**
  1. Con los mismos datos, da lo mismo que la comparación de cada módulo.
  2. Las tablas se exportan a CSV con coma decimal.

### REQ-074 — Informes PDF
- **Prioridad:** Media · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §15]`
- **Criterios:**
  1. Desde la barra de acciones de un resultado → «Informe PDF» → selector de documentos → un PDF A4 con texto, tablas paginadas y gráficas vectoriales.
  2. La ñ y las tildes se ven bien en el PDF.

### REQ-075 — Modo docente
- **Prioridad:** Media · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §15, msj. 244]`
- **Criterios:**
  1. Cada método tiene ficha: fórmula, hipótesis, ejemplo y paso a paso.
  2. **La lista se pliega por módulos**: se abre un módulo para ver sus métodos, así que por omisión la lista es corta (msj. 244).
  3. Hay una ficha accesible desde cada módulo y el asistente «¿qué método uso?» `[PLAN 21L]`.

### REQ-076 — Prácticas
- **Prioridad:** Media · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §15]`
- **Criterios:**
  1. Con la misma semilla sale el mismo enunciado.
  2. Hay dificultad, autocorrección con tolerancias y pistas.
  3. El progreso se guarda en cada proyecto.
  4. PDF con soluciones y sin ellas.

### REQ-077 — Ayuda con ejemplos
- **Prioridad:** Baja · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — SPEC §2]`
- **Criterios:**
  1. Ayuda tiene secciones y ejemplos que se pueden ejecutar.
  2. ⓘ en cada módulo abre su ayuda.

### 4.5 Usabilidad (fases 16, 20 y 29)

### REQ-080 — Buscar
- **Prioridad:** Alta · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 146 (fase 16A), msj. 244]`; la búsqueda por método es `[PLAN 29B — aprobado por silencio, msj. 46]`
- **Criterios:**
  1. Encuentra módulos, métodos, funciones del lenguaje, variables, funciones del usuario y secciones de la Ayuda. No distingue mayúsculas ni tildes.
  2. «Newton» → abre Raíces con Newton-Raphson ya elegido.
  3. «dogleg» → abre Sistemas no lineales con dogleg.
  4. «RK45» y «Black Scholes» se encuentran por sinónimo.
  5. Lo de niveles superiores al del proyecto se muestra aparte.

### REQ-081 — Catálogo: buscador, vista compacta y módulos activables
- **Prioridad:** Alta · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 244]`
- **Criterios:**
  1. **El catálogo empieza con un buscador.**
  2. Ajustes → «Lista de módulos»: Detallada o Compacta.
  3. Ajustes → «Activar o desactivar módulos»: un módulo desactivado no sale en la lista ni en Buscar, y sus datos no se borran.

### REQ-082 — Catálogo por campos
- **Prioridad:** Alta · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 280, msj. 281, msj. 282]`
- **Criterios:**
  1. «Ordenar: por nivel / por campo», en el catálogo y en Ajustes.
  2. Por campo se ven 21 campos específicos (no solo «Matemáticas» o «Física»), **ninguno con un solo módulo**. Cada campo es plegable y lleva su color y el número de módulos.
  3. **Por campo, todos los módulos se ven como en Avanzado**, y el nivel guardado del proyecto no cambia. Al volver a «por nivel», el nivel es el de antes.

### REQ-083 — Catálogo compacto, con favoritos y recientes
- **Prioridad:** Media · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 289]`
- **Criterios:**
  1. En 360×780, lo que hay encima de los módulos (buscador, ordenar, ayuda, ajustes, favoritos y recientes) es compacto, y la lista empieza en la primera mitad de la pantalla.
  2. **Cada módulo tiene una estrella para marcarlo como favorito.** En la rejilla compacta se marca manteniéndolo pulsado.
  3. Mientras no hay favoritos, una línea explica cómo marcarlos.
  4. Favoritos y recientes (los 4 últimos) se guardan en cada proyecto.

### REQ-084 — Ejemplos: no al principio, plegados y al menos 6 por módulo
- **Prioridad:** Alta · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 244, msj. 280, msj. 284, msj. 287]`
- **Criterios:**
  1. **Los ejemplos no están al comienzo del módulo**: van debajo de Calcular o, con el formulario plegado, después del resultado (msj. 244, 284).
  2. **Van plegados** en una línea «Ejemplos para probar (N) ▾». Al tocarla se despliegan, todos a la vista, sin desplazar a lo ancho; al elegir uno se vuelven a plegar (msj. 287).
  3. Los módulos con formulario tienen **6 ejemplos o más**, cada uno con su línea «qué muestra» (msj. 280).
  4. Los ejemplos marcados como «fallo esperado» fallan con el error que anuncian.
  5. Ajustes → «Al tocar un ejemplo»: «Rellena» (por omisión) o «Rellena y calcula» (msj. 281).

### REQ-085 — Calcular evidente y formulario que se pliega
- **Prioridad:** Alta · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 284 (n.º 2)]`
- **Criterios:**
  1. «Calcular» es un botón relleno del color principal, con un triángulo, en la cabecera. Abajo hay otro grande, de 56 dp.
  2. *Dado* un resultado correcto pedido en la pantalla, *entonces* el formulario se pliega en un recuadro con los datos y un botón «✎ Cambiar los datos» bien visible (no solo un lápiz).
  3. Con un fallo o un error de entrada, el formulario se queda abierto.

### REQ-086 — Resultado claro: primero el valor, luego el veredicto
- **Prioridad:** Alta · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 280, msj. 281 (n.º 3), msj. 284 (n.º 1)]`
- **Criterios:**
  1. El orden es:
     1. la cifra principal, en un recuadro de color;
     2. la interpretación, en un recuadro de color;
     3. las losetas;
     4. **después, el veredicto**, con «¿Cuánto me fío?»;
     5. las gráficas;
     6. las tablas y los detalles;
     7. los avisos;
     8. la barra de acciones: Guardar, CSV, PDF, Copiar y «Abrir en…».
  2. Ningún dato que se mostraba antes del rediseño desaparece (msj. 281).
  3. Información del tipo «f se anula en x = …» va en un recuadro de color (msj. 284, n.º 1).
  4. Hay que desplazarse menos para ver la misma información (msj. 280).

### REQ-087 — Gráficas en carrusel
- **Prioridad:** Media · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 284 (n.º 4)]`
- **Criterios:**
  1. Por omisión, las gráficas de un resultado van en carrusel, con pestañas, deslizamiento y «ampliar» sin perder la barra.
  2. Ajustes → «Gráficas de un resultado»: «Una debajo de otra», como antes.

### REQ-088 — Últimos cálculos de cada módulo
- **Prioridad:** Baja · **Origen:** `[PLAN 29E — aprobado por silencio, msj. 46]`
- **Criterios:**
  1. «↺ Últimos cálculos (N) ▾» guarda los 5 últimos de cada módulo y proyecto, sin repetir.
  2. Sobreviven a cerrar la app.
  3. Al tocar uno, sus datos vuelven al formulario.

### REQ-089 — Tamaños de toque y accesibilidad
- **Prioridad:** Media · **Origen:** `[PLAN 15B y 29E — aprobado por silencio, msj. 46]`
- **Criterios:**
  1. Todo lo que se pulsa en un módulo mide al menos 48 dp de alto.
  2. Todo lo pulsable tiene un nombre que TalkBack lee.

### REQ-090 — «Abrir en…» y accesos directos
- **Prioridad:** Baja · **Origen:** `[PLAN 28G y 28H]` `[DEDUCIDO DEL CÓDIGO – VALIDAR]`
- **Criterios:**
  1. Desde un resultado, «Abrir en…» lleva los datos a otro módulo compatible.
  2. Hay accesos directos de Android a módulos.

### REQ-091 — Autoverificación en el propio móvil
- **Prioridad:** Baja · **Pantalla:** Ajustes → «Comprobar este móvil»
- **Origen:** `[PLAN 21E — msj. 248, modulos_nuevos.txt]`
- **Criterios:**
  1. Repite en el móvil las comprobaciones de las pruebas y de los ejemplos, y da un informe sin fallos.

### 4.6 Módulos añadidos después de SPEC.md (fases 17 a 28)

Los pediste en los msj. 158–160 (fase 17), 187–191 (fase 19), 248 (`modulos_nuevos.txt`, fases 21 a 25 y 27), 277 y 294 (fase 26). Cada módulo tiene sus criterios, tomados de los casos de referencia de su fase en `PLAN.md` `[criterios: PLAN — VALIDAR]`.

Además, **todos** deben cumplir este criterio común:

### REQ-100 — Criterio común de los módulos con formulario
- **Prioridad:** Alta · **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 280–289]`
- **Criterios:**
  1. *Dado* cada módulo de la lista siguiente, *cuando* se elige su primer ejemplo y se pulsa Calcular en la cabecera, *entonces*:
     - hay un resultado sin cierre inesperado;
     - el formulario se pliega;
     - la barra con la Calculadora está a la vista;
     - la cifra principal sale antes que el veredicto.
  2. Cada uno de sus ejemplos (6 o más) termina con resultado, o falla como anuncia si está marcado como «fallo esperado».
  3. Ningún texto aparece cortado ni con rectángulos, a 320 dp ni en horizontal.

### REQ-110 — Polinomios
- **Nivel:** Simple · **Fase:** 17B (`PLAN.md`, línea 1288) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 158–160]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. Raíces de `x^3-6x^2+11x-6` → 1, 2 y 3.
  2. Raíces de `x^2+1` → ±i exactas.
  3. Wilkinson de grado 20 → sale un aviso de mal condicionamiento.
  4. `(x-1)^3` → raíz triple en 1.
  5. Polinomio constante o nulo → error tipado, no una lista vacía.

### REQ-111 — Estadística y probabilidad
- **Nivel:** Simple · **Fase:** 17C (`PLAN.md`, línea 1320) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 158–160]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. *Dado* 1e9+4, 1e9+7, 1e9+13 y 1e9+16, *cuando* se calcula la descriptiva, *entonces* la varianza muestral es 30 exacta.
  2. Φ(1,96) → 0,9750021…; el cuantil de la normal para p = 0,975 → 1,959964….
  3. `poisscdf(0, 1)` → e⁻¹ = 0,36787944117144233.
  4. Hay cuartiles de tipo 7 (los de R y Excel CUARTIL.INC) e histograma.
  5. Hay intervalos y contrastes, cuyos p-valores coinciden con las referencias de mpmath.

### REQ-112 — Tabla de valores
- **Nivel:** Simple · **Fase:** 19C (`PLAN.md`, línea 1729) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 187–191]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. *Dado* f(x) = x, de 0 a 1 con paso 0,1, *entonces* la abscisa x₃ se muestra como 0,3 (no 0,30000000000000004) y la última es 1 exacta.
  2. Con `ln(x)` desde −1, los puntos no definidos salen como hueco con su motivo, no como NaN.
  3. Pasarse del máximo de filas → error claro antes de calcular.
  4. La tabla se guarda en una variable y se exporta a CSV.

### REQ-113 — Números enteros
- **Nivel:** Simple · **Fase:** 21C (`PLAN.md`, línea 2457) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 248, modulos_nuevos.txt]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. `factor(600851475143)` → 71·839·1471·6857.
  2. `modinv(3, 11)` → 4.
  3. El teorema chino de los restos del ejemplo → 23.
  4. φ(36) → 12.
  5. `rat(pi, 1000)` → 355/113 y `rat(0.1+0.2)` → 3/10.

### REQ-114 — Coma flotante
- **Nivel:** Simple · **Fase:** 21D (`PLAN.md`, línea 2523) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 248, modulos_nuevos.txt]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. 0.1 → hexadecimal 0x3FB999999999999A; decimal exacto 0,1000000000000000055511151231257827021181583404541015625.
  2. ulp(1) → 2⁻⁵².
  3. 1 − cos(1e-8) → 0, mientras que 2·sin²(5e-9) → 5e-17 (comparación de fórmulas).
  4. Sumar 10⁶ veces 0.1: la suma ingenua → 100000,00000133288; la compensada → el double más cercano a 10⁵.

### REQ-115 — Finanzas
- **Nivel:** Simple · **Fase:** 21F (`PLAN.md`, línea 2640) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 248, modulos_nuevos.txt]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. Préstamo de 100 000 € a 30 años al 3 % → cuota de 421,60 €.
  2. El cuadro de amortización suma exactamente 100 000,00 €. La última cuota (≈ 423,8 €) recoge el redondeo y deja el pendiente en 0 exacto.

### REQ-116 — Aplicaciones de la integral
- **Nivel:** Simple · **Fase:** 21G (`PLAN.md`, línea 2725) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 248, modulos_nuevos.txt]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. Área entre x² y x + 2 → 9/2, con los cortes en −1 y 2.
  2. La misma área en [−3, 3] → 15 (26/3 + 9/2 + 11/6).
  3. Centroide del semicírculo → ȳ = 4R/(3π), con R = 1e-8, 1 y 1e8.

### REQ-117 — Álgebra exacta
- **Nivel:** Simple · **Fase:** 21H (`PLAN.md`, línea 2798) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 248, modulos_nuevos.txt]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. «0.25» se lee como 1/4 exacto.
  2. La inversa de Hilbert 4 es exacta (con fracciones) y H·H⁻¹ = I exacta.
  3. x + y = 1, x + y = 2 → incompatible.
  4. Los pasos de Gauss–Jordan se navegan (|◀ ◀ ▶ ▶|), cada operación elemental se anota y hay PDF de los pasos.
  5. Matriz de Läuchli (ε = 1e-8): Gram–Schmidt clásico da ‖QᵀQ − I‖ ≈ 0,5 y el modificado ≈ 1e-8.

### REQ-118 — Estequiometría
- **Nivel:** Simple · **Fase:** 21I (`PLAN.md`, línea 2858) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 248, modulos_nuevos.txt]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. `C3H8 + O2 -> CO2 + H2O` → C₃H₈ + 5 O₂ → 3 CO₂ + 4 H₂O.
  2. `Fe + O2 -> Fe2O3` → 4 Fe + 3 O₂ → 2 Fe₂O₃.
  3. `KMnO4 + HCl -> KCl + MnCl2 + H2O + Cl2` → 2 + 16 → 2 + 2 + 8 + 5.
  4. M(H₂O) → 18,015 g/mol.
  5. Iónica: 2 MnO₄⁻ + 5 C₂O₄²⁻ + 16 H⁺ → 2 Mn²⁺ + 10 CO₂ + 8 H₂O, con la carga ajustada.

### REQ-119 — Simplificación
- **Nivel:** Intermedio · **Fase:** 22B (`PLAN.md`, línea 3153) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 248, modulos_nuevos.txt]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. (x² − 1)/(x − 1) → x + 1, **con la condición x ≠ 1**.
  2. (x² − 4)/(x² + x − 6) → (x + 2)/(x + 3) con x ≠ 2.
  3. √(x²) → |x| (y x si se declara x > 0).
  4. sin²x + cos²x → 1.
  5. Cada resultado se comprueba por evaluación; si no pasa, devuelve la expresión original con un aviso.

### REQ-120 — Series y límites
- **Nivel:** Intermedio · **Fase:** 17D (`PLAN.md`, línea 1353) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 158–160]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. Σ 1/k² → π²/6 (sin el falso 1,6428… de Aitken).
  2. Leibniz → π/4.
  3. La armónica → «diverge» (fallo), no un número.
  4. Σ 2ᵏ → «diverge», no el «antilímite» −1.
  5. Límites: sin x/x → 1; (1 + 1/x)ˣ en ∞ → e; (x² − 1)/(x − 1) en 1 → 2; eˣ en −∞ → 0.

### REQ-121 — Iteraciones
- **Nivel:** Intermedio · **Fase:** 19H (`PLAN.md`, línea 1895) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 187–191]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. Logística con r = 2,5 → punto fijo 0,6 estable y λ = ln 0,5.
  2. Con r = 3,2 → ciclo 2 en 0,5130 y 0,7995.
  3. Con r = 4 → λ ≈ ln 2 = 0,6931 (±0,01).
  4. El diagrama de bifurcación de 2,5 a 3,6 muestra los cambios cerca de 3, de 1 + √6 ≈ 3,4495 y de 3,5441.
  5. Recurrencia lineal xₙ₊₁ = A·xₙ con su radio espectral y su fórmula cerrada (28E).

### REQ-122 — Aproximación de funciones
- **Nivel:** Intermedio · **Fase:** 17E (`PLAN.md`, línea 1395) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 158–160]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. Taylor de exp en 0 → coeficientes 1/k! (a 1e-12 relativo hasta k = 15).
  2. Taylor de 1/(1 − x) en 0 → todos los coeficientes 1 hasta k = 20.
  3. Taylor de ln(1 + x) en 0 → a₀ = 0 y a₁ = 1 (no se elige un círculo que cruce el corte).
  4. La comprobación de Taylor es a₀ = f(c).

### REQ-123 — Fourier y señales
- **Nivel:** Intermedio · **Fase:** 17F (`PLAN.md`, línea 1431) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 158–160]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. FFT de 2·cos(2π·7,3t) con Δf = 0,25 → frecuencia dominante 7,3 ± 0,02 y amplitud 2 ± 0,05 (Hann y rectangular).
  2. 10 + 0,1·sin(2πt) → la dominante es 1 Hz (la componente continua no la tapa).
  3. La FFT coincide con la DFT directa también con n que no son potencia de 2 (Bluestein).

### REQ-124 — Osciladores acoplados
- **Nivel:** Intermedio · **Fase:** 23E (`PLAN.md`, línea 3470) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 248, modulos_nuevos.txt]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. Cadena de n masas con extremos fijos → ωⱼ = 2√(k/m)·sin(jπ/(2(n + 1))).
  2. Dos masas acopladas del ejemplo → picos de resonancia en ω = 1 y √3.
  3. Los modos son M-ortogonales. Con C = 0 la energía es constante.
  4. Una K indefinida → error tipado «equilibrio inestable».

### REQ-125 — Mecánica orbital
- **Nivel:** Intermedio · **Fase:** 23F (`PLAN.md`, línea 3509) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 248, modulos_nuevos.txt]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. Dos cuerpos en órbita circular (masas 3 y 1, G = 2) → e = 0 y T = 2π√(a³/μ); tras T vuelven al punto de partida.
  2. Órbita elíptica con e = 0,5 → e y a correctos, y el apoastro a la distancia a(1 + e) en T/2.
  3. Con Verlet, la energía acotada y el momento angular constante a 1e-12.

### REQ-126 — Circuitos
- **Nivel:** Intermedio · **Fase:** 24A (`PLAN.md`, línea 3657) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 248, modulos_nuevos.txt]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. RLC serie → pico del Bode en ω₀ = 1/√(LC), con Q = (1/R)√(L/C).
  2. Transitorio al escalón subamortiguado → coincide con la respuesta analítica.
  3. Un nodo sin camino a tierra → error que dice qué nodo falla.
  4. Un lazo de fuentes de tensión → error que lo explica.

### REQ-127 — Calor físico
- **Nivel:** Intermedio · **Fase:** 24B (`PLAN.md`, línea 3709) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 248, modulos_nuevos.txt]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. Barra aislada sin fuente → la energía se conserva y tiende a uniforme.
  2. Estacionario con temperaturas fijas → perfil lineal y flujo k·ΔT/L en todos los nodos.
  3. Enfriamiento newtoniano con Bi = 1,25e-4 → la media sigue e^(−2ht/(ρcL)).

### REQ-128 — Mecánica
- **Nivel:** Intermedio · **Fase:** 26D (`PLAN.md`, línea 4274) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 277]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. Péndulo exacto con θ₀ = 90° → T/T₀ = 1,18034.
  2. Con θ₀ → 0 → T → 2π√(L/g).
  3. Doble péndulo (120°, −30°) → la energía se conserva por debajo de 1e-8 en 10⁵ pasos, con animación en el carrusel.
  4. Proyectil → ángulo de alcance máximo (45° sin rozamiento) y alcance comprobado con la EDO.

### REQ-129 — Electrostática
- **Nivel:** Intermedio · **Fase:** 26E (`PLAN.md`, línea 4315) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 277]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. Hilo con corriente → B = μ₀I/(2πr), tangente a las circunferencias (Ampère).
  2. Carga puntual → E ∝ 1/r²; hilo con carga → E ∝ 1/r.
  3. Condensador plano → C se acerca a ε₀·w/d al reducir los bordes.
  4. La capacidad sale igual por la carga y por la energía.

### REQ-130 — Schrödinger en el tiempo
- **Nivel:** Avanzado · **Fase:** 26J (`PLAN.md`, línea 4437) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 277]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. Paquete gaussiano libre → σ(t) = σ₀√(1 + (t/(2mσ₀²))²) (a 5e-4).
  2. Paquete libre → ⟨p⟩ = k₀ constante y ⟨x⟩ = x₀ + k₀t/m.
  3. Oscilador → ⟨x⟩(t) = x₀cos t (Ehrenfest). El error baja unas 4 veces al reducir a la mitad Δx y Δt.
  4. Solo unidades adimensionales (ħ = 1).

### REQ-131 — Tuberías
- **Nivel:** Intermedio · **Fase:** 26N (`PLAN.md`, línea 4477) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 277]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. Régimen laminar (Re < 2300) → f = 64/Re exacto, y caída de presión de Hagen–Poiseuille.
  2. Régimen turbulento → f de Colebrook, comparado con Haaland.
  3. Reynolds entre 2300 y 4000 → la app indica «transición».

### REQ-132 — Crecimiento poblacional
- **Nivel:** Intermedio · **Fase:** 24C (`PLAN.md`, línea 3756) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 248, modulos_nuevos.txt]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. Logístico con K = 10, r = 2 y N₀ = 1 → converge a 10, y la EDO coincide con la forma cerrada.
  2. Levadura de Carlson (Pearl, 1927) → K ≈ 665 y r ≈ 0,54.
  3. Los cuatro modelos recuperan sus parámetros a partir de datos exactos.

### REQ-133 — Ecología
- **Nivel:** Intermedio · **Fase:** 24E (`PLAN.md`, línea 3849) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 248, modulos_nuevos.txt]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. Lotka–Volterra → máximos y mínimos de la primera especie por eventos x′ = 0.
  2. Competencia con coexistencia → nodo estable, al que llega la simulación.
  3. Competencia con a₁₂ = 1,5 → exclusión.
  4. Rosenzweig–MacArthur → foco inestable y ciclo límite (paradoja del enriquecimiento).

### REQ-134 — Epidemias
- **Nivel:** Intermedio · **Fase:** 24F (`PLAN.md`, línea 3891) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 248, modulos_nuevos.txt]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. SIR → el pico se da cuando S = N/R₀, con Rₜ = 1 ahí.
  2. R₀ = β/(γ + μ) en SIR; βσ/((σ + μ)(γ + μ)) en SEIR.
  3. Con Gillespie (400 realizaciones), la probabilidad de que un brote con un infectado se apague solo es ≈ 1/R₀.
  4. SIS endémico de los ejemplos → 333,3 y 666,7. Los tamaños finales con R₀ = 2,5 y 3 coinciden con Kermack–McKendrick.

### REQ-135 — Genética de poblaciones
- **Nivel:** Intermedio · **Fase:** 26G (`PLAN.md`, línea 4359) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 277]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. Hardy–Weinberg: χ² y prueba exacta, con el p-valor de referencia.
  2. Deriva neutral (N = 20, p₀ = 0,25, 4000 réplicas) → la probabilidad de fijación contiene p₀ en su IC.
  3. Mutación-selección de un recesivo deletéreo → q* ≈ √(μ/s).
  4. Con la misma semilla salen las mismas trayectorias.

### REQ-136 — Neuronas
- **Nivel:** Avanzado · **Fase:** 26H (`PLAN.md`, línea 4398) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 277]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. Hodgkin–Huxley en reposo → −64,99638 mV.
  2. Con I = 10 µA/cm² → disparo repetitivo a ≈ 68,3 Hz, con un pico entre +30 y +50 mV.
  3. Con I = 3 → no hay disparo repetitivo.
  4. Bifurcación de Hopf de HH en I = 9,775438 µA/cm².
  5. FitzHugh–Nagumo (a = 0,7, b = 0,8, ε = 0,08) → se simula, con su retrato de fases.

### REQ-137 — Cinética enzimática
- **Nivel:** Simple · **Fase:** 26C (`PLAN.md`, línea 4609) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 294]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. Datos sintéticos de Michaelis–Menten → Vmax y Km recuperados.
  2. Hill con n = 1 → coincide con Michaelis–Menten.
  3. Se muestran las gráficas de Lineweaver–Burk y de Eadie–Hofstee.
  4. Dosis-respuesta logística de 4 parámetros → EC50 (o IC50 si es decreciente).

### REQ-138 — Ácido-base
- **Nivel:** Intermedio · **Fase:** 26F (`PLAN.md`, línea 4637) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 294]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. Ácido acético 0,1 M (Ka = 1,8e-5) → pH 2,875.
  2. Tampón equimolar → pH = pKa.
  3. Valoración del fosfórico → dos puntos de equivalencia; del acético → uno, y a media valoración pH ≈ pKa.
  4. HCl (ácido fuerte) → resultado sin gráfico de especies, y la app no falla.

### REQ-139 — Farmacocinética
- **Nivel:** Intermedio · **Fase:** 26A (`PLAN.md`, línea 4574) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 294]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. Bolo intravenoso, un compartimento → C(t) = (D/V)·e^(−kt).
  2. Oral con ka ≈ λ → el límite t·e^(−λt), sin dividir por cero.
  3. Hay Cmax, Tmax y AUC 0–∞ de la pauta.
  4. Siempre aparece el aviso de que no es para uso clínico.
  5. La solución cerrada coincide con la EDO de contraste.

### REQ-140 — Cinética química
- **Nivel:** Avanzado · **Fase:** 26O (`PLAN.md`, línea 4786) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 294]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. A → B → [A] = [A]₀e^(−kt).
  2. A → B → C → coincide con su solución cerrada.
  3. Robertson (rígido) hasta t = 4e10 → lo resuelven los implícitos, con la masa conservada a 1e-10.
  4. Gillespie frente a la solución determinista del mismo sistema.

### REQ-141 — Óptica
- **Nivel:** Intermedio · **Fase:** 26K (`PLAN.md`, línea 4696) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 294]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. Lente delgada → 1/f = 1/s + 1/s′. Dos lentes pegadas → 1/f = 1/f₁ + 1/f₂.
  2. Ángulo crítico vidrio (n = 1,5)–aire → 41,81°.
  3. Rendija → mínimos en a·sin θ = mλ; la FFT de la abertura coincide con el sinc².
  4. Borde de Fresnel → I/I₀ = ¼ en el borde de la sombra.
  5. Brewster → Rp = 0, y R + T = 1.

### REQ-142 — Termodinámica
- **Nivel:** Intermedio · **Fase:** 26L (`PLAN.md`, línea 4726) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 294]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. Carnot → η = 1 − T_f/T_c. Otto → η = 1 − r^(1−γ).
  2. Van der Waals → V_c = 3b, P_c = a/(27b²), T_c = 8a/(27Rb).
  3. CO₂ a 280 K con Maxwell → presión de vapor 52,8426 bar.
  4. En los ciclos, el calor neto es igual al trabajo neto.

### REQ-143 — Reacción-difusión
- **Nivel:** Avanzado · **Fase:** 26I (`PLAN.md`, línea 4667) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 294]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. Fisher–KPP → la velocidad del frente tiende a 2√(rD) (a menos de un 3 %).
  2. Schnakenberg → aparece un patrón de Turing cuya longitud de onda cae en la banda inestable de la relación de dispersión.
  3. Difusión pura con Neumann → se conserva la masa.
  4. Sin difusión diferencial → no hay banda inestable, y la app lo dice.

### REQ-144 — Física estadística
- **Nivel:** Avanzado · **Fase:** 26M (`PLAN.md`, línea 4757) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 294]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. Ising, barrido en T con L = 32 → el pico del calor específico está a menos de 0,08 de T_c = 2/ln(1 + √2) ≈ 2,269.
  2. Por debajo de T_c (T = 1,8, 2 y 2,1) → M coincide con Onsager–Yang dentro del error.
  3. Caminatas → ⟨r²⟩ = n dentro del IC en 1D, 2D y 3D.
  4. Percolación con L = 64 → umbral ≈ 0,5927 dentro del error.
  5. Con la misma semilla sale el mismo resultado.

### REQ-145 — Ecuaciones en derivadas parciales
- **Nivel:** Avanzado · **Fase:** 17G (`PLAN.md`, línea 1462) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 158–160]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. Calor con sin(πx) inicial → u = sin(πx)e^(−π²t), con orden 2 observado.
  2. Onda con sin(πx) → u = sin(πx)cos(πt).
  3. Poisson/Laplace 2D → sin(πx)·sinh(πy)/sinh(π).
  4. El número de Courant (o r) se ve ANTES de calcular, con un aviso si C > 1. Con C > 1, la explosión es un fallo explicado.
  5. Neumann y Robin en los extremos (18C).

### REQ-146 — Transformada de Laplace
- **Nivel:** Avanzado · **Fase:** 19L (`PLAN.md`, línea 2102) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 187–191]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. F(s) = 1/(s+1) → f(t) = e^(−t).
  2. 1/(s²+1) → sin t; 1/s² → t; 1/√s → 1/√(πt). Error ≤ 1e-8 con Talbot y ≤ 1e-4 con Stehfest.
  3. e^(−s)/s → escalón en t = 1, con aviso.
  4. `ilaplace` y `laplace` funcionan en la calculadora.

### REQ-147 — Sturm–Liouville
- **Nivel:** Avanzado · **Fase:** 23B (`PLAN.md`, línea 3355) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 248, modulos_nuevos.txt]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. −y″ = λy con Dirichlet en [0, 1] → λₙ = n²π², autofunciones √2·sin(nπx) con n − 1 nodos.
  2. Neumann → λ₀ = 0 con autofunción constante.
  3. Robin y′(0) = 0, y(1) + y′(1) = 0 → √λ·tan√λ = 1.
  4. Las autofunciones son ortogonales en la norma de w.

### REQ-148 — Schrödinger 1D
- **Nivel:** Avanzado · **Fase:** 23C (`PLAN.md`, línea 3391) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 248, modulos_nuevos.txt]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. Pozo infinito → Eₙ = n²π²/(2mL²).
  2. Oscilador armónico → Eₙ = n + ½ (ħ = m = ω = 1).
  3. En unidades del electrón (nm y eV), ħ²/(2mₑ) = 0,0380998 eV·nm².
  4. Pozo finito → estados ligados con su número de nodos.

### REQ-149 — Elementos finitos
- **Nivel:** Avanzado · **Fase:** 23H (`PLAN.md`, línea 3592) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 248, modulos_nuevos.txt]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. 1D, −u″ = f con k constante → valores nodales exactos (a 1e-13) y orden 2 en L².
  2. 2D, k = 1 + x, c = 1 y u = x² + y² → orden 2, con los nodos de Dirichlet exactos.
  3. Neumann puro incompatible → error tipado.
  4. Problema modal del cuadrado → 2π², 5π² (doble) y 8π², a un 5 %.

### REQ-150 — Autómatas y tejidos
- **Nivel:** Avanzado · **Fase:** 24H (`PLAN.md`, línea 3984) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 248, modulos_nuevos.txt]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. Con la misma semilla sale la misma evolución.
  2. Ninguna celda fuera de los estados 0…2.
  3. En cada barrido, N = N₀ + nacimientos − muertes exacto.
  4. La animación funciona con el reproductor.

### REQ-151 — Retardos y EDE
- **Nivel:** Avanzado · **Fase:** 25F (`PLAN.md`, línea 4129) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 248, modulos_nuevos.txt]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. y′ = −y(t − 1) con historia 1 → y = 1 − t en [0, 1], 1 − t + (t − 1)²/2 en [1, 2] e y(3) = −1/6, a 1e-10.
  2. Ornstein–Uhlenbeck → varianza estacionaria 0,5.
  3. Browniano geométrico → media e^0,5.
  4. Órdenes fuertes de Euler–Maruyama (0,5) y Milstein (1).

### REQ-152 — Caos y fractales
- **Nivel:** Avanzado · **Fase:** 25G (`PLAN.md`, línea 4144) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 248, modulos_nuevos.txt]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. Lorenz (10, 28, 8/3) → λ₁ ≈ 0,906 ± 0,04 y Σλ = −41/3.
  2. Hénon (1,4; 0,3) → λ₁ ≈ 0,419 y Σλ = ln 0,3.
  3. Mandelbrot: c = −1 está dentro; c = 1 escapa en 3 iteraciones.
  4. Newton para z³ − 1 → cada raíz atrae su entorno.

### REQ-153 — Variable compleja
- **Nivel:** Avanzado · **Fase:** 25C (`PLAN.md`, línea 4083) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 248, modulos_nuevos.txt]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. Residuo de 1/(z² + 1) en i → −i/2.
  2. ∮ en |z| = 2 de dz/(z² + 1) → 0; alrededor de i solo → π.
  3. z⁵ + 3z + 1 → un cero en |z| < 1 (−0,3319890295845093).
  4. ∫ dx/(1 + x²) en ℝ → π por residuos.

### REQ-154 — ¿Qué número es?
- **Nivel:** Intermedio · **Fase:** 25D (`PLAN.md`, línea 4099) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 248, modulos_nuevos.txt]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. 1,6449340668482264 → π²/6.
  2. 0,7853981633974483 → π/4.
  3. 2,5066282746310002 → √(2π).
  4. 1,4142135623730951 → √2.
  5. Un número aleatorio → «ninguna forma sencilla», sin falsos positivos.

### REQ-155 — Grafos y Markov
- **Nivel:** Intermedio · **Fase:** 25E (`PLAN.md`, línea 4114) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 248, modulos_nuevos.txt]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. Dijkstra en el grafo de Cormen → distancias 0, 8, 9, 5, 7.
  2. Árbol de expansión mínima → peso 37. Flujo máximo → 23, igual al corte.
  3. PageRank → suma 1. Con un ciclo negativo, Bellman–Ford lo detecta.
  4. Cadena de dos estados → estacionaria (q/(p+q), p/(p+q)). Ruina del jugador → i/N.

### REQ-156 — Álgebra de polinomios
- **Nivel:** Intermedio · **Fase:** 27A (`PLAN.md`, línea 4830) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 248, modulos_nuevos.txt]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. x⁴ − 1 → (x − 1)(x + 1)(x² + 1).
  2. 1/(x² − 1) → ½/(x − 1) − ½/(x + 1).
  3. mcd(x² − 1, x² − 2x + 1) → x − 1.
  4. x² − 2 y x⁴ + 1 → irreducibles sobre ℚ.
  5. Recomponer la factorización devuelve el original exacto.

### REQ-157 — Primitivas
- **Nivel:** Avanzado · **Fase:** 27B (`PLAN.md`, línea 4846) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 248, modulos_nuevos.txt]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. ∫x·eˣ → (x − 1)eˣ.
  2. ∫1/(1 + x²) → atan x.
  3. ∫sin²x → x/2 − sin(2x)/4.
  4. ∫e^(x²) → «no encontrada» (fallo esperado), no una primitiva falsa.
  5. Barrow con límites coincide con Gauss-Kronrod a 1e-12; ∫1/x en [−1, 1] → no se aplica Barrow.

### REQ-158 — EDO exactas
- **Nivel:** Avanzado · **Fase:** 27C (`PLAN.md`, línea 4862) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 248, modulos_nuevos.txt]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. y″ + y = 0, y(0) = 1, y′(0) = 0 → cos t.
  2. y″ − 3y′ + 2y = 0 → C1·eᵗ + C2·e²ᵗ.
  3. y′ = −2ty → C·e^(−t²).
  4. Una EDO no lineal (o Airy) → fallo tipado, sin solución inventada.
  5. La solución exacta se dibuja superpuesta a la numérica y se guarda como función.

### REQ-159 — Ecuaciones integrales
- **Nivel:** Avanzado · **Fase:** 27D (`PLAN.md`, línea 4887) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 248, modulos_nuevos.txt]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. u = x + ∫₀¹ x·t·u dt → 3x/2.
  2. u = 1 + ∫₀ˣ u dt → eˣ.
  3. u = sin x − ∫₀ˣ (x − t)u dt → (sin x + x cos x)/2.
  4. Con el núcleo x·t y λ = 3 → fallo «sin unicidad».

### REQ-160 — Multivariante
- **Nivel:** Avanzado · **Fase:** 27E (`PLAN.md`, línea 4913) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 248, modulos_nuevos.txt]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. Datos sobre una recta → PCA con CP1 al 100 % y dirección (1, 2, −1)/√6.
  2. Tres grupos separados → k-medias recupera sus centros; con la misma semilla, el mismo resultado.
  3. Delaunay → interpolación exacta en un plano.
  4. RBF → interpola los nodos.

### REQ-161 — Asignación y transporte
- **Nivel:** Avanzado · **Fase:** 27F (`PLAN.md`, línea 4944) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 248, modulos_nuevos.txt]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. Asignación 4×4 clásica (húngaro) → coste 140 con la asignación (3, 2, 1, 4).
  2. Transporte Powerco → 1020.
  3. Rastrigin 2D con semilla 42 → f < 1e-10 en el origen, **sin afirmar que sea el global**.
  4. NNLS → la solución con sus multiplicadores KKT.

### REQ-162 — Programas
- **Nivel:** Avanzado · **Fase:** 27J (`PLAN.md`, línea 5054) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 248, modulos_nuevos.txt]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. Programa `cubo(x)` → en la calculadora, `cubo(2) + 3^2` → 17.
  2. En Integrales, ∫₀¹ cubo(x) dx → 1/4.
  3. Una bisección escrita como programa → da lo mismo que la del módulo Raíces.
  4. Un bucle infinito → se corta por el límite de evaluaciones, con error tipado. Cancelar responde en < 0,5 s.
  5. Los programas sobreviven a cerrar la app.

### REQ-163 — Cálculo vectorial
- **Nivel:** Intermedio · **Fase:** 25B (`PLAN.md`, línea 4068) · **Prioridad:** Media `[PROPUESTO – VALIDAR]`
- **Origen:** `[PEDIDO EN LA CONVERSACIÓN — msj. 248, modulos_nuevos.txt]`. Los criterios son los casos de referencia de su fase `[criterios: PLAN — VALIDAR]`.
- **Criterios de aceptación** (además de REQ-100):
  1. Longitud de la circunferencia unidad → 2π.
  2. Trabajo de (−y, x) en ella → 2π, igual a ∬ 2 dA (Green).
  3. Área de la esfera unidad → 4π; flujo de (x, y, z) → 4π = ∭ 3 dV (Gauss).
  4. ∇(x²y + z) → el trabajo da 2 por dos caminos distintos (campo conservativo).

Funciones añadidas a la calculadora en esas fases (criterios en su fase de `PLAN.md`):

| REQ | Función | Fase | Origen |
|---|---|---|---|
| REQ-190 | Métodos numéricos en la calculadora (`raiz(…)`, integrales…) | 19A | msj. 187–191 |
| REQ-191 | Comparar con el valor exacto | 19B | msj. 187–191 |
| REQ-192 | Funciones especiales (y las extra de la 28A) | 19D, 28A | msj. 187–191; 248 (sección «OPCIONAL») |
| REQ-193 | Vectores y datos | 19E | msj. 187–191 |
| REQ-194 | Números aleatorios y Monte Carlo | 19F | msj. 187–191 |
| REQ-195 | Propagación de incertidumbres | 19G | msj. 187–191 |
| REQ-196 | Campo de direcciones y puntos de equilibrio (en EDO) | 19I | msj. 187–191 |
| REQ-197 | Programación lineal y entera | 19J | msj. 187–191 |
| REQ-198 | Suavizado de datos con ruido | 19K | msj. 187–191 |
| REQ-199 | Ajuste con funciones base elegidas | 19M | msj. 187–191 |
| REQ-200 | Funciones a trozos y lógica en el lenguaje | 21A | msj. 248 |
| REQ-201 | Importar y exportar matrices (CSV y Matrix Market) | 21B | msj. 248 |
| REQ-202 | Núcleo simbólico, derivación simbólica y diferenciación automática | 22A, 22C, 22D | msj. 248 |
| REQ-203 | Operaciones elemento a elemento y rangos | 25A | msj. 248 |
| REQ-204 | Copiar como LaTeX y Markdown | 25I | msj. 248 |
| REQ-205 | Cuadraturas gaussianas con peso, oscilatorias en [a, ∞), logm y sqrtm, recurrencias, Leontief | 28B–28F | msj. 248 (`modulos_nuevos.txt`, sección «OPCIONAL»); implementada, confirmado el 2026-11-28 |

---

## 5. Flujos críticos (de principio a fin)

| ID | Flujo | Pasos | Resultado esperado | REQ |
|---|---|---|---|---|
| FLUJO-01 | Primer uso de la calculadora | Instalar en limpio → abrir → escribir `2^3^2` con el teclado propio → «= Calcular» → «Hist.» → `5!` → tocar `e1` | 512; en el historial `e1 = 512` y `e2 = 120`; tocar `e1` lo inserta | 007, 020, 025, 026 |
| FLUJO-02 | Persistencia | `k = 0.1+0.2` → forzar el cierre (`am force-stop`) → abrir | `k` sigue valiendo 0,30000000000000004; `Ans` y `e1` no siguen | 032, 035 |
| FLUJO-03 | Módulo completo | Módulos → Raíces → «Ejemplos para probar» → Kepler → Calcular en la cabecera → «¿Cuánto me fío?» → Guardar en variable `r` → Calculadora → `2*r` | Formulario plegado; la cifra antes que el veredicto; `2*r` correcto | 050, 085, 086, 035 |
| FLUJO-04 | Proyectos y JSON | Proyectos → nuevo «P2» → `a = 5` → exportar JSON (selector) → abrir «Proyecto 1» con `a = 1` → importar fusionando | Queda `a_2 = 5`; `a = 1` no cambia | 040, 041 |
| FLUJO-05 | CSV → interpolación → calculadora | Variables y funciones → Importar CSV `puntos_coma_decimal.csv` (`;` y coma) → Interpolación → spline → «Guardar como función» `s` → Calculadora `s(1.5)` | Mismo valor que en el módulo | 043, 067, 034 |
| FLUJO-06 | Gráficos con parámetros | Gráficos → `a*sin(b*x)` → mover los deslizadores a y b → pellizcar → Explorador: extremos → exportar PNG | Dos deslizadores; los marcadores con residuo; el PNG se guarda | 056, 057 |
| FLUJO-07 | Cálculo largo y cancelación | Diagnóstico → Basilea 10⁹ → Cancelar a mitad; después Optimización → multinicio Himmelblau | Progreso visible, se cancela en < 0,5 s; el multinicio crea una copia de recuperación | 005, 042, 066 |
| FLUJO-08 | Informe PDF | Integrales → ejemplo → Calcular → barra de acciones → Informe PDF → guardar | PDF A4 legible, con ñ y gráfica vectorial | 074 |
| FLUJO-09 | Catálogo | Módulos → ordenar por campo → abrir Optimización en un proyecto Simple → marcar favorito → volver → ordenar por nivel → Buscar «Newton» | Por campo se ve en Avanzado; al volver, Simple; el favorito arriba; «Newton» abre Raíces con Newton | 082, 083, 080 |
| FLUJO-10 | Niveles | Proyecto Simple con datos → barra: A → abrir Álgebra dispersa → barra: S | El módulo aparece o desaparece; los datos intactos | 044 |
| FLUJO-11 | Giro | Raíces → ejemplo → Calcular (plegado) → girar a horizontal → girar a vertical | Dos paneles con el formulario abierto; al volver, plegado | 009, 010 |
| FLUJO-12 | Atrás con teclado | EDO → tocar el campo de ecuaciones (teclado de la app) → Atrás del sistema; repetir con el teclado de Android | Se cierra el teclado y se sigue en EDO | 008 |
| FLUJO-13 | Teclados y división | Calculadora → ABC → escribir `355÷113` en la fracción continua; repetir con «/» del teclado de Android | Las dos dan `[3; 7, 16]` | 031 |

## 6. Requisitos no funcionales

| ID | Requisito | Objetivo medible | Origen |
|---|---|---|---|
| RNF-01 | Funcionamiento sin conexión | Todo funciona en modo avión; no hay ninguna llamada de red | `[PEDIDO EN LA CONVERSACIÓN — SPEC §1]` |
| RNF-02 | Android mínimo | Funciona en el emulador API 24 (Android 7) y en el API 37 | `[PEDIDO EN LA CONVERSACIÓN — SPEC §16, respuesta del 2026-11-05]` |
| RNF-03 | Pantallas pequeñas | 320×640 dp, 360×780 dp y horizontal, sin teclas recortadas ni solapes | `[PEDIDO EN LA CONVERSACIÓN — SPEC §16]` |
| RNF-04 | Sin bloqueos de la interfaz | Ningún ANR en 5000 eventos de monkey en el emulador; los cálculos, en segundo plano | `[PEDIDO EN LA CONVERSACIÓN — SPEC §16]` |
| RNF-05 | Arranque en frío | < 2 s hasta la calculadora con el APK `medicion` en el Xiaomi; < 4 s en el emulador | `[PROPUESTO – VALIDAR]` |
| RNF-06 | Rotación y cambios de configuración | No se pierden lo escrito, el resultado ni el estado del formulario (REQ-010) | `[PEDIDO EN LA CONVERSACIÓN — msj. 287]` |
| RNF-07 | Muerte del proceso en segundo plano | Al volver tras matar el proceso, el formulario se conserva y las variables siguen; un cálculo a medias no, y la app avisa de relanzarlo | `[PROPUESTO – VALIDAR]` (riesgo R12 del PLAN) |
| RNF-08 | Permisos denegados | La app no pide permisos. Cancelar el selector de documentos (importar o exportar) no rompe nada y no deja ficheros a medias | `[PROPUESTO – VALIDAR]` |
| RNF-09 | Accesibilidad | Todo lo pulsable con nombre para TalkBack; ≥ 48 dp en los módulos; contraste AA; con la fuente del sistema al 200 % los textos no se cortan y el teclado sigue cabiendo (o la app reduce la escala y lo dice) | `[PROPUESTO – VALIDAR]` y REQ-089 |
| RNF-10 | Tema oscuro | Todo legible en oscuro: gráficas con contraste ≥ 3:1 y sin texto negro sobre negro | `[PEDIDO EN LA CONVERSACIÓN — SPEC §2]` |
| RNF-11 | Memoria | Un cálculo demasiado grande (Kronecker enorme, malla 3D) da un error tipado de memoria, no un cierre | `[PLAN — aprobado por silencio, msj. 46]` (riesgo R8) |
| RNF-12 | Seguridad | Sin datos del usuario en logcat; ningún componente exportado salvo el de LAUNCHER y el de perfiles (protegido por DUMP); `allowBackup=false` | `[PROPUESTO – VALIDAR]` |
| RNF-13 | Pantalla dividida y tabletas | Con media pantalla, la barra y «= Calcular» caben (la fila se parte en dos si mide < 300 dp) | `[PLAN 16A — aprobado por silencio, msj. 46]` |
| RNF-14 | Rendimiento de cálculo | Basilea 10⁹ en ≈ 3,1–3,5 s en el Xiaomi con el APK `medicion` | `[PEDIDO EN LA CONVERSACIÓN — msj. 8]` |
| RNF-15 | Fluidez 3D | Un fotograma de 60×60 en < 32 ms en el emulador (mediana) | `[PLAN 12B — aprobado por silencio, msj. 46]` |

## 7. Comportamientos esperados ante errores

- **Sin conexión:** no aplica; nada depende de la red.
- **Error de entrada:** mensaje en español en el campo, con la posición, y una propuesta si el arreglo es evidente. El formulario sigue abierto.
- **El método no converge o no se puede aplicar:** «✗ Sin resultado» con el motivo (error tipado). La última aproximación va aparte, marcada «NO es un resultado».
- **Límite de tiempo, de evaluaciones o de memoria:** un fallo tipado con un aviso que dice qué límite se pasó; la app sigue usable.
- **Fichero no válido** (JSON, CSV o Matrix Market): mensaje con la fila o el motivo, sin cambiar nada.
- **Errores del servidor y sesión caducada:** no aplica.

## 8. Fuera de alcance

- **17I** (intervalos y precisión alta) y **17J** (plantillas): descartadas en el msj. 186.
- Importar proyectos de CalcNum (`respuesta del 2026-11-05`: solo SPEC.md, sin la fuente ni la auditoría de CalcNum).
- Otros idiomas, y cualquier función con red.
- La APK `release` firmada con tu clave: en esta ronda se audita la `medicion` (mismo código y R8, firma de depuración). La release se pedirá cuando la `medicion` esté auditada (decidido el 2026-11-28).
- 20G (prompt para crear apps con Claude Code): no es parte de la app.

## 9. Fallos conocidos y limitaciones documentadas (no reportar como nuevos sin aportar algo)

No hay `TODO` ni `FIXME` en el código fuente. El repositorio no tiene remoto, así que no hay incidencias abiertas en ningún gestor. Lo que sigue sale de `PLAN.md`:

| ID | Descripción | Origen | Estado |
|---|---|---|---|
| FC-01 | **Rotación sugerida en el POCO/HyperOS:** con la rotación automática desactivada, tras girar con el botón de rotación sugerida y volver, el botón no reaparece. La app no fija la orientación; el comportamiento es del sistema. Con la rotación automática activada funciona | msj. 19; PLAN 2A, decisión 8 |
| FC-02 | Prueba intermitente en API 24: `IntegralesUiTest.laIntegralDeLaGaussianaEnTodaLaRectaRealVaRaizDePi` agota los 60 s tras un arranque en frío del emulador; al repetirla, pasa | PLAN 6C, decisión 8; 13C | Intermitente (de la prueba, no de la app) |
| FC-03 | El **selector de documentos del sistema** no se puede manejar en las pruebas automáticas: el recorrido real (importar o exportar JSON, CSV, PNG y PDF) solo se ha probado a mano | PLAN 2C, 5B, 13C y 21B | Hay que probarlo a mano |
| FC-04 | Tanh-sinh con una singularidad en un extremo **no nulo** (`1/sqrt(1-x^2)` en 1) pierde precisión hasta ≈ 1e-8, y lo avisa | PLAN 4C, decisión 1 | Limitación documentada |
| FC-05 | Los adaptativos **locales** de integración no resuelven `x^(-0.4)` y lo dicen; el GK global sí | PLAN 4B, decisión 2 | Limitación documentada |
| FC-06 | Una curva implícita menor que una celda de la malla no aparece hasta acercar la vista | PLAN 5A, decisión 4 | Limitación documentada |
| FC-07 | En API 24, `∫₀¹ ln x` sale −0,9999999999999999 (ART y la JVM difieren en una ulp) | PLAN 4C, decisión 7 | Aceptado |
| FC-08 | La continuación de sistemas no lineales se detiene en un punto de retorno (no usa la longitud de arco) | PLAN 7C, decisión 3 | Limitación documentada |
| FC-09 | `matnorm(A, 0)` es la norma ∞ (0 hace de código porque el lenguaje no tiene un literal para el infinito) | PLAN 6B, decisión 2 |
| FC-10 | versionName 1.0.0 y versionCode 1 sin cambiar desde la fase 0, pese a las muchas versiones instaladas | `app/build.gradle.kts` `[DEDUCIDO DEL CÓDIGO – VALIDAR]` | 

## 10. Datos y material de referencia

### 10.1 Datos que necesita cada flujo

| Flujo / REQ | Datos | ¿Existen? | Dónde |
|---|---|---|---|
| Todos | Cuenta de usuario o backend | No aplica | — |
| Todos | Permisos o hardware especial | No aplica (sin cámara, ubicación ni sensores) | — |
| FLUJO-04, REQ-041 | Proyecto JSON exportado por la app, con `a = 5` y `b = a+1` | **PENDIENTE**: se genera en la propia app durante el FLUJO-04, porque el formato lleva versión y es mejor no fabricarlo a mano | — |
| FLUJO-05, REQ-043 | CSV con `;` y coma decimal, con BOM y cabecera | GENERADO | `auditoria/especificaciones/datos_prueba/puntos_coma_decimal.csv` |
| REQ-043 | CSV con `,` y punto decimal, sin cabecera | GENERADO | `auditoria/especificaciones/datos_prueba/puntos_punto_decimal.csv` |
| REQ-034 | Tabulada (0,0), (1,2), (3,3) | GENERADO | `auditoria/especificaciones/datos_prueba/tabulada.csv` |
| REQ-034, 043 | CSV mal formado (abscisas no crecientes y una celda con texto) | GENERADO | `auditoria/especificaciones/datos_prueba/csv_erroneo.csv` |
| REQ-068 | Datos con pesos en la 3.ª columna y dos valores atípicos (y = 2 + 3x) | GENERADO | `auditoria/especificaciones/datos_prueba/regresion_atipicos.csv` |
| REQ-201 | Matriz en CSV (3×3 del ejemplo de sistemas) | GENERADO | `auditoria/especificaciones/datos_prueba/matriz_3x3.csv` |
| REQ-201 | Matriz Matrix Market real (BCSSTK01, 48×48) | OK, copiada de las pruebas | `auditoria/especificaciones/datos_prueba/bcsstk01.mtx` |
| Todos | Expresiones de prueba en ASCII (para `adb shell input text`, que no admite ñ ni tildes) | GENERADO | `auditoria/especificaciones/datos_prueba/expresiones_ascii.txt` |
| FLUJO-04/05/08 | Los ficheros, dentro del dispositivo (Descargas) | **PENDIENTE**: hace falta `adb push`, que la configuración del kit pide confirmar | — |

### 10.2 Diseños y capturas de referencia

- **No hay diseños, maquetas ni capturas** en el repositorio: solo los iconos de `res/mipmap`.
- Las referencias visuales que existen son textuales:
  - el boceto ASCII de la barra y del teclado que elegiste (respuestas del 2026-11-11 y del 2026-11-13, en `PLAN.md` 16A y 18A);
  - la descripción del armazón y del resultado de la 29A (`PLAN.md`, líneas 5371–5437).
- Las pruebas de diseño en el emulador (`*DisenoTest`) comprueban la geometría en 320×640, 360×780 y horizontal, pero no guardan capturas.
- **Recomendación:** en la primera ronda en el emulador, guarda las capturas de `31_capturar_estado.sh` como referencia para las siguientes.
