package es.rafael.calcnumerica.core.ode

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.Candidato
import es.rafael.calcnumerica.core.common.Comparacion
import es.rafael.calcnumerica.core.common.Comparador
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorEstimado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Residuo
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow

/** Un nivel del refinamiento: h, los pasos, el estado final, el cambio respecto al nivel anterior y el orden observado. */
class NivelRefinamiento(val h: Double, val pasos: Int, final: DoubleArray, val cambio: Double?, val orden: Double?) {
    private val f = final.copyOf()
    val final: DoubleArray get() = f.copyOf()
}

/** El refinamiento de malla: una fila por nivel y el estado final del más fino (guardable). */
class RefinamientoEdo internal constructor(val metodo: MetodoId, val nombres: List<String>, val filas: List<NivelRefinamiento>) : ConSalidas {
    fun tabla(): Valor.Tabla = Valor.Tabla(
        listOf("h", "pasos", "cambio ‖Δy(t₁)‖∞", "orden observado") + nombres.map { "$it(t₁)" },
        filas.map { doubleArrayOf(it.h, it.pasos.toDouble(), it.cambio ?: 0.0, it.orden ?: 0.0) + it.final },
    )

    override fun salidas(): List<Salida> = listOf(
        Salida("estado final con el h más fino (${nombres.joinToString(", ")})", Valor.Vector(filas.last().final)),
        Salida("refinamiento de malla", tabla()),
    )

    override fun toString() = "RefinamientoEdo($metodo, ${filas.size} niveles)"
}

/**
 * **Refinamiento de malla** (SPEC §13): el mismo método de paso fijo con h, h/2, h/4…; en cada nivel, el cambio del estado final respecto al
 * anterior y el orden observado p ≈ log₂(Δₖ₋₁/Δₖ), que debe acercarse al teórico si la solución es suave y el redondeo no domina
 * (Hairer, Nørsett y Wanner, *Solving ODE I*, §II.4). El error del nivel más fino se estima con Richardson: Δ/(2ᵖ − 1).
 */
object Refinamiento {
    const val MAX_NIVELES = 12

    fun refinar(
        metodo: MetodoId, sistema: SistemaEdo, t0: Double, t1: Double, y0: DoubleArray, h: Double, niveles: Int,
        ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados),
    ): Resultado<RefinamientoEdo> {
        if (Integrador.esAdaptativo(metodo)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("método", "el refinamiento de malla es para los métodos de paso fijo"))
        if (niveles !in 2..MAX_NIVELES) return Resultado.fallo(ErrorNumerico.ParametroInvalido("niveles", "deben estar entre 2 y $MAX_NIVELES"))
        val filas = ArrayList<NivelRefinamiento>()
        var evaluaciones = 0L
        var cambioAnterior: Double? = null
        for (k in 0 until niveles) {
            ctx.punto()
            ctx.progreso(k.toDouble() / niveles, "h/${1L shl k}")
            val r = Integrador.resolver(metodo, sistema, t0, t1, y0, OpcionesEdo(paso = h / 2.0.pow(k), comprobar = false), ctx)
            evaluaciones += r.evaluaciones
            if (r !is Resultado.Exito) {
                return if (filas.isEmpty()) r.let { Resultado.fallo((it as Resultado.Fallo).error, evaluaciones = evaluaciones) }
                else Resultado.fallo((r as Resultado.Fallo).error, Valor.Vector(filas.last().final), filas.size, evaluaciones)
            }
            val final = r.valor.final()
            val cambio = filas.lastOrNull()?.let { prev -> final.indices.maxOf { abs(final[it] - prev.final[it]) } }
            val orden = if (cambio != null && cambioAnterior != null && cambio > 0 && cambioAnterior > 0) ln(cambioAnterior / cambio) / ln(2.0) else null
            filas.add(NivelRefinamiento(abs(t1 - t0) / r.valor.pasosAceptados, r.valor.pasosAceptados.toInt(), final, cambio, orden))
            cambioAnterior = cambio
        }
        val p = Integrador.orden(metodo)
        val ultimo = filas.last()
        val escala = ultimo.final.maxOf { abs(it) }
        val errorAbs = (ultimo.cambio ?: 0.0) / (2.0.pow(p) - 1)
        val traza = Traza(listOf("h", "pasos", "cambio", "orden"), filas.map { doubleArrayOf(it.h, it.pasos.toDouble(), it.cambio ?: Double.NaN, it.orden ?: Double.NaN) }.map { f -> DoubleArray(f.size) { if (f[it].isNaN()) 0.0 else f[it] } })
        return Resultado.exito(
            RefinamientoEdo(metodo, sistema.nombres, filas), CriterioParada.PasosFijos(ultimo.pasos.toLong()), MetodoId.EDO_REFINAMIENTO,
            errorEstimado = ErrorEstimado(errorAbs, if (escala > 0) errorAbs / escala else null, OrigenError.DIFERENCIA_ENTRE_MALLAS),
            iteraciones = niveles, evaluaciones = evaluaciones, traza = traza,
        )
    }
}

