package es.rafael.calcnumerica.nativa.dominio

import es.rafael.calcnumerica.core.common.Area
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Nivel
import es.rafael.calcnumerica.core.ode.Integrador
import es.rafael.calcnumerica.nativa.ui.contorno.METODOS_CONTORNO
import es.rafael.calcnumerica.nativa.ui.derivadas.METODOS_DERIVACION
import es.rafael.calcnumerica.nativa.ui.dispersos.METODOS_DISPERSOS_PUBLICOS
import es.rafael.calcnumerica.nativa.ui.integrales.METODOS_INTEGRACION
import es.rafael.calcnumerica.nativa.ui.interpolacion.METODOS_INTERPOLACION
import es.rafael.calcnumerica.nativa.ui.matrices.METODOS_ALGEBRA_MAS_PUBLICOS
import es.rafael.calcnumerica.nativa.ui.matrices.METODOS_MATRICES_PUBLICOS
import es.rafael.calcnumerica.nativa.ui.matrices.METODOS_SISTEMAS_PUBLICOS
import es.rafael.calcnumerica.nativa.ui.nolineales.METODOS_NO_LINEALES_PUBLICOS
import es.rafael.calcnumerica.nativa.ui.optimizacion.METODOS_OPTIMIZACION_PUBLICOS
import es.rafael.calcnumerica.nativa.ui.raices.METODOS_RAICES

/**
 * Los niveles de uso (SPEC §2, PLAN «Decisiones»): qué módulos y qué métodos se ven con cada nivel. Los niveles son reversibles y se guardan con
 * cada proyecto; cambiar de nivel solo cambia lo que se OFRECE (catálogo, menús de métodos, tipos de gráfico), nunca borra datos.
 *
 * Un método se ofrece si su nivel mínimo (`MetodoId.nivelMinimo`, en `:core`) no supera el nivel elegido; su nivel EFECTIVO es el mayor entre el suyo
 * y el del módulo que lo aloja ([moduloDe]): un método «Simple» de un módulo «Intermedio» solo se ve desde Intermedio.
 */
object Niveles {
    /** ¿Se ve [modulo] con el nivel [nivel]? */
    fun ve(nivel: Nivel, modulo: Modulo): Boolean = modulo.nivel <= nivel

    /** ¿Se ofrece [metodo] en los menús con el nivel [nivel]? */
    fun ve(nivel: Nivel, metodo: MetodoId): Boolean = metodo.nivelMinimo <= nivel

    /** Los de [metodos] que se ofrecen con el nivel [nivel], en el mismo orden. */
    fun visibles(metodos: List<MetodoId>, nivel: Nivel): List<MetodoId> = metodos.filter { ve(nivel, it) }

    /** Los módulos del catálogo que se ven con [nivel]. */
    fun modulos(nivel: Nivel): List<Modulo> = Modulo.entries.filter { ve(nivel, it) }

    /**
     * «Métodos especializados» (PLAN, Decisiones: nivel Avanzado): están en el menú de su módulo y la página «Métodos especializados» los reúne.
     */
    val ESPECIALIZADOS: List<MetodoId> = listOf(
        MetodoId.TOMS748, MetodoId.INTEG_FILON, MetodoId.INTEG_VALOR_PRINCIPAL, MetodoId.INTEG_TANH_SINH, MetodoId.INTEG_GK_GLOBAL,
        MetodoId.DERIV_PASO_COMPLEJO, MetodoId.NOLINEAL_CONTINUACION, MetodoId.OPT_SQP, MetodoId.OPT_LBFGSB, MetodoId.OPT_PARETO_PONDERADA,
        MetodoId.OPT_PARETO_EPSILON,
    )

    /** «Laboratorios 1D» (PLAN, Decisiones): laboratorio de raíces, barrido de h y convergencia. */
    val LABORATORIOS_1D: List<MetodoId> = listOf(MetodoId.REGIONES_ATRACCION, MetodoId.SENSIBILIDAD_RAIZ, MetodoId.DERIV_BARRIDO_H, MetodoId.LABORATORIO_CONVERGENCIA)

