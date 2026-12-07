package es.rafael.calcnumerica.web.java

/**
 * `Double.parseDouble` de Java (y `String.toDouble` de Kotlin en la JVM) para la web, donde el `toDouble` de Kotlin no siempre da el Double
 * más cercano. Misma gramática que Java: espacios (≤ ' ') a los lados, signo, cifras con un punto, exponente e/E, sufijo d/D/f/F, «NaN»,
 * «Infinity» y hexadecimal (0x…p…). Redondeo al más cercano, empate al par: con ≤ 15 cifras y exponente pequeño, una sola operación exacta
 * (método rápido de Clinger); si no, con [DecimalJava], exacto. Lo comprueba `LangJavaTest` frente a Java.
 */
object LecturaDouble {
    private val POTENCIAS = DoubleArray(23) { var p = 1.0; repeat(it) { p *= 10.0 }; p }

    fun leer(texto: String): Double = leerONulo(texto) ?: throw NumberFormatException("For input string: \"$texto\"")

    fun leerONulo(texto: String): Double? {
        val t = texto.trim { it <= ' ' }
        if (t.isEmpty()) return null
        var i = 0
        var negativo = false
        if (t[0] == '+' || t[0] == '-') {
            negativo = t[0] == '-'
            i = 1
        }
        val resto = t.substring(i)
        val v = when {
            resto == "NaN" -> return Double.NaN
            resto == "Infinity" -> Double.POSITIVE_INFINITY
            resto.startsWith("0x") || resto.startsWith("0X") -> return texto.trim { it <= ' ' }.toDoubleOrNull()
            else -> decimal(resto) ?: return null
        }
        return if (negativo) -v else v
    }

    /** Cifras con un punto como mucho y exponente opcional; un sufijo d/D/f/F se ignora (como en Java). */
    private fun decimal(s0: String): Double? {
        val s = if (s0.isNotEmpty() && s0.last() in "dDfF") s0.dropLast(1) else s0
        if (s.isEmpty()) return null
        var i = 0
        val cifras = StringBuilder()
        var decimales = 0
        var punto = false
        while (i < s.length && s[i] != 'e' && s[i] != 'E') {
            val c = s[i]
            when {
                c == '.' -> {
                    if (punto) return null
                    punto = true
                }
                c in '0'..'9' -> {
                    cifras.append(c)
                    if (punto) decimales++
                }
                else -> return null
            }
            i++
        }
        if (cifras.isEmpty()) return null
        var exponente = 0L
        if (i < s.length) {
            i++
            var negExp = false
            if (i < s.length && (s[i] == '+' || s[i] == '-')) {
                negExp = s[i] == '-'
                i++
            }
            if (i >= s.length) return null
            while (i < s.length) {
                val c = s[i]
                if (c !in '0'..'9') return null
                if (exponente < 1_000_000_000L) exponente = exponente * 10 + (c - '0')
                i++
            }
            if (negExp) exponente = -exponente
        }
        // sin ceros a la izquierda; el exponente decimal del último dígito
        val sig = cifras.trimStart('0').toString()
        if (sig.isEmpty()) return 0.0
        val e10 = exponente - decimales
        if (sig.length + e10 > 400) return Double.POSITIVE_INFINITY
        if (sig.length + e10 < -400) return 0.0
        // método rápido: entero exacto (≤ 15 cifras) por o entre una potencia de diez exacta: una sola operación redondeada
        if (sig.length <= 15 && e10 in -22L..22L) {
            val m = sig.toLong().toDouble()
            return if (e10 >= 0) m * POTENCIAS[e10.toInt()] else m / POTENCIAS[(-e10).toInt()]
        }
        val escala = -e10
        return if (escala > Int.MAX_VALUE || escala < Int.MIN_VALUE) null else DecimalJava(EnteroJava(sig), escala.toInt()).toDouble()
    }
}
