package es.rafael.calcnumerica.core.multi

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorEstimado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.InterrupcionCalculo
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.deriv.FuncionMultivariable
import es.rafael.calcnumerica.core.interp.FormulaLegible
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * [puntos]: 3 o 5 (Gauss-Legendre por variable); [subdivisiones]: las de la primera malla en cada variable; cada nivel las duplica, hasta
 * [maxNiveles] mallas. Para cuando dos mallas seguidas difieren menos que máx([tolAbs], [tolRel]·|I|). [comprobar]: contrastar con la otra regla.
 */
data class OpcionesMultiple(
    val puntos: Int = 5,
    val subdivisiones: Int = 1,
    val maxNiveles: Int = 10,
    val tolRel: Double = 1e-10,
    val tolAbs: Double = 0.0,
    val comprobar: Boolean = true,
)

/** El valor de la integral y la malla final (subdivisiones por variable y nodos evaluados). */
class ResultadoMultiple internal constructor(val valor: Double, val subdivisiones: Int, val nodos: Long, val puntos: Int) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(Salida("integral", Valor.Escalar(valor)))
    override fun toString() = "ResultadoMultiple($valor, $subdivisiones subdivisiones, $nodos nodos)"
}

/**
 * **Integrales dobles y triples por Gauss-Legendre en producto tensorial** (SPEC §7; Davis y Rabinowitz, *Methods of Numerical Integration*,
 * 2.ª ed., §5.6; Stroud, *Approximate Calculation of Multiple Integrals*): la integral iterada ∫ ∫ (∫) f·J, con k subintervalos y la regla de
 * 3 o 5 puntos en cada variable (exacta hasta grado 5 o 9 por variable), y los límites de cada variable evaluados en los nodos de las
 * exteriores. Se **duplica** k mientras dos mallas difieran más de la tolerancia: esa diferencia es el error estimado (sin dividir por 2^(2m) − 1:
 * con una singularidad el orden real es menor y la extrapolación daría una cota falsa). Cada malla reserva sus (k·m)^d nodos frente al límite de
 * celdas; pasarse es un fallo tipado con la mejor aproximación.
 */
object IntegralMultiple {
    private class NoDefinida(val punto: DoubleArray) : ExcepcionLigera(null)

    private val X3 = doubleArrayOf(-sqrt(0.6), 0.0, sqrt(0.6))
    private val W3 = doubleArrayOf(5.0 / 9, 8.0 / 9, 5.0 / 9)
    private val X5: DoubleArray = run {
        val a = sqrt(5 - 2 * sqrt(10.0 / 7)) / 3
        val b = sqrt(5 + 2 * sqrt(10.0 / 7)) / 3
        doubleArrayOf(-b, -a, 0.0, a, b)
    }
    private val W5: DoubleArray = run {
        val a = (322 + 13 * sqrt(70.0)) / 900
        val b = (322 - 13 * sqrt(70.0)) / 900
        doubleArrayOf(b, a, 128.0 / 225, a, b)
    }

