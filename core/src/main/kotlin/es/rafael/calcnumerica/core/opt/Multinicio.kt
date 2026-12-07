package es.rafael.calcnumerica.core.opt

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.deriv.FuncionMultivariable
import es.rafael.calcnumerica.core.linalg.contextoPorOmision
import kotlin.math.abs
import kotlin.math.max

/** Opciones del multinicio: cuántos [arranques], la [semilla] de los puntos iniciales y las opciones del método local (BFGS). */
class OpcionesMultinicio(val arranques: Int = 30, val semilla: Long = 1L, val local: OpcionesOptimizacion = OpcionesOptimizacion())

/** Un mínimo local encontrado: su [x], [fx], cuántos arranques llegaron a él ([veces]) y la clasificación de la hessiana. */
class MinimoEncontrado internal constructor(val x: DoubleArray, val fx: Double, val veces: Int, val clasificacion: TipoPunto?)

/**
 * El resultado del multinicio: los mínimos locales DISTINTOS ordenados por f, cuántos arranques acabaron en otro punto estacionario que no es mínimo ([otros])
 * y cuántos no convergieron ([fallidos]).
 */
class ResultadoMultinicio internal constructor(val minimos: List<MinimoEncontrado>, val arranques: Int, val otros: Int, val fallidos: Int, val inicios: List<DoubleArray>) : ConSalidas {
    override fun salidas(): List<Salida> {
        val n = minimos.first().x.size
        val columnas = (1..n).map { "x$it" } + listOf("f", "arranques")
        return listOf(
            Salida("mejor x encontrado", Valor.Vector(minimos.first().x)),
            Salida("f del mejor encontrado", Valor.Escalar(minimos.first().fx)),
            Salida("mínimos locales", Valor.Tabla(columnas, minimos.map { m -> m.x + doubleArrayOf(m.fx, m.veces.toDouble()) })),
        )
    }

    override fun toString() = "ResultadoMultinicio(${minimos.size} mínimos de $arranques arranques)"
}

/**
 * **Multinicio** (SPEC §11): BFGS ([Bfgs]) desde [OpcionesMultinicio.arranques] puntos de la caja l ≤ x ≤ u repartidos por **hipercubo latino** (McKay, Beckman y
 * Conover, 1979: cada variable se divide en tantas franjas como arranques y cada franja se usa una vez) con la semilla dada (reproducible), y agrupación de los
 * mínimos que coinciden (‖x − y‖∞ ≤ 10⁻⁴·(1 + ‖y‖∞)). Solo se cuentan los puntos que la hessiana clasifica como mínimo local; la caja es para los ARRANQUES, el
 * método local puede salir de ella. El mejor es el mejor ENCONTRADO: nunca se afirma que sea el mínimo global.
 */
