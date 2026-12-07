package es.rafael.calcnumerica.core.formato

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.plataforma.textoDouble

/** El idioma de un texto formateado: qué separa los decimales y los miles. */
enum class IdiomaFormato(val decimal: Char, val miles: Char) {
    /** Sin idioma (`Locale.ROOT`): punto decimal. Lo que se exporta y se vuelve a leer (CSV, JSON, expresiones). */
    RAIZ('.', ','),

    /** Español de España: coma decimal y punto de miles. Lo que lee la persona. */
    ESPANOL(',', '.'),
}

/**
 * Un `String.format` escrito en Kotlin puro, para la versión web (allí no existe el de Java). Da EXACTAMENTE el mismo texto que
 * `java.util.Formatter` en lo que usa la app: `%s`, `%d`, `%f`, `%e`, `%g` (y `%S`, `%E`, `%G`), `%%` y `%n`; argumentos por posición
 * (`%2$s`); las marcas `-`, `+`, espacio, `0`, `,` y `(`; ancho y precisión. Lo comprueba `FormateadorPropioTest` frente al de Java con
 * cientos de miles de valores. En Android y en ordenador se sigue usando el de Java.
 *
 * Método (el de `java.util.Formatter` y `jdk.internal.math.FormattedFloatingDecimal`): los dígitos decimales más cortos que identifican el
 * `Double` (los de `toString`, algoritmo de Giulietti, JDK 19+) se redondean «hacia arriba en el 5» a la precisión pedida; `%g` usa la
 * notación decimal si el valor ya redondeado está en [10⁻⁴, 10^precisión) y la científica si no, y conserva los ceros finales.
 */
object FormateadorPropio {
    private const val MARCAS = "-#+ 0,("

    /** El texto de [patron] con [args], como `String.format(locale, patron, *args)`. Un patrón mal escrito lanza `IllegalArgumentException`. */
    fun formatear(idioma: IdiomaFormato, patron: String, vararg args: Any?): String {
        val sb = StringBuilder()
        var i = 0
        var ordinario = 0
        while (i < patron.length) {
            val c = patron[i]
            if (c != '%') {
                sb.append(c)
                i++
                continue
            }
            var j = i + 1
            // %[posición$][marcas][ancho][.precisión]conversión
            var posicion = -1
            run {
                var k = j
                while (k < patron.length && patron[k].isDigit()) k++
                if (k > j && k < patron.length && patron[k] == '$') {
                    posicion = patron.substring(j, k).toInt()
                    j = k + 1
                }
            }
            val marcas = StringBuilder()
            while (j < patron.length && patron[j] in MARCAS) marcas.append(patron[j++])
            var ancho = -1
            run {
                val k0 = j
                while (j < patron.length && patron[j].isDigit()) j++
                if (j > k0) ancho = patron.substring(k0, j).toInt()
            }
            var precision = -1
            if (j < patron.length && patron[j] == '.') {
                val k0 = ++j
                while (j < patron.length && patron[j].isDigit()) j++
                if (j == k0) throw IllegalArgumentException("precisión vacía en «$patron»")
                precision = patron.substring(k0, j).toInt()
            }
            if (j >= patron.length) throw IllegalArgumentException("formato incompleto al final de «$patron»")
            val conversion = patron[j]
            i = j + 1
            val m = Marcas(marcas.toString())
            when (conversion) {
                '%' -> sb.append(justificar("%", ancho, m))
                'n' -> sb.append('\n')
                else -> {
                    val arg = when {
                        posicion == 0 -> throw IllegalArgumentException("posición 0 en «$patron»")
                        posicion > 0 -> if (posicion <= args.size) args[posicion - 1] else throw IllegalArgumentException("falta el argumento $posicion de «$patron»")
                        else -> if (ordinario < args.size) args[ordinario++] else throw IllegalArgumentException("faltan argumentos para «$patron»")
                    }
                    sb.append(convertir(idioma, conversion, arg, ancho, precision, m))
                }
            }
        }
        return sb.toString()
    }

    private class Marcas(texto: String) {
        val izquierda = '-' in texto
        val mas = '+' in texto
        val espacio = ' ' in texto
        val ceros = '0' in texto
        val miles = ',' in texto
        val parentesis = '(' in texto
    }

    private fun convertir(idioma: IdiomaFormato, c: Char, arg: Any?, ancho: Int, precision: Int, m: Marcas): String = when (c) {
        's', 'S' -> {
            var t = if (arg is Double) textoDouble(arg) else arg.toString()
            if (precision >= 0 && precision < t.length) t = t.substring(0, precision)
            justificar(if (c == 'S') t.uppercase() else t, ancho, m)
        }
        'd' -> {
            val v = when (arg) {
                is Long -> arg
                is Int -> arg.toLong()
                is Short -> arg.toLong()
                is Byte -> arg.toLong()
                else -> throw IllegalArgumentException("%d no admite ${arg?.let { it::class.simpleName }}")
            }
            if (precision >= 0) throw IllegalArgumentException("%d no admite precisión")
            val neg = v < 0
            val sb = StringBuilder()
            signoDelante(sb, neg, m)
            magnitud(sb, v.toString().removePrefix("-"), idioma, m, anchoSinParentesis(ancho, neg, m))
            signoDetras(sb, neg, m)
            justificar(sb.toString(), ancho, m)
        }
        'f', 'e', 'E', 'g', 'G' -> {
            val v = when (arg) {
                is Double -> arg
                is Float -> arg.toDouble()
                else -> throw IllegalArgumentException("%$c no admite ${arg?.let { it::class.simpleName }}")
            }
            justificar(decimal(idioma, c, v, ancho, precision, m), ancho, m)
        }
        else -> throw IllegalArgumentException("conversión desconocida «%$c»")
    }

