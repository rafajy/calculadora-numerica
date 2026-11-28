package es.rafael.calcnumerica.core.common

/** Niveles de uso (SPEC §2). El orden de declaración es el de complejidad creciente. */
enum class Nivel { SIMPLE, INTERMEDIO, AVANZADO }

/** Un paquete de algoritmos de `:core` (CLAUDE.md). */
enum class Area { COMUN, EXPR, ROOTS, DERIV, QUAD, MULTI, LINALG, SPARSE, NONLINEAR, OPT, INTERP, ODE, BVP, UNITS, POLY, STATS, SERIES, APPROX, SIGNAL, PDE, PHYSICS, FEM, BIO, COMPLEX, GRAPH, CHAOS }

/** Parámetros que un formulario puede habilitar o deshabilitar según el método (SPEC §6). */
enum class ParametroId {
    TOLERANCIA_ABSOLUTA, TOLERANCIA_RELATIVA, MAX_ITERACIONES, NUM_TERMINOS,

    /** Intervalo [a, b] con cambio de signo (métodos con encierro). */
    INTERVALO,

    /** Punto inicial x₀ (métodos abiertos). */
    PUNTO_INICIAL,

    /** Segundo punto inicial x₁ (secante). */
    SEGUNDO_PUNTO,

    /** Derivada f′ escrita por el usuario (opcional: si falta se calcula numéricamente). */
    DERIVADA,

    /** Segunda derivada f″ escrita por el usuario (opcional: si falta se calcula numéricamente). */
    SEGUNDA_DERIVADA,

    /** Multiplicidad conocida de la raíz (opcional). */
    MULTIPLICIDAD,

    /** Punto en el que se deriva (un número, o uno por variable). */
    PUNTO_EVALUACION,

    /** Orden de la derivada (1 a 4). */
    ORDEN_DERIVADA,

    /** Esquema de diferencias: progresivo, regresivo o centrado. */
    ESQUEMA_DIFERENCIAS,

    /** Orden de precisión del esquema (p: el error de truncamiento es O(hᵖ)). */
    ORDEN_PRECISION,

    /** Paso h (manual); si falta, se elige automáticamente. */
    PASO_H,

    /** Variable respecto a la que se deriva (derivadas parciales). */
    VARIABLE_PARCIAL,

    /** Niveles de la extrapolación de Richardson. */
    NIVELES_RICHARDSON,

    /** Grado del polinomio local y número de puntos de la ventana (derivación de datos). */
    AJUSTE_LOCAL,

    /** Número de subintervalos n de una regla compuesta (n = 1: la regla simple). */
    NUM_SUBINTERVALOS,

    /** Máximo de subdivisiones de un método adaptativo. */
    MAX_SUBDIVISIONES,

    /** Frecuencia ω de f(x)·sin(ωx) o f(x)·cos(ωx) (Filon). */
    FRECUENCIA,

    /** Si el factor oscilante es el seno o el coseno (Filon). */
    TIPO_OSCILACION,

    /** El punto c de la singularidad g(x)/(x − c) (valor principal de Cauchy). */
    PUNTO_SINGULAR,

    /** Puntos del intervalo donde el integrando tiene una esquina, un salto o una singularidad: dividen la integral. */
    PUNTOS_ESPECIALES,

    /** Número de puntos de la tabla de la función acumulada. */
    NUM_PUNTOS_SALIDA,

    /** Segunda matriz B de una operación (A + B, A·B…). */
    MATRIZ_B,

    /** Exponente entero k de A^k (negativo: potencia de la inversa). */
    EXPONENTE_MATRIZ,

    /** Qué norma de matriz (1, ∞ o Frobenius). */
    TIPO_NORMA,

    /** Vector b (una columna) de un sistema o una proyección. */
    VECTOR_B,

    /** Tamaño relativo de la perturbación de A y de b. */
    PERTURBACION,

    /** Semilla de lo aleatorio (la dirección de una perturbación). */
    SEMILLA,

    /** Nombre de una variable de tipo matriz de cualquier tamaño (en lugar de la matriz del editor). */
    VARIABLE_FUENTE,

    /** Vector x: la aproximación inicial x₀ de un método iterativo o la solución que se quiere diagnosticar. */
    VECTOR_X,

    /** Factor de relajación ω de SOR (0 < ω < 2). */
    OMEGA,

    /** Precondicionador de un sistema disperso: ninguno, Jacobi, ILU(0) o IC(0). */
    PRECONDICIONADOR,

    /** Dimensión m del espacio de Krylov de GMRES(m) antes de reiniciar. */
    REINICIO_GMRES,

    /** Las ecuaciones F₁(x) = 0, …, Fₘ(x) = 0 de un sistema no lineal (separadas por «;»; vale «lado = lado»). */
    ECUACIONES,

    /** Los nombres de las incógnitas de un sistema no lineal. */
    VARIABLES_SISTEMA,

    /** El nombre del parámetro λ de una continuación F(x, λ) = 0. */
    PARAMETRO_CONTINUACION,

    /** La función objetivo f(x₁, …, xₙ) a minimizar (una expresión). */
    FUNCION_OBJETIVO,

    /** Restricciones de igualdad y desigualdad (una por línea: «x + y = 1», «x^2 <= y»…). */
    RESTRICCIONES,

    /** Cotas inferiores y superiores de las variables (l ≤ x ≤ u). */
    COTAS,

    /** La segunda función objetivo f₂ (frente de Pareto). */
    SEGUNDA_FUNCION,

    /** Número de arranques del multinicio. */
    NUM_ARRANQUES,

    /** Los puntos (xᵢ, yᵢ) que se interpolan: escritos a mano (uno por línea) o una variable (tabla, CSV importado). */
    PUNTOS_DATOS,

    /** Las derivadas y′ᵢ en los nodos (interpolación de Hermite): una tercera columna de los datos. */
    DERIVADAS_DATOS,

    /** Los pesos wᵢ ≥ 0 de cada punto (mínimos cuadrados ponderados): una tercera columna opcional de los datos. */
    PESOS_DATOS,

    /** El grado del polinomio de la regresión. */
    GRADO_POLINOMIO,

    /** La pérdida robusta de IRLS: Huber o Soft-L1. */
    PERDIDA_ROBUSTA,

    /** El modelo y = f(x; p₁, p₂…) del ajuste no lineal (una expresión en x y los parámetros). */
    MODELO_AJUSTE,

    /** Los nombres de los parámetros del modelo y sus valores iniciales. */
    PARAMETROS_MODELO,

    /** Las ecuaciones de un sistema de EDO, una por línea: y' = f(t, y), y'' = … (orden superior). */
    ECUACIONES_EDO,

    /** La función de un evento g(t, y) = 0 de una EDO (opcional) y si detiene la integración. */
    EVENTO_EDO,

    /** Los esquemas (2 a 4) de una comparativa de EDO, o el método base de un refinamiento de malla. */
    ESQUEMAS_EDO,

    /** El número de niveles (h, h/2, h/4…) de un refinamiento de malla. */
    NIVELES_REFINAMIENTO,

    /** Las condiciones de contorno de cada extremo: Dirichlet, Neumann o Robin. */
    CONDICIONES_CONTORNO,

    /** La ecuación y″ = g(t, y, y′) del disparo. */
    ECUACION_SEGUNDO_ORDEN,

    /** Los coeficientes p(t), q(t) y r(t) de y″ = p·y′ + q·y + r (diferencias finitas). */
    COEFICIENTES_LINEALES,

    /** La estimación inicial del parámetro libre del disparo. */
    ESTIMACION_PARAMETRO,

    /** El integrando f de una integral múltiple (en x, y, z y las variables del sistema de coordenadas). */
    INTEGRANDO_MULTIPLE,

    /** Los límites de cada variable (los interiores pueden depender de los exteriores). */
    LIMITES_VARIABLES,

    /** El sistema de coordenadas: cartesianas, polares, cilíndricas o esféricas. */
    SISTEMA_COORDENADAS,

    /** Los puntos de Gauss-Legendre por variable (3 o 5). */
    PUNTOS_GAUSS,

    /** La función z = f(x, y) o las tres coordenadas x(t), y(t), z(t) de un gráfico 3D. */
    FUNCION_3D,

    /** Los nodos por lado de la malla (superficie) o los puntos (curva) de un gráfico 3D. */
    RESOLUCION_3D,

    /** Los valores iniciales de los estados en t₀, en el orden en que aparecen (y, y′, …). */
    CONDICIONES_INICIALES,

    /** El número N de puntos de una integral por Monte Carlo (fase 19F). */
    NUM_MUESTRAS,

    /** Puntos pseudoaleatorios (con semilla) o cuasialeatorios de Halton (fase 19F). */
    TIPO_MUESTREO,

    /** El número (impar) de puntos de la ventana de un suavizado local: media móvil o Savitzky–Golay (fase 19K). */
    VENTANA_SUAVIZADO,

    /** El parámetro λ del spline de suavizado: elegido por validación cruzada generalizada (GCV) o a mano (fase 19K). */
    PARAMETRO_SUAVIZADO,

    /** Las funciones base φ₁(x), φ₂(x)… de un ajuste lineal en los coeficientes, una por línea (fase 19M). */
    FUNCIONES_BASE,

    /** El peso w(x) de una cuadratura gaussiana (Laguerre, Hermite o Jacobi) con sus exponentes α y β (fase 28B). */
    PESO_GAUSS,

    /** El número n de nodos de una cuadratura gaussiana (exacta hasta grado 2n − 1) (fase 28B). */
    NUM_NODOS,
}

private val INTEG_REGLA = setOf(ParametroId.INTERVALO, ParametroId.NUM_SUBINTERVALOS, ParametroId.PUNTOS_ESPECIALES)

private val INTEG_ADAPTATIVO = setOf(ParametroId.INTERVALO, ParametroId.TOLERANCIA_ABSOLUTA, ParametroId.TOLERANCIA_RELATIVA, ParametroId.MAX_SUBDIVISIONES, ParametroId.PUNTOS_ESPECIALES)

private val DERIV_BASE = setOf(ParametroId.PUNTO_EVALUACION, ParametroId.VARIABLE_PARCIAL)

private val TOL_RAIZ = setOf(ParametroId.TOLERANCIA_ABSOLUTA, ParametroId.TOLERANCIA_RELATIVA, ParametroId.MAX_ITERACIONES)

/** Lo que piden los métodos iterativos de sistemas: b, x₀ opcional, tolerancia del error hacia atrás y máximo de iteraciones. */
private val ITER_SISTEMA = setOf(ParametroId.VECTOR_B, ParametroId.VECTOR_X, ParametroId.TOLERANCIA_RELATIVA, ParametroId.MAX_ITERACIONES)

/** Lo que piden los métodos para sistemas dispersos: b, tolerancia del error hacia atrás, máximo de iteraciones y precondicionador. */
private val DISPERSO = setOf(ParametroId.VECTOR_B, ParametroId.TOLERANCIA_RELATIVA, ParametroId.MAX_ITERACIONES, ParametroId.PRECONDICIONADOR)

/** Lo que piden los métodos para sistemas no lineales: las ecuaciones, sus incógnitas, el punto inicial, la reducción exigida del residuo y las iteraciones. */
private val NO_LINEAL = setOf(ParametroId.ECUACIONES, ParametroId.VARIABLES_SISTEMA, ParametroId.PUNTO_INICIAL, ParametroId.TOLERANCIA_RELATIVA, ParametroId.MAX_ITERACIONES)

/** Lo que piden los métodos de optimización en n variables: la función, sus variables, el punto inicial, la tolerancia y las iteraciones. */
private val OPT_ND = setOf(ParametroId.FUNCION_OBJETIVO, ParametroId.VARIABLES_SISTEMA, ParametroId.PUNTO_INICIAL, ParametroId.TOLERANCIA_RELATIVA, ParametroId.MAX_ITERACIONES)

