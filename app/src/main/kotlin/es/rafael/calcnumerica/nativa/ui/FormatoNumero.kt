package es.rafael.calcnumerica.nativa.ui

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.formato.formatearEs
import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.Exacto
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.nativa.dominio.FormatoActual
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs

private val ES: Locale = Locale.forLanguageTag("es-ES")

/**
 * Precisión completa (la más corta que reproduce el double) con coma decimal. Los enteros se muestran
 * sin «,0» (512, no 512,0); -0 se muestra como 0.
 */
fun Double.aTexto(): String = FormatoActual.formato.formatear(this)

/** Cambia el punto de un número ya escrito por el separador decimal elegido en Ajustes (fase 17A). */
fun String.conSeparador(): String = replace('.', FormatoActual.formato.separador)

/** Auditoría 2026-11-29 (BUG-005): un mensaje del motor con sus números en el formato de Ajustes (ver [FormatoNumeros.numerosDelMotor]). */
fun String.delMotor(): String = FormatoActual.formato.numerosDelMotor(this)

/** Un número con [n] cifras significativas y coma decimal (para mostrar celdas de una matriz); notación científica fuera de 1e-4…1e7. */
fun Double.conCifras(n: Int = 6): String {
    val formato = FormatoActual.formato
    // con un formato elegido en Ajustes se respeta, sin pasar de [n] cifras (una celda o una lectura no necesitan más)
    if (!formato.esPorOmision) return formato.copy(cifras = if (formato.cifras == 0) n else minOf(n, formato.cifras)).formatear(this)
    if (this == 0.0) return "0"
    if (!isFinite()) return toString().conSeparador()
    val a = abs(this)
    val texto = if (a >= 1e7 || a < 1e-4) "%.${n - 1}e".formatearRaiz(this) else java.math.BigDecimal(this).round(java.math.MathContext(n)).stripTrailingZeros().toPlainString()
    return texto.conSeparador()
}

fun Long.agrupado(): String = NumberFormat.getIntegerInstance(ES).format(this)

fun Double.conDecimales(n: Int): String = "%.${n}f".formatearEs(this)

private fun complejoATexto(re: String, negativo: Boolean, im: String) = "$re ${if (negativo) "−" else "+"} ${im}i"

/**
 * El valor exacto demostrable de un número (`π/6`, `3/10`, `1/2 + 3i`), o `null` si no hay etiqueta o no añade
 * nada al decimal que ya se muestra (un 5 exacto es «5»). Es lo que distingue `sin(pi)` = 0 exacto de 1,2e-16.
 */
fun Valor.exactoComoTexto(): String? {
    val texto = when (this) {
        is Valor.Escalar -> exacto?.aTexto()
        is Valor.Complejo -> {
            val r = exactoRe
            val i = exactoIm
            if (r == null || i == null) null else complejoATexto(r.aTexto(), i.num < 0, i.valorAbsoluto().aTexto())
        }
        else -> null
    }
    return texto?.takeIf { it != comoTexto() }
}

private fun Exacto.valorAbsoluto(): Exacto = when {
    num >= 0 -> this
    this is Exacto.Racional -> Exacto.Racional(-num, den)
    else -> Exacto.MultiploDePi(-num, den)
}

/**
 * El valor como TEXTO DEL LENGUAJE, a precisión completa (punto decimal; `Double.toString` es la representación más corta que
 * recupera el mismo `double`): lo que se inserta en el editor desde los recientes y lo que se edita en una variable
 * fija. `null` si no tiene forma de expresión (tablas, funciones tabuladas, vectores complejos).
 */
fun Valor.comoExpresion(): String? = when (this) {
    is Valor.Escalar -> valor.toString()
    is Valor.Complejo -> "(${re}${if (im < 0 || (im == 0.0 && 1.0 / im < 0)) "-" else "+"}${abs(im)}*i)"
    is Valor.Vector -> (0 until tamano).joinToString(",", "[", "]") { this[it].toString() }
    is Valor.Matriz -> (0 until filas).joinToString(",", "[", "]") { i -> (0 until columnas).joinToString(",", "[", "]") { j -> this[i, j].toString() } }
    // fase 17H: en su unidad si se puede volver a leer (km/h, °C…); si no (√m), en SI
    is Valor.Magnitud -> {
        val u = unidad?.texto?.takeIf { t -> runCatching { es.rafael.calcnumerica.core.units.UnidadesTexto.leer(t) }.isSuccess }
        if (u != null) "(${enSuUnidad}{$u})" else "(${valor}{${es.rafael.calcnumerica.core.units.UnidadesTexto.textoSI(dimension)}})"
    }
    // fase 19G: (valor±u) en su unidad, a precisión completa (al insertarlo es una entrada nueva)
    is Valor.Incierto -> {
        val c = central
        if (c is Valor.Magnitud) {
            val u = c.unidad?.texto?.takeIf { t -> runCatching { es.rafael.calcnumerica.core.units.UnidadesTexto.leer(t) }.isSuccess }
            if (u != null) "((${c.enSuUnidad}±${incertidumbreMostrada()}){$u})" else "((${c.valor}±${incertidumbre}){${es.rafael.calcnumerica.core.units.UnidadesTexto.textoSI(c.dimension)}})"
        } else {
            "(${valorSI}±${incertidumbre})"
        }
    }
    else -> null
}