    /** `%f`, `%e` o `%g` de [valor] (sin justificar), como `Formatter.print(double)`. */
    private fun decimal(idioma: IdiomaFormato, c: Char, valor: Double, ancho: Int, precision: Int, m: Marcas): String {
        if (valor.isNaN()) return if (c.isUpperCase()) "NAN" else "NaN"
        val neg = valor < 0.0 || (valor == 0.0 && 1.0 / valor < 0.0)
        val v = kotlin.math.abs(valor)
        val sb = StringBuilder()
        signoDelante(sb, neg, m)
        if (v.isInfinite()) {
            sb.append(if (c.isUpperCase()) "INFINITY" else "Infinity")
        } else {
            val mayuscula = c.isUpperCase()
            when (c.lowercaseChar()) {
                'f' -> {
                    val p = if (precision == -1) 6 else precision
                    val d = Digitos.de(v)
                    val exp = d.redondear(d.exp + p)
                    val mant = StringBuilder(d.decimal(p, exp))
                    anadirCeros(mant, p)
                    magnitud(sb, mant, idioma, m, anchoSinParentesis(ancho, neg, m))
                }
                'e' -> {
                    val p = if (precision == -1) 6 else precision
                    val d = Digitos.de(v)
                    val exp = d.redondear(p + 1)
                    val mant = StringBuilder(d.cientifica(p))
                    anadirCeros(mant, p)
                    val e = if (v == 0.0) "+00" else exponente(exp)
                    magnitud(sb, mant, idioma, m, if (ancho == -1) -1 else anchoSinParentesis(ancho - e.length - 1, neg, m))
                    sb.append(if (mayuscula) 'E' else 'e').append(e)
                }
                else -> {
                    var p = when (precision) {
                        -1 -> 6
                        0 -> 1
                        else -> precision
                    }
                    val mant: StringBuilder
                    var e: String? = null
                    if (v == 0.0) {
                        mant = StringBuilder("0")
                        p -= 1
                    } else {
                        val d = Digitos.de(v)
                        val exp = d.redondear(p)
                        if (exp - 1 < -4 || exp - 1 >= p) {
                            mant = StringBuilder(d.cientifica(p - 1))
                            e = exponente(exp)
                            p -= 1
                        } else {
                            mant = StringBuilder(d.decimal(p - exp, exp))
                            p -= exp
                        }
                    }
                    anadirCeros(mant, p)
                    val anchoMant = when {
                        ancho == -1 -> -1
                        e != null -> anchoSinParentesis(ancho - e.length - 1, neg, m)
                        else -> anchoSinParentesis(ancho, neg, m)
                    }
                    magnitud(sb, mant, idioma, m, anchoMant)
                    if (e != null) sb.append(if (mayuscula) 'E' else 'e').append(e)
                }
            }
        }
        signoDetras(sb, neg, m)
        return sb.toString()
    }

    /**
     * Los dígitos significativos de un `Double` positivo: valor = 0,[d] × 10^[exp]. Salen de su `toString` (los más cortos que lo identifican),
     * sin ceros a la izquierda ni a la derecha; el cero es «0» con exponente 0.
     */
    private class Digitos(val d: CharArray, val n: Int, var exp: Int) {
        /**
         * Redondea a [cifras] dígitos «hacia arriba en el 5» (`applyPrecision` de Java) y devuelve el exponente resultante (uno más si
         * 9,99… pasa a 10). Con [cifras] negativo o mayor que los dígitos que hay, no cambia nada.
         */
        fun redondear(cifras: Int): Int {
            if (cifras >= n || cifras < 0) return exp
            if (cifras == 0) {
                return if (d[0] >= '5') {
                    d[0] = '1'
                    d.fill('0', 1, n)
                    exp + 1
                } else {
                    d.fill('0', 0, n)
                    exp
                }
            }
            if (d[cifras] >= '5') {
                var i = cifras - 1
                var q = d[i]
                if (q == '9') {
                    while (q == '9' && i > 0) q = d[--i]
                    if (q == '9') {
                        d[0] = '1'
                        d.fill('0', 1, n)
                        return exp + 1
                    }
                }
                d[i] = q + 1
                d.fill('0', i + 1, n)
            } else {
                d.fill('0', cifras, n)
            }
            return exp
        }

