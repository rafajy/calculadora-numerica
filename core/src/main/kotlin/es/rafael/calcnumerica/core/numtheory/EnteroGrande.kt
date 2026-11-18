package es.rafael.calcnumerica.core.numtheory

import java.math.BigDecimal
import java.math.BigInteger

/** Un entero (o una fracción) leído de un texto, o el error con la posición del carácter (desde 0). */
sealed interface LecturaEntera<out T> {
    data class Ok<T>(val valor: T) : LecturaEntera<T>
    data class Error(val posicion: Int, val mensaje: String) : LecturaEntera<Nothing>
}

/**
 * Enteros de cualquier tamaño escritos como expresión (fase 21C, módulo «Números enteros»): cifras (con espacios o `_` entre grupos),
 * `+ − * ^`, paréntesis y signo, con la precedencia de la calculadora (`-2^2` = −4, `2^3^2` = 512). Así se escribe `2^67 - 1` sin
 * teclear sus 21 cifras. Todo es exacto (`BigInteger`); el resultado se limita a [MAX_BITS] bits para no agotar la memoria.
 *
 * También fracciones exactas: `p/q`, un decimal (`3.14159` = 314159/100000) o una expresión entera.
 */
object EnteroGrande {
    /** El tamaño máximo de un entero del módulo: 10 000 bits (unas 3000 cifras). */
    const val MAX_BITS = 10_000

    fun leer(texto: String): LecturaEntera<BigInteger> = try {
        val p = Lector(texto)
        val v = p.suma()
        p.espacios()
        if (p.i < texto.length) throw FalloLectura(p.i, "sobra «${texto[p.i]}»")
        LecturaEntera.Ok(v)
    } catch (e: FalloLectura) {
        LecturaEntera.Error(e.posicion, e.message ?: "")
    }

    /** Una fracción exacta: `p/q` (cada parte, una expresión entera) o un decimal con punto o coma. */
    fun leerFraccion(texto: String): LecturaEntera<Fraccion> {
        val t = texto.trim()
        Regex("^[+\\-−]?\\d+[.,]\\d*([eE][+\\-]?\\d+)?$").matchEntire(t)?.let {
            val d = BigDecimal(t.replace(',', '.').replace('−', '-'))
            return LecturaEntera.Ok(
                if (d.scale() <= 0) Fraccion(d.toBigIntegerExact(), BigInteger.ONE) else Fraccion.de(d.unscaledValue(), BigInteger.TEN.pow(d.scale())),
            )
        }
        val barra = barraPrincipal(texto)
        if (barra < 0) return when (val r = leer(texto)) {
            is LecturaEntera.Ok -> LecturaEntera.Ok(Fraccion(r.valor, BigInteger.ONE))
            is LecturaEntera.Error -> r
        }
        val p = when (val r = leer(texto.substring(0, barra))) {
            is LecturaEntera.Ok -> r.valor
            is LecturaEntera.Error -> return r
        }
        val q = when (val r = leer(texto.substring(barra + 1))) {
            is LecturaEntera.Ok -> r.valor
            is LecturaEntera.Error -> return LecturaEntera.Error(barra + 1 + r.posicion, r.mensaje)
        }
        if (q.signum() == 0) return LecturaEntera.Error(barra + 1, "el denominador es 0")
        return LecturaEntera.Ok(Fraccion.de(p, q))
    }

    /** La posición de la única «/» fuera de paréntesis (también «÷» del teclado ABC y «∕», como en el analizador de la calculadora), o −1. */
    private fun barraPrincipal(texto: String): Int {
        var nivel = 0
        for ((k, c) in texto.withIndex()) {
            when (c) {
                '(' -> nivel++
                ')' -> nivel--
                '/', '÷', '∕' -> if (nivel == 0) return k
            }
        }
        return -1
    }

    private class FalloLectura(val posicion: Int, mensaje: String) : Exception(mensaje)

    private class Lector(val t: String) {
        var i = 0

        fun espacios() {
            while (i < t.length && t[i].isWhitespace()) i++
        }

        private fun ve(c: Char): Boolean {
            espacios()
            return i < t.length && t[i] == c
        }

        private fun limitar(v: BigInteger, pos: Int): BigInteger {
            if (v.bitLength() > MAX_BITS) throw FalloLectura(pos, "el número tiene más de $MAX_BITS bits (unas 3000 cifras): demasiado grande")
            return v
        }

        fun suma(): BigInteger {
            var v = producto()
            while (true) {
                espacios()
                if (i >= t.length) return v
                val c = t[i]
                val pos = i
                v = when (c) {
                    '+' -> { i++; limitar(v + producto(), pos) }
                    '-', '−' -> { i++; limitar(v - producto(), pos) }
                    else -> return v
                }
            }
        }

        private fun producto(): BigInteger {
            var v = unario()
            while (ve('*') || ve('×') || ve('·')) {
                val pos = i
                i++
                v = limitar(v * unario(), pos)
            }
            return v
        }

        private fun unario(): BigInteger {
            espacios()
            if (i < t.length && (t[i] == '-' || t[i] == '−')) { i++; return unario().negate() }
            if (i < t.length && t[i] == '+') { i++; return unario() }
            return potencia()
        }

        private fun potencia(): BigInteger {
            val base = atomo()
            if (!ve('^')) return base
            val pos = i
            i++
            val exp = unario() // asociativa por la derecha: 2^3^2 = 2^9; admite 2^-1 para dar el error
            if (exp.signum() < 0) throw FalloLectura(pos, "el exponente es negativo: el resultado no es entero")
            if (base.abs() <= BigInteger.ONE) return if (base.signum() == 0 && exp.signum() == 0) BigInteger.ONE else base.pow(if (exp.testBit(0)) 1 else if (base.signum() == 0) 1 else 2)
            if (exp.bitLength() > 31 || base.bitLength().toLong() * exp.toLong() > MAX_BITS + 64) throw FalloLectura(pos, "el número tiene más de $MAX_BITS bits (unas 3000 cifras): demasiado grande")
            return limitar(base.pow(exp.toInt()), pos)
        }

        private fun atomo(): BigInteger {
            espacios()
            if (i >= t.length) throw FalloLectura(i, "falta un número")
            if (t[i] == '(') {
                val pos = i
                i++
                val v = suma()
                if (!ve(')')) throw FalloLectura(pos, "falta cerrar el paréntesis")
                i++
                return v
            }
            val inicio = i
            val sb = StringBuilder()
            while (i < t.length && (t[i].isDigit() || ((t[i] == '_' || t[i] == ' ') && i + 1 < t.length && t[i + 1].isDigit() && sb.isNotEmpty()))) {
                if (t[i].isDigit()) sb.append(t[i])
                i++
            }
            if (sb.isEmpty()) throw FalloLectura(inicio, "«${t[inicio]}» no vale aquí: se esperaba un entero")
            if (sb.length > 3100) throw FalloLectura(inicio, "el número tiene más de $MAX_BITS bits (unas 3000 cifras): demasiado grande")
            if (i < t.length && (t[i] == '.' || t[i] == ',')) throw FalloLectura(i, "solo enteros: sin decimales")
            return limitar(BigInteger(sb.toString()), inicio)
        }
    }
}
