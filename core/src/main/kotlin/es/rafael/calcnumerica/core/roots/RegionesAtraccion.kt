package es.rafael.calcnumerica.core.roots

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.abs

/**
 * A qué raíz converge un método según el punto inicial. [x0s] son los puntos de partida; [indiceRaiz] el índice (en [raices], ordenadas
 * de menor a mayor) de la raíz a la que llegó cada uno, o −1 si el método falló o no convergió; [iteraciones] cuántas gastó.
 */
class RegionesAtraccion(
    val x0s: DoubleArray,
    val indiceRaiz: IntArray,
    val iteraciones: IntArray,
    val raices: DoubleArray,
) : ConSalidas {
    val puntos: Int get() = x0s.size

    /** La fracción de puntos iniciales que acaba en la raíz [k]. */
    fun fraccion(k: Int): Double = indiceRaiz.count { it == k }.toDouble() / puntos

    val fraccionSinConvergencia: Double get() = indiceRaiz.count { it < 0 }.toDouble() / puntos

    override fun salidas(): List<Salida> = listOf(Salida("Raíces alcanzadas", Valor.Vector(raices)))

    override fun toString() = "RegionesAtraccion(raíces=${raices.toList()}, $puntos puntos)"

    /**
     * **Regiones de atracción** (SPEC §4, laboratorio): se lanza el método desde [puntos] puntos iniciales equiespaciados
     * de [a, b] y se anota a qué raíz llega cada uno. Dos finales se consideran la misma raíz si difieren menos de `1e-6·(1+|x|)`. Un
     * método que falla (derivada nula, no converge, función no definida) deja ese punto «sin convergencia»: es información, no un error
     * (para `x³ − x` con Newton, Newton cae en regiones entrelazadas cerca de ±1/√3; Peitgen–Richter, *The Beauty of Fractals*).
     *
     * `metodo` ejecuta el método elegido desde un punto inicial, con el contexto de cálculo que recibe (así se cuentan las evaluaciones y se puede cancelar).
     */
    companion object {
        const val PUNTOS_MINIMOS = 2
        const val PUNTOS_MAXIMOS = 100_000
        private const val TOLERANCIA_RAIZ = 1e-6

        fun calcular(
            metodo: (Double, ContextoCalculo) -> Resultado<Raiz>,
            a0: Double,
            b0: Double,
            puntos: Int,
            ctx: ContextoCalculo,
            nombreMetodo: String,
        ): Resultado<RegionesAtraccion> {
            if (!a0.isFinite() || !b0.isFinite() || a0 == b0) return Resultado.fallo(ErrorNumerico.ParametroInvalido("intervalo", "hace falta un intervalo [a, b] finito con a ≠ b"))
            if (puntos !in PUNTOS_MINIMOS..PUNTOS_MAXIMOS) return Resultado.fallo(ErrorNumerico.ParametroInvalido("puntos iniciales", "deben estar entre $PUNTOS_MINIMOS y $PUNTOS_MAXIMOS"))
            val a = minOf(a0, b0)
            val b = maxOf(a0, b0)
            val inicio = ctx.evaluaciones
            ctx.reservarCeldas(3L * puntos)
            val x0s = DoubleArray(puntos) { if (it == puntos - 1) b else a + (b - a) * it / (puntos - 1) }
            val hallada = DoubleArray(puntos) { Double.NaN }
            val residuos = DoubleArray(puntos) { Double.POSITIVE_INFINITY }
            val iteraciones = IntArray(puntos)
            var total = 0L
            for (i in 0 until puntos) {
                ctx.punto()
                if (i % 8 == 0) ctx.progreso(i.toDouble() / puntos, "puntos iniciales")
                val r = metodo(x0s[i], ctx)
                iteraciones[i] = r.iteraciones
                total += r.iteraciones
                if (r is Resultado.Exito) {
                    hallada[i] = r.valor.x
                    residuos[i] = abs(r.valor.fx)
                }
            }
            // agrupa los finales en raíces distintas y las ordena
            // (de cada grupo se queda con la que tiene menor |f|: así una raíz en 0 sale como 0 y no como -1e-31)
            val distintas = ArrayList<Double>()
            val mejorResiduo = ArrayList<Double>()
            for (i in hallada.indices) {
                val x = hallada[i]
                if (x.isNaN()) continue
                val k = distintas.indexOfFirst { abs(it - x) <= TOLERANCIA_RAIZ * (1.0 + abs(x)) }
                if (k < 0) {
                    distintas.add(x)
                    mejorResiduo.add(residuos[i])
                } else if (residuos[i] < mejorResiduo[k]) {
                    distintas[k] = x
                    mejorResiduo[k] = residuos[i]
                }
            }
            if (distintas.isEmpty()) return Resultado.fallo(ErrorNumerico.SinRaices(a, b, puntos), iteraciones = total.toInt(), evaluaciones = ctx.evaluaciones - inicio)
            distintas.sort()
            val indice = IntArray(puntos) { i ->
                val x = hallada[i]
                if (x.isNaN()) -1 else distintas.indexOfFirst { abs(it - x) <= TOLERANCIA_RAIZ * (1.0 + abs(x)) }
            }
            val regiones = RegionesAtraccion(x0s, indice, iteraciones, distintas.toDoubleArray())
            val traza = Traza(listOf("x₀", "raíz", "iteraciones"), List(puntos) { doubleArrayOf(x0s[it], if (indice[it] >= 0) distintas[indice[it]] else Double.NaN, iteraciones[it].toDouble()) })
            val sin = indice.count { it < 0 }
            val avisos = ArrayList<Aviso>()
            avisos.add(Aviso(CodigoAviso.GENERAL, "$nombreMetodo desde $puntos puntos iniciales equiespaciados de [$a, $b]: ${distintas.size} raíz(ces) alcanzada(s)."))
            if (sin > 0) avisos.add(Aviso(CodigoAviso.GENERAL, "$sin de $puntos puntos iniciales no convergieron (derivada nula, no convergencia o función no definida)."))
            return Resultado.exito(
                regiones,
                CriterioParada.PasosFijos(puntos.toLong()),
                MetodoId.REGIONES_ATRACCION,
                iteraciones = total.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                evaluaciones = ctx.evaluaciones - inicio,
                avisos = avisos,
                traza = traza,
            )
        }
    }
}
