package es.rafael.calcnumerica.core.chem

import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.linalg.GaussJordanExacto
import es.rafael.calcnumerica.core.linalg.MatrizRacional
import es.rafael.calcnumerica.core.linalg.Racional
import java.math.BigInteger

/** Una reacción escrita: los reactivos y los productos, sin coeficientes. */
class Reaccion(val reactivos: List<Formula>, val productos: List<Formula>) {
    val especies: List<Formula> get() = reactivos + productos

    companion object {
        private val FLECHAS = listOf("<=>", "⇌", "->", "→", "⟶", "=")

        /** «C3H8 + O2 -> CO2 + H2O»: una flecha (->, →, ⇌ o =) y las especies separadas por « + » con espacios (Fe+3 es una carga). */
        fun leer(texto: String): Reaccion {
            val t = texto.trim()
            val flecha = FLECHAS.firstOrNull { t.contains(it) } ?: throw FormulaInvalida(0, "falta la flecha entre reactivos y productos (-> o =)")
            val i = t.indexOf(flecha)
            if (t.indexOf(flecha, i + flecha.length) >= 0) throw FormulaInvalida(t.indexOf(flecha, i + flecha.length), "hay más de una flecha")
            fun lado(s: String, desde: Int): List<Formula> {
                if (s.isBlank()) throw FormulaInvalida(desde, "falta un lado de la reacción")
                var pos = desde
                return s.split(Regex("""\s\+\s""")).map { parte ->
                    val inicio = pos + (parte.length - parte.trimStart().length)
                    pos += parte.length + 3
                    val p = parte.trim()
                    if (p.isNotEmpty() && p[0].isDigit()) throw FormulaInvalida(inicio, "no escribas coeficientes: se calculan")
                    try {
                        Formula.leer(p)
                    } catch (e: FormulaInvalida) {
                        throw FormulaInvalida(inicio + e.posicion, "«$p»: ${e.message}")
                    }
                }
            }
            return Reaccion(lado(t.substring(0, i), 0), lado(t.substring(i + flecha.length), i + flecha.length))
        }
    }
}

/** La reacción con sus [coeficientes] enteros mínimos (uno por especie, en orden). */
class ReaccionAjustada(val reaccion: Reaccion, val coeficientes: List<BigInteger>) {
    fun texto(): String {
        fun lado(fs: List<Formula>, cs: List<BigInteger>) = fs.indices.joinToString(" + ") { k -> (if (cs[k] == BigInteger.ONE) "" else "${cs[k]} ") + fs[k].texto }
        val n = reaccion.reactivos.size
        return lado(reaccion.reactivos, coeficientes.take(n)) + " → " + lado(reaccion.productos, coeficientes.drop(n))
    }
}

/** El núcleo tiene dimensión > 1: hay varias reacciones independientes y no se elige una en silencio. */
class SinAjusteUnico(val dimension: Int) : IllegalArgumentException("hay $dimension reacciones independientes con estas especies: no hay un ajuste único (separa la reacción o quita una especie)")

class ReaccionImposible(mensaje: String) : IllegalArgumentException(mensaje)

/**
 * Ajuste de reacciones por álgebra lineal exacta (fase 21I; Smith y Missen, *Chemical Reaction Equilibrium Analysis*, cap. 2): la matriz de
 * átomos de cada elemento (y la carga, como un elemento más) por especie, con los productos en negativo; su núcleo racional exacto (21H); y su
 * vector reducido a los enteros mínimos. Núcleo 0: imposible; dimensión > 1: sin ajuste único; un coeficiente 0 o de signo contrario: la
 * reacción no es posible con esas especies.
 */
object AjusteReaccion {
    fun ajustar(r: Reaccion, ctx: ContextoCalculo): ReaccionAjustada {
        val especies = r.especies
        val elementos = LinkedHashSet<String>()
        for (e in especies) elementos.addAll(e.atomos.keys)
        val filas = elementos.toList() + (if (especies.any { it.carga != 0 }) listOf("carga") else emptyList())
        if (filas.isEmpty()) throw ReaccionImposible("las especies no tienen átomos ni carga")
        val n = r.reactivos.size
        val m = MatrizRacional(filas.size, especies.size) { i, j ->
            val f = especies[j]
            val v = if (filas[i] == "carga") f.carga else f.atomos[filas[i]] ?: 0
            Racional.de((if (j < n) v else -v).toLong())
        }
        val nucleo = GaussJordanExacto.espacios(m, ctx, anotar = false).nucleo
        if (nucleo.isEmpty()) throw ReaccionImposible("no hay ninguna combinación de estas especies que conserve los átomos y la carga")
        if (nucleo.size > 1) throw SinAjusteUnico(nucleo.size)
        val v = nucleo.single()
        val mcm = v.fold(BigInteger.ONE) { a, x -> a / a.gcd(x.q) * x.q }
        var enteros = v.map { (it.p * (mcm / it.q)) }
        val mcd = enteros.fold(BigInteger.ZERO) { a, x -> a.gcd(x) }
        enteros = enteros.map { it / mcd }
        if (enteros.all { it.signum() <= 0 }) enteros = enteros.map { it.negate() }
        enteros.withIndex().firstOrNull { it.value.signum() <= 0 }?.let { (k, c) ->
            val f = especies[k].texto
            throw ReaccionImposible(if (c.signum() == 0) "«$f» no puede participar: su coeficiente sería 0" else "«$f» tendría que estar al otro lado de la flecha")
        }
        return ReaccionAjustada(r, enteros)
    }
}