    /** Los menús de métodos de cada módulo (los mismos que usan las pantallas). */
    val MENUS: Map<Modulo, List<MetodoId>> by lazy {
        mapOf(
            Modulo.RAICES to METODOS_RAICES,
            Modulo.LABORATORIOS to listOf(MetodoId.COMPARACION_RAICES, MetodoId.REGIONES_ATRACCION, MetodoId.SENSIBILIDAD_RAIZ),
            Modulo.DERIVADAS to METODOS_DERIVACION,
            Modulo.INTEGRALES to METODOS_INTEGRACION,
            Modulo.MATRICES to METODOS_MATRICES_PUBLICOS,
            Modulo.ALGEBRA_MAS to METODOS_ALGEBRA_MAS_PUBLICOS,
            Modulo.SISTEMAS to METODOS_SISTEMAS_PUBLICOS.filter { it !in METODOS_ALGEBRA_MAS_PUBLICOS } + METODOS_NO_LINEALES_PUBLICOS,
            Modulo.ALGEBRA_DISPERSA to METODOS_DISPERSOS_PUBLICOS,
            Modulo.OPTIMIZACION to METODOS_OPTIMIZACION_PUBLICOS,
            Modulo.INTERPOLACION to METODOS_INTERPOLACION,
            Modulo.EDO to Integrador.METODOS + listOf(MetodoId.EDO_REFINAMIENTO, MetodoId.EDO_COMPARATIVA, MetodoId.EDO_CAMPO_DIRECCIONES),
            Modulo.CONTORNO to METODOS_CONTORNO,
            Modulo.STURM_LIOUVILLE to listOf(MetodoId.SL_DIFERENCIAS), // fase 23B
            Modulo.SCHRODINGER to listOf(MetodoId.SCHRODINGER_1D), // fase 23C
            Modulo.OSCILADORES to es.rafael.calcnumerica.nativa.ui.fisica.OPERACIONES_OSCILADORES, // fase 23E
            Modulo.ORBITAL to listOf(MetodoId.FIS_N_CUERPOS), // fase 23F
            Modulo.CIRCUITOS to es.rafael.calcnumerica.nativa.ui.fisica.OPERACIONES_CIRCUITOS, // fase 24A
            Modulo.CALOR_FISICO to listOf(MetodoId.FIS_CALOR_CONDUCCION), // fase 24B
            Modulo.MECANICA to es.rafael.calcnumerica.nativa.ui.fisica.OPERACIONES_MECANICA, // fase 26D
            Modulo.ELECTROSTATICA to es.rafael.calcnumerica.nativa.ui.fisica.OPERACIONES_ELECTROSTATICA, // fase 26E
            Modulo.GENETICA to es.rafael.calcnumerica.nativa.ui.bio.OPERACIONES_GENETICA, // fase 26G
            Modulo.NEURONAS to es.rafael.calcnumerica.nativa.ui.bio.OPERACIONES_NEURONAS, // fase 26H
            Modulo.SCHRODINGER_TIEMPO to es.rafael.calcnumerica.nativa.ui.fisica.OPERACIONES_SCHRODINGER_TIEMPO, // fase 26J
            Modulo.TUBERIAS to es.rafael.calcnumerica.nativa.ui.fisica.OPERACIONES_TUBERIAS, // fase 26N
            Modulo.FISICA_ESTADISTICA to es.rafael.calcnumerica.nativa.ui.fisica.OPERACIONES_MC, // fase 26M
            Modulo.REACCION_DIFUSION to es.rafael.calcnumerica.nativa.ui.bio.OPERACIONES_RD, // fase 26I
            Modulo.TERMODINAMICA to es.rafael.calcnumerica.nativa.ui.fisica.OPERACIONES_TERMO, // fase 26L
            Modulo.OPTICA to es.rafael.calcnumerica.nativa.ui.fisica.OPERACIONES_OPTICA, // fase 26K
            Modulo.CINETICA_QUIMICA to es.rafael.calcnumerica.nativa.ui.quimica.OPERACIONES_CINETICA, // fase 26O
            Modulo.FARMACOCINETICA to es.rafael.calcnumerica.nativa.ui.bio.OPERACIONES_FARMACO, // fase 26A
            Modulo.ACIDO_BASE to es.rafael.calcnumerica.nativa.ui.quimica.OPERACIONES_ACIDO_BASE, // fase 26F
            Modulo.ENZIMAS to es.rafael.calcnumerica.nativa.ui.bio.OPERACIONES_ENZIMAS, // fase 26C
            Modulo.CRECIMIENTO to es.rafael.calcnumerica.nativa.ui.bio.OPERACIONES_CRECIMIENTO, // fase 24C
            Modulo.ECOLOGIA to es.rafael.calcnumerica.nativa.ui.bio.OPERACIONES_ECOLOGIA, // fase 24E
            Modulo.EPIDEMIAS to es.rafael.calcnumerica.nativa.ui.bio.OPERACIONES_EPIDEMIAS, // fase 24F (y los estocásticos de la 24D)
            Modulo.TEJIDO to es.rafael.calcnumerica.nativa.ui.bio.OPERACIONES_TEJIDO, // fases 24G y 24H
            Modulo.ALGEBRA_POLI to es.rafael.calcnumerica.nativa.ui.algebrapoli.OPERACIONES_ALGEBRA_POLI, // fase 27A
            Modulo.PRIMITIVAS to es.rafael.calcnumerica.nativa.ui.primitivas.OPERACIONES_PRIMITIVAS, // fase 27B
            Modulo.EDO_EXACTA to es.rafael.calcnumerica.nativa.ui.edoexacta.OPERACIONES_EDO_EXACTA, // fase 27C
            Modulo.EC_INTEGRAL to es.rafael.calcnumerica.nativa.ui.integralesecuaciones.OPERACIONES_EC_INTEGRAL, // fase 27D
            Modulo.MULTIVARIANTE to es.rafael.calcnumerica.nativa.ui.multivariante.OPERACIONES_MULTIVARIANTE, // fase 27E
            Modulo.COMBINATORIA to es.rafael.calcnumerica.nativa.ui.combinatoria.OPERACIONES_COMBINATORIA, // fase 27F
            Modulo.PROGRAMAS to es.rafael.calcnumerica.nativa.ui.programas.OPERACIONES_PROGRAMAS, // fase 27J
            Modulo.VECTORIAL to es.rafael.calcnumerica.nativa.ui.vectorial.OPERACIONES_VECTORIAL, // fase 25B
            Modulo.COMPLEJA to es.rafael.calcnumerica.nativa.ui.compleja.OPERACIONES_COMPLEJA, // fase 25C
            Modulo.QUE_NUMERO to listOf(MetodoId.RECONOCER_CONSTANTE), // fase 25D
            Modulo.GRAFOS to es.rafael.calcnumerica.nativa.ui.grafos.OPERACIONES_GRAFOS, // fase 25E
            Modulo.RETARDOS to es.rafael.calcnumerica.nativa.ui.retardos.OPERACIONES_RETARDOS, // fase 25F
            Modulo.CAOS to es.rafael.calcnumerica.nativa.ui.caos.OPERACIONES_CAOS, // fase 25G
            Modulo.ELEMENTOS_FINITOS to es.rafael.calcnumerica.nativa.ui.fem.OPERACIONES_EF_2D + MetodoId.FEM_POISSON_1D, // fase 23H
            Modulo.INTEGRALES_MULTIPLES to listOf(MetodoId.MULTI_DOBLE, MetodoId.MULTI_TRIPLE),
            Modulo.GRAFICOS_3D to listOf(MetodoId.GRAF3D_SUPERFICIE, MetodoId.GRAF3D_CURVA, MetodoId.GRAF3D_PARAMETRICA, MetodoId.GRAF3D_REVOLUCION, MetodoId.GRAF3D_IMPLICITA, MetodoId.GRAF3D_CAMPO),
            Modulo.COMPARACIONES to listOf(MetodoId.COMPARACION_METODOS, MetodoId.ANALISIS_SENSIBILIDAD, MetodoId.LABORATORIO_CONVERGENCIA),
        )
    }

