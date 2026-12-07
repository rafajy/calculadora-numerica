package es.rafael.calcnumerica.web.java

/** El idioma de los símbolos de un formato decimal. */
enum class IdiomaJava(val decimal: Char, val miles: Char) { RAIZ('.', ','), ESPANOL(',', '.') }

/** `java.text.DecimalFormatSymbols`: separadores y signo menos (que la app cambia por el tipográfico «−»). */
class SimbolosDecimalesJava(idioma: IdiomaJava = IdiomaJava.ESPANOL) {
    var decimalSeparator: Char = idioma.decimal
    var groupingSeparator: Char = idioma.miles
    var minusSign: Char = '-'
    var infinity: String = "∞"
    var naN: String = "NaN"
}

/**
 * `java.text.DecimalFormat` para la web, con los patrones que usa la app («#,##0.00», «0.######», «0.######E0»…): cifras enteras mínimas,
 * decimales mínimos y máximos, agrupación y notación científica. Redondea como Java (HALF_EVEN): parte de los dígitos más cortos del Double
 * (los de `Double.toString`) y, en un empate aparente, decide con el valor binario exacto, como `DigitList.shouldRoundUp`; un BigDecimal se
 * redondea con su valor exacto. Lo comprueba `FormatoDecimalJavaTest` frente a Java.
 */
class FormatoDecimalJava(patron: String, var simbolos: SimbolosDecimalesJava = SimbolosDecimalesJava()) {
    private val cientifico: Boolean
    private val minEnteros: Int
    private val minFraccion: Int
    private val maxFraccion: Int
    private val minExponente: Int
    var isGroupingUsed: Boolean
    var groupingSize: Int

    init {
        val (mantisa, exponente) = patron.indexOf('E').let { if (it < 0) patron to "" else patron.substring(0, it) to patron.substring(it + 1) }
        cientifico = exponente.isNotEmpty()
        minExponente = exponente.count { it == '0' }
        val punto = mantisa.indexOf('.')
        val entera = if (punto < 0) mantisa else mantisa.substring(0, punto)
        val fraccion = if (punto < 0) "" else mantisa.substring(punto + 1)
        minEnteros = entera.count { it == '0' }
        minFraccion = fraccion.count { it == '0' }
        maxFraccion = fraccion.count { it == '0' || it == '#' }
        val coma = entera.lastIndexOf(',')
        isGroupingUsed = coma >= 0
        groupingSize = if (coma >= 0) entera.length - coma - 1 else 3
    }

    fun format(x: Any?): String = when (x) {
        is Double -> format(x)
        is Float -> format(x.toDouble())
        is Long -> format(x)
        is Int -> format(x.toLong())
        is DecimalJava -> format(x)
        is EnteroJava -> format(DecimalJava(x))
        else -> throw IllegalArgumentException("Cannot format given Object as a Number")
    }

    fun format(x: Long): String = format(DecimalJava.valueOf(x))

    fun format(x: Double): String {
        val negativo = x < 0.0 || (x == 0.0 && 1.0 / x < 0.0)
        if (x.isNaN()) return simbolos.naN
        if (x.isInfinite()) return (if (negativo) simbolos.minusSign.toString() else "") + simbolos.infinity
        val a = kotlin.math.abs(x)
        val d = if (a == 0.0) Digitos(charArrayOf(), 0) else Digitos.deDouble(a)
        val exacto = if (a == 0.0) DecimalJava.ZERO else DecimalJava(a)
        return componer(negativo, d, exacto)
    }

    fun format(x: DecimalJava): String {
        val negativo = x.signum() < 0
        val a = x.abs()
        val d = if (a.signum() == 0) Digitos(charArrayOf(), 0) else Digitos.deDecimal(a)
        return componer(negativo, d, a)
    }

    /** Redondea [d] (dígitos de |valor|, cuyo valor exacto es [exacto]) y lo escribe con el patrón. */
    private fun componer(negativo: Boolean, d: Digitos, exacto: DecimalJava): String {
        val sb = StringBuilder()
        if (negativo) sb.append(simbolos.minusSign)
        if (cientifico) {
            val cifras = minEnteros + maxFraccion
            d.redondear(cifras, exacto)
            if (d.n == 0) {
                sb.append('0')
                if (minFraccion > 0) sb.append(simbolos.decimalSeparator).append("0".repeat(minFraccion))
                sb.append('E').append("0".repeat(maxOf(1, minExponente)))
                return sb.toString()
            }
            val exp = d.exp - minEnteros
            val enteros = d.texto(0, minEnteros)
            sb.append(enteros)
            var frac = d.texto(minEnteros, d.n).trimEnd('0')
            if (frac.length < minFraccion) frac = frac.padEnd(minFraccion, '0')
            if (frac.isNotEmpty()) sb.append(simbolos.decimalSeparator).append(frac)
            sb.append('E')
            if (exp < 0) sb.append(simbolos.minusSign)
            sb.append(kotlin.math.abs(exp).toString().padStart(maxOf(1, minExponente), '0'))
            return sb.toString()
        }
        d.redondearFijo(maxFraccion, exacto)
        // parte entera: los dígitos antes del punto (exp), o ninguno
        val entera = if (d.exp > 0) d.texto(0, d.exp) else ""
        val enteraConCeros = entera.padStart(minEnteros, '0').ifEmpty { if (minEnteros == 0 && d.n == 0 && minFraccion == 0) "0" else "" }
        sb.append(agrupar(enteraConCeros))
        var frac = if (d.exp >= 0) d.texto(d.exp, d.n) else "0".repeat(-d.exp) + d.texto(0, d.n)
        frac = frac.trimEnd('0')
        if (frac.length < minFraccion) frac = frac.padEnd(minFraccion, '0')
        if (frac.isNotEmpty()) sb.append(simbolos.decimalSeparator).append(frac)
        return sb.toString()
    }

