package es.rafael.calcnumerica.nativa.dominio

import es.rafael.calcnumerica.nativa.R

/**
 * Fase 30B (usabilidad, decisión 11): el recorrido con globos sobre la pantalla real. Cada [Paso] señala un elemento por su etiqueta (la misma de
 * las pruebas) y lo explica con lenguaje de tarea; los que no están en la pantalla abierta (o en la barra elegida) se saltan, y siempre acaba en
 * [Paso.FIN], sin objetivo.
 */
object Recorrido {
    /** Un paso: el elemento que señala ([objetivo], `null` = en medio de la pantalla) y sus textos (`<clave>_titulo` y `<clave>_texto`). */
    enum class Paso(val objetivo: String?, val clave: String, val titulo: Int, val texto: Int) {
        INICIO("barra_inicio", "rec_inicio", R.string.rec_inicio_titulo, R.string.rec_inicio_texto),
        CALCULADORA("barra_calculadora", "rec_calculadora", R.string.rec_calculadora_titulo, R.string.rec_calculadora_texto),
        EDITOR("editor_propio", "rec_editor", R.string.rec_editor_titulo, R.string.rec_editor_texto),
        CALCULAR("boton_calcular_abajo", "rec_calcular", R.string.rec_calcular_titulo, R.string.rec_calcular_texto),
        MODULOS("boton_modulos", "rec_modulos", R.string.rec_modulos_titulo, R.string.rec_modulos_texto),
        MIS_DATOS("barra_mis_datos", "rec_mis_datos", R.string.rec_mis_datos_titulo, R.string.rec_mis_datos_texto),
        VARIABLES("barra_variables", "rec_variables", R.string.rec_variables_titulo, R.string.rec_variables_texto),
        FUNCIONES("barra_funciones", "rec_funciones", R.string.rec_funciones_titulo, R.string.rec_funciones_texto),
        BUSCAR("barra_buscar", "rec_buscar", R.string.rec_buscar_titulo, R.string.rec_buscar_texto),
        NIVEL("barra_nivel", "rec_nivel", R.string.rec_nivel_titulo, R.string.rec_nivel_texto),
        MAS("boton_perfil", "rec_mas", R.string.rec_mas_titulo, R.string.rec_mas_texto),
        FIN(null, "rec_fin", R.string.rec_fin_titulo, R.string.rec_fin_texto),
    }

    /** Los pasos cuyos objetivos están entre los [disponibles] (los elementos a la vista), en su orden, y siempre el cierre. */
    fun pasos(disponibles: Set<String>): List<Paso> = Paso.entries.filter { it.objetivo == null || it.objetivo in disponibles }

    /**
     * El paso que se enseña: [guardado] si su elemento está entre los [disponibles]; si no, el primero posterior que lo esté (como mucho, el
     * cierre). El recorrido guarda el paso, no su posición en [pasos]: esa lista cambia cuando un elemento aparece o desaparece.
     */
    fun visible(guardado: Paso, disponibles: Set<String>): Paso = pasos(disponibles).first { it.ordinal >= guardado.ordinal }

    /**
     * El paso que sigue al [visto] entre los [disponibles], o `null` tras el cierre. Siempre es posterior: un toque en «Siguiente» nunca repite
     * el paso, aunque entre dos toques aparezcan elementos (hallado en el móvil tras los lotes 5 y 6).
     */
    fun siguiente(visto: Paso, disponibles: Set<String>): Paso? = pasos(disponibles).firstOrNull { it.ordinal > visto.ordinal }

    /** Dónde va el globo respecto a su objetivo. */
    enum class Lado { ARRIBA, ABAJO, CENTRO }

    /** El globo va del lado con más sitio: debajo de un objetivo de la mitad de arriba y encima de uno de la de abajo; sin objetivo, en medio. */
    fun lado(arriba: Float?, abajo: Float?, altoPantalla: Float): Lado = when {
        arriba == null || abajo == null -> Lado.CENTRO
        altoPantalla - abajo >= arriba -> Lado.ABAJO
        else -> Lado.ARRIBA
    }

    /**
     * Propuestas de A (A-034): el alto que puede ocupar el globo en su [lado] sin tapar el objetivo (de [arriba] a [abajo]), dejando [margen] con
     * el borde de la pantalla y [separacion] con el objetivo. Si el globo es más alto, su texto se desplaza dentro y los botones siguen a la vista.
     */
    fun altoDisponible(lado: Lado, arriba: Float?, abajo: Float?, altoPantalla: Float, margen: Float, separacion: Float): Float = when (lado) {
        Lado.ABAJO -> altoPantalla - margen - (abajo ?: 0f) - separacion
        Lado.ARRIBA -> (arriba ?: altoPantalla) - separacion - margen
        Lado.CENTRO -> altoPantalla - 2 * margen
    }.coerceAtLeast(0f)
}