    /** Los métodos que no están en ningún menú, con el módulo donde se usan. */
    private val SIN_MENU: Map<MetodoId, Modulo> = mapOf(
        MetodoId.SUMA_COMPENSADA to Modulo.DIAGNOSTICO,
        MetodoId.EVALUAR_EXPRESION to Modulo.CALCULADORA,
        MetodoId.EXPLORADOR_RAICES to Modulo.EXPLORADOR,
        MetodoId.EXPLORADOR_EXTREMOS to Modulo.EXPLORADOR,
        MetodoId.EXPLORADOR_INTERSECCIONES to Modulo.EXPLORADOR,
        MetodoId.MATRICES_THOMAS to Modulo.MATRICES,
        MetodoId.CONVERSOR_UNIDADES to Modulo.CONVERSOR,
        MetodoId.COMA_FLOTANTE to Modulo.COMA_FLOTANTE,
        MetodoId.CUADERNO to Modulo.CUADERNO,
        MetodoId.TABLA_VALORES to Modulo.TABLA_VALORES,
        MetodoId.ITERACION_ORBITA to Modulo.ITERACIONES,
        MetodoId.ITERACION_BIFURCACION to Modulo.ITERACIONES,
        MetodoId.ITERACION_RECURRENCIA to Modulo.ITERACIONES,
        MetodoId.LAPLACE_DIRECTA to Modulo.LAPLACE,
        MetodoId.LAPLACE_TALBOT to Modulo.LAPLACE,
        MetodoId.LAPLACE_STEHFEST to Modulo.LAPLACE,
        MetodoId.SIMB_SIMPLIFICAR to Modulo.SIMPLIFICACION, // fase 22B
        MetodoId.MATRICES_EIG_TRIDIAGONAL to Modulo.MATRICES, // fase 23A (motor sin pantalla propia)
        MetodoId.FIN_OPCIONES to Modulo.FINANZAS, // fase 26P (una operación de Finanzas, que no tiene menú de métodos)
    )