    fun integrar(
        f: FuncionMultivariable,
        limites: List<Limite>,
        coordenadas: Coordenadas,
        opciones: OpcionesMultiple = OpcionesMultiple(),
        ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados),
    ): Resultado<ResultadoMultiple> {
        val d = limites.size
        if (d !in 2..3) return Resultado.fallo(ErrorNumerico.ParametroInvalido("dimensión", "solo integrales dobles o triples (hay $d límites)"))
        if (!coordenadas.admite(d)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("coordenadas", "las ${coordenadas.name.lowercase()} son de dimensión ${coordenadas.dimension}, no $d"))
        if (opciones.puntos != 3 && opciones.puntos != 5) return Resultado.fallo(ErrorNumerico.ParametroInvalido("puntos", "Gauss-Legendre de 3 o de 5 puntos"))
        if (opciones.subdivisiones < 1 || opciones.maxNiveles < 1) return Resultado.fallo(ErrorNumerico.ParametroInvalido("subdivisiones", "deben ser ≥ 1"))
        if (!(opciones.tolRel >= 0 && opciones.tolAbs >= 0)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("tolerancia", "debe ser ≥ 0"))
        val filas = ArrayList<DoubleArray>()
        var evaluaciones = 0L
        var anterior: Double? = null
        var actual = 0.0
        var k = opciones.subdivisiones
        var nodos = 0L
        try {
            for (nivel in 1..opciones.maxNiveles) {
                nodos = (k.toDouble() * opciones.puntos).pow(d).toLong()
                try {
                    ctx.reservarCeldas(nodos)
                } catch (e: InterrupcionCalculo) {
                    val memoria = e.error as? ErrorNumerico.MemoriaInsuficiente ?: throw e
                    return Resultado.fallo(memoria, anterior?.let { Valor.Escalar(it) }, nivel - 1, evaluaciones, traza = traza(filas))
                }
                ctx.progreso((nivel - 1).toDouble() / opciones.maxNiveles, "k = $k")
                actual = malla(f, limites, coordenadas, opciones.puntos, k, ctx)
                evaluaciones += nodos
                val dif = anterior?.let { abs(actual - it) }
                filas.add(doubleArrayOf(k.toDouble(), nodos.toDouble(), actual, dif ?: 0.0))
                val tol = max(opciones.tolAbs, opciones.tolRel * abs(actual))
                if (dif != null && dif <= tol) return cerrar(f, limites, coordenadas, opciones, actual, dif, k, nodos, nivel, evaluaciones, filas, ctx)
                if (opciones.maxNiveles == 1) {
                    // una sola malla pedida: el valor, sin estimación del error
                    return Resultado.exito(
                        ResultadoMultiple(actual, k, nodos, opciones.puntos), CriterioParada.PasosFijos(nodos), metodo(d), iteraciones = 1, evaluaciones = evaluaciones,
                        avisos = listOf(Aviso(CodigoAviso.GENERAL, "una sola malla: sin estimación del error (hacen falta dos)")), traza = traza(filas),
                    )
                }
                anterior = actual
                k *= 2
            }
        } catch (e: NoDefinida) {
            return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(e.punto.firstOrNull(), "el integrando o un límite no está definido (o no es finito) en (${e.punto.joinToString(", ") { FormulaLegible.corto(it) }})"), evaluaciones = evaluaciones, traza = traza(filas))
        }
        return Resultado.fallo(
            ErrorNumerico.NoConverge(opciones.maxNiveles, opciones.maxNiveles, "dos mallas seguidas aún difieren ${FormulaLegible.corto(abs(actual - (anterior ?: actual)))}"),
            Valor.Escalar(actual), opciones.maxNiveles, evaluaciones, traza = traza(filas),
        )
    }

    private fun metodo(d: Int) = if (d == 2) MetodoId.MULTI_DOBLE else MetodoId.MULTI_TRIPLE

    private fun traza(filas: List<DoubleArray>) = Traza(listOf("subdivisiones", "nodos", "integral", "diferencia"), filas.map { it.copyOf() })

    private fun cerrar(
        f: FuncionMultivariable, limites: List<Limite>, coordenadas: Coordenadas, o: OpcionesMultiple, valor: Double, dif: Double,
        k: Int, nodos: Long, niveles: Int, evaluaciones0: Long, filas: List<DoubleArray>, ctx: ContextoCalculo,
    ): Resultado<ResultadoMultiple> {
        var evaluaciones = evaluaciones0
        var comprobacion: Comprobacion? = null
        val avisos = ArrayList<Aviso>()
        if (o.comprobar) {
            // Auditoría 2026-11-29 (BUG-003): la otra regla se refina en SU PROPIA malla hasta la misma tolerancia (como en la 25B). Evaluada en la
            // malla final de esta, la de 3 puntos aún no ha convergido y la comprobación fallaba con integrandos suaves (la bola en esféricas).
            val otra = if (o.puntos == 5) 3 else 5
            var kk = o.subdivisiones
            var previo: Double? = null
            var v = 0.0
            var difOtra = Double.POSITIVE_INFINITY
            for (nivel in 1..o.maxNiveles) {
                val nodosOtra = (kk.toDouble() * otra).pow(limites.size).toLong()
                val puede = try { ctx.reservarCeldas(nodosOtra); true } catch (e: InterrupcionCalculo) { if (e.error is ErrorNumerico.MemoriaInsuficiente) false else throw e }
                if (!puede) break
                v = malla(f, limites, coordenadas, otra, kk, ctx)
                evaluaciones += nodosOtra
                previo?.let { difOtra = abs(v - it) }
                if (difOtra <= max(o.tolAbs, o.tolRel * abs(v))) break
                previo = v
                kk *= 2
            }
            if (difOtra.isFinite()) { // con una sola malla de la otra regla no hay nada que contrastar
                val discrepancia = abs(v - valor)
                val ok = discrepancia <= 5 * (dif + difOtra) + 1e-13 * max(abs(valor), Double.MIN_VALUE)
                comprobacion = Comprobacion("Gauss-Legendre de $otra puntos con su propia malla", ok, discrepancia)
                if (!ok) avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "con la regla de $otra puntos (refinada aparte) la integral difiere ${FormulaLegible.corto(discrepancia)}, más que los errores estimados de las dos: puede que el integrando o los límites no sean suaves"))
            }
        }
        val escala = abs(valor)
        return Resultado.exito(
            ResultadoMultiple(valor, k, nodos, o.puntos), CriterioParada.ToleranciaCombinada(o.tolAbs, o.tolRel), metodo(limites.size),
            errorEstimado = ErrorEstimado(dif, if (escala > 0) dif / escala else null, OrigenError.DIFERENCIA_ENTRE_MALLAS),
            iteraciones = niveles, evaluaciones = evaluaciones, avisos = avisos, comprobacion = comprobacion, traza = traza(filas),
        )
    }

    /** La integral iterada en la malla de k subintervalos por variable con la regla de [m] puntos. */
    private fun malla(f: FuncionMultivariable, limites: List<Limite>, coordenadas: Coordenadas, m: Int, k: Int, ctx: ContextoCalculo): Double {
        val x = if (m == 3) X3 else X5
        val w = if (m == 3) W3 else W5
        val d = limites.size
        val v = DoubleArray(d)
        var cuenta = 0L
        fun nivel(j: Int): Double {
            val exteriores = v.copyOf(j)
            val a = limites[j].inferior.evaluar(exteriores)
            val b = limites[j].superior.evaluar(exteriores)
            if (!a.isFinite() || !b.isFinite()) throw NoDefinida(exteriores)
            val h = (b - a) / k
            var suma = 0.0
            for (p in 0 until k) {
                val centro = a + h * (p + 0.5)
                var parcial = 0.0
                for (q in 0 until m) {
                    v[j] = centro + 0.5 * h * x[q]
                    val valor = if (j == d - 1) {
                        if (++cuenta % 4096 == 0L) { ctx.punto(); ctx.contarEvaluaciones(4096) }
                        val fv = f.evaluar(v) * coordenadas.jacobiano(v)
                        if (!fv.isFinite()) throw NoDefinida(v.copyOf())
                        fv
                    } else nivel(j + 1)
                    parcial += w[q] * valor
                }
                suma += 0.5 * h * parcial
            }
            return suma
        }
        val r = nivel(0)
        ctx.contarEvaluaciones((cuenta % 4096).toInt())
        return r
    }
}
