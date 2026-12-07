package es.rafael.calcnumerica.core.roots

import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorEstimado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Residuo
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/** Cómo se encontró una raíz de [ListaRaices]. */
enum class TipoRaiz {
    /** f cambia de signo: raíz simple (o de multiplicidad impar), refinada con Brent. */
    CAMBIO_DE_SIGNO,

    /** f toca el eje sin cruzarlo (multiplicidad par): precisión limitada a ≈ √ε. */
    TANGENCIAL,
}

/** Una raíz de la lista: [errorAbs] es la cota de su error (la del encierro, o la del mínimo si es tangencial). */
class RaizHallada(val x: Double, val fx: Double, val tipo: TipoRaiz, val errorAbs: Double)

/** Un cambio de signo que NO es una raíz (un polo, un salto) y por qué. */
class Descartada(val x: Double, val motivo: String)

/** Las raíces de [a, b] más lo que se descartó y dónde f no está definida. Nunca vacía de raíces dentro de un éxito. */
class ListaRaices(
    val a: Double,
    val b: Double,
    val raices: List<RaizHallada>,
    val descartadas: List<Descartada>,
    val sinDefinir: List<Pair<Double, Double>>,
) : ConSalidas {
    init {
        require(raices.isNotEmpty()) { "una lista de raíces vacía es un SinRaices, no un éxito" }
    }

    /** `Raíces` (el vector con todas) y cada raíz (hasta [MAX_SALIDAS]); con una sola, esa raíz es la salida principal. */
    override fun salidas(): List<Salida> {
        if (raices.size == 1) return listOf(Salida("Raíz", Valor.Escalar(raices[0].x)))
        return listOf(Salida("Raíces", Valor.Vector(DoubleArray(raices.size) { raices[it].x }))) +
            raices.take(MAX_SALIDAS).mapIndexed { k, r -> Salida("Raíz ${k + 1}", Valor.Escalar(r.x)) }
    }

    override fun toString() = "ListaRaices(${raices.map { it.x }})"

    companion object {
        const val MAX_SALIDAS = 12
    }
}

/**
 * **Todas las raíces de f en [a, b]** (SPEC §4): búsqueda en una malla uniforme, refinado de cada hallazgo y verificación.
 *
 * 1. Se evalúa f en `malla + 1` puntos equiespaciados. Donde f no es un número real finito se anota «no definida».
 * 2. **Cambios de signo** entre nodos vecinos: se refinan con Brent (si no converge, con bisección) y pasan por su comprobación
 *    posterior: un polo (`1/x`, `tan x`) o un salto NO es una raíz y se anota como *descartada*, con el motivo.
 * 3. **Ceros exactos** en un nodo: raíz (tangencial si sus vecinos tienen el mismo signo).
 * 4. **Raíces tangenciales** (`x²`, multiplicidad par) y pares de raíces dentro de una misma celda: en cada mínimo local de |f|
 *    de la malla con f del mismo signo en los tres nodos, se minimiza s·f por sección áurea (Kiefer, 1953). Si s·f llega a ser
 *    ≤ 0 hay un cruce, y por tanto DOS cambios de signo, que se refinan; si el mínimo es ≈ 0 (≤ 1e-10 × la mediana de |f|), es una
 *    raíz tangencial, con una precisión de √ε (un mínimo plano no permite más: Wilkinson, *Rounding Errors in Algebraic Processes*).
 *
 * Una malla no prueba nada: dos raíces más próximas que el paso, o una tangencial con f no tan pequeña, pueden escaparse. Por eso un
 * aviso siempre dice el paso de la malla, y si no se halla ninguna raíz el resultado es un fallo [ErrorNumerico.SinRaices].
 */
object TodasLasRaices {
    const val MALLA_PREDETERMINADA = 2000
    const val MALLA_MINIMA = 10
    const val MALLA_MAXIMA = 1_000_000
    private const val UMBRAL_TANGENCIAL = 1e-10
    private const val ITERACIONES_REFINADO_MINIMAS = 500