    /** El módulo donde se usa [metodo] (el primero cuyo menú lo tiene). */
    fun moduloDe(metodo: MetodoId): Modulo =
        SIN_MENU[metodo] ?: MENUS.entries.firstOrNull { metodo in it.value }?.key ?: when (metodo.area) {
            Area.ROOTS -> Modulo.RAICES
            Area.DERIV -> Modulo.DERIVADAS
            Area.QUAD -> Modulo.INTEGRALES
            Area.MULTI -> Modulo.INTEGRALES_MULTIPLES
            Area.LINALG -> Modulo.MATRICES
            Area.SPARSE -> Modulo.ALGEBRA_DISPERSA
            Area.NONLINEAR -> Modulo.SISTEMAS
            Area.OPT -> Modulo.OPTIMIZACION
            Area.INTERP -> Modulo.INTERPOLACION
            Area.ODE -> Modulo.EDO
            Area.BVP -> Modulo.CONTORNO
            Area.UNITS -> Modulo.CONVERSOR
            Area.POLY -> Modulo.POLINOMIOS
            Area.STATS -> Modulo.ESTADISTICA
            Area.SERIES -> Modulo.SERIES
            Area.APPROX -> Modulo.APROXIMACION
            Area.SIGNAL -> Modulo.FOURIER
            Area.PDE -> Modulo.EDP
            Area.PHYSICS -> Modulo.SCHRODINGER
            Area.FEM -> Modulo.ELEMENTOS_FINITOS
            Area.BIO -> Modulo.CRECIMIENTO
            Area.COMPLEX -> Modulo.COMPLEJA
            Area.GRAPH -> Modulo.GRAFOS
            Area.CHAOS -> Modulo.CAOS
            Area.EXPR, Area.COMUN -> Modulo.CALCULADORA
        }

    /** El nivel desde el que [metodo] se puede usar: el mayor entre el suyo y el de su módulo. */
    fun efectivo(metodo: MetodoId): Nivel = maxOf(metodo.nivelMinimo, moduloDe(metodo).nivel)

    /** Lo que se añade al pasar de [nivel] al siguiente (para explicarlo en el catálogo y en Ajustes), o vacío si es el último. */
    fun anade(nivel: Nivel): List<Modulo> = Nivel.entries.getOrNull(nivel.ordinal + 1)?.let { s -> Modulo.entries.filter { it.nivel == s } }.orEmpty()
}
