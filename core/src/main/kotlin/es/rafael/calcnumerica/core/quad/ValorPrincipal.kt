package es.rafael.calcnumerica.core.quad

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.formato.formatear
import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.AcumuladorNeumaier
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorEstimado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.roots.FuncionContada
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.roots.FuncionIndefinida
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

/**
 * **Valor principal de Cauchy** (SPEC §6): `PV ∫ₐᵇ g(x)/(x − c) dx = lím_{ε→0} (∫ₐ^{c−ε} + ∫_{c+ε}^b)`, con a < c < b. La integral ordinaria diverge (como ln), pero
 * los dos lados se cancelan.
 *
 * Con m = mín(c − a, b − c) se separa el tramo SIMÉTRICO [c − m, c + m] del resto, que es una integral ordinaria (x − c ≥ m en él):
 *
 *     PV ∫_{c−m}^{c+m} g(x)/(x − c) dx = ∫₀ᵐ [g(c + t) − g(c − t)] / t dt     (el integrando es regular en t = 0: vale 2g′(c))
 *
 * La resta de los dos lados cancela EXACTAMENTE la singularidad, sin ln ni límites; los nodos de Gauss-Kronrod global no tocan t = 0 (en t ≈ 1e-9 la resta pierde
 * ≈ ε/t dígitos, pero ese tramo pesa dt). La comprobación posterior usa la fórmula DISTINTA, restando la singularidad en todo [a, b]:
 * `∫ (g(x) − g(c))/(x − c) dx + g(c)·ln((b − c)/(c − a))`.
 *
 * Referencia: Davis y Rabinowitz, *Methods of Numerical Integration*, 2.ª ed., §2.12; Hunter, «Some Gauss-type formulae for the evaluation of Cauchy principal values», 1972.
 * Si g no es suave en c (g(x) = sign x) el valor principal puede no existir: es un fallo `NoConverge`.
 */
object ValorPrincipal {
    fun integrar(g: FuncionEscalar, a0: Double, b0: Double, c: Double, p: ParametrosIntegral, ctx: ContextoCalculo): Resultado<Integral> {
        p.problema()?.let { return Resultado.fallo(it) }
        val (limites, error) = ordenarLimites(a0, b0)
        if (limites == null) return Resultado.fallo(error!!)
        val a = limites.a
        val b = limites.b
        if (!c.isFinite() || !(c > a && c < b)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("punto singular c", "debe ser un número estrictamente dentro de (a, b) = ($a, $b)"))
        val inicio = ctx.evaluaciones

        fun evaluar(x: Double): Double {
            val v = g.evaluar(x)
            if (!v.isFinite()) throw FuncionIndefinida(x)
            return v
        }
        try {
            val m = min(c - a, b - c)
            val simetrica = FuncionContada(FuncionEscalar { t -> ctx.contarEvaluaciones(1); (evaluar(c + t) - evaluar(c - t)) / t }, ctx)
            val ordinaria = FuncionContada(FuncionEscalar { x -> evaluar(x) / (x - c) }, ctx)
            class Tramo(val codigo: Int, val desde: Double, val hasta: Double, val n: Nucleo)
            val tramos = ArrayList<Tramo>()
            tramos.add(Tramo(0, c - m, c + m, GaussKronrodGlobal.nucleo(simetrica, 0.0, m, p, ctx)))
            if (b - c > m) tramos.add(Tramo(1, c + m, b, GaussKronrodGlobal.nucleo(ordinaria, c + m, b, p, ctx)))
            if (c - a > m) tramos.add(Tramo(2, a, c - m, GaussKronrodGlobal.nucleo(ordinaria, a, c - m, p, ctx)))
            ctx.punto()
            tramos.firstOrNull { !it.n.cumplida }?.let { t ->
                val valorParcial = AcumuladorNeumaier().also { s -> tramos.forEach { s.sumar(it.n.valor) } }.total()
                return Resultado.fallo(
                    ErrorNumerico.NoConverge(
                        t.n.subdivisiones, p.maxSubdivisiones,
                        "en el tramo ${if (t.codigo == 0) "simétrico alrededor de c" else "[${t.desde}, ${t.hasta}]"} no se llega a la tolerancia (error estimado ${"%.2e".formatear(t.n.error)}): " +
                            "si g no es suave en c el valor principal puede no existir",
                    ),
                    Valor.Escalar(limites.signo * valorParcial), t.n.subdivisiones, ctx.evaluaciones - inicio, emptyList(), null,
                )
            }
            val valor = AcumuladorNeumaier()
            val errorTotal = AcumuladorNeumaier()
            val escala = AcumuladorNeumaier()
            for (t in tramos) { valor.sumar(t.n.valor); errorTotal.sumar(t.n.error); escala.sumar(t.n.escala) }
            val v = valor.total()
            val e = errorTotal.total() + 4.0 * EPS * escala.total()
            val avisos = ArrayList<Aviso>()
            avisos.add(
                Aviso(
                    CodigoAviso.GENERAL,
                    "Valor principal de Cauchy de ∫ g(x)/(x − c) dx con c = $c: la integral ordinaria diverge (el integrando no es integrable en c) y se toma el límite simétrico " +
                        "lím (∫ₐ^{c−ε} + ∫_{c+ε}^b).",
                ),
            )
            val comprobacion = comprobar(::evaluar, a, b, c, v, e, escala.total(), p, ctx, avisos)
            val borde = ArrayList<Double>()
            for (t in tramos) {
                if (t.codigo == 0) for (x in t.n.bordes) { borde.add(c - x); borde.add(c + x) } else for (x in t.n.bordes) borde.add(x)
            }
            val bordes = borde.distinct().sorted().toDoubleArray()
            val filas = tramos.map { doubleArrayOf(it.codigo.toDouble(), it.desde, it.hasta, it.n.valor, it.n.error) }
            return Resultado.exito(
                Integral(limites.signo * v, bordes),
                CriterioParada.ToleranciaCombinada(p.tolAbs, p.tolRel),
                MetodoId.INTEG_VALOR_PRINCIPAL,
                errorEstimado = ErrorEstimado(e, if (v != 0.0) e / abs(v) else null, OrigenError.EMBEBIDO),
                iteraciones = tramos.sumOf { it.n.subdivisiones },
                evaluaciones = ctx.evaluaciones - inicio,
                avisos = avisos,
                comprobacion = comprobacion,
                traza = Traza(listOf("tramo", "a", "b", "integral", "error"), filas),
            )
        } catch (e: FuncionIndefinida) {
            return noDefinida(e)
        }
    }

