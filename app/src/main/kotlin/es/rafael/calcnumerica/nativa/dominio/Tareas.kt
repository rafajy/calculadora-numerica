package es.rafael.calcnumerica.nativa.dominio

import androidx.annotation.StringRes
import es.rafael.calcnumerica.nativa.R

/**
 * Fase 30C (usabilidad, decisión D5): la tarea de cada módulo en palabras llanas («Calcula el área bajo una curva»). Va siempre junto a los métodos
 * ([Modulo.descripcion]): el lenguaje de tarea acompaña al técnico, no lo sustituye.
 */
@get:StringRes
val Modulo.tarea: Int
    get() = when (this) {
        Modulo.CALCULADORA -> R.string.tarea_calculadora
        Modulo.VARIABLES_FUNCIONES -> R.string.tarea_variables_funciones
        Modulo.RAICES -> R.string.tarea_raices
        Modulo.DERIVADAS -> R.string.tarea_derivadas
        Modulo.INTEGRALES -> R.string.tarea_integrales
        Modulo.GRAFICOS -> R.string.tarea_graficos
        Modulo.MATRICES -> R.string.tarea_matrices
        Modulo.SISTEMAS -> R.string.tarea_sistemas
        Modulo.INTERPOLACION -> R.string.tarea_interpolacion
        Modulo.POLINOMIOS -> R.string.tarea_polinomios
        Modulo.ESTADISTICA -> R.string.tarea_estadistica
        Modulo.TABLA_VALORES -> R.string.tarea_tabla_valores
        Modulo.EXPLORADOR -> R.string.tarea_explorador
        Modulo.CONVERSOR -> R.string.tarea_conversor
        Modulo.ENTEROS -> R.string.tarea_enteros
        Modulo.COMA_FLOTANTE -> R.string.tarea_coma_flotante
        Modulo.FINANZAS -> R.string.tarea_finanzas
        Modulo.APLICACIONES_INTEGRAL -> R.string.tarea_aplicaciones_integral
        Modulo.ALGEBRA_EXACTA -> R.string.tarea_algebra_exacta
        Modulo.ESTEQUIOMETRIA -> R.string.tarea_estequiometria
        Modulo.SIMPLIFICACION -> R.string.tarea_simplificacion
        Modulo.OPTIMIZACION -> R.string.tarea_optimizacion
        Modulo.EDO -> R.string.tarea_edo
        Modulo.CONTORNO -> R.string.tarea_contorno
        Modulo.INTEGRALES_MULTIPLES -> R.string.tarea_integrales_multiples
        Modulo.SERIES -> R.string.tarea_series
        Modulo.ITERACIONES -> R.string.tarea_iteraciones
        Modulo.APROXIMACION -> R.string.tarea_aproximacion
        Modulo.FOURIER -> R.string.tarea_fourier
        Modulo.OSCILADORES -> R.string.tarea_osciladores
        Modulo.ORBITAL -> R.string.tarea_orbital
        Modulo.CIRCUITOS -> R.string.tarea_circuitos
        Modulo.CALOR_FISICO -> R.string.tarea_calor_fisico
        Modulo.MECANICA -> R.string.tarea_mecanica
        Modulo.ELECTROSTATICA -> R.string.tarea_electrostatica
        Modulo.SCHRODINGER_TIEMPO -> R.string.tarea_schrodinger_tiempo
        Modulo.TUBERIAS -> R.string.tarea_tuberias
        Modulo.CRECIMIENTO -> R.string.tarea_crecimiento
        Modulo.ECOLOGIA -> R.string.tarea_ecologia
        Modulo.EPIDEMIAS -> R.string.tarea_epidemias
        Modulo.GENETICA -> R.string.tarea_genetica
        Modulo.NEURONAS -> R.string.tarea_neuronas
        Modulo.ENZIMAS -> R.string.tarea_enzimas
        Modulo.ACIDO_BASE -> R.string.tarea_acido_base
        Modulo.FARMACOCINETICA -> R.string.tarea_farmacocinetica
        Modulo.CINETICA_QUIMICA -> R.string.tarea_cinetica_quimica
        Modulo.OPTICA -> R.string.tarea_optica
        Modulo.TERMODINAMICA -> R.string.tarea_termodinamica
        Modulo.REACCION_DIFUSION -> R.string.tarea_reaccion_difusion
        Modulo.FISICA_ESTADISTICA -> R.string.tarea_fisica_estadistica
        Modulo.EDP -> R.string.tarea_edp
        Modulo.LAPLACE -> R.string.tarea_laplace
        Modulo.STURM_LIOUVILLE -> R.string.tarea_sturm_liouville
        Modulo.SCHRODINGER -> R.string.tarea_schrodinger
        Modulo.ELEMENTOS_FINITOS -> R.string.tarea_elementos_finitos
        Modulo.TEJIDO -> R.string.tarea_tejido
        Modulo.RETARDOS -> R.string.tarea_retardos
        Modulo.CAOS -> R.string.tarea_caos
        Modulo.COMPLEJA -> R.string.tarea_compleja
        Modulo.QUE_NUMERO -> R.string.tarea_que_numero
        Modulo.GRAFOS -> R.string.tarea_grafos
        Modulo.ALGEBRA_POLI -> R.string.tarea_algebra_poli
        Modulo.PRIMITIVAS -> R.string.tarea_primitivas
        Modulo.EDO_EXACTA -> R.string.tarea_edo_exacta
        Modulo.EC_INTEGRAL -> R.string.tarea_ec_integral
        Modulo.MULTIVARIANTE -> R.string.tarea_multivariante
        Modulo.COMBINATORIA -> R.string.tarea_combinatoria
        Modulo.PROGRAMAS -> R.string.tarea_programas
        Modulo.VECTORIAL -> R.string.tarea_vectorial
        Modulo.GRAFICOS_AVANZADOS -> R.string.tarea_graficos_avanzados
        Modulo.PROYECTOS -> R.string.tarea_proyectos
        Modulo.CUADERNO -> R.string.tarea_cuaderno
        Modulo.PARAMETROS -> R.string.tarea_parametros
        Modulo.COMPARACIONES -> R.string.tarea_comparaciones
        Modulo.LABORATORIOS -> R.string.tarea_laboratorios
        Modulo.ALGEBRA_MAS -> R.string.tarea_algebra_mas
        Modulo.ALGEBRA_DISPERSA -> R.string.tarea_algebra_dispersa
        Modulo.GRAFICOS_3D -> R.string.tarea_graficos_3d
        Modulo.ESPECIALIZADOS -> R.string.tarea_especializados
        Modulo.PRACTICAS -> R.string.tarea_practicas
        Modulo.MODO_DOCENTE -> R.string.tarea_modo_docente
        Modulo.DIAGNOSTICO -> R.string.tarea_diagnostico
    }

/** El nombre de la cadena de [tarea] en strings.xml (`tarea_<módulo>`), para las pruebas. */
val Modulo.claveTarea: String get() = "tarea_" + name.lowercase()