    fun buscar(
        f: FuncionEscalar,
        a0: Double,
        b0: Double,
        p: ParametrosRaiz = ParametrosRaiz(),
        ctx: ContextoCalculo,
        malla: Int = MALLA_PREDETERMINADA,
    ): Resultado<ListaRaices> {
        val fallo = { e: ErrorNumerico -> Resultado.fallo(e) }
        if (!a0.isFinite() || !b0.isFinite() || a0 == b0) return fallo(ErrorNumerico.ParametroInvalido("intervalo", "hace falta un intervalo [a, b] finito con a ≠ b"))
        if (malla !in MALLA_MINIMA..MALLA_MAXIMA) return fallo(ErrorNumerico.ParametroInvalido("malla", "debe estar entre $MALLA_MINIMA y $MALLA_MAXIMA celdas"))
        p.problema()?.let { return fallo(it) }
        val a = minOf(a0, b0)
        val b = maxOf(a0, b0)
        return Busqueda(f, a, b, p, ctx, malla).ejecutar()
    }

    private class Busqueda(val f: FuncionEscalar, val a: Double, val b: Double, val p: ParametrosRaiz, val ctx: ContextoCalculo, val n: Int) {
        private val evaluacionesIniciales = ctx.evaluaciones
        private val refinado = p.copy(maxIter = max(p.maxIter, ITERACIONES_REFINADO_MINIMAS))
        private val xs = DoubleArray(n + 1) { if (it == n) b else a + (b - a) * it / n }
        private val ys = DoubleArray(n + 1)
        private val raices = ArrayList<RaizHallada>()
        private val descartadas = ArrayList<Descartada>()
        private var iteracionesRefinado = 0

        private fun ev(x: Double): Double {
            ctx.punto()
            ctx.contarEvaluaciones(1)
            return f.evaluar(x)
        }

        fun ejecutar(): Resultado<ListaRaices> {
            ctx.reservarCeldas(2L * (n + 1))
            for (i in 0..n) {
                ys[i] = ev(xs[i])
                if (i % 256 == 0) ctx.progreso(0.5 * i / n, "malla")
            }
            val finito = BooleanArray(n + 1) { ys[it].isFinite() }
            if (finito.none { it }) {
                return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(a, "f no es un número real finito en ningún punto de la malla"), evaluaciones = evaluaciones())
            }
            val escala = escalaTipica(finito)
            val sinDefinir = intervalosSinDefinir(finito)

            // ceros exactos en los nodos
            for (i in 0..n) if (finito[i] && ys[i] == 0.0) {
                val vecinosIguales = i > 0 && i < n && finito[i - 1] && finito[i + 1] && ys[i - 1] != 0.0 && ys[i + 1] != 0.0 && (ys[i - 1] > 0) == (ys[i + 1] > 0)
                raices.add(RaizHallada(xs[i], 0.0, if (vecinosIguales) TipoRaiz.TANGENCIAL else TipoRaiz.CAMBIO_DE_SIGNO, 0.0))
            }
            // cambios de signo entre nodos
            for (i in 0 until n) {
                if (finito[i] && finito[i + 1] && ys[i] != 0.0 && ys[i + 1] != 0.0 && (ys[i] > 0) != (ys[i + 1] > 0)) refinar(xs[i], xs[i + 1])
                if (i % 64 == 0) ctx.progreso(0.5 + 0.25 * i / n, "refinado")
            }
            // mínimos locales de |f| sin cambio de signo: raíces tangenciales o pares de raíces en una celda
            for (i in 1 until n) {
                if (!(finito[i - 1] && finito[i] && finito[i + 1])) continue
                val y = ys[i]
                if (y == 0.0 || ys[i - 1] == 0.0 || ys[i + 1] == 0.0) continue
                if ((ys[i - 1] > 0) != (y > 0) || (ys[i + 1] > 0) != (y > 0)) continue
                if (abs(y) < abs(ys[i - 1]) && abs(y) <= abs(ys[i + 1])) explorarMinimo(i, escala)
                if (i % 64 == 0) ctx.progreso(0.75 + 0.25 * i / n, "mínimos")
            }
            return cerrar(escala, sinDefinir)
        }

