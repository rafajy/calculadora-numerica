package es.rafael.calcnumerica.nativa.dominio

import androidx.annotation.StringRes
import es.rafael.calcnumerica.core.common.Nivel
import es.rafael.calcnumerica.nativa.R

/** El nombre visible de un nivel de uso (SPEC §2). */
@StringRes
fun Nivel.nombreRes(): Int = when (this) {
    Nivel.SIMPLE -> R.string.nivel_simple
    Nivel.INTERMEDIO -> R.string.nivel_intermedio
    Nivel.AVANZADO -> R.string.nivel_avanzado
}

/**
 * Los módulos de la aplicación (catálogo de SPEC §2), con su [nivel] de uso, su [nombre], una [descripcion] de una línea y su [ruta] de
 * navegación. Explorador, gráficos avanzados y parámetros son partes del módulo Gráficos (abren Gráficos); los métodos especializados viven en
 * sus módulos y tienen una página que los reúne. El reparto por niveles es el aprobado en PLAN.md (y lo comprueba `NivelesTest`).
 */
enum class Modulo(val nivel: Nivel, @StringRes val nombre: Int, val ruta: String, @StringRes val descripcion: Int) {
    CALCULADORA(Nivel.SIMPLE, R.string.mod_calculadora, RUTA_CALCULADORA, R.string.mod_calculadora_desc),
    VARIABLES_FUNCIONES(Nivel.SIMPLE, R.string.mod_variables_funciones, RUTA_VARIABLES, R.string.mod_variables_funciones_desc),
    RAICES(Nivel.SIMPLE, R.string.mod_raices, RUTA_RAICES, R.string.mod_raices_desc),
    DERIVADAS(Nivel.SIMPLE, R.string.mod_derivadas, RUTA_DERIVADAS, R.string.mod_derivadas_desc),
    INTEGRALES(Nivel.SIMPLE, R.string.mod_integrales, RUTA_INTEGRALES, R.string.mod_integrales_desc),
    GRAFICOS(Nivel.SIMPLE, R.string.mod_graficos, RUTA_GRAFICOS, R.string.mod_graficos_desc),
    MATRICES(Nivel.SIMPLE, R.string.mod_matrices, RUTA_MATRICES, R.string.mod_matrices_desc),
    SISTEMAS(Nivel.SIMPLE, R.string.mod_sistemas, RUTA_SISTEMAS, R.string.mod_sistemas_desc),
    INTERPOLACION(Nivel.SIMPLE, R.string.mod_interpolacion, RUTA_INTERPOLACION, R.string.mod_interpolacion_desc),
    POLINOMIOS(Nivel.SIMPLE, R.string.mod_polinomios, RUTA_POLINOMIOS, R.string.mod_polinomios_desc),
    ESTADISTICA(Nivel.SIMPLE, R.string.mod_estadistica, RUTA_ESTADISTICA, R.string.mod_estadistica_desc),
    TABLA_VALORES(Nivel.SIMPLE, R.string.mod_tabla_valores, RUTA_TABLA_VALORES, R.string.mod_tabla_valores_desc),
    EXPLORADOR(Nivel.SIMPLE, R.string.mod_explorador, RUTA_GRAFICOS, R.string.mod_explorador_desc),
    CONVERSOR(Nivel.SIMPLE, R.string.mod_conversor, RUTA_CONVERSOR, R.string.mod_conversor_desc),
    /** Fase 21C: teoría de números con enteros de cualquier tamaño. */
    ENTEROS(Nivel.SIMPLE, R.string.mod_enteros, RUTA_ENTEROS, R.string.mod_enteros_desc),
    /** Fase 21D: laboratorio de coma flotante. */
    COMA_FLOTANTE(Nivel.SIMPLE, R.string.mod_coma_flotante, RUTA_COMA_FLOTANTE, R.string.mod_coma_flotante_desc),
    /** Fase 21F: matemática financiera. */
    FINANZAS(Nivel.SIMPLE, R.string.mod_finanzas, RUTA_FINANZAS, R.string.mod_finanzas_desc),
    /** Fase 21G: áreas, volúmenes, longitudes, curvatura, centroides y sumas de Riemann. */
    APLICACIONES_INTEGRAL(Nivel.SIMPLE, R.string.mod_aplicaciones_integral, RUTA_APLICACIONES_INTEGRAL, R.string.mod_aplicaciones_integral_desc),
    /** Fase 21H: Gauss–Jordan exacto paso a paso. */
    ALGEBRA_EXACTA(Nivel.SIMPLE, R.string.mod_algebra_exacta, RUTA_ALGEBRA_EXACTA, R.string.mod_algebra_exacta_desc),
    /** Fase 21I: ajuste de reacciones, masas molares y reactivo limitante. */
    ESTEQUIOMETRIA(Nivel.SIMPLE, R.string.mod_estequiometria, RUTA_ESTEQUIOMETRIA, R.string.mod_estequiometria_desc),
    /** Fase 22B: simplificación algebraica con equivalencia local. */
    SIMPLIFICACION(Nivel.INTERMEDIO, R.string.mod_simplificacion, RUTA_SIMPLIFICACION, R.string.mod_simplificacion_desc),
    OPTIMIZACION(Nivel.INTERMEDIO, R.string.mod_optimizacion, RUTA_OPTIMIZACION, R.string.mod_optimizacion_desc),
    EDO(Nivel.INTERMEDIO, R.string.mod_edo, RUTA_EDO, R.string.mod_edo_desc),
    CONTORNO(Nivel.INTERMEDIO, R.string.mod_contorno, RUTA_CONTORNO, R.string.mod_contorno_desc),
    INTEGRALES_MULTIPLES(Nivel.INTERMEDIO, R.string.mod_integrales_multiples, RUTA_MULTIPLES, R.string.mod_integrales_multiples_desc),
    SERIES(Nivel.INTERMEDIO, R.string.mod_series, RUTA_SERIES, R.string.mod_series_desc),
    ITERACIONES(Nivel.INTERMEDIO, R.string.mod_iteraciones, RUTA_ITERACIONES, R.string.mod_iteraciones_desc),
    APROXIMACION(Nivel.INTERMEDIO, R.string.mod_aproximacion, RUTA_APROXIMACION, R.string.mod_aproximacion_desc),
    FOURIER(Nivel.INTERMEDIO, R.string.mod_fourier, RUTA_FOURIER, R.string.mod_fourier_desc),
    /** Fase 23E: osciladores acoplados y modos normales. */
    OSCILADORES(Nivel.INTERMEDIO, R.string.mod_osciladores, RUTA_OSCILADORES, R.string.mod_osciladores_desc),
    /** Fase 23F: gravitación de N cuerpos. */
    ORBITAL(Nivel.INTERMEDIO, R.string.mod_orbital, RUTA_ORBITAL, R.string.mod_orbital_desc),
    /** Fase 24A: circuitos eléctricos lineales. */
    CIRCUITOS(Nivel.INTERMEDIO, R.string.mod_circuitos, RUTA_CIRCUITOS, R.string.mod_circuitos_desc),
    /** Fase 24B: transferencia de calor física y radiación. */
    CALOR_FISICO(Nivel.INTERMEDIO, R.string.mod_calor_fisico, RUTA_CALOR_FISICO, R.string.mod_calor_fisico_desc),
    /** Fase 26D: péndulo exacto, doble péndulo y proyectiles. */
    MECANICA(Nivel.INTERMEDIO, R.string.mod_mecanica, RUTA_MECANICA, R.string.mod_mecanica_desc),
    /** Fase 26E: electrostática y magnetostática en el plano. */
    ELECTROSTATICA(Nivel.INTERMEDIO, R.string.mod_electrostatica, RUTA_ELECTROSTATICA, R.string.mod_electrostatica_desc),
    /** Fase 26J: Schrödinger dependiente del tiempo. */
    SCHRODINGER_TIEMPO(Nivel.AVANZADO, R.string.mod_schrodinger_tiempo, RUTA_SCHRODINGER_TIEMPO, R.string.mod_schrodinger_tiempo_desc),
    /** Fase 26N: fluidos en tuberías. */
    TUBERIAS(Nivel.INTERMEDIO, R.string.mod_tuberias, RUTA_TUBERIAS, R.string.mod_tuberias_desc),
    /** Fase 24C: crecimiento poblacional y ajuste de modelos. */
    CRECIMIENTO(Nivel.INTERMEDIO, R.string.mod_crecimiento, RUTA_CRECIMIENTO, R.string.mod_crecimiento_desc),
    /** Fase 24E: ecología de dos especies. */
    ECOLOGIA(Nivel.INTERMEDIO, R.string.mod_ecologia, RUTA_ECOLOGIA, R.string.mod_ecologia_desc),
    /** Fase 24F: modelos epidemiológicos (con el motor de reacciones de la 24D). */
    EPIDEMIAS(Nivel.INTERMEDIO, R.string.mod_epidemias, RUTA_EPIDEMIAS, R.string.mod_epidemias_desc),
    /** Fase 26G: genética de poblaciones. */
    GENETICA(Nivel.INTERMEDIO, R.string.mod_genetica, RUTA_GENETICA, R.string.mod_genetica_desc),
    /** Fase 26H: neuronas excitables. */
    NEURONAS(Nivel.AVANZADO, R.string.mod_neuronas, RUTA_NEURONAS, R.string.mod_neuronas_desc),
    /** Fase 26C: cinética enzimática y dosis-respuesta. */
    ENZIMAS(Nivel.SIMPLE, R.string.mod_enzimas, RUTA_ENZIMAS, R.string.mod_enzimas_desc),
    /** Fase 26F: equilibrio ácido-base y valoraciones. */
    ACIDO_BASE(Nivel.INTERMEDIO, R.string.mod_acido_base, RUTA_ACIDO_BASE, R.string.mod_acido_base_desc),
    /** Fase 26A: farmacocinética de compartimentos. */
    FARMACOCINETICA(Nivel.INTERMEDIO, R.string.mod_farmacocinetica, RUTA_FARMACOCINETICA, R.string.mod_farmacocinetica_desc),
    /** Fase 26O: cinética química y redes de reacciones. */
    CINETICA_QUIMICA(Nivel.AVANZADO, R.string.mod_cinetica_quimica, RUTA_CINETICA_QUIMICA, R.string.mod_cinetica_quimica_desc),
    /** Fase 26K: óptica geométrica y ondulatoria. */
    OPTICA(Nivel.INTERMEDIO, R.string.mod_optica, RUTA_OPTICA, R.string.mod_optica_desc),
    /** Fase 26L: termodinámica de gases reales y ciclos. */
    TERMODINAMICA(Nivel.INTERMEDIO, R.string.mod_termodinamica, RUTA_TERMODINAMICA, R.string.mod_termodinamica_desc),
    /** Fase 26I: reacción-difusión y patrones de Turing. */
    REACCION_DIFUSION(Nivel.AVANZADO, R.string.mod_reaccion_difusion, RUTA_REACCION_DIFUSION, R.string.mod_reaccion_difusion_desc),
    /** Fase 26M: física estadística por Monte Carlo. */
    FISICA_ESTADISTICA(Nivel.AVANZADO, R.string.mod_fisica_estadistica, RUTA_FISICA_ESTADISTICA, R.string.mod_fisica_estadistica_desc),
    EDP(Nivel.AVANZADO, R.string.mod_edp, RUTA_EDP, R.string.mod_edp_desc),
    LAPLACE(Nivel.AVANZADO, R.string.mod_laplace, RUTA_LAPLACE, R.string.mod_laplace_desc),
    /** Fase 23B: autovalores de Sturm–Liouville. */
    STURM_LIOUVILLE(Nivel.AVANZADO, R.string.mod_sturm_liouville, RUTA_STURM_LIOUVILLE, R.string.mod_sturm_liouville_desc),
    /** Fase 23C: estados ligados de la ecuación de Schrödinger 1D. */
    SCHRODINGER(Nivel.AVANZADO, R.string.mod_schrodinger, RUTA_SCHRODINGER, R.string.mod_schrodinger_desc),
    /** Fase 23H: elementos finitos 1D y 2D (con las mallas de la 23G). */
    ELEMENTOS_FINITOS(Nivel.AVANZADO, R.string.mod_elementos_finitos, RUTA_ELEMENTOS_FINITOS, R.string.mod_elementos_finitos_desc),
    /** Fases 24G y 24H: rejillas, autómatas y tejidos. */
    TEJIDO(Nivel.AVANZADO, R.string.mod_tejido, RUTA_TEJIDO, R.string.mod_tejido_desc),
    /** Fase 25F: ecuaciones con retardo y estocásticas. */
    RETARDOS(Nivel.AVANZADO, R.string.mod_retardos, RUTA_RETARDOS, R.string.mod_retardos_desc),
    /** Fase 25G: caos y fractales. */
    CAOS(Nivel.AVANZADO, R.string.mod_caos, RUTA_CAOS, R.string.mod_caos_desc),
    /** Fase 25C: variable compleja. */
    COMPLEJA(Nivel.AVANZADO, R.string.mod_compleja, RUTA_COMPLEJA, R.string.mod_compleja_desc),
    /** Fase 25D: reconocimiento de constantes. */
    QUE_NUMERO(Nivel.INTERMEDIO, R.string.mod_que_numero, RUTA_QUE_NUMERO, R.string.mod_que_numero_desc),
    /** Fase 25E: grafos y cadenas de Markov. */
    GRAFOS(Nivel.INTERMEDIO, R.string.mod_grafos, RUTA_GRAFOS, R.string.mod_grafos_desc),
    /** Fase 27A. */
    ALGEBRA_POLI(Nivel.INTERMEDIO, R.string.mod_algebra_poli, RUTA_ALGEBRA_POLI, R.string.mod_algebra_poli_desc),
    /** Fase 27B. */
    PRIMITIVAS(Nivel.AVANZADO, R.string.mod_primitivas, RUTA_PRIMITIVAS, R.string.mod_primitivas_desc),
    /** Fase 27C. */
    EDO_EXACTA(Nivel.AVANZADO, R.string.mod_edo_exacta, RUTA_EDO_EXACTA, R.string.mod_edo_exacta_desc),
    /** Fase 27D. */
    EC_INTEGRAL(Nivel.AVANZADO, R.string.mod_ec_integral, RUTA_EC_INTEGRAL, R.string.mod_ec_integral_desc),
    /** Fase 27E. */
    MULTIVARIANTE(Nivel.AVANZADO, R.string.mod_multivariante, RUTA_MULTIVARIANTE, R.string.mod_multivariante_desc),
    /** Fase 27F. */
    COMBINATORIA(Nivel.AVANZADO, R.string.mod_combinatoria, RUTA_COMBINATORIA, R.string.mod_combinatoria_desc),
    /** Fase 27J. */
    PROGRAMAS(Nivel.AVANZADO, R.string.mod_programas, RUTA_PROGRAMAS, R.string.mod_programas_desc),
    /** Fase 25B: cálculo vectorial. */
    VECTORIAL(Nivel.INTERMEDIO, R.string.mod_vectorial, RUTA_VECTORIAL, R.string.mod_vectorial_desc),
    GRAFICOS_AVANZADOS(Nivel.INTERMEDIO, R.string.mod_graficos_avanzados, RUTA_GRAFICOS, R.string.mod_graficos_avanzados_desc),
    PROYECTOS(Nivel.INTERMEDIO, R.string.mod_proyectos, RUTA_PROYECTOS, R.string.mod_proyectos_desc),
    CUADERNO(Nivel.INTERMEDIO, R.string.mod_cuaderno, RUTA_CUADERNO, R.string.mod_cuaderno_desc),
    PARAMETROS(Nivel.INTERMEDIO, R.string.mod_parametros, RUTA_GRAFICOS, R.string.mod_parametros_desc),
    COMPARACIONES(Nivel.INTERMEDIO, R.string.mod_comparaciones, RUTA_COMPARACIONES, R.string.mod_comparaciones_desc),
    LABORATORIOS(Nivel.AVANZADO, R.string.mod_laboratorios, RUTA_LABORATORIO, R.string.mod_laboratorios_desc),
    ALGEBRA_MAS(Nivel.AVANZADO, R.string.mod_algebra_mas, RUTA_ALGEBRA_MAS, R.string.mod_algebra_mas_desc),
    ALGEBRA_DISPERSA(Nivel.AVANZADO, R.string.mod_algebra_dispersa, RUTA_ALGEBRA_DISPERSA, R.string.mod_algebra_dispersa_desc),
    GRAFICOS_3D(Nivel.AVANZADO, R.string.mod_graficos_3d, RUTA_GRAFICOS_3D, R.string.mod_graficos_3d_desc),
    ESPECIALIZADOS(Nivel.AVANZADO, R.string.mod_especializados, RUTA_ESPECIALIZADOS, R.string.mod_especializados_desc),
    PRACTICAS(Nivel.AVANZADO, R.string.mod_practicas, RUTA_PRACTICAS, R.string.mod_practicas_desc),
    MODO_DOCENTE(Nivel.AVANZADO, R.string.mod_modo_docente, RUTA_DOCENTE, R.string.mod_modo_docente_desc),
    DIAGNOSTICO(Nivel.AVANZADO, R.string.mod_diagnostico, RUTA_DIAGNOSTICO, R.string.mod_diagnostico_desc),
}

