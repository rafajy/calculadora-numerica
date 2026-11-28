package es.rafael.calcnumerica.nativa.dominio

import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Nivel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * La tabla de niveles de PLAN («Decisiones») y SPEC §2, escrita aquí ENTERA: cada módulo y cada método con su nivel. Si alguien cambia un nivel en
 * el código sin cambiar la decisión, esta prueba lo dice.
 */
class NivelesTest {
    private val modulosSimple = setOf(
        Modulo.ENZIMAS, // fase 26C
        Modulo.CALCULADORA, Modulo.VARIABLES_FUNCIONES, Modulo.RAICES, Modulo.DERIVADAS, Modulo.INTEGRALES, Modulo.GRAFICOS, Modulo.MATRICES,
        Modulo.SISTEMAS, Modulo.INTERPOLACION, Modulo.EXPLORADOR, Modulo.CONVERSOR,
        Modulo.POLINOMIOS, Modulo.ESTADISTICA, // fases 17B y 17C
        Modulo.TABLA_VALORES, // fase 19C
        Modulo.ENTEROS, // fase 21C
        Modulo.COMA_FLOTANTE, // fase 21D
        Modulo.FINANZAS, // fase 21F
        Modulo.APLICACIONES_INTEGRAL, // fase 21G
        Modulo.ALGEBRA_EXACTA, // fase 21H
        Modulo.ESTEQUIOMETRIA, // fase 21I
    )
    private val modulosIntermedio = setOf(
        Modulo.TERMODINAMICA, // fase 26L
        Modulo.OPTICA, // fase 26K
        Modulo.FARMACOCINETICA, // fase 26A
        Modulo.ACIDO_BASE, // fase 26F
        Modulo.OPTIMIZACION, Modulo.EDO, Modulo.CONTORNO, Modulo.INTEGRALES_MULTIPLES, Modulo.GRAFICOS_AVANZADOS, Modulo.PROYECTOS, Modulo.CUADERNO,
        Modulo.PARAMETROS, Modulo.COMPARACIONES, Modulo.SERIES, Modulo.APROXIMACION, Modulo.FOURIER, // fases 17D, 17E y 17F
        Modulo.ITERACIONES, // fase 19H
        Modulo.SIMPLIFICACION, // fase 22B
        Modulo.OSCILADORES, Modulo.ORBITAL, // fases 23E y 23F
        Modulo.CIRCUITOS, Modulo.CALOR_FISICO, Modulo.CRECIMIENTO, Modulo.ECOLOGIA, Modulo.EPIDEMIAS, // fases 24A, 24B, 24C, 24E y 24F
        Modulo.VECTORIAL, Modulo.QUE_NUMERO, Modulo.GRAFOS, // fases 25B, 25D y 25E
        Modulo.ALGEBRA_POLI, // fase 27A
        Modulo.MECANICA, Modulo.ELECTROSTATICA, Modulo.GENETICA, Modulo.TUBERIAS, // fases 26D, 26E, 26G y 26N
    )
    private val modulosAvanzado = setOf(
        Modulo.FISICA_ESTADISTICA, // fase 26M
        Modulo.REACCION_DIFUSION, // fase 26I
        Modulo.CINETICA_QUIMICA, // fase 26O
        Modulo.LABORATORIOS, Modulo.ALGEBRA_MAS, Modulo.ALGEBRA_DISPERSA, Modulo.GRAFICOS_3D, Modulo.ESPECIALIZADOS, Modulo.PRACTICAS,
        Modulo.MODO_DOCENTE, Modulo.DIAGNOSTICO, Modulo.EDP, // fase 17G
        Modulo.LAPLACE, // fase 19L
        Modulo.STURM_LIOUVILLE, Modulo.SCHRODINGER, Modulo.ELEMENTOS_FINITOS, // fases 23B, 23C y 23H
        Modulo.TEJIDO, // fases 24G y 24H
        Modulo.COMPLEJA, Modulo.RETARDOS, Modulo.CAOS, // fases 25C, 25F y 25G
        Modulo.PRIMITIVAS, // fase 27B
        Modulo.EDO_EXACTA, // fase 27C
        Modulo.EC_INTEGRAL, // fase 27D
        Modulo.NEURONAS, Modulo.SCHRODINGER_TIEMPO, // fases 26H y 26J
        Modulo.MULTIVARIANTE, // fase 27E
        Modulo.COMBINATORIA, // fase 27F
        Modulo.PROGRAMAS, // fase 27J
    )

