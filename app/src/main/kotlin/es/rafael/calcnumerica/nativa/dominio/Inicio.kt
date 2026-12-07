package es.rafael.calcnumerica.nativa.dominio

import java.lang.Math
import androidx.annotation.StringRes
import es.rafael.calcnumerica.core.common.Nivel
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.sesion.DestinoApertura

/**
 * Fase 30A (usabilidad, decisiones 2 y 18): lo que ofrece la pantalla de Inicio. Las tareas frecuentes van en palabras de tarea con sus métodos
 * debajo (el lenguaje de tarea y el de método, juntos) y solo las que el nivel del proyecto muestra; «Prueba esto» cambia cada día y abre su
 * módulo con la función y el intervalo ya puestos (con «Abrir en…», fase 28G).
 */
object Inicio {
    /** Una tarea frecuente: su texto (`<clave>`, `<clave>_metodos` en `strings.xml`) y el módulo que abre (`null`: el catálogo entero). */
    enum class Tarea(val clave: String, @StringRes val titulo: Int, @StringRes val metodos: Int, val modulo: Modulo?) {
        CUENTA("ini_cuenta", R.string.ini_cuenta, R.string.ini_cuenta_metodos, Modulo.CALCULADORA),
        ECUACION("ini_ecuacion", R.string.ini_ecuacion, R.string.ini_ecuacion_metodos, Modulo.RAICES),
        DIBUJAR("ini_dibujar", R.string.ini_dibujar, R.string.ini_dibujar_metodos, Modulo.GRAFICOS),
        DERIVAR("ini_derivar", R.string.ini_derivar, R.string.ini_derivar_metodos, Modulo.DERIVADAS),
        INTEGRAR("ini_integrar", R.string.ini_integrar, R.string.ini_integrar_metodos, Modulo.INTEGRALES),
        MATRICES("ini_matrices", R.string.ini_matrices, R.string.ini_matrices_metodos, Modulo.SISTEMAS),
        ESTADISTICA("ini_estadistica", R.string.ini_estadistica, R.string.ini_estadistica_metodos, Modulo.ESTADISTICA),
        EDO("ini_edo", R.string.ini_edo, R.string.ini_edo_metodos, Modulo.EDO),
        TODO("ini_todo", R.string.ini_todo, R.string.ini_todo_metodos, null),
    }

    /** Las tareas que se ofrecen con el [nivel] del proyecto y sin los módulos [ocultos] (Ajustes); «Ver todo», siempre. */
    fun tareas(nivel: Nivel, ocultos: Set<Modulo>): List<Tarea> =
        Tarea.entries.filter { t -> t.modulo == null || (t.modulo.nivel <= nivel && t.modulo !in ocultos) }

    /** Una propuesta de «Prueba esto»: la pregunta ([clave] en `strings.xml`) y lo que se abre: [funcion] en [a, b] en [destino]. */
    data class Prueba(val clave: String, @StringRes val pregunta: Int, val destino: DestinoApertura, val funcion: String, val a: String, val b: String)

    val PRUEBAS: List<Prueba> = listOf(
        Prueba("ini_p_cos", R.string.ini_p_cos, DestinoApertura.RAICES, "cos(x)-x", "0", "1"),
        Prueba("ini_p_campana", R.string.ini_p_campana, DestinoApertura.INTEGRALES, "exp(-x^2)", "-6", "6"),
        Prueba("ini_p_sinc", R.string.ini_p_sinc, DestinoApertura.GRAFICOS, "sin(x)/x", "-20", "20"),
        Prueba("ini_p_interes", R.string.ini_p_interes, DestinoApertura.RAICES, "(1+x)^10-2", "0", "0.2"),
        Prueba("ini_p_pi", R.string.ini_p_pi, DestinoApertura.INTEGRALES, "4/(1+x^2)", "0", "1"),
        Prueba("ini_p_ondas", R.string.ini_p_ondas, DestinoApertura.GRAFICOS, "sin(x)+sin(3*x)/3+sin(5*x)/5", "-10", "10"),
        Prueba("ini_p_caida", R.string.ini_p_caida, DestinoApertura.RAICES, "4.9*x^2-100", "0", "10"),
        Prueba("ini_p_seno", R.string.ini_p_seno, DestinoApertura.INTEGRALES, "sin(x)", "0", "pi"),
        Prueba("ini_p_wallis", R.string.ini_p_wallis, DestinoApertura.RAICES, "x^3-2*x-5", "2", "3"),
        Prueba("ini_p_decae", R.string.ini_p_decae, DestinoApertura.GRAFICOS, "x*exp(-x)", "0", "10"),
    )

    /** La propuesta del día [dia] (días desde 1970, sin `java.time`, que no está en API 24): una cada día, en orden y dando la vuelta. */
    fun pruebaDelDia(dia: Long): Prueba = PRUEBAS[Math.floorMod(dia, PRUEBAS.size.toLong()).toInt()]
}