        /** La mantisa en notación decimal con hasta [precision] decimales y exponente [e] (`fillDecimal` de Java). */
        fun decimal(precision: Int, e: Int): String {
            val sb = StringBuilder()
            if (e > 0) {
                if (n < e) {
                    sb.appendRange(d, 0, n)
                    repeat(e - n) { sb.append('0') }
                } else {
                    val t = minOf(n - e, precision)
                    sb.appendRange(d, 0, e)
                    if (t > 0) sb.append('.').appendRange(d, e, e + t)
                }
            } else {
                val ceros = maxOf(0, minOf(-e, precision))
                val t = maxOf(0, minOf(n, precision + e))
                if (ceros > 0) {
                    sb.append("0.")
                    repeat(ceros) { sb.append('0') }
                    if (t > 0) sb.appendRange(d, 0, t)
                } else if (t > 0) {
                    sb.append("0.").appendRange(d, 0, t)
                } else {
                    sb.append('0')
                }
            }
            return sb.toString()
        }

        /** La mantisa en notación científica con hasta [precision] decimales (`fillScientific` de Java). */
        fun cientifica(precision: Int): String {
            val t = maxOf(0, minOf(n - 1, precision))
            return if (t > 0) "${d[0]}." + d.concatToString(1, 1 + t) else d[0].toString()
        }

        companion object {
            fun de(v: Double): Digitos {
                if (v == 0.0) return Digitos(charArrayOf('0'), 1, 0)
                // el texto de Java (en la web también: allí Kotlin escribe los Double de otra forma)
                val s = textoDouble(v)
                val iE = s.indexOfFirst { it == 'E' || it == 'e' }
                val mantisa = if (iE >= 0) s.substring(0, iE) else s
                val e10 = if (iE >= 0) s.substring(iE + 1).removePrefix("+").toInt() else 0
                val punto = mantisa.indexOf('.').let { if (it < 0) mantisa.length else it }
                val todos = mantisa.removePrefix("-").replace(".", "")
                var antes = punto - (if (mantisa.startsWith("-")) 1 else 0)
                var inicio = 0
                while (inicio < todos.length - 1 && todos[inicio] == '0') {
                    inicio++
                    antes--
                }
                var fin = todos.length
                while (fin > inicio + 1 && todos[fin - 1] == '0') fin--
                val cifras = todos.substring(inicio, fin).toCharArray()
                return Digitos(cifras, cifras.size, antes + e10)
            }
        }
    }

    /** El exponente de la notación científica: signo y al menos dos cifras («+05», «-123»). */
    private fun exponente(exp: Int): String {
        val (signo, e) = if (exp <= 0) '-' to (-exp + 1) else '+' to (exp - 1)
        return signo + (if (e <= 9) "0$e" else e.toString())
    }

    /** Completa con ceros hasta [precision] decimales (y pone el punto si hace falta): `addZeros` de Java. */
    private fun anadirCeros(sb: StringBuilder, precision: Int) {
        val punto = sb.indexOf(".")
        val sinPunto = punto < 0
        val hay = if (sinPunto) 0 else sb.length - punto - 1
        if (hay >= precision) return
        if (sinPunto) sb.append('.')
        repeat(precision - hay) { sb.append('0') }
    }

    /**
     * Las cifras de [valor] (con «.» decimal) en el [idioma]: su separador decimal, el de miles si se pidió «,», y ceros a la izquierda hasta
     * [ancho] si se pidió «0» (contando lo que ya hay en [sb], el signo): `localizedMagnitude` de Java.
     */
    private fun magnitud(sb: StringBuilder, valor: CharSequence, idioma: IdiomaFormato, m: Marcas, ancho: Int) {
        val inicio = sb.length
        val punto = valor.indexOf('.').let { if (it < 0) valor.length else it }
        var miles = m.miles
        for (j in valor.indices) {
            if (j == punto) {
                sb.append(idioma.decimal)
                miles = false
                continue
            }
            sb.append(valor[j])
            if (miles && j != punto - 1 && (punto - j) % 3 == 1) sb.append(idioma.miles)
        }
        if (ancho != -1 && m.ceros) while (sb.length < ancho) sb.insert(inicio, '0')
    }

    private fun CharSequence.indexOf(c: Char): Int {
        for (i in indices) if (this[i] == c) return i
        return -1
    }

    private fun anchoSinParentesis(ancho: Int, neg: Boolean, m: Marcas) = if (ancho != -1 && neg && m.parentesis) ancho - 1 else ancho

    private fun signoDelante(sb: StringBuilder, neg: Boolean, m: Marcas) {
        if (!neg) {
            if (m.mas) sb.append('+') else if (m.espacio) sb.append(' ')
        } else {
            sb.append(if (m.parentesis) '(' else '-')
        }
    }

    private fun signoDetras(sb: StringBuilder, neg: Boolean, m: Marcas) {
        if (neg && m.parentesis) sb.append(')')
    }

    /** Rellena con espacios hasta [ancho], a la izquierda (o a la derecha con la marca «-»). */
    private fun justificar(t: String, ancho: Int, m: Marcas): String {
        if (ancho == -1 || t.length >= ancho) return t
        val relleno = " ".repeat(ancho - t.length)
        return if (m.izquierda) t + relleno else relleno + t
    }
}