    private fun agrupar(entera: String): String {
        if (!isGroupingUsed || groupingSize <= 0 || entera.length <= groupingSize) return entera
        val sb = StringBuilder()
        for ((i, c) in entera.withIndex()) {
            if (i > 0 && (entera.length - i) % groupingSize == 0) sb.append(simbolos.groupingSeparator)
            sb.append(c)
        }
        return sb.toString()
    }

    /** Dígitos significativos de |valor|: valor = 0,dígitos × 10^[exp] (como el `DigitList` de Java). */
    private class Digitos(var d: CharArray, var exp: Int) {
        val n: Int get() = d.size

        fun texto(desde: Int, hasta: Int): String = buildString {
            for (i in desde until hasta) append(if (i < d.size) d[i] else '0')
        }

        /** Deja [cifras] dígitos significativos. */
        fun redondear(cifras: Int, exacto: DecimalJava) = cortar(cifras, exacto)

        /** Deja [maxFraccion] decimales (lo que quede a la derecha de la coma). */
        fun redondearFijo(maxFraccion: Int, exacto: DecimalJava) {
            val corte = exp + maxFraccion
            if (corte < 0) {
                d = charArrayOf()
                return
            }
            cortar(corte, exacto)
        }

        private fun cortar(corte: Int, exacto: DecimalJava) {
            if (corte >= n) return
            if (subir(corte, exacto)) {
                var i = corte - 1
                while (i >= 0 && d[i] == '9') i--
                if (i < 0) {
                    d = charArrayOf('1')
                    exp++
                } else {
                    d[i] = d[i] + 1
                    d = d.copyOf(i + 1)
                }
            } else {
                d = d.copyOf(corte)
            }
            // sin ceros finales
            var fin = d.size
            while (fin > 0 && d[fin - 1] == '0') fin--
            d = d.copyOf(fin)
        }

        /** HALF_EVEN sobre los dígitos, con el valor exacto para los empates aparentes (`shouldRoundUp` de Java). */
        private fun subir(corte: Int, exacto: DecimalJava): Boolean {
            val c = d[corte]
            if (c > '5') return true
            if (c < '5') return false
            if (corte < n - 1) return true
            // el corte cae justo en un 5 final: ¿los dígitos son el valor exacto, o lo redondearon hacia arriba o hacia abajo?
            val comoDecimal = DecimalJava(EnteroJava(d.concatToString()), n - exp)
            val cmp = comoDecimal.compareTo(exacto)
            return when {
                cmp > 0 -> false
                cmp < 0 -> true
                else -> corte > 0 && (d[corte - 1] - '0') % 2 != 0
            }
        }

        companion object {
            fun deDouble(a: Double): Digitos {
                val t = textoDoubleJava(a)
                val iE = t.indexOf('E')
                val mantisa = if (iE >= 0) t.substring(0, iE) else t
                val e10 = if (iE >= 0) t.substring(iE + 1).toInt() else 0
                return normalizar(mantisa, e10)
            }

            fun deDecimal(a: DecimalJava): Digitos {
                val u = a.unscaledValue().toString()
                return normalizar(u, -a.scale())
            }

            /** Dígitos de «mantisa × 10^e10» sin ceros a los lados. */
            private fun normalizar(mantisa: String, e10: Int): Digitos {
                val punto = mantisa.indexOf('.').let { if (it < 0) mantisa.length else it }
                val todos = mantisa.replace(".", "")
                var antes = punto
                var ini = 0
                while (ini < todos.length && todos[ini] == '0') {
                    ini++
                    antes--
                }
                var fin = todos.length
                while (fin > ini && todos[fin - 1] == '0') fin--
                if (ini >= fin) return Digitos(charArrayOf(), 0)
                return Digitos(todos.substring(ini, fin).toCharArray(), antes + e10)
            }
        }
    }

    companion object {
        /** `NumberFormat.getIntegerInstance`: enteros con separador de miles, sin decimales. */
        fun entero(idioma: IdiomaJava) = FormatoDecimalJava("#,##0", SimbolosDecimalesJava(idioma))
    }
}