    private val metodosIntermedio = setOf(
        "FIS_TERMO_GAS", "FIS_TERMO_CICLO", // fase 26L
        "FIS_OPTICA_PARAXIAL", "FIS_OPTICA_SNELL", "FIS_FRAUNHOFER", "FIS_FRESNEL_BORDE", // fase 26K
        "BIO_FARMACO_SIMULACION", "BIO_FARMACO_AJUSTE", // fase 26A
        "QUIM_PH", "QUIM_VALORACION", // fase 26F
        "SERIES_SUMA_FINITA", "SERIES_LEVIN", "SERIES_WYNN", "SERIES_AITKEN", "SERIES_RICHARDSON", "SERIES_LIMITE", "ITERACION_ORBITA", "ITERACION_BIFURCACION", "ITERACION_RECURRENCIA", "APROX_TAYLOR", "APROX_CHEBYSHEV", "APROX_PADE", "SENAL_ESPECTRO", "SENAL_DFT", "SENAL_FILTRO", // fases 17D, 17E y 17F
        "HALLEY", "NEWTON_MODIFICADO", "COMPARACION_RAICES", "DERIV_RICHARDSON", "DERIV_ESQUINAS", "DERIV_JACOBIANO", "DERIV_HESSIANA",
        "OPT_SECCION_AUREA", "OPT_BRENT_1D", "MATRICES_QR_PIVOTEO", "MATRICES_LDLT", "MATRICES_SVD", "MATRICES_PINV", "MATRICES_KRON", "MATRICES_EXPM", "MATRICES_SQRTM", "MATRICES_LOGM",
        "MATRICES_EIG_GENERAL", "MATRICES_SCHUR", "SISTEMAS_JACOBI", "SISTEMAS_GAUSS_SEIDEL", "SISTEMAS_SOR", "SISTEMAS_GRADIENTE_CONJUGADO",
        "SISTEMAS_COMPARAR", "NOLINEAL_BROYDEN", "NOLINEAL_LM", "NOLINEAL_DOGLEG", "NOLINEAL_COMPARAR", "OPT_GRADIENTE", "OPT_NEWTON", "OPT_BFGS",
        "OPT_NELDER_MEAD", "OPT_COORDENADAS", "OPT_COMPARAR", "OPT_PENALIZACION", "OPT_LAGRANGIANO", "OPT_REGION_CONFIANZA",
        "OPT_COMPARAR_RESTRINGIDO", "OPT_MULTINICIO", "OPT_CLASIFICAR", "OPT_SENSIBILIDAD", "OPT_PROGRAMACION_LINEAL", "OPT_PROGRAMACION_ENTERA", "AJUSTE_ROBUSTO", "AJUSTE_NO_LINEAL", "AJUSTE_BASES", "SUAVIZADO_MEDIA_MOVIL", "SUAVIZADO_SAVITZKY_GOLAY", "SUAVIZADO_SPLINE", "EDO_EULER",
        "EDO_RALSTON", "EDO_HEUN", "EDO_PUNTO_MEDIO", "EDO_RK4", "EDO_RK45", "EDO_AB2", "EDO_AB4", "EDO_AB2_AM2", "EDO_AB4_AM4",
        "EDO_EULER_IMPLICITO", "EDO_TRAPECIO_IMPLICITO", "EDO_BDF2", "EDO_TRAPECIO_ADAPTATIVO", "EDO_BDF2_ADAPTATIVO", "EDO_REFINAMIENTO",
        "EDO_VERLET", "EDO_YOSHIDA4", "EDO_PUNTO_MEDIO_IMPLICITO", // fase 23D
        "EDO_COMPARATIVA", "EDO_CAMPO_DIRECCIONES", "BVP_DISPARO", "BVP_DIFERENCIAS", "MULTI_DOBLE", "MULTI_TRIPLE", "MULTI_MONTE_CARLO", "CUADERNO", "COMPARACION_METODOS", "ANALISIS_SENSIBILIDAD",
        "ESTAD_REGRESION_MULTIPLE", "ESTAD_CORRELACION", "ESTAD_ANOVA", // fase 21J
        "ESTAD_MANN_WHITNEY", "ESTAD_WILCOXON", "ESTAD_KRUSKAL_WALLIS", "ESTAD_BOOTSTRAP", "ESTAD_QQ", // fase 21K
        "SIMB_SIMPLIFICAR", // fase 22B
        "DERIV_SIMBOLICA", // fase 22C
        "FIS_MODOS_NORMALES", "FIS_RESPUESTA_OSCILADORES", "FIS_RESPUESTA_FRECUENCIA", // fase 23E
        "FIS_N_CUERPOS", // fase 23F
        "CIRC_CONTINUA", "CIRC_ALTERNA", "CIRC_BODE", "CIRC_TRANSITORIO", // fase 24A
        "FIS_CALOR_CONDUCCION", // fase 24B
        "BIO_CRECIMIENTO_SIMULACION", "BIO_CRECIMIENTO_AJUSTE", // fase 24C
        "BIO_LESLIE", // fase 26B
        "BIO_HARDY_WEINBERG", "BIO_SELECCION", "BIO_WRIGHT_FISHER", // fase 26G
        "FIS_PENDULO", "FIS_DOBLE_PENDULO", "FIS_PROYECTIL", // fase 26D
        "FIS_ELECTROSTATICA", "FIS_MAGNETOSTATICA", "FIS_CONDUCTORES", // fase 26E
        "FIS_TUBERIA", "FIS_RED_TUBERIAS", // fase 26N
        "BIO_ECOLOGIA", "BIO_ECOLOGIA_BARRIDO", // fase 24E
        "BIO_EPIDEMIA", "BIO_EPIDEMIA_BARRIDO", "REAC_GILLESPIE", // fases 24D y 24F
        "CALC_VECTORIAL_OPERADORES", "CALC_VECTORIAL_LINEA", "CALC_VECTORIAL_SUPERFICIE", "CALC_VECTORIAL_TEOREMA", "CALC_VECTORIAL_CONSERVATIVO", // fase 25B
        "RECONOCER_CONSTANTE", // fase 25D
        "SENAL_FIR", "SENAL_IIR", "SENAL_CONVOLUCION", "SENAL_ESPECTROGRAMA", // fase 25H
        "GRAFO_DIJKSTRA", "GRAFO_BELLMAN_FORD", "GRAFO_ARBOL_MINIMO", "GRAFO_FLUJO_MAXIMO", "GRAFO_COMPONENTES", "GRAFO_PAGERANK", "GRAFO_LAPLACIANO", "MARKOV_PASOS", "MARKOV_ESTACIONARIA", "MARKOV_CLASIFICACION", "MARKOV_ABSORCION", // fase 25E
        "POLI_FACTORIZAR_EXACTO", "POLI_FRACCIONES_SIMPLES", "POLI_MCD", "POLI_RAICES_EXACTAS", // fase 27A
    )
    private val metodosAvanzado = setOf(
        "FIS_ISING", "FIS_ISING_BARRIDO", "FIS_CAMINATA", "FIS_PERCOLACION", // fase 26M
        "BIO_REACCION_DIFUSION", "BIO_TURING", // fase 26I
        "REAC_CINETICA", "REAC_AJUSTE_K", "REAC_CINETICA_ESTOCASTICA", // fase 26O
        "BIO_NEURONA_HH", "BIO_NEURONA_FHN", // fase 26H
        "FIS_SCHRODINGER_TIEMPO", // fase 26J
        "FIN_OPCIONES", // fase 26P
        "SUMA_COMPENSADA", "TOMS748", "REGIONES_ATRACCION", "SENSIBILIDAD_RAIZ", "DERIV_PASO_COMPLEJO", "DERIV_BARRIDO_H", "INTEG_GK_GLOBAL",
        "INTEG_TANH_SINH", "INTEG_FILON", "INTEG_VALOR_PRINCIPAL", "MATRICES_ESPACIOS", "MATRICES_PROYECCION", "MATRICES_MINIMA_NORMA",
        "MATRICES_PERTURBACION", "MATRICES_COMPARAR", "MATRICES_MAPA_CALOR", "MATRICES_PATRON", "SISTEMAS_SOR_BARRIDO", "SPARSE_PCG", "SPARSE_MINRES",
        "SPARSE_GMRES", "SPARSE_BICGSTAB", "SPARSE_COMPARAR", "SPARSE_COMPARAR_PREC", "NOLINEAL_CONTINUACION", "OPT_LBFGSB", "OPT_SQP",
        "OPT_PARETO_PONDERADA", "OPT_PARETO_EPSILON", "GRAF3D_SUPERFICIE", "GRAF3D_CURVA", "LABORATORIO_CONVERGENCIA",
        "EDP_CALOR_EXPLICITO", "EDP_CALOR_IMPLICITO", "EDP_CALOR_CRANK_NICOLSON", "EDP_ONDA", "EDP_POISSON", // fase 17G
        "LAPLACE_DIRECTA", "LAPLACE_TALBOT", "LAPLACE_STEHFEST", // fase 19L
        "MATRICES_EIG_GENERALIZADA", "MATRICES_EIG_TRIDIAGONAL", "SPARSE_EIGS", // fase 23A
        "SL_DIFERENCIAS", // fase 23B
        "SCHRODINGER_1D", // fase 23C
        "MALLA_DELAUNAY", "FEM_POISSON_2D", "FEM_POISSON_1D", "FEM_MODAL", // fases 23G y 23H
        "REAC_TAU_LEAPING", // fase 24D
        "REJILLA_AUTOMATA", "BIO_TEJIDO", // fases 24G y 24H
        "COMPLEJA_CONTORNO", "COMPLEJA_RESIDUO", "COMPLEJA_CEROS_POLOS", "COMPLEJA_INTEGRAL_REAL", // fase 25C
        "DDE_PASOS", "EDE_EULER_MARUYAMA", "EDE_MILSTEIN", "EDE_ORDEN", // fase 25F
        "SENAL_ONDICULAS", // fase 25H
        "CAOS_LYAPUNOV_EDO", "CAOS_POINCARE", "CAOS_HENON", "FRACTAL_MANDELBROT", "FRACTAL_JULIA", "FRACTAL_NEWTON", // fase 25G
        "SIMB_PRIMITIVA", // fase 27B
        "EDO_EXACTA", // fase 27C
        "INTEGRAL_FREDHOLM", "INTEGRAL_VOLTERRA", "INTEGRAL_VALORES_NUCLEO", // fase 27D
        "INTEG_GAUSS_PESO", "INTEG_OSCILATORIA_INFINITA", // fases 28B y 28C
        "MULTI_PCA", "MULTI_KMEDIAS", "MULTI_DELAUNAY", "MULTI_RBF", "MULTI_REGRESION_2D", // fase 27E
        "OPT_EVOLUCION_DIFERENCIAL", "OPT_RECOCIDO", "OPT_ENJAMBRE", "OPT_HUNGARO", "OPT_TRANSPORTE", "OPT_QP", "OPT_NNLS", // fase 27F
        "GRAF3D_PARAMETRICA", "GRAF3D_REVOLUCION", "GRAF3D_IMPLICITA", "GRAF3D_CAMPO", // fase 27G
        "PROGRAMA", // fase 27J
    )

