package es.rafael.calcnumerica.nativa.ui

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Lo que un teclado físico puede pedir a la pantalla que está delante: Calcular (en la versión de ordenador, con Intro o Ctrl+Intro).
 *
 * Cada pantalla de módulo ([es.rafael.calcnumerica.nativa.ui.componentes.PantallaModulo]) anota su acción al entrar y la quita al salir; manda la
 * última anotada, que es la de delante. En Android nadie da el registro ([LocalAtajos] es `null`) y no se anota nada: allí no cambia nada.
 * Se usa solo desde el hilo de la interfaz.
 */
class RegistroAtajos {
    /** Con qué tecla se pide Calcular. */
    enum class Tecla {
        /** Ctrl+Intro: calcula siempre. */
        CTRL_INTRO,

        /**
         * Intro, antes de que lo vea el elemento con el foco: calcula solo si el foco está en un campo de una línea del formulario (en uno de
         * varias líneas Intro añade una línea, y un botón con el foco se pulsa con Intro).
         */
        INTRO_EN_CAMPO,

        /** Intro que nadie ha usado (nada tiene el foco, o lo que lo tiene no hace nada con Intro): calcula. */
        INTRO_SUELTO,
    }

    /** Calcular en una pantalla: devuelve si lo ha atendido. */
    fun interface Accion {
        fun calcular(tecla: Tecla): Boolean
    }

    private val pila = mutableListOf<Accion>()

    fun anotar(a: Accion) {
        pila.add(a)
    }

    fun quitar(a: Accion) {
        pila.remove(a)
    }

    private var campo: Any? = null
    private var campoVariasLineas = false

    /**
     * Un campo de formulario ([es.rafael.calcnumerica.nativa.ui.teclado.CampoConTecladoApp]) ha recibido el foco ([campo] lo identifica). Lo
     * anota el campo, se escriba con el teclado de la app o con el físico.
     */
    fun enfocado(campo: Any, variasLineas: Boolean) {
        this.campo = campo
        campoVariasLineas = variasLineas
    }

    /** [campo] ha perdido el foco (o ha salido de la pantalla). */
    fun desenfocado(campo: Any) {
        if (this.campo === campo) this.campo = null
    }

    /** El foco está en un campo de una línea del formulario: allí Intro calcula (en uno de varias líneas añade una línea). */
    val enCampoDeUnaLinea: Boolean get() = campo != null && !campoVariasLineas

    /**
     * Lo que la autoprueba de la versión web necesita de la pantalla de módulo de delante: tocar su primer ejemplo, saber qué resultado
     * tiene ([resultado]: cambia al llegar uno nuevo; 0 = ninguno) y si está calculando.
     */
    class Pantalla(val primerEjemplo: (() -> Unit)?, val resultado: () -> Int, val calculando: () -> Boolean)

    private val pantallas = mutableListOf<Pantalla>()

    fun anotarPantalla(p: Pantalla) {
        pantallas.add(p)
    }

    fun quitarPantalla(p: Pantalla) {
        pantallas.remove(p)
    }

    /** La pantalla de módulo de delante, o `null`. */
    val pantalla: Pantalla? get() = pantallas.lastOrNull()

    /** Pide Calcular con [tecla] a la pantalla de delante y devuelve si lo ha atendido (`false` si no hay ninguna que calcule). */
    fun calcular(tecla: Tecla): Boolean = pila.lastOrNull()?.calcular(tecla) ?: false
}

/** El registro de atajos de teclado; `null` en Android. */
val LocalAtajos = staticCompositionLocalOf<RegistroAtajos?> { null }
