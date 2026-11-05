package es.rafael.calcnumerica.core.roots

import es.rafael.calcnumerica.core.common.Candidato
import es.rafael.calcnumerica.core.common.Comparacion
import es.rafael.calcnumerica.core.common.Comparador
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.abs

/**
 * La comparación de métodos de raíces: la [comparacion] (una fila por método), la [raizReferencia] (la del método de menor residuo,
 * pulida con Brent a precisión de máquina si hay encierro) y el orden de convergencia observado de cada método que tuvo éxito.
 */
class ComparacionRaices(
    val comparacion: Comparacion<Raiz>,
    val raizReferencia: Double,
    val ordenes: Map<MetodoId, OrdenObservado>,
) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(Salida("Raíz de referencia", Valor.Escalar(raizReferencia)))
    override fun toString() = "ComparacionRaices(${comparacion.filas.size} métodos, referencia=$raizReferencia)"
}

/**
 * **Comparar métodos de raíces** (SPEC §15 y §4): ejecuta con el mismo problema los métodos con encierro (bisección, Illinois, Brent,
 * TOMS 748 en [a, b]), la secante (desde a y b), los abiertos Newton numérico, Halley y Newton modificado (desde x₀, por omisión el
 * punto medio) y el automático, con el [Comparador] genérico. Los métodos que fallan son filas con su mensaje. Los órdenes de
 * convergencia se miden contra una raíz de referencia a precisión de máquina (Brent con tolerancia 4ε), no contra la propia salida del método.
 */
object ComparadorRaices {
    fun comparar(f: FuncionEscalar, a0: Double, b0: Double, x0: Double?, p: ParametrosRaiz, ctx: ContextoCalculo): Resultado<ComparacionRaices> {
        if (!a0.isFinite() || !b0.isFinite() || a0 == b0) return Resultado.fallo(ErrorNumerico.ParametroInvalido("intervalo", "hace falta un intervalo [a, b] finito con a ≠ b"))
        if (x0 != null && !x0.isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("punto inicial", "debe ser un número finito"))
        p.problema()?.let { return Resultado.fallo(it) }
        val a = minOf(a0, b0)
        val b = maxOf(a0, b0)
        val inicial = x0 ?: (0.5 * a + 0.5 * b)
        val inicio = ctx.evaluaciones

        fun c(id: MetodoId, cuerpo: (ContextoCalculo) -> Resultado<Raiz>) = Candidato(id, Trabajo<Raiz> { cuerpo(it) })
        val candidatos = listOf(
            c(MetodoId.BISECCION) { Biseccion.resolver(f, a, b, p, it) },
            c(MetodoId.ILLINOIS) { Illinois.resolver(f, a, b, p, it) },
            c(MetodoId.BRENT) { Brent.resolver(f, a, b, p, it) },
            c(MetodoId.TOMS748) { Toms748.resolver(f, a, b, p, it) },
            c(MetodoId.SECANTE) { Secante.resolver(f, a, b, p, it) },
            c(MetodoId.NEWTON_NUMERICO) { NewtonNumerico.resolver(f, inicial, p, it) },
            c(MetodoId.HALLEY) { Halley.resolver(f, null, null, inicial, p, it) },
            c(MetodoId.NEWTON_MODIFICADO) { NewtonModificado.resolver(f, null, null, null, inicial, p, it) },
            c(MetodoId.RAICES_AUTOMATICO) { Automatico.resolver(f, a, b, inicial, p, it) },
        )
        val comparacion = Comparador.comparar(candidatos, ctx) { x, y -> abs(x.x - y.x) }
        val referencia = comparacion.referencia
            ?: return Resultado.fallo(
                ErrorNumerico.ProblemaIncompatible(
                    "ningún método halló una raíz en [$a, $b] (" + comparacion.filas.joinToString("; ") { "${it.metodo}: ${it.mensaje}" } + ")",
                ),
                iteraciones = comparacion.filas.sumOf { it.iteraciones },
                evaluaciones = ctx.evaluaciones - inicio,
            )
        val x = (referencia.resultado as Resultado.Exito<Raiz>).valor.x
        // referencia a precisión de máquina: Brent en un entorno de la raíz que cambie de signo (si no, la del método de menor residuo)
        val precisa = ParametrosRaiz(tolAbs = 1e-300, tolRel = 4.0 * EPS, maxIter = 500)
        val raizExacta = pulir(f, x, precisa, ctx) ?: x
        val ordenes = HashMap<MetodoId, OrdenObservado>()
        for (fila in comparacion.filas) {
            val traza = fila.resultado.traza
            if (fila.exito && traza != null) ordenes[fila.metodo] = OrdenConvergencia.desdeTraza(traza, raizExacta)
        }
        return Resultado.exito(
            ComparacionRaices(comparacion, raizExacta, ordenes),
            CriterioParada.PasosFijos(comparacion.filas.size.toLong()),
            MetodoId.COMPARACION_RAICES,
            iteraciones = comparacion.filas.sumOf { it.iteraciones },
            evaluaciones = ctx.evaluaciones - inicio,
        )
    }

    /** Brent con precisión de máquina en un entorno de [x] con cambio de signo; `null` si no se encuentra (se usa [x] tal cual). */
    private fun pulir(f: FuncionEscalar, x: Double, precisa: ParametrosRaiz, ctx: ContextoCalculo): Double? {
        val ancho = 1e-6 * (1.0 + abs(x))
        val lo = x - ancho
        val hi = x + ancho
        ctx.contarEvaluaciones(2)
        val flo = f.evaluar(lo)
        val fhi = f.evaluar(hi)
        if (!flo.isFinite() || !fhi.isFinite() || (flo < 0.0) == (fhi < 0.0) || flo == 0.0 || fhi == 0.0) return null
        val r = Brent.resolver(f, lo, hi, precisa, ctx)
        return (r as? Resultado.Exito<Raiz>)?.valor?.x
    }
}