    @Test
    fun `cada modulo tiene el nivel de SPEC 2`() {
        assertEquals(Modulo.entries.size, modulosSimple.size + modulosIntermedio.size + modulosAvanzado.size)
        for (m in Modulo.entries) {
            val esperado = when (m) {
                in modulosSimple -> Nivel.SIMPLE
                in modulosIntermedio -> Nivel.INTERMEDIO
                else -> Nivel.AVANZADO
            }
            assertEquals("nivel de $m", esperado, m.nivel)
        }
    }

    @Test
    fun `cada metodo tiene el nivel de la tabla de decisiones`() {
        val nombres = MetodoId.entries.map { it.name }.toSet()
        assertTrue("la tabla nombra métodos que no existen: ${(metodosIntermedio + metodosAvanzado) - nombres}", nombres.containsAll(metodosIntermedio + metodosAvanzado))
        for (m in MetodoId.entries) {
            val esperado = when (m.name) {
                in metodosIntermedio -> Nivel.INTERMEDIO
                in metodosAvanzado -> Nivel.AVANZADO
                else -> Nivel.SIMPLE
            }
            assertEquals("nivel de $m", esperado, m.nivelMinimo)
        }
    }

    @Test
    fun `especializados, laboratorios, algebra mas, dispersos y 3D son de nivel avanzado`() {
        val avanzados = Niveles.ESPECIALIZADOS + Niveles.LABORATORIOS_1D + Niveles.MENUS.getValue(Modulo.ALGEBRA_MAS) +
            Niveles.MENUS.getValue(Modulo.ALGEBRA_DISPERSA) + Niveles.MENUS.getValue(Modulo.GRAFICOS_3D)
        for (m in avanzados) assertEquals("$m", Nivel.AVANZADO, Niveles.efectivo(m))
        assertEquals(11, Niveles.ESPECIALIZADOS.size)
    }

