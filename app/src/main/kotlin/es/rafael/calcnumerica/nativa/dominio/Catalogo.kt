package es.rafael.calcnumerica.nativa.dominio

import androidx.annotation.StringRes
import es.rafael.calcnumerica.nativa.R

/** Niveles de uso de SPEC §2 (reversibles; el selector llega en 15A). Cada módulo declara el suyo desde ya. */
enum class Nivel(@StringRes val nombre: Int) {
    SIMPLE(R.string.nivel_simple),
    INTERMEDIO(R.string.nivel_intermedio),
    AVANZADO(R.string.nivel_avanzado),
}

/**
 * Los módulos de la aplicación (catálogo de SPEC §2). [ruta] es su destino de navegación, o `null` si todavía
 * no existe (se muestra «Próximamente»). El reparto por niveles es el aprobado en PLAN.md.
 */
enum class Modulo(val nivel: Nivel, @StringRes val nombre: Int, val ruta: String? = null) {
    CALCULADORA(Nivel.SIMPLE, R.string.mod_calculadora, RUTA_CALCULADORA),
    VARIABLES_FUNCIONES(Nivel.SIMPLE, R.string.mod_variables_funciones, RUTA_VARIABLES),
    RAICES(Nivel.SIMPLE, R.string.mod_raices, RUTA_RAICES),
    DERIVADAS(Nivel.SIMPLE, R.string.mod_derivadas, RUTA_DERIVADAS),
    INTEGRALES(Nivel.SIMPLE, R.string.mod_integrales, RUTA_INTEGRALES),
    GRAFICOS(Nivel.SIMPLE, R.string.mod_graficos, RUTA_GRAFICOS),
    MATRICES(Nivel.SIMPLE, R.string.mod_matrices, RUTA_MATRICES),
    SISTEMAS(Nivel.SIMPLE, R.string.mod_sistemas, RUTA_SISTEMAS),
    INTERPOLACION(Nivel.SIMPLE, R.string.mod_interpolacion, RUTA_INTERPOLACION),
    EXPLORADOR(Nivel.SIMPLE, R.string.mod_explorador),
    CONVERSOR(Nivel.SIMPLE, R.string.mod_conversor, RUTA_CONVERSOR),
    OPTIMIZACION(Nivel.INTERMEDIO, R.string.mod_optimizacion, RUTA_OPTIMIZACION),
    EDO(Nivel.INTERMEDIO, R.string.mod_edo, RUTA_EDO),
    CONTORNO(Nivel.INTERMEDIO, R.string.mod_contorno, RUTA_CONTORNO),
    INTEGRALES_MULTIPLES(Nivel.INTERMEDIO, R.string.mod_integrales_multiples, RUTA_MULTIPLES),
    GRAFICOS_AVANZADOS(Nivel.INTERMEDIO, R.string.mod_graficos_avanzados),
    PROYECTOS(Nivel.INTERMEDIO, R.string.mod_proyectos, RUTA_PROYECTOS),
    CUADERNO(Nivel.INTERMEDIO, R.string.mod_cuaderno, RUTA_CUADERNO),
    PARAMETROS(Nivel.INTERMEDIO, R.string.mod_parametros),
    COMPARACIONES(Nivel.INTERMEDIO, R.string.mod_comparaciones, RUTA_COMPARACIONES),
    LABORATORIOS(Nivel.AVANZADO, R.string.mod_laboratorios, RUTA_LABORATORIO),
    ALGEBRA_MAS(Nivel.AVANZADO, R.string.mod_algebra_mas, RUTA_ALGEBRA_MAS),
    ALGEBRA_DISPERSA(Nivel.AVANZADO, R.string.mod_algebra_dispersa, RUTA_ALGEBRA_DISPERSA),
    GRAFICOS_3D(Nivel.AVANZADO, R.string.mod_graficos_3d, RUTA_GRAFICOS_3D),
    ESPECIALIZADOS(Nivel.AVANZADO, R.string.mod_especializados),
    PRACTICAS(Nivel.AVANZADO, R.string.mod_practicas, RUTA_PRACTICAS),
    MODO_DOCENTE(Nivel.AVANZADO, R.string.mod_modo_docente, RUTA_DOCENTE),
    DIAGNOSTICO(Nivel.AVANZADO, R.string.mod_diagnostico, RUTA_DIAGNOSTICO);

    val disponible: Boolean get() = ruta != null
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
const val RUTA_CUADERNO = "cuaderno"
const val RUTA_COMPARACIONES = "comparaciones"
const val RUTA_DOCENTE = "docente"
const val RUTA_PRACTICAS = "practicas"