/** Lo que piden los métodos con restricciones generales: lo de n variables más las restricciones y las cotas. */
private val OPT_RESTRINGIDO = OPT_ND + setOf(ParametroId.RESTRICCIONES, ParametroId.COTAS)

/** Lo que piden todos los integradores de EDO: las ecuaciones, las condiciones iniciales y el intervalo [t₀, t₁]. */
private val EDO_BASE = setOf(ParametroId.ECUACIONES_EDO, ParametroId.CONDICIONES_INICIALES, ParametroId.INTERVALO)

/** Los de paso fijo, además, h (y el evento opcional). */
private val EDO_FIJO = EDO_BASE + setOf(ParametroId.PASO_H, ParametroId.EVENTO_EDO)

/** Los adaptativos, tolerancias y puntos de salida (y el evento opcional). */
private val EDO_ADAPTATIVO = EDO_BASE + setOf(ParametroId.TOLERANCIA_RELATIVA, ParametroId.TOLERANCIA_ABSOLUTA, ParametroId.NUM_PUNTOS_SALIDA, ParametroId.EVENTO_EDO)

/** Lo que piden las integrales múltiples. */
private val MULTIPLE = setOf(ParametroId.INTEGRANDO_MULTIPLE, ParametroId.LIMITES_VARIABLES, ParametroId.SISTEMA_COORDENADAS, ParametroId.PUNTOS_GAUSS, ParametroId.TOLERANCIA_RELATIVA, ParametroId.TOLERANCIA_ABSOLUTA)

private operator fun Set<ParametroId>.plus(p: ParametroId): Set<ParametroId> = this + setOf(p)

/**
 * Identificador y descriptor de cada método numérico. Lo consumen los formularios (qué parámetros
 * habilitar), el catálogo y los niveles, la comparación y las fichas docentes.
 *
 * Cada fase añade sus entradas aquí. El nombre visible de cada método vive en `strings.xml` con la
 * clave [claveRecurso]; una prueba de `:app` exige que exista.
 */