    @Test
    fun `cada metodo vive en un modulo y no se ve antes que su modulo`() {
        for (m in MetodoId.entries) {
            val modulo = Niveles.moduloDe(m)
            assertTrue("$m en $modulo", Niveles.efectivo(m) >= modulo.nivel)
            assertTrue("$m en $modulo", Niveles.efectivo(m) >= m.nivelMinimo)
        }
        // los menús de las pantallas solo tienen métodos de su módulo o de un módulo que se ve a la vez (Sistemas aloja los no lineales)
        for ((modulo, menu) in Niveles.MENUS) for (m in menu) assertEquals("$m", modulo, Niveles.moduloDe(m))
        assertEquals(Modulo.SISTEMAS, Niveles.moduloDe(MetodoId.NOLINEAL_NEWTON))
        assertEquals(Modulo.ALGEBRA_MAS, Niveles.moduloDe(MetodoId.MATRICES_PERTURBACION))
        assertEquals(Modulo.EXPLORADOR, Niveles.moduloDe(MetodoId.EXPLORADOR_EXTREMOS))
    }

    @Test
    fun `con nivel simple los menus solo ofrecen lo simple`() {
        assertEquals(
            listOf(
                MetodoId.RAICES_AUTOMATICO, MetodoId.TODAS_LAS_RAICES, MetodoId.BISECCION, MetodoId.ILLINOIS, MetodoId.SECANTE, MetodoId.NEWTON,
                MetodoId.NEWTON_NUMERICO, MetodoId.PUNTO_FIJO, MetodoId.BRENT,
            ),
            Niveles.visibles(Niveles.MENUS.getValue(Modulo.RAICES), Nivel.SIMPLE),
        )
        assertEquals(Niveles.MENUS.getValue(Modulo.RAICES).size - 1, Niveles.visibles(Niveles.MENUS.getValue(Modulo.RAICES), Nivel.INTERMEDIO).size) // sin TOMS 748
        assertEquals(Niveles.MENUS.getValue(Modulo.RAICES), Niveles.visibles(Niveles.MENUS.getValue(Modulo.RAICES), Nivel.AVANZADO))
        for (menu in Niveles.MENUS.values) for (m in Niveles.visibles(menu, Nivel.SIMPLE)) assertEquals(Nivel.SIMPLE, m.nivelMinimo)
    }

    @Test
    fun `cada nivel ve sus modulos y los de los anteriores`() {
        assertEquals(modulosSimple, Niveles.modulos(Nivel.SIMPLE).toSet())
        assertEquals(modulosSimple + modulosIntermedio, Niveles.modulos(Nivel.INTERMEDIO).toSet())
        assertEquals(Modulo.entries.toSet(), Niveles.modulos(Nivel.AVANZADO).toSet())
        assertEquals(modulosIntermedio, Niveles.anade(Nivel.SIMPLE).toSet())
        assertEquals(modulosAvanzado, Niveles.anade(Nivel.INTERMEDIO).toSet())
        assertTrue(Niveles.anade(Nivel.AVANZADO).isEmpty())
    }
}