/** La comparativa de esquemas: la del comparador común (filas, referencia y discrepancias). */
class ComparativaEdo internal constructor(val comparacion: Comparacion<SolucionEdo>) : ConSalidas {
    override fun salidas(): List<Salida> {
        val filas = comparacion.filas.filter { it.exito }
        val primera = (filas.firstOrNull()?.resultado as? Resultado.Exito)?.valor
        return buildList {
            primera?.let { add(Salida("estado final del primer esquema", Valor.Vector(it.final()))) }
            add(Salida("comparativa (nº, pasos, evaluaciones, discrepancia, tiempo ms)", Valor.Tabla(
                listOf("nº", "pasos", "evaluaciones", "discrepancia", "tiempo ms"),
                comparacion.filas.mapIndexed { i, f -> doubleArrayOf((i + 1).toDouble(), ((f.resultado as? Resultado.Exito)?.valor?.pasosAceptados ?: 0).toDouble(), f.evaluaciones.toDouble(), f.discrepancia ?: 0.0, f.tiempoMs.toDouble()) },
            )))
        }
    }

    override fun toString() = "ComparativaEdo(${comparacion.filas.size} esquemas)"
}

/**
 * **Comparativa de 2 a 4 esquemas** (SPEC §13) con el comparador común (3B): cada uno con el h dado (los de paso fijo) o la tolerancia dada
 * (los adaptativos). La referencia es el de menor error estimado y la discrepancia, la distancia ‖y(t₁) − y_ref(t₁)‖∞.
 */
object Comparativa {
    fun comparar(
        metodos: List<MetodoId>, sistema: SistemaEdo, t0: Double, t1: Double, y0: DoubleArray, opciones: OpcionesEdo,
        ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados),
    ): Resultado<ComparativaEdo> {
        if (metodos.size !in 2..4) return Resultado.fallo(ErrorNumerico.ParametroInvalido("esquemas", "elige de 2 a 4 esquemas"))
        if (metodos.toSet().size != metodos.size) return Resultado.fallo(ErrorNumerico.ParametroInvalido("esquemas", "hay esquemas repetidos"))
        val candidatos = metodos.map { m ->
            Candidato(m, Trabajo<SolucionEdo> { c ->
                // el comparador elige como referencia el de menor «residuo»: en una EDO es el error estimado del estado final
                when (val r = Integrador.resolver(m, sistema, t0, t1, y0, opciones.copy(evento = null), c)) {
                    is Resultado.Exito -> Resultado.exito(
                        r.valor, r.criterioParada, r.metodo, r.errorEstimado,
                        Residuo(r.errorEstimado?.absoluto ?: Double.MAX_VALUE, max(r.valor.final().maxOf { abs(it) }, Double.MIN_VALUE), "error estimado del estado final"),
                        r.iteraciones, r.evaluaciones, r.avisos, r.comprobacion, r.traza,
                    )
                    is Resultado.Fallo -> r
                }
            })
        }
        val comp = Comparador.comparar(candidatos, ctx) { a, b -> a.final().indices.maxOf { abs(a.final()[it] - b.final()[it]) } }
        val evaluaciones = comp.filas.sumOf { it.evaluaciones }
        return Resultado.exito(ComparativaEdo(comp), CriterioParada.MetodoDirecto, MetodoId.EDO_COMPARATIVA, iteraciones = metodos.size, evaluaciones = evaluaciones)
    }
}
