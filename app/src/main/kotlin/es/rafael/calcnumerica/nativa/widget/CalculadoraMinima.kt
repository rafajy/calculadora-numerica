package es.rafael.calcnumerica.nativa.widget

import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.nativa.dominio.FormatoNumeros
import es.rafael.calcnumerica.nativa.dominio.Modulo

/** Fase 30G: las teclas de la calculadora mínima del widget: lo que se ve ([texto]) y, para las de escribir, lo que entiende el motor ([fuente]). */
enum class TeclaMini(val texto: String, val fuente: String = texto) {
    D0("0"), D1("1"), D2("2"), D3("3"), D4("4"), D5("5"), D6("6"), D7("7"), D8("8"), D9("9"),
    COMA(",", "."), MAS("+"), MENOS("−", "-"), POR("×", "*"), ENTRE("÷", "/"),
    BORRAR("⌫", ""), LIMPIAR("C", ""), IGUAL("=", "");

    val esCifra: Boolean get() = ordinal <= D9.ordinal || this == COMA
    val esOperador: Boolean get() = this == MAS || this == MENOS || this == POR || this == ENTRE
}

/**
 * Lo que muestra el widget: la cuenta escrita ([expresion], con la coma y los signos de la app), su [resultado] ya formateado y el [valor] con
 * toda su precisión (para seguir la cuenta desde él); [error], si la última cuenta no tiene resultado (dividir entre 0, una cuenta incompleta).
 */
data class EstadoMini(val expresion: String = "", val resultado: String? = null, val valor: Double? = null, val error: Boolean = false)

/**
 * Fase 30G (usabilidad, decisión 20): la calculadora mínima del widget de la pantalla de inicio. Las cuentas las hace el motor de la app (el AST de
 * `:core/expr`, sin ningún otro intérprete); un resultado no finito se dice como error, nunca como NaN.
 */
object CalculadoraMinima {
    /** Lo más largo que se puede escribir (el widget es pequeño). */
    const val MAXIMO = 32

    private val formato = FormatoNumeros()

    /** El estado tras pulsar [t] con el estado [e]. */
    fun pulsar(e: EstadoMini, t: TeclaMini): EstadoMini = when {
        t == TeclaMini.LIMPIAR -> EstadoMini()
        t == TeclaMini.BORRAR -> if (e.resultado != null || e.error) EstadoMini() else EstadoMini(e.expresion.dropLast(1))
        t == TeclaMini.IGUAL -> calcular(e.expresion)
        // tras un resultado, una cifra empieza otra cuenta y un operador sigue desde el resultado (con toda su precisión)
        t.esCifra && (e.resultado != null || e.error) -> EstadoMini(t.texto)
        t.esOperador && e.valor != null -> EstadoMini(escribir(e.valor) + t.texto)
        t.esOperador && e.error -> EstadoMini(if (t == TeclaMini.MENOS) t.texto else "")
        t.esOperador -> {
            val ultimo = e.expresion.lastOrNull()?.toString()
            // dos operadores seguidos: el nuevo sustituye al anterior; al principio solo vale el signo menos
            when {
                e.expresion.isEmpty() -> EstadoMini(if (t == TeclaMini.MENOS) t.texto else "")
                OPERADORES.contains(ultimo) -> EstadoMini((e.expresion.dropLast(1) + t.texto).take(MAXIMO))
                else -> EstadoMini((e.expresion + t.texto).take(MAXIMO))
            }
        }
        else -> EstadoMini((e.expresion + t.texto).take(MAXIMO))
    }

    /** Lo escrito (con la coma y los signos de la app) en la sintaxis del motor. */
    fun fuente(expresion: String): String = TeclaMini.entries.fold(expresion) { s, t -> if (t.fuente.isEmpty() || t.fuente == t.texto) s else s.replace(t.texto, t.fuente) }

    /** El valor de lo escrito, o `null` si no es una cuenta completa o no da un número finito. */
    fun evaluar(expresion: String): Double? {
        if (expresion.isBlank()) return null
        val f = (CompiladorReal.compilar(fuente(expresion), emptyList()) as? Analizado.Ok)?.valor ?: return null
        return runCatching { f.evaluar(DoubleArray(0)) }.getOrNull()?.takeIf { it.isFinite() }
    }

    private fun calcular(expresion: String): EstadoMini {
        if (expresion.isBlank()) return EstadoMini()
        val v = evaluar(expresion) ?: return EstadoMini(expresion, error = true)
        return EstadoMini(expresion, formato.formatear(v), v)
    }

    /** Un resultado escrito para seguir la cuenta: con toda su precisión y la coma de la app. */
    private fun escribir(v: Double): String = v.toString().removeSuffix(".0").replace('.', ',').replace("E", "e").replace("-", TeclaMini.MENOS.texto)

    private val OPERADORES = setOf(TeclaMini.MAS.texto, TeclaMini.MENOS.texto, TeclaMini.POR.texto, TeclaMini.ENTRE.texto)
}

/** Fase 30G: los módulos favoritos que caben en el widget. */
object FavoritosWidget {
    /** Cuántos módulos favoritos lleva el widget. */
    const val CUANTOS = 3

    /** Los primeros [CUANTOS] favoritos (la calculadora no: el widget ya lo es). */
    fun elegir(favoritos: List<Modulo>): List<Modulo> = favoritos.filter { it != Modulo.CALCULADORA }.take(CUANTOS)
}