const val RUTA_CALCULADORA = "calculadora"
const val RUTA_DIAGNOSTICO = "diagnostico"
const val RUTA_VARIABLES = "variables_funciones"
const val RUTA_PROYECTOS = "proyectos"
const val RUTA_RAICES = "raices"
const val RUTA_DERIVADAS = "derivadas"
const val RUTA_INTEGRALES = "integrales"
const val RUTA_LABORATORIO = "laboratorio_raices"
const val RUTA_GRAFICOS = "graficos"
const val RUTA_MATRICES = "matrices"
const val RUTA_ALGEBRA_MAS = "algebra_mas"
const val RUTA_SISTEMAS = "sistemas"
const val RUTA_ALGEBRA_DISPERSA = "algebra_dispersa"
const val RUTA_NO_LINEALES = "no_lineales"
const val RUTA_OPTIMIZACION = "optimizacion"
const val RUTA_INTERPOLACION = "interpolacion"
const val RUTA_EDO = "edo"
const val RUTA_CONTORNO = "contorno"
const val RUTA_MULTIPLES = "integrales_multiples"
const val RUTA_GRAFICOS_3D = "graficos_3d"
const val RUTA_CONVERSOR = "conversor"
const val RUTA_POLINOMIOS = "polinomios"
const val RUTA_ESTADISTICA = "estadistica"
const val RUTA_SERIES = "series"
const val RUTA_TABLA_VALORES = "tabla_valores"
const val RUTA_ITERACIONES = "iteraciones"
const val RUTA_LAPLACE = "laplace"
const val RUTA_STURM_LIOUVILLE = "sturm_liouville"
const val RUTA_SCHRODINGER = "schrodinger"
const val RUTA_OSCILADORES = "osciladores"
const val RUTA_ORBITAL = "mecanica_orbital"
const val RUTA_CIRCUITOS = "circuitos"
const val RUTA_MECANICA = "mecanica"
const val RUTA_ELECTROSTATICA = "electrostatica"
const val RUTA_GENETICA = "genetica_poblaciones"
const val RUTA_NEURONAS = "neuronas"
const val RUTA_SCHRODINGER_TIEMPO = "schrodinger_tiempo"
const val RUTA_TUBERIAS = "tuberias"
const val RUTA_FISICA_ESTADISTICA = "fisica_estadistica"
const val RUTA_REACCION_DIFUSION = "reaccion_difusion"
const val RUTA_TERMODINAMICA = "termodinamica"
const val RUTA_OPTICA = "optica"
const val RUTA_CINETICA_QUIMICA = "cinetica_quimica"
const val RUTA_FARMACOCINETICA = "farmacocinetica"
const val RUTA_ACIDO_BASE = "acido_base"
const val RUTA_ENZIMAS = "cinetica_enzimatica"
const val RUTA_CALOR_FISICO = "calor_fisico"
const val RUTA_CRECIMIENTO = "crecimiento"
const val RUTA_ECOLOGIA = "ecologia"
const val RUTA_EPIDEMIAS = "epidemias"
const val RUTA_TEJIDO = "automatas_tejidos"
const val RUTA_VECTORIAL = "vectorial"
const val RUTA_PROGRAMAS = "programas"
const val RUTA_COMBINATORIA = "combinatoria"
const val RUTA_MULTIVARIANTE = "multivariante"
const val RUTA_EC_INTEGRAL = "ecuaciones_integrales"
const val RUTA_EDO_EXACTA = "edo_exacta"
const val RUTA_PRIMITIVAS = "primitivas"
const val RUTA_ALGEBRA_POLI = "algebra_polinomios"
const val RUTA_COMPLEJA = "variable_compleja"
const val RUTA_QUE_NUMERO = "que_numero"
const val RUTA_GRAFOS = "grafos_markov"
const val RUTA_RETARDOS = "retardos_ede"
const val RUTA_CAOS = "caos_fractales"
const val RUTA_ELEMENTOS_FINITOS = "elementos_finitos"
const val RUTA_ENTEROS = "enteros"
const val RUTA_COMA_FLOTANTE = "coma_flotante"
const val RUTA_FINANZAS = "finanzas"
const val RUTA_APLICACIONES_INTEGRAL = "aplicaciones_integral"
const val RUTA_ALGEBRA_EXACTA = "algebra_exacta"
const val RUTA_ESTEQUIOMETRIA = "estequiometria"
const val RUTA_SIMPLIFICACION = "simplificacion"
const val RUTA_APROXIMACION = "aproximacion"
const val RUTA_FOURIER = "fourier"
const val RUTA_EDP = "edp_parciales"
const val RUTA_CUADERNO = "cuaderno"
const val RUTA_COMPARACIONES = "comparaciones"
const val RUTA_DOCENTE = "docente"
const val RUTA_PRACTICAS = "practicas"
const val RUTA_ESPECIALIZADOS = "especializados"
const val RUTA_AJUSTES = "ajustes"
const val RUTA_AYUDA = "ayuda"