    /** La fórmula restando la singularidad en todo [a, b]: otra rama del cálculo, con otros integrandos. */
    private fun comprobar(
        evaluar: (Double) -> Double,
        a: Double,
        b: Double,
        c: Double,
        valor: Double,
        error: Double,
        escala: Double,
        p: ParametrosIntegral,
        ctx: ContextoCalculo,
        avisos: MutableList<Aviso>,
    ): Comprobacion? {
        val nombre = "Fórmula restando la singularidad (g(x) − g(c))/(x − c)"
        val gc = try {
            evaluar(c)
        } catch (e: FuncionIndefinida) {
            avisos.add(Aviso(CodigoAviso.GENERAL, "No se pudo comprobar con $nombre: g no está definida en c."))
            return null
        }
        val restada = FuncionContada(FuncionEscalar { x -> ctx.contarEvaluaciones(0); (evaluar(x) - gc) / (x - c) }, ctx)
        val izq = GaussKronrodGlobal.nucleo(restada, a, c, ParametrosIntegral(0.0, 1e-10, 500), ctx)
        val der = GaussKronrodGlobal.nucleo(restada, c, b, ParametrosIntegral(0.0, 1e-10, 500), ctx)
        if (!izq.cumplida || !der.cumplida) {
            avisos.add(Aviso(CodigoAviso.GENERAL, "No se pudo comprobar con $nombre: no convergió (g no es lo bastante suave en c)."))
            return null
        }
        val otro = izq.valor + der.valor + gc * ln((b - c) / (c - a))
        val discrepancia = abs(valor - otro)
        val tolerancia = 5.0 * (error + izq.error + der.error) + 8.0 * EPS * max(escala, izq.escala + der.escala + abs(gc))
        val superada = discrepancia <= tolerancia
        if (!superada) avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "$nombre da ${"%.15g".formatearRaiz(otro)} y difiere en ${"%.2e".formatear(discrepancia)}: el valor principal no se da por comprobado."))
        return Comprobacion(nombre, superada, discrepancia)
    }
}