/** Fase 19G: el factor de la unidad con que se muestra un valor con incertidumbre (1 sin unidad o en SI). */
private fun Valor.Incierto.factorMostrado(): Double = (central as? Valor.Magnitud)?.unidad?.factor ?: 1.0

/** Una incertidumbre (o una desviación, o una contribución) SI en la unidad en que se muestra el valor. */
fun Valor.Incierto.incertidumbreMostrada(si: Double = incertidumbre): Double = si / factorMostrado()

/** Un valor SI (la media o un extremo de Monte Carlo) en la unidad en que se muestra (con su cero desplazado, si es °C o °F). */
fun Valor.Incierto.valorMostrado(si: Double = valorSI): Double {
    val c = central as? Valor.Magnitud ?: return si
    if (si == c.valor) return c.enSuUnidad
    val u = c.unidad ?: return si
    return si / u.factor - u.desplazamiento
}

/** El texto de la unidad con que se muestra, o `null` si es un número. */
fun Valor.Incierto.unidadMostrada(): String? = (central as? Valor.Magnitud)?.let { it.unidad?.texto ?: es.rafael.calcnumerica.core.units.UnidadesTexto.textoSI(it.dimension) }

/**
 * Fase 19G: «x ± u» con la incertidumbre a 2 cifras y el valor a la misma posición (GUM §7.2.6, [es.rafael.calcnumerica.core.common.RedondeoIncertidumbre]):
 * «9,810 ± 0,020», «(9,810 ± 0,020) m/s²», «(6,67430 ± 0,00015)E-11». Con u = 0, el valor con todas sus cifras.
 */
fun textoConIncertidumbre(x: Double, u: Double, unidad: String? = null): String {
    val r = es.rafael.calcnumerica.core.common.RedondeoIncertidumbre.redondear(x, u)
    val numeros = if (u == 0.0) "${x.aTexto()} ± 0" else "${r.valor.conSeparador()} ± ${r.incertidumbre.conSeparador()}"
    val conExponente = if (r.exponente != null) "($numeros)E${r.exponente}" else numeros
    return when {
        unidad == null -> conExponente
        r.exponente != null -> "$conExponente $unidad"
        else -> "($conExponente) $unidad"
    }
}

/** Un número redondeado a la posición que marca la incertidumbre [u] (los extremos del intervalo de Monte Carlo), con su exponente. */
fun textoALaPosicionDe(x: Double, u: Double): String {
    if (u == 0.0) return x.aTexto()
    val r = es.rafael.calcnumerica.core.common.RedondeoIncertidumbre.redondear(x, u)
    return r.valor.conSeparador() + (r.exponente?.let { "E$it" } ?: "")
}

fun Valor.Incierto.comoTextoIncierto(): String = textoConIncertidumbre(valorMostrado(), incertidumbreMostrada(), unidadMostrada())

/**
 * Como [comoTexto], pero un vector de más de [maximo] elementos se resume con sus primeros y últimos (`[1, 2, 3, …, 98, 99, 100] (100 elementos)`): los
 * resultados de los sistemas dispersos tienen cientos de miles de componentes y no caben en pantalla; «Guardar en variable» conserva el vector entero.
 */
fun Valor.comoTextoResumido(maximo: Int = 12): String {
    val k = maximo / 2
    return when {
        this is Valor.Vector && tamano > maximo -> {
            val ini = (0 until k).joinToString(", ") { this[it].aTexto() }
            val fin = (tamano - k until tamano).joinToString(", ") { this[it].aTexto() }
            "[$ini, …, $fin] ($tamano elementos)"
        }
        // la DFT completa de una señal larga (fase 17F)
        this is Valor.VectorComplejo && tamano > maximo -> {
            fun e(i: Int) = if (im(i) == 0.0) re(i).aTexto() else complejoATexto(re(i).aTexto(), im(i) < 0, abs(im(i)).aTexto())
            "[${(0 until k).joinToString(", ") { e(it) }}, …, ${(tamano - k until tamano).joinToString(", ") { e(it) }}] ($tamano elementos)"
        }
        else -> comoTexto()
    }
}

