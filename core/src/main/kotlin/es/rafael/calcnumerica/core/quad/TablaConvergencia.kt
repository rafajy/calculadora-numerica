package es.rafael.calcnumerica.core.quad

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.roots.FuncionContada
import kotlin.math.abs
import kotlin.math.ln

/**
 * La tabla de convergencia de una regla compuesta (SPEC §6: «tabla y curva de convergencia»): la regla con n = m, 2m, 4m… subintervalos
 * (m = su múltiplo mínimo), con la diferencia entre aproximaciones sucesivas `dₖ = |I(nₖ) − I(nₖ₋₁)|` y el ORDEN observado
 * `log₂(dₖ₋₁/dₖ)`: en un integrando suave debe acercarse al orden teórico de la regla, y si no, algo del integrando (una esquina, una
 * singularidad) le quita precisión. Se para al llegar al redondeo (dₖ ≤ 8·ε·∫|f|) o a [NIVELES] niveles.
 */
internal object TablaConvergencia {
    const val NIVELES = 12
    const val N_MAXIMO = 1 shl 22

    class Tabla(val traza: Traza, val ordenes: List<Double>)

    fun construir(regla: ReglaCompuesta, f: FuncionContada, a: Double, b: Double, ctx: ContextoCalculo): Tabla {
        val filas = ArrayList<DoubleArray>()
        var previo = Double.NaN
        var dPrevia = Double.NaN
        val ordenes = ArrayList<Double>()
        var n = regla.multiplo
        for (k in 0 until NIVELES) {
            if (n > N_MAXIMO) break
            ctx.punto()
            val e = regla.integrar(f, a, b, n, ctx)
            val d = if (previo.isNaN()) Double.NaN else abs(e.valor - previo)
            val ruido = 8.0 * EPS * e.absoluto
            val orden = if (!d.isNaN() && !dPrevia.isNaN() && d > ruido && dPrevia > ruido) ln(dPrevia / d) / ln(2.0) else Double.NaN
            filas.add(doubleArrayOf(n.toDouble(), e.valor, d, orden))
            if (!orden.isNaN()) ordenes.add(orden)
            previo = e.valor
            dPrevia = d
            if (!d.isNaN() && d <= ruido && k >= 3) break // ya en el redondeo
            n *= 2
        }
        return Tabla(Traza(listOf("n", "I(n)", "diferencia", "orden"), filas), ordenes)
    }

    /** La mediana de los últimos 3 órdenes observados, o `null` si hay menos de 2. */
    fun ordenFinal(t: Tabla): Double? {
        val u = t.ordenes.takeLast(3)
        if (u.size < 2) return null
        return u.sorted()[u.size / 2]
    }
}
