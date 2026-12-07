package es.rafael.calcnumerica.core.quad

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.formato.formatear
import es.rafael.calcnumerica.core.common.AcumuladorNeumaier
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorEstimado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.roots.FuncionContada
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.roots.FuncionIndefinida
import kotlin.math.abs

/**
 * La función acumulada tabulada: `f[i] = F(x[i]) = ∫ₐ^{x[i]} f`. Sus salidas son la [Valor.FuncionTabulada] (que «Guardar en variable» deja llamable en la
 * calculadora con interpolación lineal) y la [Valor.Tabla] (x, F(x)) que se exporta a CSV.
 */
class Acumulada(val x: DoubleArray, val f: DoubleArray) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(
        Salida("F(x) como función tabulada", Valor.FuncionTabulada(x, f)),
        Salida("Tabla (x, F(x))", Valor.Tabla(listOf("x", "F(x)"), List(x.size) { doubleArrayOf(x[it], f[it]) })),
    )

    override fun toString() = "Acumulada(${x.size} puntos en [${x.first()}, ${x.last()}])"
}

/**
 * **Función acumulada** F(x) = ∫ₐˣ f(t) dt (SPEC §6): se calcula en [puntos] abscisas equiespaciadas de [a, b] integrando CADA TRAMO entre abscisas consecutivas con
 * Gauss-Kronrod global (con 1 a 4 regiones iniciales según cuántos puntos haya: pocos puntos son tramos largos, donde una sola regla de 15 nodos podría no ver una estructura
 * estrecha) y sumando de forma acumulada con Neumaier. El error acumulado en x[i] es la suma de los errores estimados de los tramos hasta i.
 *
 * Como F es suave aunque f no lo sea (F es continua aunque f salte), la tabla se interpola bien con la función tabulada: el error de la interpolación lineal entre
 * dos puntos es ≤ h²/8·máx|f′|. La comprobación posterior es la integral TOTAL con otra regla (Simpson adaptativo).
 */
object FuncionAcumulada {
    const val PUNTOS_MINIMOS = 2
    const val PUNTOS_MAXIMOS = 100_000

    fun calcular(f: FuncionEscalar, a0: Double, b0: Double, puntos: Int, p: ParametrosIntegral, ctx: ContextoCalculo): Resultado<Acumulada> {
        p.problema()?.let { return Resultado.fallo(it) }
        if (!a0.isFinite() || !b0.isFinite() || a0 >= b0) return Resultado.fallo(ErrorNumerico.ParametroInvalido("intervalo", "hace falta un intervalo finito con a < b (la tabla va de a hacia b)"))
        if (puntos !in PUNTOS_MINIMOS..PUNTOS_MAXIMOS) return Resultado.fallo(ErrorNumerico.ParametroInvalido("puntos de salida", "deben estar entre $PUNTOS_MINIMOS y $PUNTOS_MAXIMOS"))
        ctx.reservarCeldas(4L * puntos)
        val inicio = ctx.evaluaciones
        val c = FuncionContada(f, ctx)
        val paneles = if (puntos <= 50) 4 else if (puntos <= 400) 2 else 1
        val xs = DoubleArray(puntos) { nodo(a0, b0, it, puntos - 1) }
        val fs = DoubleArray(puntos)
        val errores = DoubleArray(puntos)
        val suma = AcumuladorNeumaier()
        val errorAcum = AcumuladorNeumaier()
        val escala = AcumuladorNeumaier()
        try {
            for (i in 1 until puntos) {
                ctx.punto()
                if (i % 16 == 0) ctx.progreso(i.toDouble() / puntos, "tramos")
                val n = GaussKronrodGlobal.nucleo(c, xs[i - 1], xs[i], p, ctx, paneles)
                if (!n.cumplida) {
                    return Resultado.fallo(
                        ErrorNumerico.NoConverge(n.subdivisiones, p.maxSubdivisiones, "en el tramo [${xs[i - 1]}, ${xs[i]}] no se llega a la tolerancia (error estimado ${"%.2e".formatear(n.error)})${n.motivoSiNo?.let { ": $it" } ?: ""}"),
                        null, i, ctx.evaluaciones - inicio, emptyList(), null,
                    )
                }
                suma.sumar(n.valor)
                errorAcum.sumar(n.error)
                escala.sumar(n.escala)
                fs[i] = suma.total()
                errores[i] = errorAcum.total()
            }
        } catch (e: FuncionIndefinida) {
            return noDefinida(e)
        }
        ctx.punto()
        val total = fs.last()
        val errorTotal = errores.last() + 4.0 * EPS * escala.total()
        val avisos = ArrayList<es.rafael.calcnumerica.core.common.Aviso>()
        val comprobacion = try {
            ComprobacionIntegral.otraRegla(c, xs.first(), xs.last(), total, errorTotal, escala.total(), usadoGk = true, ctx = ctx, avisos = avisos)
        } catch (e: FuncionIndefinida) {
            null
        }
        val traza = Traza(listOf("x", "F(x)", "error acumulado"), List(puntos) { doubleArrayOf(xs[it], fs[it], errores[it]) })
        return Resultado.exito(
            Acumulada(xs, fs),
            CriterioParada.PasosFijos((puntos - 1).toLong()),
            MetodoId.INTEG_ACUMULADA,
            errorEstimado = ErrorEstimado(errorTotal, if (total != 0.0) errorTotal / abs(total) else null, OrigenError.EMBEBIDO),
            iteraciones = puntos - 1,
            evaluaciones = ctx.evaluaciones - inicio,
            avisos = avisos,
            comprobacion = comprobacion,
            traza = traza,
        )
    }
}