object Multinicio {
    fun minimizar(
        f: FuncionMultivariable, inferior: DoubleArray, superior: DoubleArray, op: OpcionesMultinicio = OpcionesMultinicio(), ctx: ContextoCalculo = contextoPorOmision(),
    ): Resultado<ResultadoMultinicio> {
        val n = inferior.size
        if (n == 0 || superior.size != n) return Resultado.fallo(ErrorNumerico.ParametroInvalido("caja", "hacen falta una cota inferior y una superior por variable"))
        for (i in 0 until n) {
            if (!inferior[i].isFinite() || !superior[i].isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("caja", "las cotas de la caja de arranques deben ser números finitos"))
            if (!(inferior[i] < superior[i])) return Resultado.fallo(ErrorNumerico.ParametroInvalido("caja", "en la variable ${i + 1} la cota inferior debe ser menor que la superior"))
        }
        if (op.arranques !in 1..10_000) return Resultado.fallo(ErrorNumerico.ParametroInvalido("arranques", "debe ser un entero entre 1 y 10 000"))
        Validacion.entrada(DoubleArray(n) { 0.5 * (inferior[it] + superior[it]) }, op.local)?.let { return Resultado.fallo(it) }
        val inicios = hipercuboLatino(inferior, superior, op.arranques, Rng(op.semilla))
        val minimos = ArrayList<MinimoEncontrado>()
        val traza = TrazaOpt(listOf("arranque", "f final", "‖∇f‖∞", "iteraciones", "mínimo nº (0 = ninguno)"))
        var otros = 0
        var fallidos = 0
        var evaluaciones = 0L
        for ((k, x0) in inicios.withIndex()) {
            ctx.punto()
            ctx.progreso(k.toDouble() / inicios.size, "arranque ${k + 1} de ${inicios.size}")
            val r = Bfgs.minimizar(f, x0, op.local, ctx)
            evaluaciones += r.evaluaciones
            if (r !is Resultado.Exito) { fallidos++; traza.anotar(k + 1.0, 0.0, 0.0, r.iteraciones.toDouble(), 0.0); continue }
            val v = r.valor
            if (v.clasificacion != TipoPunto.MINIMO_LOCAL) { otros++; traza.anotar(k + 1.0, v.fx, v.normaGradiente, r.iteraciones.toDouble(), 0.0); continue }
            val x = v.x.aArray()
            val idx = minimos.indexOfFirst { m -> (0 until n).all { abs(m.x[it] - x[it]) <= 1e-4 * (1.0 + normaInf(m.x)) } }
            if (idx < 0) {
                minimos.add(MinimoEncontrado(x, v.fx, 1, v.clasificacion))
            } else {
                val m = minimos[idx]
                minimos[idx] = if (v.fx < m.fx) MinimoEncontrado(x, v.fx, m.veces + 1, v.clasificacion) else MinimoEncontrado(m.x, m.fx, m.veces + 1, m.clasificacion)
            }
            traza.anotar(k + 1.0, v.fx, v.normaGradiente, r.iteraciones.toDouble(), (if (idx < 0) minimos.size else idx + 1).toDouble())
        }
        if (minimos.isEmpty()) {
            return Resultado.fallo(
                ErrorNumerico.NoConverge(op.arranques, op.arranques, "ninguno de los ${op.arranques} arranques llegó a un mínimo local ($otros a otros puntos estacionarios, $fallidos sin converger: ¿f no está acotada?)"),
                null, op.arranques, evaluaciones, emptyList(), traza.construir(),
            )
        }
        minimos.sortBy { it.fx }
        val avisos = ArrayList<Aviso>()
        avisos.add(
            Aviso(
                CodigoAviso.MINIMO_LOCAL_CANDIDATO,
                "Se encontraron ${minimos.size} mínimos locales distintos desde ${op.arranques} arranques en la caja. El de menor f es el mejor ENCONTRADO: no se garantiza que sea el mínimo global (puede haber otros fuera de la caja o en cuencas que ningún arranque ha visitado).",
            ),
        )
        if (otros > 0) avisos.add(Aviso(CodigoAviso.GENERAL, "$otros arranques acabaron en puntos estacionarios que no son mínimos (sillas o máximos): no se cuentan."))
        if (fallidos > 0) avisos.add(Aviso(CodigoAviso.GENERAL, "$fallidos arranques no convergieron."))
        return Resultado.exito(
            ResultadoMultinicio(minimos, op.arranques, otros, fallidos, inicios), CriterioParada.PasosFijos(op.arranques.toLong()), MetodoId.OPT_MULTINICIO,
            iteraciones = op.arranques, evaluaciones = evaluaciones, avisos = avisos,
            comprobacion = Comprobacion("cada mínimo listado tiene gradiente ≈ 0 y hessiana definida positiva", true, 0.0),
            traza = traza.construir(),
        )
    }

    /** k puntos por hipercubo latino en la caja: cada variable recorre sus k franjas en un orden aleatorio, con un punto al azar dentro de cada franja. */
    internal fun hipercuboLatino(lo: DoubleArray, hi: DoubleArray, k: Int, rng: Rng): List<DoubleArray> {
        val n = lo.size
        val perm = Array(n) {
            val p = IntArray(k) { it }
            for (i in k - 1 downTo 1) { val j = rng.siguienteInt(i + 1); val t = p[i]; p[i] = p[j]; p[j] = t }
            p
        }
        return List(k) { a -> DoubleArray(n) { i -> lo[i] + (perm[i][a] + rng.siguienteDouble()) / k * (hi[i] - lo[i]) } }
    }

}