        private fun evaluaciones() = ctx.evaluaciones - evaluacionesIniciales

        /** La mediana de |f| en los nodos definidos (no la afectan los polos); si es 0, el máximo. */
        private fun escalaTipica(finito: BooleanArray): Double {
            val v = ys.indices.filter { finito[it] }.map { abs(ys[it]) }.sorted()
            val mediana = v[v.size / 2]
            return if (mediana > 0.0) mediana else v.last()
        }

        private fun intervalosSinDefinir(finito: BooleanArray): List<Pair<Double, Double>> {
            val r = ArrayList<Pair<Double, Double>>()
            var i = 0
            while (i <= n) {
                if (!finito[i]) {
                    var j = i
                    while (j + 1 <= n && !finito[j + 1]) j++
                    r.add(xs[i] to xs[j])
                    i = j + 1
                } else i++
            }
            return r
        }

        /** Un cambio de signo en [lo, hi]: Brent (y bisección si no converge) y comprobación posterior; un polo se descarta. */
        private fun refinar(lo: Double, hi: Double) {
            var r: Resultado<Raiz> = Brent.resolver(f, lo, hi, refinado, ctx)
            if (r is Resultado.Fallo && r.error is ErrorNumerico.NoConverge) r = Biseccion.resolver(f, lo, hi, refinado, ctx)
            iteracionesRefinado += r.iteraciones
            when (r) {
                is Resultado.Exito -> raices.add(RaizHallada(r.valor.x, r.valor.fx, TipoRaiz.CAMBIO_DE_SIGNO, r.errorEstimado?.absoluto ?: p.tol(r.valor.x)))
                is Resultado.Fallo -> when (val e = r.error) {
                    is ErrorNumerico.RaizNoVerificada -> descartadas.add(Descartada(e.x, e.detalle))
                    is ErrorNumerico.FuncionNoDefinida -> descartadas.add(Descartada(e.x ?: 0.5 * (lo + hi), "f no está definida cerca de este punto"))
                    else -> descartadas.add(Descartada(0.5 * (lo + hi), "no se pudo refinar el cambio de signo: ${e.mensaje}"))
                }
            }
        }

        /** Minimiza s·f (s = signo de f en el nodo [i]) en [x_{i-1}, x_{i+1}] por sección áurea, buscando un cruce o un mínimo ≈ 0. */
        private fun explorarMinimo(i: Int, escala: Double) {
            val s = if (ys[i] > 0) 1.0 else -1.0
            val lo = xs[i - 1]
            val hi = xs[i + 1]
            var izq = lo
            var der = hi
            val razon = (sqrt(5.0) - 1.0) / 2.0
            var x1 = der - razon * (der - izq)
            var x2 = izq + razon * (der - izq)
            var g1 = s * ev(x1)
            var g2 = s * ev(x2)
            if (!g1.isFinite() || !g2.isFinite()) return
            val tolMinimo = 1e-10 * (1.0 + abs(xs[i]))
            var cruce: Double? = null
            var vueltas = 0
            while (vueltas++ < 200) {
                if (g1 <= 0.0) { cruce = x1; break }
                if (g2 <= 0.0) { cruce = x2; break }
                if (der - izq <= tolMinimo) break
                if (g1 < g2) {
                    der = x2; x2 = x1; g2 = g1
                    x1 = der - razon * (der - izq)
                    g1 = s * ev(x1)
                } else {
                    izq = x1; x1 = x2; g1 = g2
                    x2 = izq + razon * (der - izq)
                    g2 = s * ev(x2)
                }
                if (!g1.isFinite() || !g2.isFinite()) return
            }
            if (cruce != null) {
                val fc = ev(cruce)
                if (!fc.isFinite()) return
                if (fc == 0.0) {
                    raices.add(RaizHallada(cruce, 0.0, TipoRaiz.TANGENCIAL, 0.0))
                } else {
                    // f vale lo mismo (signo s) en los extremos y −s en el cruce: hay dos cambios de signo
                    refinar(lo, cruce)
                    refinar(cruce, hi)
                }
                return
            }
            val (xm, gm) = if (g1 < g2) x1 to g1 else x2 to g2
            if (gm <= UMBRAL_TANGENCIAL * escala && gm <= 0.5 * abs(ys[i])) {
                raices.add(RaizHallada(xm, s * gm, TipoRaiz.TANGENCIAL, max(der - izq, 1e-8 * (1.0 + abs(xm)))))
            }
        }