enum class MetodoId(
    val area: Area,
    val nivelMinimo: Nivel,
    val parametros: Set<ParametroId> = emptySet(),
) {
    /** Suma compensada de Neumaier: módulo de ejemplo de la fase 0 (serie de Basilea). */
    SUMA_COMPENSADA(Area.COMUN, Nivel.AVANZADO, setOf(ParametroId.NUM_TERMINOS)),

    /** Intérprete de expresiones de la calculadora (analizador + evaluador sobre el AST propio). */
    EVALUAR_EXPRESION(Area.EXPR, Nivel.SIMPLE),

    // ---------- raíces de f(x) = 0 (fase 3A) ----------
    BISECCION(Area.ROOTS, Nivel.SIMPLE, TOL_RAIZ + ParametroId.INTERVALO),
    ILLINOIS(Area.ROOTS, Nivel.SIMPLE, TOL_RAIZ + ParametroId.INTERVALO),
    SECANTE(Area.ROOTS, Nivel.SIMPLE, TOL_RAIZ + setOf(ParametroId.PUNTO_INICIAL, ParametroId.SEGUNDO_PUNTO)),
    NEWTON(Area.ROOTS, Nivel.SIMPLE, TOL_RAIZ + setOf(ParametroId.PUNTO_INICIAL, ParametroId.DERIVADA)),
    NEWTON_NUMERICO(Area.ROOTS, Nivel.SIMPLE, TOL_RAIZ + ParametroId.PUNTO_INICIAL),
    PUNTO_FIJO(Area.ROOTS, Nivel.SIMPLE, TOL_RAIZ + ParametroId.PUNTO_INICIAL),
    BRENT(Area.ROOTS, Nivel.SIMPLE, TOL_RAIZ + ParametroId.INTERVALO),
    TOMS748(Area.ROOTS, Nivel.AVANZADO, TOL_RAIZ + ParametroId.INTERVALO),
    HALLEY(Area.ROOTS, Nivel.INTERMEDIO, TOL_RAIZ + setOf(ParametroId.PUNTO_INICIAL, ParametroId.DERIVADA, ParametroId.SEGUNDA_DERIVADA)),
    NEWTON_MODIFICADO(
        Area.ROOTS, Nivel.INTERMEDIO,
        TOL_RAIZ + setOf(ParametroId.PUNTO_INICIAL, ParametroId.DERIVADA, ParametroId.SEGUNDA_DERIVADA, ParametroId.MULTIPLICIDAD),
    ),
    RAICES_AUTOMATICO(Area.ROOTS, Nivel.SIMPLE, TOL_RAIZ + setOf(ParametroId.INTERVALO, ParametroId.PUNTO_INICIAL)),

    // ---------- todas las raíces y laboratorio (fase 3B) ----------
    /** Todas las raíces en [a, b]: malla, cambios de signo, refinado, raíces tangenciales y discontinuidades. */
    TODAS_LAS_RAICES(Area.ROOTS, Nivel.SIMPLE, TOL_RAIZ + ParametroId.INTERVALO),

    /** Comparación de varios métodos de raíces sobre la misma ecuación. */
    COMPARACION_RAICES(Area.ROOTS, Nivel.INTERMEDIO, TOL_RAIZ + setOf(ParametroId.INTERVALO, ParametroId.PUNTO_INICIAL)),

    /** Laboratorio: a qué raíz converge un método según el punto inicial. */
    REGIONES_ATRACCION(Area.ROOTS, Nivel.AVANZADO, TOL_RAIZ + setOf(ParametroId.INTERVALO, ParametroId.PUNTO_INICIAL)),

    /** Laboratorio: cómo se mueve la raíz al variar un parámetro de f. */
    SENSIBILIDAD_RAIZ(Area.ROOTS, Nivel.AVANZADO, TOL_RAIZ + ParametroId.PUNTO_INICIAL),

    // ---------- derivación numérica (fase 4A) ----------
    /** Diferencias finitas (progresivas, regresivas o centradas, orden 1 a 4) con paso manual o automático. */
    DERIV_DIFERENCIAS(Area.DERIV, Nivel.SIMPLE, DERIV_BASE + setOf(ParametroId.ORDEN_DERIVADA, ParametroId.ESQUEMA_DIFERENCIAS, ParametroId.ORDEN_PRECISION, ParametroId.PASO_H)),

    /** Extrapolación de Richardson sobre diferencias centradas. */
    DERIV_RICHARDSON(Area.DERIV, Nivel.INTERMEDIO, DERIV_BASE + setOf(ParametroId.ORDEN_DERIVADA, ParametroId.PASO_H, ParametroId.NIVELES_RICHARDSON)),

    /** Paso complejo f′(x) ≈ Im f(x + ih)/h (solo expresiones analíticas). */
    DERIV_PASO_COMPLEJO(Area.DERIV, Nivel.AVANZADO, DERIV_BASE),

    /** Barrido de h: aproximación, discrepancia y redondeo para cada paso. */
    DERIV_BARRIDO_H(Area.DERIV, Nivel.AVANZADO, DERIV_BASE + setOf(ParametroId.ORDEN_DERIVADA, ParametroId.ESQUEMA_DIFERENCIAS, ParametroId.ORDEN_PRECISION)),

    /** Detección de esquinas, saltos y derivadas infinitas. */
    DERIV_ESQUINAS(Area.DERIV, Nivel.INTERMEDIO, DERIV_BASE),

    /** Derivada de datos tabulados (CSV) por ajuste polinómico local. */
    DERIV_DATOS(Area.DERIV, Nivel.SIMPLE, setOf(ParametroId.ORDEN_DERIVADA, ParametroId.AJUSTE_LOCAL)),

    /** Jacobiano de F: ℝⁿ → ℝᵐ. */
    DERIV_JACOBIANO(Area.DERIV, Nivel.INTERMEDIO, setOf(ParametroId.PUNTO_EVALUACION, ParametroId.PASO_H)),

    /** Hessiana de f: ℝⁿ → ℝ. */
    DERIV_HESSIANA(Area.DERIV, Nivel.INTERMEDIO, setOf(ParametroId.PUNTO_EVALUACION, ParametroId.PASO_H)),

    // ---------- integración 1D (fase 4B) ----------
    INTEG_RECT_IZQUIERDO(Area.QUAD, Nivel.SIMPLE, INTEG_REGLA),
    INTEG_RECT_DERECHO(Area.QUAD, Nivel.SIMPLE, INTEG_REGLA),
    INTEG_PUNTO_MEDIO(Area.QUAD, Nivel.SIMPLE, INTEG_REGLA),
    INTEG_TRAPECIO(Area.QUAD, Nivel.SIMPLE, INTEG_REGLA),
    INTEG_SIMPSON_13(Area.QUAD, Nivel.SIMPLE, INTEG_REGLA),
    INTEG_SIMPSON_38(Area.QUAD, Nivel.SIMPLE, INTEG_REGLA),
    INTEG_GAUSS_LEGENDRE5(Area.QUAD, Nivel.SIMPLE, INTEG_REGLA),
    INTEG_SIMPSON_ADAPTATIVO(Area.QUAD, Nivel.SIMPLE, INTEG_ADAPTATIVO),
    INTEG_ROMBERG(Area.QUAD, Nivel.SIMPLE, setOf(ParametroId.INTERVALO, ParametroId.TOLERANCIA_ABSOLUTA, ParametroId.TOLERANCIA_RELATIVA, ParametroId.NIVELES_RICHARDSON, ParametroId.PUNTOS_ESPECIALES)),
    INTEG_GK_ADAPTATIVO(Area.QUAD, Nivel.SIMPLE, INTEG_ADAPTATIVO),
    INTEG_GK_GLOBAL(Area.QUAD, Nivel.AVANZADO, INTEG_ADAPTATIVO),

    // ---------- integración 1D: casos especiales (fase 4C) ----------
    /** Tanh-sinh (doble exponencial): singularidades integrables en los extremos. */
    INTEG_TANH_SINH(Area.QUAD, Nivel.AVANZADO, setOf(ParametroId.INTERVALO, ParametroId.TOLERANCIA_ABSOLUTA, ParametroId.TOLERANCIA_RELATIVA, ParametroId.NIVELES_RICHARDSON, ParametroId.PUNTOS_ESPECIALES)),

    /** Límites infinitos (−∞, +∞) por cambio de variable. */
    INTEG_INFINITOS(Area.QUAD, Nivel.SIMPLE, setOf(ParametroId.INTERVALO, ParametroId.TOLERANCIA_ABSOLUTA, ParametroId.TOLERANCIA_RELATIVA, ParametroId.MAX_SUBDIVISIONES)),

    /** Filon: f(x)·sin(ωx) y f(x)·cos(ωx) con ω grande. */
    INTEG_FILON(Area.QUAD, Nivel.AVANZADO, setOf(ParametroId.INTERVALO, ParametroId.FRECUENCIA, ParametroId.TIPO_OSCILACION, ParametroId.NUM_SUBINTERVALOS, ParametroId.TOLERANCIA_ABSOLUTA, ParametroId.TOLERANCIA_RELATIVA, ParametroId.NIVELES_RICHARDSON)),

    /** Valor principal de Cauchy de g(x)/(x − c). */
    INTEG_VALOR_PRINCIPAL(Area.QUAD, Nivel.AVANZADO, setOf(ParametroId.INTERVALO, ParametroId.PUNTO_SINGULAR, ParametroId.TOLERANCIA_ABSOLUTA, ParametroId.TOLERANCIA_RELATIVA, ParametroId.MAX_SUBDIVISIONES)),

    /** Función acumulada F(x) = ∫ₐˣ f: tabla, gráfica, CSV y función tabulada. */
    INTEG_ACUMULADA(Area.QUAD, Nivel.SIMPLE, setOf(ParametroId.INTERVALO, ParametroId.NUM_PUNTOS_SALIDA, ParametroId.TOLERANCIA_ABSOLUTA, ParametroId.TOLERANCIA_RELATIVA)),

    /** Cuadratura gaussiana con peso (Laguerre, Hermite o Jacobi) por Golub–Welsch (fase 28B). */
    INTEG_GAUSS_PESO(Area.QUAD, Nivel.AVANZADO, setOf(ParametroId.PESO_GAUSS, ParametroId.NUM_NODOS)),

    /** ∫ₐ^∞ f(x)·sin(ωx) o f(x)·cos(ωx): medias ondas entre ceros y extrapolación ε de Wynn (fase 28C). */
    INTEG_OSCILATORIA_INFINITA(Area.QUAD, Nivel.AVANZADO, setOf(ParametroId.INTERVALO, ParametroId.FRECUENCIA, ParametroId.TIPO_OSCILACION, ParametroId.TOLERANCIA_ABSOLUTA, ParametroId.TOLERANCIA_RELATIVA)),

    /** Monte Carlo (fase 19F): la media de f en N puntos pseudoaleatorios (con semilla) o de Halton, con su intervalo de confianza del 95 %. */
    INTEG_MONTE_CARLO(Area.QUAD, Nivel.SIMPLE, setOf(ParametroId.INTERVALO, ParametroId.NUM_MUESTRAS, ParametroId.TIPO_MUESTREO, ParametroId.SEMILLA)),

    // ---------- mínimo 1D y explorador de gráficos (fase 5B) ----------
    /** Sección áurea (Kiefer, 1953): mínimo de una función unimodal en [a, b] sin derivadas. */
    OPT_SECCION_AUREA(Area.OPT, Nivel.INTERMEDIO, TOL_RAIZ + ParametroId.INTERVALO),

    /** Brent (1973): sección áurea con interpolación parabólica; mínimo de una función unimodal en [a, b]. */
    OPT_BRENT_1D(Area.OPT, Nivel.INTERMEDIO, TOL_RAIZ + ParametroId.INTERVALO),

    /** Explorador: raíces de una curva en [a, b] (todas, verificadas). Área COMUN: no es un método del módulo Raíces (su menú es el de `Area.ROOTS`). */
    EXPLORADOR_RAICES(Area.COMUN, Nivel.SIMPLE, TOL_RAIZ + ParametroId.INTERVALO),

    /** Explorador: máximos y mínimos locales interiores de una curva en [a, b]. */
    EXPLORADOR_EXTREMOS(Area.OPT, Nivel.SIMPLE, TOL_RAIZ + ParametroId.INTERVALO),

    /** Explorador: puntos donde se cortan dos curvas en [a, b] (raíces de f − g). */
    EXPLORADOR_INTERSECCIONES(Area.COMUN, Nivel.SIMPLE, TOL_RAIZ + ParametroId.INTERVALO),

    // ---------- matrices: operaciones y descomposiciones (fase 6A) ----------
    MATRICES_SUMA(Area.LINALG, Nivel.SIMPLE, setOf(ParametroId.MATRIZ_B)),
    MATRICES_RESTA(Area.LINALG, Nivel.SIMPLE, setOf(ParametroId.MATRIZ_B)),
    MATRICES_PRODUCTO(Area.LINALG, Nivel.SIMPLE, setOf(ParametroId.MATRIZ_B)),
    MATRICES_TRANSPUESTA(Area.LINALG, Nivel.SIMPLE),
    MATRICES_POTENCIA(Area.LINALG, Nivel.SIMPLE, setOf(ParametroId.EXPONENTE_MATRIZ)),
    MATRICES_TRAZA(Area.LINALG, Nivel.SIMPLE),
    MATRICES_NORMA(Area.LINALG, Nivel.SIMPLE, setOf(ParametroId.TIPO_NORMA)),

    /** Determinante: exacto (Bareiss, BigInteger) si todos los elementos son enteros; si no, por LU con pivoteo parcial. */
    MATRICES_DET(Area.LINALG, Nivel.SIMPLE),

    /** Inversa por LU con pivoteo parcial. */
    MATRICES_INV(Area.LINALG, Nivel.SIMPLE),

    /** P·A = L·U con pivoteo parcial por filas (Golub y Van Loan, alg. 3.4.1). */
    MATRICES_LU(Area.LINALG, Nivel.SIMPLE),

    /** A = Q·R por reflexiones de Householder. */
    MATRICES_QR(Area.LINALG, Nivel.SIMPLE),

    /** A·P = Q·R con pivoteo de columnas (Businger y Golub, 1965): revela el rango. */
    MATRICES_QR_PIVOTEO(Area.LINALG, Nivel.INTERMEDIO),

    /** A = L·Lᵀ de una matriz simétrica definida positiva. */
    MATRICES_CHOLESKY(Area.LINALG, Nivel.SIMPLE),

    /** A = L·D·Lᵀ de una matriz simétrica (sin pivoteo). */
    MATRICES_LDLT(Area.LINALG, Nivel.INTERMEDIO),

    /** Algoritmo de Thomas para sistemas tridiagonales (O(n), memoria lineal). */
    MATRICES_THOMAS(Area.LINALG, Nivel.SIMPLE),

    // ---------- matrices: SVD, rango, pseudoinversa, condición, kron y expm (fase 6B) ----------
    /** SVD A = U·Σ·Vᵀ por Jacobi unilateral con QR con pivoteo previo (Drmač y Veselić, 2008). */
    MATRICES_SVD(Area.LINALG, Nivel.INTERMEDIO),

    /** Rango numérico por los valores singulares (σᵢ > máx(m, n)·ε·σ₁). */
    MATRICES_RANGO(Area.LINALG, Nivel.SIMPLE),

    /** Pseudoinversa de Moore-Penrose A⁺ = V·Σ⁺·Uᵀ. */
    MATRICES_PINV(Area.LINALG, Nivel.INTERMEDIO),

    /** Número de condición κ(A) en norma 1, 2, ∞ o de Frobenius. */
    MATRICES_COND(Area.LINALG, Nivel.SIMPLE, setOf(ParametroId.TIPO_NORMA)),

    /** Producto de Kronecker A ⊗ B. */
    MATRICES_KRON(Area.LINALG, Nivel.INTERMEDIO, setOf(ParametroId.MATRIZ_B)),

    /** Exponencial de una matriz por escalado y cuadrado con aproximantes de Padé (Higham, 2005). */
    MATRICES_EXPM(Area.LINALG, Nivel.INTERMEDIO),

    /** Raíz cuadrada principal A^(1/2) por Denman–Beavers con escalado (fase 28D). */
    MATRICES_SQRTM(Area.LINALG, Nivel.INTERMEDIO),

    /** Logaritmo principal log A por escalado inverso y cuadrado (fase 28D). */
    MATRICES_LOGM(Area.LINALG, Nivel.INTERMEDIO),

    // ---------- matrices: valores propios y Álgebra + (fase 6C) ----------
    /** Valores y vectores propios de una matriz SIMÉTRICA por el método de Jacobi cíclico (Rutishauser, 1966). */
    MATRICES_EIG_SIMETRICA(Area.LINALG, Nivel.SIMPLE),

    /** Valores propios de una matriz general por la forma de Schur real (Francis, 1961) y vectores propios por iteración inversa. */
    MATRICES_EIG_GENERAL(Area.LINALG, Nivel.INTERMEDIO),

    /** Autoproblema generalizado K x = λ M x (K simétrica, M SPD) denso: Cholesky de M, Jacobi de L⁻¹KL⁻ᵀ (fase 23A). */
    MATRICES_EIG_GENERALIZADA(Area.LINALG, Nivel.AVANZADO, setOf(ParametroId.MATRIZ_B)),

    /** Autoproblema generalizado tridiagonal: bisección con la sucesión de Sturm e iteración inversa (fase 23A). */
    MATRICES_EIG_TRIDIAGONAL(Area.LINALG, Nivel.AVANZADO),

    /** Forma de Schur real A = Q·T·Qᵀ (T casi triangular superior: bloques 1×1 y 2×2). */
    MATRICES_SCHUR(Area.LINALG, Nivel.INTERMEDIO),

    /** Los cuatro espacios fundamentales de A con bases ortonormales (por la SVD). */
    MATRICES_ESPACIOS(Area.LINALG, Nivel.AVANZADO),

    /** Proyección ortogonal de b sobre el espacio columna de A. */
    MATRICES_PROYECCION(Area.LINALG, Nivel.AVANZADO, setOf(ParametroId.VECTOR_B)),

    /** Mínimos cuadrados de norma mínima: x = A⁺·b. */
    MATRICES_MINIMA_NORMA(Area.LINALG, Nivel.AVANZADO, setOf(ParametroId.VECTOR_B)),

    /** Perturbación de A·x = b: cota teórica según κ(A) frente a la variación real. */
    MATRICES_PERTURBACION(Area.LINALG, Nivel.AVANZADO, setOf(ParametroId.VECTOR_B, ParametroId.PERTURBACION, ParametroId.SEMILLA)),

    /** Comparar LU, QR, QR con pivoteo, Cholesky y SVD sobre la misma matriz (residuo, ortogonalidad, tiempo). */
    MATRICES_COMPARAR(Area.LINALG, Nivel.AVANZADO),

    /** Mapa de calor de los valores de una matriz (con sus estadísticas). */
    MATRICES_MAPA_CALOR(Area.LINALG, Nivel.AVANZADO, setOf(ParametroId.VARIABLE_FUENTE)),

    /** Patrón de dispersión de una matriz (dónde están los elementos no nulos). */
    MATRICES_PATRON(Area.LINALG, Nivel.AVANZADO, setOf(ParametroId.VARIABLE_FUENTE)),

    // ---------- sistemas lineales A·x = b (fase 7A) ----------
    /** Gauss con pivoteo parcial (P·A = L·U) y sustituciones; error hacia atrás y número de condición. */
    SISTEMAS_LU(Area.LINALG, Nivel.SIMPLE, setOf(ParametroId.VECTOR_B)),

    /** QR con pivoteo de columnas: mínimos cuadrados de un sistema alto de rango completo (también cuadrado). */
    SISTEMAS_QR(Area.LINALG, Nivel.SIMPLE, setOf(ParametroId.VECTOR_B)),

    /** Jacobi: x⁽ᵏ⁺¹⁾ = D⁻¹(b − (L+U)x⁽ᵏ⁾). */
    SISTEMAS_JACOBI(Area.LINALG, Nivel.INTERMEDIO, ITER_SISTEMA),

    /** Gauss-Seidel: usa en cada paso las componentes ya actualizadas. */
    SISTEMAS_GAUSS_SEIDEL(Area.LINALG, Nivel.INTERMEDIO, ITER_SISTEMA),

    /** SOR: Gauss-Seidel con sobrerrelajación ω. */
    SISTEMAS_SOR(Area.LINALG, Nivel.INTERMEDIO, ITER_SISTEMA + ParametroId.OMEGA),

    /** Barrido de ω de SOR: iteraciones frente a ω y ω óptimo teórico de Young. */
    SISTEMAS_SOR_BARRIDO(Area.LINALG, Nivel.AVANZADO, ITER_SISTEMA),

    /** Gradiente conjugado de Hestenes y Stiefel (exige A simétrica definida positiva). */
    SISTEMAS_GRADIENTE_CONJUGADO(Area.LINALG, Nivel.INTERMEDIO, ITER_SISTEMA),

    /** Recomendador: qué método conviene según la forma, la simetría, la dominancia y el condicionamiento de A. */
    SISTEMAS_RECOMENDADOR(Area.LINALG, Nivel.SIMPLE),

    /** Comparación de LU, QR, Jacobi, Gauss-Seidel, SOR y gradiente conjugado sobre el mismo sistema. */
    SISTEMAS_COMPARAR(Area.LINALG, Nivel.INTERMEDIO, ITER_SISTEMA + ParametroId.OMEGA),

    /** Diagnóstico de una solución x dada: residuo, error hacia atrás, cota y error relativo. */
    SISTEMAS_DIAGNOSTICO(Area.LINALG, Nivel.SIMPLE, setOf(ParametroId.VECTOR_B, ParametroId.VECTOR_X)),

    /** Modelo input-output de Leontief (I − A)·x = d con la condición de productividad (fase 28F). */
    SISTEMAS_LEONTIEF(Area.LINALG, Nivel.SIMPLE, setOf(ParametroId.VECTOR_B)),

    // ---------- sistemas dispersos (fase 7B) ----------
    /** Gradiente conjugado precondicionado (A simétrica definida positiva, precondicionador SPD: Jacobi o IC(0)). */
    SPARSE_PCG(Area.SPARSE, Nivel.AVANZADO, DISPERSO),

    /** MINRES de Paige y Saunders: A simétrica, también indefinida. */
    SPARSE_MINRES(Area.SPARSE, Nivel.AVANZADO, DISPERSO),

    /** GMRES(m) con reinicio y precondicionamiento por la derecha: A cualquiera. */
    SPARSE_GMRES(Area.SPARSE, Nivel.AVANZADO, DISPERSO + ParametroId.REINICIO_GMRES),

    /** BiCGSTAB de van der Vorst con precondicionamiento por la derecha: A cualquiera. */
    SPARSE_BICGSTAB(Area.SPARSE, Nivel.AVANZADO, DISPERSO),

    /** Comparación de PCG, MINRES, GMRES y BiCGSTAB con el precondicionador elegido. */
    SPARSE_COMPARAR(Area.SPARSE, Nivel.AVANZADO, DISPERSO + ParametroId.REINICIO_GMRES),

    /** Comparación de los cuatro precondicionadores con el método elegido. */
    SPARSE_COMPARAR_PREC(Area.SPARSE, Nivel.AVANZADO, DISPERSO + ParametroId.REINICIO_GMRES),

    /** Valores propios de K x = λ M x dispersas por Lanczos con desplazamiento-inversión y recuento de Sturm (fase 23A). */
    SPARSE_EIGS(Area.SPARSE, Nivel.AVANZADO),

    // ---------- sistemas no lineales F(x) = 0 (fase 7C) ----------
    /** Newton con jacobiano central numérico y amortiguación (búsqueda lineal por retroceso sobre ‖F‖₂). */
    NOLINEAL_NEWTON(Area.NONLINEAR, Nivel.SIMPLE, NO_LINEAL),

    /** Broyden amortiguado: actualiza el jacobiano con una modificación de rango 1 en vez de recalcularlo. */
    NOLINEAL_BROYDEN(Area.NONLINEAR, Nivel.INTERMEDIO, NO_LINEAL),

    /** Levenberg-Marquardt (Nielsen, 1999): también para más ecuaciones que incógnitas. */
    NOLINEAL_LM(Area.NONLINEAR, Nivel.INTERMEDIO, NO_LINEAL),

    /** Dogleg de Powell (región de confianza). */
    NOLINEAL_DOGLEG(Area.NONLINEAR, Nivel.INTERMEDIO, NO_LINEAL),

    /** Comparación de Newton, Broyden, Levenberg-Marquardt y dogleg desde el mismo punto inicial. */
    NOLINEAL_COMPARAR(Area.NONLINEAR, Nivel.INTERMEDIO, NO_LINEAL),

    /** Continuación en un parámetro: sigue la solución de F(x, λ) = 0 desde λ₀ hasta λ₁. */
    NOLINEAL_CONTINUACION(
        Area.NONLINEAR, Nivel.AVANZADO,
        NO_LINEAL + setOf(ParametroId.PARAMETRO_CONTINUACION, ParametroId.INTERVALO, ParametroId.NUM_SUBINTERVALOS),
    ),

    // ---------- optimización sin restricciones en n variables (fase 8A) ----------
    /** Descenso por el gradiente con paso de Barzilai-Borwein y búsqueda lineal no monótona (Raydan, 1997). */
    OPT_GRADIENTE(Area.OPT, Nivel.INTERMEDIO, OPT_ND),

    /** Newton con hessiana por diferencias finitas, modificada si no es definida positiva, y búsqueda lineal de Armijo. */
    OPT_NEWTON(Area.OPT, Nivel.INTERMEDIO, OPT_ND),

    /** BFGS (cuasi-Newton) con búsqueda lineal de Wolfe fuerte. */
    OPT_BFGS(Area.OPT, Nivel.INTERMEDIO, OPT_ND),

    /** Nelder-Mead (símplice): sin derivadas. */
    OPT_NELDER_MEAD(Area.OPT, Nivel.INTERMEDIO, OPT_ND),

    /** Búsqueda por coordenadas (una variable cada vez) con aceleración a lo largo del desplazamiento del ciclo: sin derivadas. */
    OPT_COORDENADAS(Area.OPT, Nivel.INTERMEDIO, OPT_ND),

    /** Comparación de los cinco métodos desde el mismo punto inicial. */
    OPT_COMPARAR(Area.OPT, Nivel.INTERMEDIO, OPT_ND),

    // ---------- optimización con restricciones (fase 8B) ----------
    /** Penalización cuadrática con μ creciente (igualdades, desigualdades y cotas). */
    OPT_PENALIZACION(Area.OPT, Nivel.INTERMEDIO, OPT_RESTRINGIDO),

    /** Lagrangiano aumentado de Powell-Hestenes-Rockafellar (igualdades, desigualdades y cotas). */
    OPT_LAGRANGIANO(Area.OPT, Nivel.INTERMEDIO, OPT_RESTRINGIDO),

    /** L-BFGS con cotas (variante proyectada): solo cotas l ≤ x ≤ u. */
    OPT_LBFGSB(Area.OPT, Nivel.AVANZADO, OPT_ND + ParametroId.COTAS),

    /** SQP con BFGS amortiguado, función de mérito ℓ₁ y corrección de segundo orden. */
    OPT_SQP(Area.OPT, Nivel.AVANZADO, OPT_RESTRINGIDO),

    /** Región de confianza (norma ∞) con hessiana numérica: solo cotas. */
    OPT_REGION_CONFIANZA(Area.OPT, Nivel.INTERMEDIO, OPT_ND + ParametroId.COTAS),

    /** Comparación de los cinco métodos con restricciones desde el mismo punto inicial. */
    OPT_COMPARAR_RESTRINGIDO(Area.OPT, Nivel.INTERMEDIO, OPT_RESTRINGIDO),

    // ---------- multinicio, Pareto y análisis (fase 8C) ----------
    /** Multinicio: BFGS desde muchos puntos de una caja (hipercubo latino con semilla) y agrupación de los mínimos distintos. */
    OPT_MULTINICIO(
        Area.OPT, Nivel.INTERMEDIO,
        setOf(ParametroId.FUNCION_OBJETIVO, ParametroId.VARIABLES_SISTEMA, ParametroId.COTAS, ParametroId.NUM_ARRANQUES, ParametroId.SEMILLA, ParametroId.TOLERANCIA_RELATIVA, ParametroId.MAX_ITERACIONES),
    ),

    /** Frente de Pareto de dos objetivos por suma ponderada (de los objetivos normalizados). */
    OPT_PARETO_PONDERADA(Area.OPT, Nivel.AVANZADO, OPT_ND + setOf(ParametroId.SEGUNDA_FUNCION, ParametroId.NUM_PUNTOS_SALIDA)),

    /** Frente de Pareto de dos objetivos por ε-restricción (min f₁ con f₂ ≤ ε, por SQP). */
    OPT_PARETO_EPSILON(Area.OPT, Nivel.AVANZADO, OPT_ND + setOf(ParametroId.SEGUNDA_FUNCION, ParametroId.NUM_PUNTOS_SALIDA)),

    /** Clasificar un punto estacionario por la hessiana (la del Lagrangiano reducida al espacio tangente si hay restricciones). */
    OPT_CLASIFICAR(Area.OPT, Nivel.INTERMEDIO, setOf(ParametroId.FUNCION_OBJETIVO, ParametroId.VARIABLES_SISTEMA, ParametroId.PUNTO_EVALUACION, ParametroId.RESTRICCIONES, ParametroId.COTAS)),

    /** Sensibilidad paramétrica: cómo se mueven x*(p) y f*(p) al variar un parámetro p de f. */
    OPT_SENSIBILIDAD(Area.OPT, Nivel.INTERMEDIO, OPT_ND + setOf(ParametroId.PARAMETRO_CONTINUACION, ParametroId.INTERVALO, ParametroId.NUM_PUNTOS_SALIDA)),

    /** Programación lineal: símplex de dos fases con la regla de Bland, con precios sombra, costes reducidos y rangos de sensibilidad (fase 19J). */
    OPT_PROGRAMACION_LINEAL(Area.OPT, Nivel.INTERMEDIO, setOf(ParametroId.FUNCION_OBJETIVO, ParametroId.VARIABLES_SISTEMA, ParametroId.RESTRICCIONES)),

    /** Programación entera o mixta: ramificación y poda sobre el símplex, con límite de nodos (fase 19J). */
    OPT_PROGRAMACION_ENTERA(Area.OPT, Nivel.INTERMEDIO, setOf(ParametroId.FUNCION_OBJETIVO, ParametroId.VARIABLES_SISTEMA, ParametroId.RESTRICCIONES, ParametroId.MAX_ITERACIONES)),

    // ---------- interpolación (fase 9A) ----------
    /** Polinomio interpolador en la forma de Newton (diferencias divididas). */
    INTERP_NEWTON(Area.INTERP, Nivel.SIMPLE, setOf(ParametroId.PUNTOS_DATOS, ParametroId.PUNTO_EVALUACION)),

    /** Polinomio interpolador de Lagrange evaluado con la fórmula baricéntrica. */
    INTERP_LAGRANGE(Area.INTERP, Nivel.SIMPLE, setOf(ParametroId.PUNTOS_DATOS, ParametroId.PUNTO_EVALUACION)),

    /** Polinomio de Hermite: interpola los valores y las derivadas primeras en los nodos. */
    INTERP_HERMITE(Area.INTERP, Nivel.SIMPLE, setOf(ParametroId.PUNTOS_DATOS, ParametroId.DERIVADAS_DATOS, ParametroId.PUNTO_EVALUACION)),

    /** Spline cúbico natural (S″ = 0 en los extremos), con el polinomio de cada tramo. */
    INTERP_SPLINE(Area.INTERP, Nivel.SIMPLE, setOf(ParametroId.PUNTOS_DATOS, ParametroId.PUNTO_EVALUACION)),

    // ---------- ajuste de datos (fase 9B) ----------
    /** Regresión polinómica por mínimos cuadrados (ponderados) con QR, errores estándar e IC 90/95/99 %. */
    AJUSTE_POLINOMICO(Area.INTERP, Nivel.SIMPLE, setOf(ParametroId.PUNTOS_DATOS, ParametroId.PESOS_DATOS, ParametroId.GRADO_POLINOMIO, ParametroId.PUNTO_EVALUACION)),

    /** Regresión polinómica robusta (Huber o Soft-L1) por mínimos cuadrados iterativamente reponderados. */
    AJUSTE_ROBUSTO(
        Area.INTERP, Nivel.INTERMEDIO,
        setOf(ParametroId.PUNTOS_DATOS, ParametroId.PESOS_DATOS, ParametroId.GRADO_POLINOMIO, ParametroId.PERDIDA_ROBUSTA, ParametroId.PUNTO_EVALUACION, ParametroId.TOLERANCIA_RELATIVA, ParametroId.MAX_ITERACIONES),
    ),

    /** Ajuste no lineal de un modelo y = f(x; p) por Levenberg-Marquardt, con errores estándar asintóticos. */
    AJUSTE_NO_LINEAL(
        Area.INTERP, Nivel.INTERMEDIO,
        setOf(ParametroId.PUNTOS_DATOS, ParametroId.PESOS_DATOS, ParametroId.MODELO_AJUSTE, ParametroId.PARAMETROS_MODELO, ParametroId.PUNTO_EVALUACION, ParametroId.TOLERANCIA_RELATIVA, ParametroId.MAX_ITERACIONES),
    ),

    // ---------- suavizado de datos con ruido (fase 19K) ----------
    /** Media móvil centrada de una ventana impar (en los bordes la ventana se acorta de forma simétrica). */
    SUAVIZADO_MEDIA_MOVIL(Area.INTERP, Nivel.INTERMEDIO, setOf(ParametroId.PUNTOS_DATOS, ParametroId.VENTANA_SUAVIZADO)),

    /** Savitzky–Golay: ajuste polinómico local por mínimos cuadrados en cada ventana, con la derivada suavizada. */
    SUAVIZADO_SAVITZKY_GOLAY(Area.INTERP, Nivel.INTERMEDIO, setOf(ParametroId.PUNTOS_DATOS, ParametroId.VENTANA_SUAVIZADO, ParametroId.GRADO_POLINOMIO)),

    /** Spline cúbico de suavizado de Reinsch con λ por validación cruzada generalizada (GCV) o a mano. */
    SUAVIZADO_SPLINE(Area.INTERP, Nivel.INTERMEDIO, setOf(ParametroId.PUNTOS_DATOS, ParametroId.PARAMETRO_SUAVIZADO)),

    // ---------- EDO de valor inicial: explícitos y multipaso (fase 10A) ----------
    /** Euler explícito (orden 1). */
    EDO_EULER(Area.ODE, Nivel.INTERMEDIO, EDO_FIJO),

    /** Ralston: Runge-Kutta de orden 2 con α = 2/3 (el de menor error de truncamiento). */
    EDO_RALSTON(Area.ODE, Nivel.INTERMEDIO, EDO_FIJO),

    /** Heun: trapecio explícito, Runge-Kutta de orden 2. */
    EDO_HEUN(Area.ODE, Nivel.INTERMEDIO, EDO_FIJO),

    /** Punto medio explícito, Runge-Kutta de orden 2. */
    EDO_PUNTO_MEDIO(Area.ODE, Nivel.INTERMEDIO, EDO_FIJO),

    /** Runge-Kutta clásico de orden 4. */
    EDO_RK4(Area.ODE, Nivel.INTERMEDIO, EDO_FIJO),

    /** Dormand-Prince 5(4) adaptativo con salida densa. */
    EDO_RK45(Area.ODE, Nivel.INTERMEDIO, EDO_ADAPTATIVO),

    /** Adams-Bashforth de 2 pasos (orden 2). */
    EDO_AB2(Area.ODE, Nivel.INTERMEDIO, EDO_FIJO),

    /** Adams-Bashforth de 4 pasos (orden 4). */
    EDO_AB4(Area.ODE, Nivel.INTERMEDIO, EDO_FIJO),

    /** Predictor-corrector PECE: AB2 y Adams-Moulton de orden 2 (trapecio). */
    EDO_AB2_AM2(Area.ODE, Nivel.INTERMEDIO, EDO_FIJO),

    /** Predictor-corrector PECE: AB4 y Adams-Moulton de orden 4 (3 pasos). */
    EDO_AB4_AM4(Area.ODE, Nivel.INTERMEDIO, EDO_FIJO),

    // ---------- EDO: implícitos, eventos, rigidez (fase 10B) ----------
    /** Euler implícito (orden 1, L-estable), con Newton interno. */
    EDO_EULER_IMPLICITO(Area.ODE, Nivel.INTERMEDIO, EDO_FIJO),

    /** Trapecio implícito (orden 2, A-estable), con Newton interno. */
    EDO_TRAPECIO_IMPLICITO(Area.ODE, Nivel.INTERMEDIO, EDO_FIJO),

    /** BDF2 (orden 2, L-estable), con Newton interno. */
    EDO_BDF2(Area.ODE, Nivel.INTERMEDIO, EDO_FIJO),

    /** Störmer–Verlet (velocidad-Verlet, salto de rana) para q″ = a(t, q): simpléctico y reversible, orden 2 (fase 23D). */
    EDO_VERLET(Area.ODE, Nivel.INTERMEDIO, EDO_FIJO),

    /** Yoshida de orden 4: composición triple de Verlet, simpléctica y reversible (fase 23D). */
    EDO_YOSHIDA4(Area.ODE, Nivel.INTERMEDIO, EDO_FIJO),

    /** Punto medio implícito: simpléctico para cualquier sistema hamiltoniano, conserva los invariantes cuadráticos; orden 2 (fase 23D). */
    EDO_PUNTO_MEDIO_IMPLICITO(Area.ODE, Nivel.INTERMEDIO, EDO_FIJO),

    /** Trapecio implícito de paso variable con estimación embebida. */
    EDO_TRAPECIO_ADAPTATIVO(Area.ODE, Nivel.INTERMEDIO, EDO_ADAPTATIVO),

    /** BDF2 de paso variable con estimación embebida. */
    EDO_BDF2_ADAPTATIVO(Area.ODE, Nivel.INTERMEDIO, EDO_ADAPTATIVO),

    /** Refinamiento de malla: un método de paso fijo con h, h/2, h/4… y su orden observado. */
    EDO_REFINAMIENTO(Area.ODE, Nivel.INTERMEDIO, EDO_BASE + setOf(ParametroId.PASO_H, ParametroId.ESQUEMAS_EDO, ParametroId.NIVELES_REFINAMIENTO)),

    /** Comparativa de 2 a 4 esquemas sobre el mismo problema. */
    EDO_COMPARATIVA(Area.ODE, Nivel.INTERMEDIO, EDO_BASE + setOf(ParametroId.PASO_H, ParametroId.TOLERANCIA_RELATIVA, ParametroId.ESQUEMAS_EDO)),

    /**
     * Campo de direcciones: pendientes e isoclinas de y′ = f(t, y), o el plano de fases de un sistema autónomo de 2 ecuaciones con sus nulclinas,
     * sus equilibrios clasificados y las trayectorias por un punto (fase 19I).
     */
    EDO_CAMPO_DIRECCIONES(Area.ODE, Nivel.INTERMEDIO, setOf(ParametroId.ECUACIONES_EDO)),

    // ---------- problemas de contorno (fase 11) ----------
    /** Disparo: el parámetro libre en a se ajusta con la secante sobre un PVI integrado con Dormand-Prince. */
    BVP_DISPARO(
        Area.BVP, Nivel.INTERMEDIO,
        setOf(ParametroId.ECUACION_SEGUNDO_ORDEN, ParametroId.CONDICIONES_CONTORNO, ParametroId.INTERVALO, ParametroId.NUM_SUBINTERVALOS, ParametroId.TOLERANCIA_RELATIVA, ParametroId.ESTIMACION_PARAMETRO, ParametroId.PUNTO_EVALUACION),
    ),

    /** Diferencias finitas de orden 2 con puntos fantasma y algoritmo de Thomas (ecuación lineal). */
    BVP_DIFERENCIAS(
        Area.BVP, Nivel.INTERMEDIO,
        setOf(ParametroId.COEFICIENTES_LINEALES, ParametroId.CONDICIONES_CONTORNO, ParametroId.INTERVALO, ParametroId.NUM_SUBINTERVALOS, ParametroId.PUNTO_EVALUACION),
    ),

    /** Autovalores de Sturm–Liouville −(p y′)′ + q y = λ w y por diferencias conservativas y bisección de Sturm (fase 23B). */
    SL_DIFERENCIAS(Area.BVP, Nivel.AVANZADO),

    // ---------- física (fase 23) ----------
    /** Estados ligados de la ecuación de Schrödinger estacionaria 1D, construida sobre Sturm–Liouville (fase 23C). */
    SCHRODINGER_1D(Area.PHYSICS, Nivel.AVANZADO),

    /** Modos normales K φ = ω² M φ de un sistema de osciladores acoplados (fase 23E). */
    FIS_MODOS_NORMALES(Area.PHYSICS, Nivel.INTERMEDIO),

    /** Respuesta temporal de M q″ + C q′ + K q = F(t): Verlet sin amortiguamiento, RK45 con él (fase 23E). */
    FIS_RESPUESTA_OSCILADORES(Area.PHYSICS, Nivel.INTERMEDIO),

    /** Curva de resonancia: amplitud estacionaria de (K − ω²M + iωC) Q = F₀ (fase 23E). */
    FIS_RESPUESTA_FRECUENCIA(Area.PHYSICS, Nivel.INTERMEDIO),

    /** Gravitación de N cuerpos con Verlet, Yoshida o RK45, colisiones y ápsides, energía y momento angular (fase 23F). */
    FIS_N_CUERPOS(Area.PHYSICS, Nivel.INTERMEDIO),

    // ---------- circuitos (fase 24A) ----------
    /** Punto de operación en continua de un circuito lineal por análisis nodal modificado (L en cortocircuito, C abierto). */
    CIRC_CONTINUA(Area.PHYSICS, Nivel.INTERMEDIO),

    /** Régimen senoidal permanente por fasores complejos (análisis nodal modificado), impedancia y potencias (fase 24A). */
    CIRC_ALTERNA(Area.PHYSICS, Nivel.INTERMEDIO),

    /** Diagrama de Bode de una salida respecto a una fuente: barrido logarítmico, resonancia, banda a −3 dB y Q (fase 24A). */
    CIRC_BODE(Area.PHYSICS, Nivel.INTERMEDIO),

    /** Transitorio con los modelos compañeros del trapecio, punto inicial consistente y balance de energía (fase 24A). */
    CIRC_TRANSITORIO(Area.PHYSICS, Nivel.INTERMEDIO),

    // ---------- calor físico (fase 24B) ----------
    /** Conducción del calor en una barra con k, ρ y c, convección y radiación (Newton por paso) y balance de energía (fase 24B). */
    FIS_CALOR_CONDUCCION(Area.PHYSICS, Nivel.INTERMEDIO),

    // ---------- mecánica (fase 26D) ----------
    /** Péndulo simple de amplitud cualquiera: período exacto con la integral elíptica K, contrastado con la EDO (fase 26D). */
    FIS_PENDULO(Area.PHYSICS, Nivel.INTERMEDIO),

    /** Doble péndulo por las ecuaciones de Hamilton con Gauss–Legendre de 2 etapas (simpléctico), energía y separación de trayectorias (fase 26D). */
    FIS_DOBLE_PENDULO(Area.PHYSICS, Nivel.INTERMEDIO),

    /** Proyectil sin rozamiento, con rozamiento lineal (cerrado, W de Lambert) o cuadrático (EDO), y ángulo de alcance máximo por Brent (fase 26D). */
    FIS_PROYECTIL(Area.PHYSICS, Nivel.INTERMEDIO),

    // ---------- electrostática y magnetostática (fase 26E) ----------
    /** Cargas puntuales e hilos con carga en el plano: potencial, equipotenciales, líneas de E, E en un punto y ley de Gauss (fase 26E). */
    FIS_ELECTROSTATICA(Area.PHYSICS, Nivel.INTERMEDIO),

    /** Hilos con corriente (Biot–Savart): B, sus líneas (curvas de nivel de A_z), B en un punto y ley de Ampère (fase 26E). */
    FIS_MAGNETOSTATICA(Area.PHYSICS, Nivel.INTERMEDIO),

    /** Conductores a potencial fijo: Laplace por SOR, cargas por la ley de Gauss discreta y capacidad por unidad de longitud (fase 26E). */
    FIS_CONDUCTORES(Area.PHYSICS, Nivel.INTERMEDIO),

    /** Schrödinger dependiente del tiempo 1D por Crank–Nicolson (unitario): paquetes, efecto túnel, ⟨x⟩, ⟨p⟩ y transmisión (fase 26J). */
    FIS_SCHRODINGER_TIEMPO(Area.PHYSICS, Nivel.AVANZADO),

    // ---------- fluidos en tuberías (fase 26N) ----------
    /** Una tubería: Reynolds, factor de fricción (laminar, Colebrook por TOMS 748, Haaland), pérdida de carga y diagrama de Moody (fase 26N). */
    FIS_TUBERIA(Area.PHYSICS, Nivel.INTERMEDIO),

    /** Red de tuberías por nudos: alturas y caudales por Newton y por el método de Cross, con continuidad y mallas comprobadas (fase 26N). */
    FIS_RED_TUBERIAS(Area.PHYSICS, Nivel.INTERMEDIO),

    // ---------- óptica (fase 26K) ----------
    /** Óptica paraxial por matrices ABCD: lentes delgadas y gruesas, dioptrios, espejos y espacios; focal, planos principales, imagen y aumento (fase 26K). */
    FIS_OPTICA_PARAXIAL(Area.PHYSICS, Nivel.INTERMEDIO),

    /** Refracción exacta por la ley de Snell en una pila de medios, con reflexión total y las reflectancias de Fresnel (fase 26K). */
    FIS_OPTICA_SNELL(Area.PHYSICS, Nivel.INTERMEDIO),

    /** Difracción de Fraunhofer: rendija, doble rendija y red cerradas, y una abertura escrita por FFT (fase 26K). */
    FIS_FRAUNHOFER(Area.PHYSICS, Nivel.INTERMEDIO),

    /** Difracción de Fresnel por un borde recto con las integrales de Fresnel (fase 26K). */
    FIS_FRESNEL_BORDE(Area.PHYSICS, Nivel.INTERMEDIO),

    // ---------- termodinámica (fase 26L) ----------
    /** Gas ideal, Van der Waals y Redlich–Kwong: isotermas, volúmenes de la cúbica, punto crítico y coexistencia por la regla de Maxwell (fase 26L). */
    FIS_TERMO_GAS(Area.PHYSICS, Nivel.INTERMEDIO),

    /** Ciclos de un gas ideal (Carnot, Otto, Diesel, Brayton o escritos por procesos): estados, trabajo, calor y rendimiento (fase 26L). */
    FIS_TERMO_CICLO(Area.PHYSICS, Nivel.INTERMEDIO),

    // ---------- física estadística por Monte Carlo (fase 26M) ----------
    /** Modelo de Ising 2D a una temperatura por Metropolis o Wolff: animación de los espines, m(t) y e(t) (fase 26M). */
    FIS_ISING(Area.PHYSICS, Nivel.AVANZADO),

    /** Barrido en temperatura del modelo de Ising: M, E, calor específico y susceptibilidad con errores por bloques, frente a Onsager (fase 26M). */
    FIS_ISING_BARRIDO(Area.PHYSICS, Nivel.AVANZADO),

    /** Caminatas aleatorias en 1D, 2D y 3D: ⟨r²⟩ frente a n con su IC (fase 26M). */
    FIS_CAMINATA(Area.PHYSICS, Nivel.AVANZADO),

    /** Percolación de sitios con Hoshen–Kopelman: racimos, probabilidad de atravesar y umbral por bisección sobre réplicas (fase 26M). */
    FIS_PERCOLACION(Area.PHYSICS, Nivel.AVANZADO),

    // ---------- valoración de opciones (fase 26P) ----------
    /** Opciones europeas y americanas: Black–Scholes y griegas, árbol de Cox–Ross–Rubinstein, Monte Carlo antitético y volatilidad implícita (fase 26P). */
    FIN_OPCIONES(Area.COMUN, Nivel.AVANZADO),

    // ---------- biología (fase 24) ----------
    /** Simulación de los modelos exponencial, logístico, de Gompertz y de Richards, con su EDO de contraste (fase 24C). */
    BIO_CRECIMIENTO_SIMULACION(Area.BIO, Nivel.INTERMEDIO),

    /** Ajuste de los modelos de crecimiento por Levenberg–Marquardt con parámetros positivos y selección por AIC/AICc/BIC (fase 24C). */
    BIO_CRECIMIENTO_AJUSTE(Area.BIO, Nivel.INTERMEDIO),

    /** Dos especies (Lotka–Volterra, Holling II, competencia, mutualismo): series, periodo, invariante y plano de fases (fase 24E). */
    BIO_ECOLOGIA(Area.BIO, Nivel.INTERMEDIO),

    /** Barrido de un parámetro de un modelo ecológico: población final, máximo o periodo con su sensibilidad (fase 24E). */
    BIO_ECOLOGIA_BARRIDO(Area.BIO, Nivel.INTERMEDIO),

    /** SIR, SIS, SIRS, SEIR, SIRD o reacciones escritas: curvas, incidencia, pico, tamaño final, R₀ y Rₜ (fase 24F). */
    BIO_EPIDEMIA(Area.BIO, Nivel.INTERMEDIO),

    /** Barrido de un parámetro epidemiológico: pico, instante del pico o tamaño final, con su sensibilidad (fase 24F). */
    BIO_EPIDEMIA_BARRIDO(Area.BIO, Nivel.INTERMEDIO),

    /** Matriz de Leslie (o de proyección no negativa): λ₁, estructura estable, valor reproductivo, sensibilidades, elasticidades y proyección (fase 26B). */
    BIO_LESLIE(Area.BIO, Nivel.INTERMEDIO),

    // ---------- farmacocinética (fase 26A) ----------
    /** Farmacocinética de 1 y 2 compartimentos (bolo, infusión y oral, dosis múltiples): C(t), Cmax, Tmax, t½, AUC y estado estacionario (fase 26A). */
    BIO_FARMACO_SIMULACION(Area.BIO, Nivel.INTERMEDIO),

    /** Ajuste de ka, k y V (o de los dos compartimentos) a datos C(t) por Levenberg–Marquardt con IC (fase 26A). */
    BIO_FARMACO_AJUSTE(Area.BIO, Nivel.INTERMEDIO),

    // ---------- cinética enzimática (fase 26C) ----------
    /** Michaelis–Menten, inhibición competitiva, no competitiva y acompetitiva, y Hill: ajuste directo con IC, frente a Lineweaver–Burk y Eadie–Hofstee (fase 26C). */
    BIO_ENZIMA(Area.BIO, Nivel.SIMPLE),

    /** Curva dosis-respuesta logística de 4 parámetros: EC50 o IC50, pendiente de Hill, mínimo y máximo con IC (fase 26C). */
    BIO_DOSIS_RESPUESTA(Area.BIO, Nivel.SIMPLE),

    // ---------- equilibrio ácido-base (fase 26F) ----------
    /** pH de una disolución de ácidos, bases y sales (fuertes, débiles y polipróticos) por el balance de carga, con la especiación (fase 26F). */
    QUIM_PH(Area.COMUN, Nivel.INTERMEDIO),

    /** Curva de valoración ácido-base con la dilución y las equivalencias por el máximo de dpH/dV (fase 26F). */
    QUIM_VALORACION(Area.COMUN, Nivel.INTERMEDIO),

    // ---------- genética de poblaciones (fase 26G) ----------
    /** Contraste de Hardy–Weinberg de unos recuentos genotípicos: χ² y prueba exacta (fase 26G). */
    BIO_HARDY_WEINBERG(Area.BIO, Nivel.INTERMEDIO),

    /** Recursión determinista de la frecuencia alélica con selección y mutación, y sus equilibrios (fase 26G). */
    BIO_SELECCION(Area.BIO, Nivel.INTERMEDIO),

    /** Deriva de Wright–Fisher por muestreo binomial: trayectorias, probabilidad y tiempo de fijación por Monte Carlo (fase 26G). */
    BIO_WRIGHT_FISHER(Area.BIO, Nivel.INTERMEDIO),

    // ---------- neuronas excitables (fase 26H) ----------
    /** Hodgkin–Huxley: potencial de acción, disparos, equilibrio y su estabilidad, curva f–I y bifurcación de Hopf (fase 26H). */
    BIO_NEURONA_HH(Area.BIO, Nivel.AVANZADO),

    /** FitzHugh–Nagumo: plano de fases con nulclinas, disparos, curva f–I y bifurcación de Hopf (fase 26H). */
    BIO_NEURONA_FHN(Area.BIO, Nivel.AVANZADO),

    // ---------- reacción-difusión (fase 26I) ----------
    /** Reacción-difusión en 1D o 2D (Fisher–KPP, Gray–Scott, Schnakenberg o escrito) por Strang con difusión implícita ADI y Thomas (fase 26I). */
    BIO_REACCION_DIFUSION(Area.BIO, Nivel.AVANZADO),

    /** Análisis lineal de Turing: relación de dispersión λ(k), banda de k inestables y longitud de onda dominante (fase 26I). */
    BIO_TURING(Area.BIO, Nivel.AVANZADO),

    // ---------- rejillas y tejidos (fases 24G y 24H) ----------
    /** Autómata celular en una rejilla (reglas B/S de tipo «vida», síncrono o aleatorio con semilla) (fase 24G). */
    REJILLA_AUTOMATA(Area.BIO, Nivel.AVANZADO),

    /** Tejido en una rejilla: división con inhibición por contacto, muerte y migración por adhesión diferencial (fase 24H). */
    BIO_TEJIDO(Area.BIO, Nivel.AVANZADO),

    // ---------- motor de reacciones (fase 24D) ----------
    /** Simulación estocástica exacta de una red de reacciones: Gillespie directo (SSA) con varias realizaciones y bandas (fase 24D). */
    REAC_GILLESPIE(Area.ODE, Nivel.INTERMEDIO),

    /** Simulación estocástica aproximada por tau-leaping con la elección de τ de Cao, Gillespie y Petzold (fase 24D). */
    REAC_TAU_LEAPING(Area.ODE, Nivel.AVANZADO),

    // ---------- cinética química (fase 26O) ----------
    /** Mecanismo de reacciones integrado con los implícitos y el jacobiano analítico, con la masa conservada y el estado estacionario de las intermedias (fase 26O). */
    REAC_CINETICA(Area.ODE, Nivel.AVANZADO),

    /** Ajuste de las constantes de velocidad a concentraciones medidas por Levenberg–Marquardt en escala logarítmica, con IC (fase 26O). */
    REAC_AJUSTE_K(Area.ODE, Nivel.AVANZADO),

    /** El mecanismo con pocas moléculas: Gillespie (24D) frente a la cinética determinista (fase 26O). */
    REAC_CINETICA_ESTOCASTICA(Area.ODE, Nivel.AVANZADO),

    // ---------- mallas y elementos finitos (fase 23G y 23H) ----------
    /** Malla de calidad de un polígono con agujeros: Delaunay de Bowyer–Watson, lados recuperados y refinamiento de Ruppert (fase 23G). */
    MALLA_DELAUNAY(Area.FEM, Nivel.AVANZADO),

    /** Elementos finitos lineales en 2D: −∇·(k∇u) + c·u = f con Dirichlet/Neumann por lado, PCG + IC(0) y estimador de residuo (fase 23H). */
    FEM_POISSON_2D(Area.FEM, Nivel.AVANZADO),

    /** Elementos finitos lineales en 1D: −(k u′)′ + c·u = f con Thomas (fase 23H). */
    FEM_POISSON_1D(Area.FEM, Nivel.AVANZADO),

    /** Análisis modal por elementos finitos: K u = λ M u con Lanczos (fase 23H). */
    FEM_MODAL(Area.FEM, Nivel.AVANZADO),

    // ---------- integrales múltiples (fase 12A) ----------
    /** Integral doble por Gauss-Legendre en producto tensorial con duplicación de subdivisiones. */
    MULTI_DOBLE(Area.MULTI, Nivel.INTERMEDIO, MULTIPLE),

    /** Integral triple por Gauss-Legendre en producto tensorial con duplicación de subdivisiones. */
    MULTI_TRIPLE(Area.MULTI, Nivel.INTERMEDIO, MULTIPLE),

    /** Integral doble o triple por Monte Carlo o Halton (fase 19F), también con límites variables y cambio de coordenadas. */
    MULTI_MONTE_CARLO(
        Area.MULTI, Nivel.INTERMEDIO,
        setOf(ParametroId.INTEGRANDO_MULTIPLE, ParametroId.LIMITES_VARIABLES, ParametroId.SISTEMA_COORDENADAS, ParametroId.NUM_MUESTRAS, ParametroId.TIPO_MUESTREO, ParametroId.SEMILLA),
    ),

    // ---------- cálculo vectorial (fase 25B) ----------
    /** Gradiente, laplaciano, divergencia y rotacional en un punto por diferencias centradas de orden 6. */
    CALC_VECTORIAL_OPERADORES(Area.MULTI, Nivel.INTERMEDIO),

    /** Integrales de línea: longitud, ∫ f ds y trabajo ∫ F·dr sobre una curva r(t). */
    CALC_VECTORIAL_LINEA(Area.MULTI, Nivel.INTERMEDIO),

    /** Integrales de superficie: área y flujo ∬ F·(r_u × r_v) de una superficie r(u, v). */
    CALC_VECTORIAL_SUPERFICIE(Area.MULTI, Nivel.INTERMEDIO),

    /** Teoremas de Green, Stokes y Gauss con sus dos lados calculados por separado. */
    CALC_VECTORIAL_TEOREMA(Area.MULTI, Nivel.INTERMEDIO),

    /** ¿Es un campo conservativo en una caja? Rotacional relativo y potencial por integración. */
    CALC_VECTORIAL_CONSERVATIVO(Area.MULTI, Nivel.INTERMEDIO),

    // ---------- programas sencillos (fase 27J) ----------
    /** Un programa del usuario (si, mientras, para, devolver) ejecutado sobre el árbol de expresiones. */
    PROGRAMA(Area.EXPR, Nivel.AVANZADO),

    // ---------- gráficos 3D ampliados (fase 27G) ----------
    /** Superficie paramétrica r(u, v). */
    GRAF3D_PARAMETRICA(Area.COMUN, Nivel.AVANZADO, setOf(ParametroId.FUNCION_3D, ParametroId.INTERVALO, ParametroId.RESOLUCION_3D)),

    /** Superficie de revolución de y = f(x) alrededor del eje x. */
    GRAF3D_REVOLUCION(Area.COMUN, Nivel.AVANZADO, setOf(ParametroId.FUNCION_3D, ParametroId.INTERVALO, ParametroId.RESOLUCION_3D)),

    /** Superficie implícita F(x, y, z) = 0 por marching tetrahedra. */
    GRAF3D_IMPLICITA(Area.COMUN, Nivel.AVANZADO, setOf(ParametroId.FUNCION_3D, ParametroId.INTERVALO, ParametroId.RESOLUCION_3D)),

    /** Campo vectorial F(x, y, z) con flechas. */
    GRAF3D_CAMPO(Area.COMUN, Nivel.AVANZADO, setOf(ParametroId.FUNCION_3D, ParametroId.INTERVALO, ParametroId.RESOLUCION_3D)),

    // ---------- optimización global y combinatoria (fase 27F) ----------
    /** Evolución diferencial DE/rand/1/bin en una caja. */
    OPT_EVOLUCION_DIFERENCIAL(Area.OPT, Nivel.AVANZADO),

    /** Recocido simulado en una caja. */
    OPT_RECOCIDO(Area.OPT, Nivel.AVANZADO),

    /** Enjambre de partículas en una caja. */
    OPT_ENJAMBRE(Area.OPT, Nivel.AVANZADO),

    /** Problema de asignación por el algoritmo húngaro. */
    OPT_HUNGARO(Area.OPT, Nivel.AVANZADO),

    /** Problema de transporte (programa lineal). */
    OPT_TRANSPORTE(Area.OPT, Nivel.AVANZADO),

    /** Programa cuadrático convexo con sus KKT. */
    OPT_QP(Area.OPT, Nivel.AVANZADO),

    /** Mínimos cuadrados con variables no negativas (NNLS). */
    OPT_NNLS(Area.OPT, Nivel.AVANZADO),

    // ---------- multivariante y datos en el plano (fase 27E) ----------
    /** Componentes principales por la SVD de los datos centrados (y estandarizados). */
    MULTI_PCA(Area.STATS, Nivel.AVANZADO),

    /** k-medias de Lloyd con inicio k-means++ y semilla. */
    MULTI_KMEDIAS(Area.STATS, Nivel.AVANZADO),

    /** Interpolación lineal sobre la triangulación de Delaunay. */
    MULTI_DELAUNAY(Area.STATS, Nivel.AVANZADO),

    /** Funciones de base radial de placa delgada. */
    MULTI_RBF(Area.STATS, Nivel.AVANZADO),

    /** Regresión polinómica en dos variables. */
    MULTI_REGRESION_2D(Area.STATS, Nivel.AVANZADO),

    // ---------- ecuaciones integrales (fase 27D) ----------
    /** Fredholm de 2.ª especie por Nyström con Gauss-Legendre e interpolación natural. */
    INTEGRAL_FREDHOLM(Area.QUAD, Nivel.AVANZADO),

    /** Volterra de 2.ª especie por trapecio en marcha con extrapolación de Richardson. */
    INTEGRAL_VOLTERRA(Area.QUAD, Nivel.AVANZADO),

    /** Valores característicos de un núcleo (valores propios del operador integral discretizado). */
    INTEGRAL_VALORES_NUCLEO(Area.QUAD, Nivel.AVANZADO),

    // ---------- EDO con solución exacta (fase 27C) ----------
    /** EDO lineales: coeficientes constantes (polinomio característico y coeficientes indeterminados) y primer orden con factor integrante. */
    EDO_EXACTA(Area.ODE, Nivel.AVANZADO),

    // ---------- integración simbólica (fase 27B) ----------
    /** Primitiva simbólica verificada (su derivada es el integrando) e integral definida por Barrow. */
    SIMB_PRIMITIVA(Area.EXPR, Nivel.AVANZADO),

    // ---------- álgebra exacta de polinomios (fase 27A) ----------
    /** Factorización exacta sobre ℚ (libre de cuadrados, raíces racionales y factores de grado ≥ 2 verificados). */
    POLI_FACTORIZAR_EXACTO(Area.POLY, Nivel.INTERMEDIO),

    /** Fracciones simples de un cociente de polinomios. */
    POLI_FRACCIONES_SIMPLES(Area.POLY, Nivel.INTERMEDIO),

    /** Máximo común divisor, mínimo común múltiplo e identidad de Bézout de dos polinomios. */
    POLI_MCD(Area.POLY, Nivel.INTERMEDIO),

    /** Raíces exactas (racionales, con radicales y complejas) hasta grado 2 en cada factor. */
    POLI_RAICES_EXACTAS(Area.POLY, Nivel.INTERMEDIO),

    // ---------- reconocimiento de constantes (fase 25D) ----------
    /** ¿Qué número es? Formas cerradas por fracciones continuas y relaciones enteras por PSLQ. */
    RECONOCER_CONSTANTE(Area.EXPR, Nivel.INTERMEDIO),

    // ---------- señales ampliado (fase 25H) ----------
    /** Filtro FIR por el método de la ventana. */
    SENAL_FIR(Area.SIGNAL, Nivel.INTERMEDIO),

    /** Filtro IIR Butterworth o Chebyshev I por la transformación bilineal. */
    SENAL_IIR(Area.SIGNAL, Nivel.INTERMEDIO),

    /** Convolución y correlación por FFT. */
    SENAL_CONVOLUCION(Area.SIGNAL, Nivel.INTERMEDIO),

    /** Espectrograma (transformada de Fourier de tiempo corto). */
    SENAL_ESPECTROGRAMA(Area.SIGNAL, Nivel.INTERMEDIO),

    /** Ondículas de Haar y Daubechies-4 con eliminación de ruido por umbral. */
    SENAL_ONDICULAS(Area.SIGNAL, Nivel.AVANZADO),

    // ---------- caos y fractales (fase 25G) ----------
    /** Espectro de Lyapunov de una EDO (Benettin con reortonormalización). */
    CAOS_LYAPUNOV_EDO(Area.CHAOS, Nivel.AVANZADO),

    /** Sección de Poincaré: cortes de un plano. */
    CAOS_POINCARE(Area.CHAOS, Nivel.AVANZADO),

    /** El mapa de Hénon y sus exponentes de Lyapunov. */
    CAOS_HENON(Area.CHAOS, Nivel.AVANZADO),

    /** El conjunto de Mandelbrot por tiempo de escape. */
    FRACTAL_MANDELBROT(Area.CHAOS, Nivel.AVANZADO),

    /** Un conjunto de Julia por tiempo de escape. */
    FRACTAL_JULIA(Area.CHAOS, Nivel.AVANZADO),

    /** Cuencas de atracción de Newton en el plano complejo. */
    FRACTAL_NEWTON(Area.CHAOS, Nivel.AVANZADO),

    // ---------- retardos y estocásticas (fase 25F) ----------
    /** Ecuaciones con retardo por el método de los pasos (DOPRI5 con salida densa). */
    DDE_PASOS(Area.ODE, Nivel.AVANZADO),

    /** Ecuación estocástica por Euler–Maruyama (orden fuerte 0,5). */
    EDE_EULER_MARUYAMA(Area.ODE, Nivel.AVANZADO),

    /** Ecuación estocástica por Milstein (orden fuerte 1). */
    EDE_MILSTEIN(Area.ODE, Nivel.AVANZADO),

    /** Laboratorio de órdenes fuerte y débil de los esquemas estocásticos. */
    EDE_ORDEN(Area.ODE, Nivel.AVANZADO),

    // ---------- grafos y cadenas de Markov (fase 25E) ----------
    /** Caminos mínimos con pesos ≥ 0 (Dijkstra con montículo). */
    GRAFO_DIJKSTRA(Area.GRAPH, Nivel.INTERMEDIO),

    /** Caminos mínimos con pesos cualesquiera; detecta ciclos negativos (Bellman–Ford). */
    GRAFO_BELLMAN_FORD(Area.GRAPH, Nivel.INTERMEDIO),

    /** Árbol generador mínimo (Kruskal, comprobado con Prim). */
    GRAFO_ARBOL_MINIMO(Area.GRAPH, Nivel.INTERMEDIO),

    /** Flujo máximo y corte mínimo (Edmonds–Karp). */
    GRAFO_FLUJO_MAXIMO(Area.GRAPH, Nivel.INTERMEDIO),

    /** Componentes fuertes (Tarjan) y orden topológico (Kahn). */
    GRAFO_COMPONENTES(Area.GRAPH, Nivel.INTERMEDIO),

    /** PageRank por iteración de potencias. */
    GRAFO_PAGERANK(Area.GRAPH, Nivel.INTERMEDIO),

    /** Espectro del laplaciano: componentes y conectividad algebraica. */
    GRAFO_LAPLACIANO(Area.GRAPH, Nivel.INTERMEDIO),

    /** Distribución de una cadena de Markov a n pasos. */
    MARKOV_PASOS(Area.GRAPH, Nivel.INTERMEDIO),

    /** Distribución estacionaria de una cadena de Markov. */
    MARKOV_ESTACIONARIA(Area.GRAPH, Nivel.INTERMEDIO),

    /** Clasificación de estados: clases, recurrencia y periodo. */
    MARKOV_CLASIFICACION(Area.GRAPH, Nivel.INTERMEDIO),

    /** Absorción con la matriz fundamental (I − Q)⁻¹. */
    MARKOV_ABSORCION(Area.GRAPH, Nivel.INTERMEDIO),

    // ---------- variable compleja (fase 25C) ----------
    /** ∮ f dz en un círculo (trapecio), un rectángulo o un contorno paramétrico (Gauss-Kronrod). */
    COMPLEJA_CONTORNO(Area.COMPLEX, Nivel.AVANZADO),

    /** Residuo y orden de un polo por los coeficientes de Laurent. */
    COMPLEJA_RESIDUO(Area.COMPLEX, Nivel.AVANZADO),

    /** Ceros y polos dentro de un contorno con su orden (principio del argumento). */
    COMPLEJA_CEROS_POLOS(Area.COMPLEX, Nivel.AVANZADO),

    /** ∫ℝ f(x) dx por residuos en el semiplano superior. */
    COMPLEJA_INTEGRAL_REAL(Area.COMPLEX, Nivel.AVANZADO),

    // ---------- gráficos 3D (fase 12B) ----------
    /** Superficie z = f(x, y) en una malla, con orden del pintor y sombreado. */
    GRAF3D_SUPERFICIE(Area.COMUN, Nivel.AVANZADO, setOf(ParametroId.FUNCION_3D, ParametroId.INTERVALO, ParametroId.RESOLUCION_3D)),

    /** Curva (x(t), y(t), z(t)). */
    GRAF3D_CURVA(Area.COMUN, Nivel.AVANZADO, setOf(ParametroId.FUNCION_3D, ParametroId.INTERVALO, ParametroId.RESOLUCION_3D)),

    // ---------- conversor y cuaderno (fase 13A) ----------
    /** Conversión afín entre unidades de una de las 23 magnitudes, en decimal exacto con un solo redondeo final. */
    CONVERSOR_UNIDADES(Area.UNITS, Nivel.SIMPLE),

    // ---------- laboratorio de coma flotante (fase 21D) ----------
    /** Anatomía IEEE-754 de un double, ulp, sumas compensadas y error de fórmulas equivalentes (módulo «Coma flotante»). */
    COMA_FLOTANTE(Area.COMUN, Nivel.SIMPLE),

    /** Evaluación de una celda del cuaderno (recálculo reactivo por dependencias). */
    CUADERNO(Area.COMUN, Nivel.INTERMEDIO),

    // ---------- comparación, sensibilidad y laboratorio (fase 13B) ----------
    /** Varios métodos con los mismos datos, lado a lado (comparador genérico). */
    COMPARACION_METODOS(Area.COMUN, Nivel.INTERMEDIO),

    /** Barrido de un parámetro del problema: el resultado, su derivada respecto al parámetro y el número de condición. */
    ANALISIS_SENSIBILIDAD(Area.COMUN, Nivel.INTERMEDIO),

    /** Laboratorio de convergencia: la misma aproximación con mallas cada vez más finas, el error y el orden observado. */
    LABORATORIO_CONVERGENCIA(Area.COMUN, Nivel.AVANZADO),

    /** Todas las raíces de un polinomio: valores propios de la matriz compañera equilibrada, refinado de Newton y agrupación de raíces múltiples (fase 17B). */
    POLI_RAICES(Area.POLY, Nivel.SIMPLE),

    /** Aritmética de polinomios: suma, producto, división larga, derivada, primitiva y evaluación de Horner con cota de error (fase 17B). */
    POLI_ARITMETICA(Area.POLY, Nivel.SIMPLE),

    /** Estadística descriptiva: media compensada, varianza por dos pasadas corregida, cuartiles de tipo 7 e histograma de Freedman–Diaconis (fase 17C). */
    ESTAD_DESCRIPTIVA(Area.STATS, Nivel.SIMPLE),

    /** Distribuciones normal, t, χ², binomial y Poisson: densidad o probabilidad, distribución acumulada y cuantiles (fase 17C). */
    ESTAD_DISTRIBUCION(Area.STATS, Nivel.SIMPLE),

    /** Intervalos de confianza: media (t de Student) y proporción (Wilson) (fase 17C). */
    ESTAD_INTERVALO(Area.STATS, Nivel.SIMPLE),

    /** Contraste t de una muestra y de dos muestras (Welch) (fase 17C). */
    ESTAD_CONTRASTE_T(Area.STATS, Nivel.SIMPLE),

    /** Contraste χ² de Pearson de bondad del ajuste (fase 17C). */
    ESTAD_CHI2_BONDAD(Area.STATS, Nivel.SIMPLE),

    /** Regresión lineal múltiple por QR con pivoteo sobre los datos centrados: t, p, VIF, R² y F (fase 21J). */
    ESTAD_REGRESION_MULTIPLE(Area.STATS, Nivel.INTERMEDIO),

    /** Correlación de Pearson, Spearman y Kendall (τ-b) con sus valores p, exactos por permutación con pocos datos (fase 21J). */
    ESTAD_CORRELACION(Area.STATS, Nivel.INTERMEDIO),

    /** ANOVA de un factor con la tabla completa (fase 21J). */
    ESTAD_ANOVA(Area.STATS, Nivel.INTERMEDIO),

    /** Contraste de Mann–Whitney de dos muestras independientes, con p exacta sin empates hasta 20 datos por muestra (fase 21K). */
    ESTAD_MANN_WHITNEY(Area.STATS, Nivel.INTERMEDIO),

    /** Contraste de rangos con signo de Wilcoxon, de una muestra o pareado, con p exacta sin empates hasta 20 diferencias (fase 21K). */
    ESTAD_WILCOXON(Area.STATS, Nivel.INTERMEDIO),

    /** Contraste de Kruskal–Wallis de k muestras, con la χ² corregida por empates (fase 21K). */
    ESTAD_KRUSKAL_WALLIS(Area.STATS, Nivel.INTERMEDIO),

    /** Bootstrap con semilla: intervalos percentil y BCa de la media, la mediana o la desviación típica (fase 21K). */
    ESTAD_BOOTSTRAP(Area.STATS, Nivel.INTERMEDIO),

    /** Gráfico Q–Q de unos datos frente a cualquier distribución del módulo (fase 21K). */
    ESTAD_QQ(Area.STATS, Nivel.INTERMEDIO),

    /** Simplificación algebraica con equivalencia local: fracciones racionales, factorización sobre ℚ, identidades seguras (fase 22B). */
    SIMB_SIMPLIFICAR(Area.EXPR, Nivel.INTERMEDIO),

    /** Derivada simbólica exacta: f′, f″…, parciales, con la regla de la cadena y la tabla de funciones (fase 22C). */
    DERIV_SIMBOLICA(Area.DERIV, Nivel.INTERMEDIO, DERIV_BASE + ParametroId.ORDEN_DERIVADA),

    /** Suma o producto finito con suma compensada de Neumaier (fase 17D). */
    SERIES_SUMA_FINITA(Area.SERIES, Nivel.INTERMEDIO),

    /** Serie infinita acelerada con la transformación u de Levin (1973). */
    SERIES_LEVIN(Area.SERIES, Nivel.INTERMEDIO),

    /** Serie infinita acelerada con el algoritmo épsilon de Wynn (1956). */
    SERIES_WYNN(Area.SERIES, Nivel.INTERMEDIO),

    /** Serie infinita acelerada con el Δ² de Aitken iterado. */
    SERIES_AITKEN(Area.SERIES, Nivel.INTERMEDIO),

    /** Serie infinita por extrapolación de Richardson de las sumas parciales en n = 2ʲ. */
    SERIES_RICHARDSON(Area.SERIES, Nivel.INTERMEDIO),

    /** Límite de f(x) en un punto o en ±∞ por extrapolación de Richardson (laterales, infinitos, oscilación) (fase 17D). */
    SERIES_LIMITE(Area.SERIES, Nivel.INTERMEDIO),

    /** Polinomio de Taylor con los coeficientes por la fórmula integral de Cauchy (fase 17E). */
    APROX_TAYLOR(Area.APPROX, Nivel.INTERMEDIO),

    /** Interpolación de Chebyshev con grado adaptativo (fase 17E). */
    APROX_CHEBYSHEV(Area.APPROX, Nivel.INTERMEDIO),

    /** Aproximante de Padé [L/M] por SVD (Gonnet, Güttel y Trefethen, 2013) (fase 17E). */
    APROX_PADE(Area.APPROX, Nivel.INTERMEDIO),

    /** Espectro de amplitud y fase con ventana (FFT de base 2 o Bluestein) y frecuencia dominante interpolada (fase 17F). */
    SENAL_ESPECTRO(Area.SIGNAL, Nivel.INTERMEDIO),

    /** Transformada discreta de Fourier completa (los n coeficientes complejos) por FFT (fase 17F). */
    SENAL_DFT(Area.SIGNAL, Nivel.INTERMEDIO),

    /** Filtro ideal paso bajo, paso alto o paso banda en el dominio de la frecuencia (fase 17F). */
    SENAL_FILTRO(Area.SIGNAL, Nivel.INTERMEDIO),

    /** Ecuación del calor 1D con el método θ explícito (θ = 0; estable si r = α·Δt/Δx² ≤ ½) (fase 17G). */
    EDP_CALOR_EXPLICITO(Area.PDE, Nivel.AVANZADO),

    /** Ecuación del calor 1D con el método θ implícito (θ = 1, Euler implícito; incondicionalmente estable) (fase 17G). */
    EDP_CALOR_IMPLICITO(Area.PDE, Nivel.AVANZADO),

    /** Ecuación del calor 1D con Crank–Nicolson (θ = ½; orden 2 en t y en x) (fase 17G). */
    EDP_CALOR_CRANK_NICOLSON(Area.PDE, Nivel.AVANZADO),

    /** Ecuación de onda 1D con salto de rana (estable si el número de Courant c·Δt/Δx ≤ 1) (fase 17G). */
    EDP_ONDA(Area.PDE, Nivel.AVANZADO),

    /** Poisson y Laplace 2D en un rectángulo: 5 puntos y gradiente conjugado con IC(0) (fase 17G). */
    EDP_POISSON(Area.PDE, Nivel.AVANZADO),

    /** Tabla de valores de hasta 4 funciones de x en abscisas a + k·h calculadas en decimal (fase 19C). */
    TABLA_VALORES(Area.COMUN, Nivel.SIMPLE),

    /** Órbita de xₙ₊₁ = g(xₙ): tabla, telaraña, puntos fijos con su estabilidad, ciclos y exponente de Lyapunov (fase 19H). */
    ITERACION_ORBITA(Area.SERIES, Nivel.INTERMEDIO),

    /** Diagrama de bifurcación de xₙ₊₁ = g(xₙ, r) y exponente de Lyapunov λ(r) (fase 19H). */
    ITERACION_BIFURCACION(Area.SERIES, Nivel.INTERMEDIO),

    /** Recurrencias lineales xₙ₊₁ = A·xₙ o de orden k: órbita, radio espectral y fórmula cerrada (fase 28E). */
    ITERACION_RECURRENCIA(Area.SERIES, Nivel.INTERMEDIO),

    /** Transformada de Laplace directa F(s) = ∫₀^∞ e^(−st)·f(t) dt con la cuadratura de intervalo infinito (fase 19L). */
    LAPLACE_DIRECTA(Area.SIGNAL, Nivel.AVANZADO),

    /** Inversa de Laplace con el contorno fijo de Talbot (Abate y Whitt, 2006), comparada con Stehfest (fase 19L). */
    LAPLACE_TALBOT(Area.SIGNAL, Nivel.AVANZADO),

    /** Inversa de Laplace con Stehfest (solo s reales; N ≤ 16), comparada con Talbot (fase 19L). */
    LAPLACE_STEHFEST(Area.SIGNAL, Nivel.AVANZADO),

    /** Ajuste y = a₁·φ₁(x) + … + aₘ·φₘ(x) con funciones base elegidas: mínimos cuadrados por QR (ponderados o robustos) (fase 19M). */
    AJUSTE_BASES(
        Area.INTERP, Nivel.INTERMEDIO,
        setOf(ParametroId.PUNTOS_DATOS, ParametroId.PESOS_DATOS, ParametroId.FUNCIONES_BASE, ParametroId.PERDIDA_ROBUSTA, ParametroId.PUNTO_EVALUACION, ParametroId.TOLERANCIA_RELATIVA, ParametroId.MAX_ITERACIONES),
    ),
    ;

    /** Clave del recurso de texto con el nombre del método: `metodo_<id en minúsculas>`. */
    val claveRecurso: String get() = "metodo_" + name.lowercase()
}