/** Corrección tras la 30E: una matriz de más de estos números se muestra compacta ([comoTextoCompacto]). */
const val MAX_NUMEROS_MATRIZ_COMPLETA = 36

/** Cuántos números tiene un vector o una matriz (0 si no es ninguno de los dos). */
fun Valor.cuantosNumeros(): Int = when (this) {
    is Valor.Vector -> tamano
    is Valor.VectorComplejo -> tamano
    is Valor.Matriz -> filas * columnas
    else -> 0
}

/**
 * Corrección tras la 30E (pedida al probar el último fotograma de «proliferación y muerte» en Autómatas, una matriz de miles de números): el texto
 * compacto de un vector de más de [maximo] elementos (los primeros y los últimos, como [comoTextoResumido]) o de una matriz de más de
 * [MAX_NUMEROS_MATRIZ_COMPLETA] números (las dos primeras filas y las dos últimas, cada una con sus tres primeros y tres últimos elementos), con su
 * tamaño; `null` si cabe entera. La lista completa sigue a un toque, y lo que se copia, guarda o exporta va siempre entero.
 */
fun Valor.comoTextoCompacto(maximo: Int = 12): String? = when {
    (this is Valor.Vector || this is Valor.VectorComplejo) && cuantosNumeros() > maximo -> comoTextoResumido(maximo)
    this is Valor.Matriz && filas * columnas > MAX_NUMEROS_MATRIZ_COMPLETA -> {
        fun fila(i: Int): String = if (columnas <= 6) (0 until columnas).joinToString(", ", "[", "]") { this[i, it].aTexto() }
        else "[" + (0 until 3).joinToString(", ") { this[i, it].aTexto() } + ", …, " + (columnas - 3 until columnas).joinToString(", ") { this[i, it].aTexto() } + "]"
        val filasTexto = if (filas <= 4) (0 until filas).map { fila(it) } else listOf(fila(0), fila(1), "…", fila(filas - 2), fila(filas - 1))
        filasTexto.joinToString(", ", "[", "]") + " ($filas×$columnas: ${filas * columnas} números)"
    }
    else -> null
}

/**
 * Auditoría 2026-11-29 (BUG-007): un entero exacto de 15 cifras o más (`nCr(60,30)`) escrito con todas sus cifras, en vez de la notación E de
 * Double.toString. Solo con la etiqueta exacta (sin ella se inventarían cifras) y con el formato por omisión (con cifras elegidas manda el ajuste).
 */
private fun Valor.Escalar.enteroExacto(): String? {
    val e = exacto as? Exacto.Racional ?: return null
    if (e.den != 1L || abs(valor) < 1e15 || e.num.toDouble() != valor || !FormatoActual.formato.esPorOmision) return null
    return e.num.toString()
}

/** Presentación de un [Valor] con el formato de Ajustes (cifras, notación y separador; fase 17A). */
fun Valor.comoTexto(): String = when (this) {
    is Valor.Escalar -> enteroExacto() ?: valor.aTexto()
    is Valor.Complejo -> complejoATexto(re.aTexto(), im < 0, abs(im).aTexto())
    is Valor.Vector -> (0 until tamano).joinToString(", ", "[", "]") { this[it].aTexto() }
    is Valor.Matriz -> (0 until filas).joinToString(", ", "[", "]") { i ->
        (0 until columnas).joinToString(", ", "[", "]") { j -> this[i, j].aTexto() }
    }
    // un elemento de parte imaginaria exactamente 0 es real: se muestra sin «+ 0i» (los valores propios reales de una matriz general salen así)
    is Valor.VectorComplejo -> (0 until tamano).joinToString(", ", "[", "]") {
        if (im(it) == 0.0) re(it).aTexto() else complejoATexto(re(it).aTexto(), im(it) < 0, abs(im(it)).aTexto())
    }
    is Valor.FuncionDefinida -> descripcion
    // fase 17H: el número en su unidad y la unidad («0,8333333333333334 m/s»); sin unidad elegida, la del SI (N, J, kg·m²/s³…)
    is Valor.Magnitud -> "${enSuUnidad.aTexto()} ${unidad?.texto ?: es.rafael.calcnumerica.core.units.UnidadesTexto.textoSI(dimension)}"
    is Valor.Incierto -> comoTextoIncierto()
    is Valor.Tabla -> "tabla $numFilas×${columnas.size} (${columnas.joinToString(", ")})"
    is Valor.FuncionTabulada -> "${if (esSpline) "spline cúbico" else "función tabulada"}: $numPuntos puntos en [${dominioInicio.aTexto()}, ${dominioFin.aTexto()}]"
}
