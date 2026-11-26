package es.rafael.calcnumerica.nativa.dominio

import es.rafael.calcnumerica.core.common.MetodoId

/**
 * Fase 29B: otras formas de buscar un método (siglas, nombres en inglés, conceptos), además de su nombre y de su identificador. La búsqueda no
 * distingue mayúsculas ni tildes, así que basta con una forma de cada palabra.
 */
object SinonimosMetodos {
    private val SINONIMOS: Map<MetodoId, String> = mapOf(
        MetodoId.NEWTON to "newton raphson tangente",
        MetodoId.NEWTON_NUMERICO to "newton raphson",
        MetodoId.ILLINOIS to "regula falsi posicion falsa",
        MetodoId.BRENT to "brent dekker zeroin",
        MetodoId.TOMS748 to "alefeld potra shi",
        MetodoId.EDO_RK4 to "rk4 runge kutta clasico",
        MetodoId.EDO_RK45 to "rk45 runge kutta dopri dormand prince ode45 adaptativo",
        MetodoId.EDO_EULER to "euler explicito",
        MetodoId.EDO_BDF2 to "bdf gear rigida stiff",
        MetodoId.EDO_BDF2_ADAPTATIVO to "bdf gear rigida stiff",
        MetodoId.EDO_AB4_AM4 to "adams bashforth moulton predictor corrector",
        MetodoId.EDO_VERLET to "verlet simplectico leapfrog",
        MetodoId.FIN_OPCIONES to "black scholes opciones call put griegas binomial crr volatilidad implicita",
        MetodoId.MATRICES_EIG_SIMETRICA to "autovalores valores propios eigenvalores eigenvalues jacobi espectro",
        MetodoId.MATRICES_EIG_GENERAL to "autovalores valores propios eigenvalores eigenvalues espectro qr francis",
        MetodoId.MATRICES_EIG_GENERALIZADA to "autovalores generalizados qz",
        MetodoId.MATRICES_SVD to "svd valores singulares descomposicion",
        MetodoId.MATRICES_PINV to "moore penrose pseudoinversa",
        MetodoId.MATRICES_DET to "determinante",
        MetodoId.MATRICES_INV to "inversa",
        MetodoId.SPARSE_EIGS to "autovalores dispersos lanczos arnoldi",
        MetodoId.SISTEMAS_LU to "gauss eliminacion gaussiana",
        MetodoId.SISTEMAS_GRADIENTE_CONJUGADO to "cg gradiente conjugado",
        MetodoId.SPARSE_PCG to "cg gradiente conjugado precondicionado",
        MetodoId.SPARSE_GMRES to "gmres krylov",
        MetodoId.OPT_BFGS to "bfgs cuasi newton quasi",
        MetodoId.OPT_LBFGSB to "lbfgs l-bfgs-b cotas",
        MetodoId.OPT_NELDER_MEAD to "simplex simplice amoeba",
        MetodoId.OPT_PROGRAMACION_LINEAL to "simplex programacion lineal lp",
        MetodoId.OPT_SQP to "sqp programacion cuadratica secuencial",
        MetodoId.INTERP_SPLINE to "spline trazador cubico",
        MetodoId.INTERP_LAGRANGE to "lagrange baricentrico",
        MetodoId.AJUSTE_POLINOMICO to "regresion minimos cuadrados mco",
        MetodoId.AJUSTE_NO_LINEAL to "levenberg marquardt curve fit",
        MetodoId.INTEG_GK_ADAPTATIVO to "quadpack gauss kronrod",
        MetodoId.INTEG_GK_GLOBAL to "quadpack qag gauss kronrod",
        MetodoId.INTEG_TANH_SINH to "doble exponencial",
        MetodoId.SENAL_DFT to "fft transformada de fourier dft",
        MetodoId.SENAL_ESPECTRO to "fft espectro periodograma",
        MetodoId.MULTI_PCA to "pca componentes principales",
        MetodoId.MULTI_KMEDIAS to "kmeans k medias clustering",
        MetodoId.GRAFO_DIJKSTRA to "camino minimo mas corto",
        MetodoId.GRAFO_PAGERANK to "pagerank google",
        MetodoId.ESTAD_CONTRASTE_T to "t de student test contraste hipotesis",
        MetodoId.ESTAD_ANOVA to "anova analisis de la varianza",
        MetodoId.EDE_EULER_MARUYAMA to "sde estocastica browniano",
        MetodoId.FRACTAL_MANDELBROT to "mandelbrot fractal",
        MetodoId.REAC_GILLESPIE to "ssa gillespie estocastico",
    )

    /** Las palabras extra con que se encuentra [metodo] (vacío si no tiene). */
    fun de(metodo: MetodoId): String = SINONIMOS[metodo].orEmpty()
}
