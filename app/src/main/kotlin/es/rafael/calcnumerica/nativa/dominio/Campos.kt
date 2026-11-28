package es.rafael.calcnumerica.nativa.dominio

import androidx.annotation.StringRes
import es.rafael.calcnumerica.nativa.R

/**
 * Fase 29B: los 21 campos del catálogo, en el orden de la tabla aprobada (PLAN.md, fase 29), cada uno con su color de acento (claro y oscuro, en
 * ARGB) y sus módulos en ese orden. Todo módulo está en exactamente un campo y ningún campo tiene uno solo (lo comprueba `CamposTest`).
 */
enum class Campo(@StringRes val nombre: Int, val colorClaro: Long, val colorOscuro: Long, val modulos: List<Modulo>) {
    NUMEROS(R.string.campo_numeros, 0xFF29538E, 0xFF98B7E1, listOf(Modulo.CALCULADORA, Modulo.VARIABLES_FUNCIONES, Modulo.CONVERSOR, Modulo.COMA_FLOTANTE, Modulo.QUE_NUMERO)),
    DISCRETA(R.string.campo_discreta, 0xFF29378E, 0xFF98A2E1, listOf(Modulo.ENTEROS, Modulo.COMBINATORIA, Modulo.GRAFOS)),
    ALGEBRA(R.string.campo_algebra, 0xFF39298E, 0xFFA498E1, listOf(Modulo.POLINOMIOS, Modulo.ALGEBRA_POLI, Modulo.SIMPLIFICACION)),
    ALGEBRA_LINEAL(R.string.campo_algebra_lineal, 0xFF56298E, 0xFFB898E1, listOf(Modulo.MATRICES, Modulo.SISTEMAS, Modulo.ALGEBRA_EXACTA, Modulo.ALGEBRA_MAS, Modulo.ALGEBRA_DISPERSA)),
    CALCULO(R.string.campo_calculo, 0xFF73298E, 0xFFCD98E1, listOf(Modulo.DERIVADAS, Modulo.INTEGRALES, Modulo.APLICACIONES_INTEGRAL, Modulo.PRIMITIVAS, Modulo.SERIES, Modulo.TABLA_VALORES)),
    NO_LINEALES(R.string.campo_no_lineales, 0xFF8E298D, 0xFFE198E0, listOf(Modulo.RAICES, Modulo.OPTIMIZACION)),
    VARIAS_VARIABLES(R.string.campo_varias_variables, 0xFF8E2970, 0xFFE198CB, listOf(Modulo.INTEGRALES_MULTIPLES, Modulo.VECTORIAL, Modulo.COMPLEJA)),
    APROXIMACION(R.string.campo_aproximacion, 0xFF8E2953, 0xFFE198B7, listOf(Modulo.INTERPOLACION, Modulo.APROXIMACION, Modulo.FOURIER, Modulo.LAPLACE)),
    EDO(R.string.campo_edo, 0xFF8E2937, 0xFFE198A2, listOf(Modulo.EDO, Modulo.EDO_EXACTA, Modulo.CONTORNO, Modulo.STURM_LIOUVILLE, Modulo.RETARDOS)),
    EDP(R.string.campo_edp, 0xFF8E3929, 0xFFE1A498, listOf(Modulo.EDP, Modulo.ELEMENTOS_FINITOS, Modulo.EC_INTEGRAL)),
    DINAMICOS(R.string.campo_dinamicos, 0xFF8E5629, 0xFFE1B898, listOf(Modulo.ITERACIONES, Modulo.CAOS)),
    ESTADISTICA(R.string.campo_estadistica, 0xFF8E7329, 0xFFE1CD98, listOf(Modulo.ESTADISTICA, Modulo.MULTIVARIANTE, Modulo.FINANZAS)),
    VISUALIZACION(R.string.campo_visualizacion, 0xFF8D8E29, 0xFFE0E198, listOf(Modulo.GRAFICOS, Modulo.EXPLORADOR, Modulo.GRAFICOS_AVANZADOS, Modulo.PARAMETROS, Modulo.GRAFICOS_3D)),
    MECANICA(R.string.campo_mecanica, 0xFF708E29, 0xFFCBE198, listOf(Modulo.MECANICA, Modulo.OSCILADORES, Modulo.ORBITAL, Modulo.FISICA_ESTADISTICA)),
    ELECTROMAGNETISMO(R.string.campo_electromagnetismo, 0xFF538E29, 0xFFB7E198, listOf(Modulo.CIRCUITOS, Modulo.ELECTROSTATICA, Modulo.OPTICA)),
    CUANTICA(R.string.campo_cuantica, 0xFF378E29, 0xFFA2E198, listOf(Modulo.SCHRODINGER, Modulo.SCHRODINGER_TIEMPO)),
    QUIMICA(R.string.campo_quimica, 0xFF298E39, 0xFF98E1A4, listOf(Modulo.ESTEQUIOMETRIA, Modulo.CALOR_FISICO, Modulo.TUBERIAS, Modulo.ACIDO_BASE, Modulo.CINETICA_QUIMICA, Modulo.TERMODINAMICA)),
    POBLACIONES(R.string.campo_poblaciones, 0xFF298E56, 0xFF98E1B8, listOf(Modulo.CRECIMIENTO, Modulo.ECOLOGIA, Modulo.GENETICA, Modulo.EPIDEMIAS)),
    NEUROCIENCIA(R.string.campo_neurociencia, 0xFF298E73, 0xFF98E1CD, listOf(Modulo.NEURONAS, Modulo.TEJIDO, Modulo.ENZIMAS, Modulo.FARMACOCINETICA, Modulo.REACCION_DIFUSION)),
    HERRAMIENTAS(R.string.campo_herramientas, 0xFF298D8E, 0xFF98E0E1, listOf(Modulo.PROYECTOS, Modulo.CUADERNO, Modulo.PROGRAMAS, Modulo.COMPARACIONES, Modulo.LABORATORIOS, Modulo.ESPECIALIZADOS, Modulo.DIAGNOSTICO)),
    DOCENCIA(R.string.campo_docencia, 0xFF29708E, 0xFF98CBE1, listOf(Modulo.PRACTICAS, Modulo.MODO_DOCENTE));