        private fun cerrar(escala: Double, sinDefinir: List<Pair<Double, Double>>): Resultado<ListaRaices> {
            val h = (b - a) / n
            val ordenadas = raices.sortedBy { it.x }
            val unicas = ArrayList<RaizHallada>()
            for (r in ordenadas) {
                val previa = unicas.lastOrNull()
                if (previa != null && abs(r.x - previa.x) <= 1e-9 * (1.0 + abs(r.x))) {
                    if (abs(r.fx) < abs(previa.fx)) unicas[unicas.size - 1] = r
                } else unicas.add(r)
            }
            val avisos = ArrayList<Aviso>()
            avisos.add(
                Aviso(
                    CodigoAviso.GENERAL,
                    "Búsqueda en una malla de ${n + 1} puntos equiespaciados (paso h = ${formato(h)}): dos raíces más próximas que h, o una raíz tangencial " +
                        "con |f| no muy pequeña, pueden pasar desapercibidas.",
                ),
            )
            for ((desde, hasta) in sinDefinir) {
                avisos.add(Aviso(CodigoAviso.GENERAL, if (desde == hasta) "f no está definida en x = ${formato(desde)}." else "f no está definida en [${formato(desde)}, ${formato(hasta)}] (no es un número real finito)."))
            }
            for (d in descartadas.sortedBy { it.x }) avisos.add(Aviso(CodigoAviso.GENERAL, "Se descartó x ≈ ${formato(d.x)}: ${d.motivo}."))
            for (r in unicas.filter { it.tipo == TipoRaiz.TANGENCIAL }) {
                val precision = if (r.errorAbs > 0.0) " Su precisión se limita a ≈ ${formato(r.errorAbs)}; se puede afinar con el método de Newton modificado desde x₀ = ${formato(r.x)}." else ""
                avisos.add(Aviso(CodigoAviso.RAIZ_MULTIPLE_SOSPECHADA, "x ≈ ${formato(r.x)} es una raíz tangencial (f no cambia de signo; multiplicidad par).$precision"))
            }
            if (unicas.isEmpty()) {
                return Resultado.fallo(ErrorNumerico.SinRaices(a, b, n + 1), iteraciones = iteracionesRefinado, evaluaciones = evaluaciones(), avisos = avisos)
            }
            val traza = Traza(listOf("k", "x", "f(x)", "tipo"), unicas.mapIndexed { k, r -> doubleArrayOf(k + 1.0, r.x, r.fx, if (r.tipo == TipoRaiz.TANGENCIAL) 1.0 else 0.0) })
            val mayor = unicas.maxOf { abs(it.fx) }
            val lista = ListaRaices(a, b, unicas, descartadas.sortedBy { it.x }, sinDefinir)
            return Resultado.exito(
                lista,
                CriterioParada.ToleranciaCombinada(p.tolAbs, p.tolRel),
                MetodoId.TODAS_LAS_RAICES,
                errorEstimado = ErrorEstimado(unicas.maxOf { it.errorAbs }, null, OrigenError.COTA_ENCIERRO),
                residuo = Residuo(mayor, max(escala, mayor), "|f(x)| en cada raíz"),
                iteraciones = iteracionesRefinado,
                evaluaciones = evaluaciones(),
                avisos = avisos,
                comprobacion = Comprobacion("Reevaluación de f en cada raíz (los polos y saltos se descartaron)", true, if (escala > 0.0) mayor / escala else 0.0),
                traza = traza,
            )
        }

        private fun formato(x: Double): String = if (x == 0.0) "0" else "%.10g".formatearRaiz(x).let { t ->
            if ('e' in t || 'E' in t) t else if ('.' in t) t.trimEnd('0').trimEnd('.') else t
        }
    }
}