    companion object {
        /** El campo de [modulo]. */
        fun de(modulo: Modulo): Campo = entries.first { modulo in it.modulos }
    }
}

/**
 * Fase 29B: los módulos recientes y favoritos del catálogo (por proyecto). Se guardan como los nombres de los módulos separados por comas; un nombre
 * que ya no existe (de una versión anterior) se omite.
 */
object CatalogoPersonal {
    /** Cuántos recientes se muestran. */
    const val RECIENTES = 4

    fun leer(texto: String?): List<Modulo> =
        texto.orEmpty().split(',').mapNotNull { n -> Modulo.entries.firstOrNull { it.name == n.trim() } }.distinct()

    fun escribir(modulos: Collection<Modulo>): String = modulos.joinToString(",") { it.name }

    /** [modulo] pasa a ser el más reciente (sin repetir), y se quedan los [RECIENTES] últimos. La calculadora no cuenta: es la pantalla principal. */
    fun anadirReciente(recientes: List<Modulo>, modulo: Modulo): List<Modulo> =
        if (modulo == Modulo.CALCULADORA) recientes else (listOf(modulo) + recientes.filter { it != modulo }).take(RECIENTES)

    /** Añade [modulo] a los favoritos o lo quita, conservando el orden en que se marcaron. */
    fun alternarFavorito(favoritos: List<Modulo>, modulo: Modulo): List<Modulo> = if (modulo in favoritos) favoritos - modulo else favoritos + modulo

    /** El módulo cuya pantalla es [ruta] (sin sus argumentos: `que_numero?ans=…`); varios comparten la de Gráficos: cuenta Gráficos. */
    fun moduloDeRuta(ruta: String?): Modulo? {
        val base = ruta?.substringBefore('?') ?: return null
        return Modulo.entries.firstOrNull { it.ruta == base }
    }
}
