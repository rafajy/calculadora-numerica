package es.rafael.calcnumerica.core.opt

import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/** Una asignación: la columna de cada fila (−1 si la fila sobra en un problema rectangular) y su coste (o beneficio) total. */
class Asignacion internal constructor(columnaDeFila: IntArray, val coste: Double, val maximizar: Boolean) : ConSalidas {
    private val c = columnaDeFila.copyOf()
    val columnaDeFila: IntArray get() = c.copyOf()
    override fun salidas(): List<Salida> = listOf(
        Salida(if (maximizar) "beneficio" else "coste", Valor.Escalar(coste)),
        Salida("asignación", Valor.Tabla(listOf("fila", "columna"), c.indices.filter { c[it] >= 0 }.map { doubleArrayOf(it + 1.0, c[it] + 1.0) })),
    )
}

/** Un plan de transporte: [envios] (origen × destino) y su coste. */
class PlanTransporte internal constructor(val envios: List<DoubleArray>, val coste: Double, val sobrante: DoubleArray) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(
        Salida("coste", Valor.Escalar(coste)),
        Salida("envíos", Valor.Matriz(envios.size, envios[0].size, DoubleArray(envios.size * envios[0].size) { envios[it / envios[0].size][it % envios[0].size] })),
    )
}

/** La solución de un QP o un NNLS con sus multiplicadores de Lagrange (igualdades y después desigualdades; en NNLS, los de u ≥ 0). */
class SolucionCuadratica internal constructor(x: DoubleArray, multiplicadores: DoubleArray, val objetivo: Double) : ConSalidas {
    private val xx = x.copyOf()
    private val mm = multiplicadores.copyOf()
    val x: DoubleArray get() = xx.copyOf()
    val multiplicadores: DoubleArray get() = mm.copyOf()
    override fun salidas(): List<Salida> = listOf(
        Salida("x", Valor.Vector(xx)),
        Salida("objetivo", Valor.Escalar(objetivo)),
        Salida("multiplicadores", Valor.Vector(if (mm.isEmpty()) doubleArrayOf(0.0) else mm)),
    )
}

/**
 * **Optimización combinatoria y cuadrática expuesta** (fase 27F, PM18):
 * - **algoritmo húngaro** O(n³) con potenciales (Kuhn, 1955; Munkres, 1957; la variante de Jonker-Volgenant por caminos más cortos), también
 *   rectangular y para maximizar; los potenciales duales u + v ≤ c, con igualdad en la asignación, son el **certificado** de optimalidad;
 * - **transporte** como programa lineal sobre el símplex de la 19J (oferta ≤, demanda =);
 * - **QP** estrictamente convexo (el subproblema de la 8B: SVD, Cholesky y LDP por NNLS) y **NNLS** de Lawson y Hanson, ambos con sus
 *   condiciones KKT comprobadas de forma independiente (multiplicadores por mínimos cuadrados sobre las activas).
 */
object Combinatoria {
    private const val MAX_N = 300

    fun asignar(costes: Array<DoubleArray>, maximizar: Boolean, ctx: ContextoCalculo): Resultado<Asignacion> {
        val filas = costes.size
        if (filas == 0) return Resultado.fallo(ErrorNumerico.ParametroInvalido("costes", "hace falta al menos una fila"))
        val cols = costes[0].size
        if (cols == 0 || costes.any { it.size != cols }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("costes", "todas las filas con el mismo número de columnas"))
        if (filas > MAX_N || cols > MAX_N) return Resultado.fallo(ErrorNumerico.ParametroInvalido("costes", "como mucho $MAX_N×$MAX_N"))
        if (costes.any { f -> f.any { !it.isFinite() } }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("costes", "hay un coste que no es un número finito"))
        // el algoritmo necesita filas ≤ columnas: si no, se traspone
        val traspuesta = filas > cols
        val n = if (traspuesta) cols else filas
        val m = if (traspuesta) filas else cols
        val a = Array(n + 1) { i -> DoubleArray(m + 1) { j -> if (i == 0 || j == 0) 0.0 else (if (traspuesta) costes[j - 1][i - 1] else costes[i - 1][j - 1]).let { if (maximizar) -it else it } } }
        val u = DoubleArray(n + 1); val v = DoubleArray(m + 1)
        val p = IntArray(m + 1); val camino = IntArray(m + 1)
        for (i in 1..n) {
            ctx.punto()
            p[0] = i
            var j0 = 0
            val minv = DoubleArray(m + 1) { Double.POSITIVE_INFINITY }
            val usado = BooleanArray(m + 1)
            do {
                usado[j0] = true
                val i0 = p[j0]
                var delta = Double.POSITIVE_INFINITY; var j1 = 0
                for (j in 1..m) if (!usado[j]) {
                    val cur = a[i0][j] - u[i0] - v[j]
                    if (cur < minv[j]) { minv[j] = cur; camino[j] = j0 }
                    if (minv[j] < delta) { delta = minv[j]; j1 = j }
                }
                for (j in 0..m) if (usado[j]) { u[p[j]] += delta; v[j] -= delta } else minv[j] -= delta
                j0 = j1
            } while (p[j0] != 0)
            do { val j1 = camino[j0]; p[j0] = p[j1]; j0 = j1 } while (j0 != 0)
        }
        val colDeFila = IntArray(filas) { -1 }
        for (j in 1..m) if (p[j] != 0) { if (traspuesta) colDeFila[j - 1] = p[j] - 1 else colDeFila[p[j] - 1] = j - 1 }
        val coste = colDeFila.indices.filter { colDeFila[it] >= 0 }.sumOf { costes[it][colDeFila[it]] }
        // certificado dual: u_i + v_j ≤ a_ij para todo (i, j) y = en la asignación
        val esc = max(1.0, costes.maxOf { f -> f.maxOf { abs(it) } })
        var peor = 0.0
        for (i in 1..n) for (j in 1..m) peor = max(peor, u[i] + v[j] - a[i][j])
        for (j in 1..m) if (p[j] != 0) peor = max(peor, abs(u[p[j]] + v[j] - a[p[j]][j]))
        return Resultado.exito(
            Asignacion(colDeFila, coste, maximizar), CriterioParada.MetodoDirecto, MetodoId.OPT_HUNGARO, iteraciones = n,
            comprobacion = Comprobacion("potenciales duales: u + v ≤ c y = en la asignación (certificado de optimalidad)", peor <= 1e-9 * esc, peor / esc),
        )
    }

    fun transporte(costes: Array<DoubleArray>, oferta: DoubleArray, demanda: DoubleArray, ctx: ContextoCalculo): Resultado<PlanTransporte> {
        val o = costes.size
        if (o == 0 || oferta.size != o) return Resultado.fallo(ErrorNumerico.ParametroInvalido("oferta", "una por cada fila de costes"))
        val d = costes[0].size
        if (d == 0 || costes.any { it.size != d } || demanda.size != d) return Resultado.fallo(ErrorNumerico.ParametroInvalido("demanda", "una por cada columna de costes"))
        if (o * d > 2500) return Resultado.fallo(ErrorNumerico.ParametroInvalido("costes", "como mucho 2500 rutas"))
        if ((oferta + demanda).any { !it.isFinite() || it < 0 } || costes.any { f -> f.any { !it.isFinite() } }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("datos", "costes finitos, ofertas y demandas finitas y ≥ 0"))
        val so = oferta.sum(); val sd = demanda.sum()
        val tol = 1e-12 * max(so, sd).coerceAtLeast(1.0)
        if (so < sd - tol) return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("la oferta total (${so}) es menor que la demanda total (${sd}): no se puede atender toda la demanda"))
        val equilibrado = abs(so - sd) <= tol
        val nombres = List(o * d) { "x${it / d + 1}_${it % d + 1}" }
        val restr = ArrayList<RestriccionLineal>()
        for (i in 0 until o) restr.add(RestriccionLineal(DoubleArray(o * d) { if (it / d == i) 1.0 else 0.0 }, if (equilibrado) SentidoRestriccion.IGUAL else SentidoRestriccion.MENOR_IGUAL, oferta[i]))
        for (j in 0 until d) restr.add(RestriccionLineal(DoubleArray(o * d) { if (it % d == j) 1.0 else 0.0 }, SentidoRestriccion.IGUAL, demanda[j]))
        // con el problema equilibrado hay una restricción redundante: se quita la última de demanda (el símplex de dos fases la toleraría, pero así no hay artificial básica)
        if (equilibrado) restr.removeAt(restr.size - 1)
        val pl = ProblemaLineal(nombres, DoubleArray(o * d) { costes[it / d][it % d] }, false, restr)
        val r = ProgramacionLineal.resolver(pl, ctx)
        if (r !is Resultado.Exito) return r as Resultado.Fallo
        val x = r.valor.x
        val envios = List(o) { i -> DoubleArray(d) { j -> x[i * d + j].let { if (abs(it) <= tol) 0.0 else it } } }
        val sobrante = DoubleArray(o) { oferta[it] - envios[it].sum() }
        var peor = 0.0
        for (j in 0 until d) peor = max(peor, abs((0 until o).sumOf { envios[it][j] } - demanda[j]))
        for (i in 0 until o) peor = max(peor, -sobrante[i]) // no se envía más de lo ofertado
        if (equilibrado) for (i in 0 until o) peor = max(peor, abs(sobrante[i]))
        peor = max(peor, -(envios.minOf { it.min() }))
        val ok = peor <= 1e-9 * max(so, 1.0) && r.comprobacion?.superada != false
        return Resultado.exito(
            PlanTransporte(envios, r.valor.z, sobrante), CriterioParada.MetodoDirecto, MetodoId.OPT_TRANSPORTE, iteraciones = r.iteraciones, avisos = r.avisos,
            comprobacion = Comprobacion("ofertas y demandas cuadran, envíos ≥ 0 y optimalidad primal-dual del símplex (19J)", ok, peor / max(so, 1.0)),
        )
    }

    fun nnls(a: Array<DoubleArray>, b: DoubleArray, ctx: ContextoCalculo): Resultado<SolucionCuadratica> {
        val m = a.size
        if (m == 0 || b.size != m) return Resultado.fallo(ErrorNumerico.ParametroInvalido("b", "un valor por cada fila de A"))
        val n = a[0].size
        if (n == 0 || a.any { it.size != n }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("A", "todas las filas con el mismo número de columnas"))
        if (a.any { f -> f.any { !it.isFinite() } } || b.any { !it.isFinite() }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("datos", "hay un dato que no es un número finito"))
        ctx.punto()
        val x = Nnls.resolver(Array(m) { a[it].copyOf() }, b.copyOf())
        val r = DoubleArray(m) { i -> b[i] - (0 until n).sumOf { a[i][it] * x[it] } }
        val w = DoubleArray(n) { j -> (0 until m).sumOf { a[it][j] * r[it] } }
        val na = sqrt(a.sumOf { f -> f.sumOf { it * it } }); val nb = sqrt(b.sumOf { it * it })
        val tol = 1e-10 * na * max(nb, na * x.maxOf { abs(it) }).coerceAtLeast(1e-300)
        // KKT de min ½‖Au − b‖² con u ≥ 0: u ≥ 0, μ = −w ≥ 0, μ·u = 0
        var peor = 0.0
        for (j in 0 until n) {
            peor = max(peor, -x[j])
            peor = if (x[j] > 0) max(peor, abs(w[j])) else max(peor, w[j])
        }
        val mult = DoubleArray(n) { if (x[it] > 0) 0.0 else -w[it] }
        return Resultado.exito(
            SolucionCuadratica(x, mult, 0.5 * r.sumOf { it * it }), CriterioParada.MetodoDirecto, MetodoId.OPT_NNLS,
            comprobacion = Comprobacion("KKT: u ≥ 0, w = Aᵀ(b − Au) ≤ 0 en las cotas activas y = 0 en las libres", peor <= tol, peor / max(na * max(nb, 1e-300), 1e-300)),
        )
    }

    fun qp(g: DoubleArray, c: DoubleArray, ae: List<DoubleArray>, be: DoubleArray, ai: List<DoubleArray>, bi: DoubleArray, ctx: ContextoCalculo): Resultado<SolucionCuadratica> {
        val n = c.size
        if (n == 0 || g.size != n * n) return Resultado.fallo(ErrorNumerico.ParametroInvalido("G", "una matriz n×n con n = ${c.size}"))
        if (ae.size != be.size || ai.size != bi.size || (ae + ai).any { it.size != n }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("restricciones", "cada fila con $n coeficientes y su término"))
        if ((g.toList() + c.toList() + be.toList() + bi.toList() + (ae + ai).flatMap { it.toList() }).any { !it.isFinite() }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("datos", "hay un dato que no es un número finito"))
        val escG = g.maxOf { abs(it) }.coerceAtLeast(1e-300)
        for (i in 0 until n) for (j in 0 until i) if (abs(g[i * n + j] - g[j * n + i]) > 1e-12 * escG) return Resultado.fallo(ErrorNumerico.ParametroInvalido("G", "debe ser simétrica"))
        if (!definidaPositiva(g, n)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("G", "debe ser definida positiva (QP estrictamente convexo)"))
        ctx.punto()
        val s = SubproblemaQP.resolver(g, c, ae, be, ai, bi) ?: return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("las restricciones son incompatibles: el QP no tiene puntos factibles"))
        val x = s.d
        // KKT independiente: activas, multiplicadores por mínimos cuadrados, estacionariedad, signo y factibilidad
        val grad = DoubleArray(n) { i -> (0 until n).sumOf { g[i * n + it] * x[it] } + c[i] }
        val escala = max(1.0, max(x.maxOf { abs(it) }, grad.maxOf { abs(it) }))
        val holg = DoubleArray(ai.size) { k -> bi[k] - (0 until n).sumOf { ai[k][it] * x[it] } }
        val activas = ai.indices.filter { holg[it] <= 1e-9 * escala * max(1.0, ai[it].maxOf { v -> abs(v) }) }
        val filas = ae + activas.map { ai[it] }
        val nu = minimosCuadrados(filas, DoubleArray(n) { -grad[it] }) // Aᵀν = −∇f
        val mult = DoubleArray(ae.size + ai.size)
        for (k in ae.indices) mult[k] = nu[k]
        for ((t, k) in activas.withIndex()) mult[ae.size + k] = nu[ae.size + t]
        var peor = 0.0
        for (i in 0 until n) peor = max(peor, abs(grad[i] + filas.indices.sumOf { filas[it][i] * nu[it] }))
        for (k in ae.indices) peor = max(peor, abs((0 until n).sumOf { ae[k][it] * x[it] } - be[k]))
        for (k in ai.indices) peor = max(peor, -holg[k])
        for (k in activas) peor = max(peor, -mult[ae.size + k])
        val obj = 0.5 * (0 until n).sumOf { i -> x[i] * (0 until n).sumOf { g[i * n + it] * x[it] } } + (0 until n).sumOf { c[it] * x[it] }
        return Resultado.exito(
            SolucionCuadratica(x, mult, obj), CriterioParada.MetodoDirecto, MetodoId.OPT_QP,
            comprobacion = Comprobacion("KKT: Gx + c + Aᵀλ = 0, λ ≥ 0 en las desigualdades activas y restricciones cumplidas", peor <= 1e-8 * escala, peor / escala),
        )
    }

    private fun definidaPositiva(g: DoubleArray, n: Int): Boolean {
        val l = DoubleArray(n * n)
        for (j in 0 until n) {
            var s = g[j * n + j]
            for (k in 0 until j) s -= l[j * n + k] * l[j * n + k]
            if (!(s > 1e-14 * g.maxOf { abs(it) })) return false
            l[j * n + j] = sqrt(s)
            for (i in j + 1 until n) {
                var t = g[i * n + j]
                for (k in 0 until j) t -= l[i * n + k] * l[j * n + k]
                l[i * n + j] = t / l[j * n + j]
            }
        }
        return true
    }

    /** ν que minimiza ‖Σ νₖ·filaₖ − r‖ (ecuaciones normales con una regularización mínima: son pocas restricciones activas). */
    private fun minimosCuadrados(filas: List<DoubleArray>, r: DoubleArray): DoubleArray {
        val k = filas.size
        if (k == 0) return DoubleArray(0)
        val m = Array(k) { i -> DoubleArray(k) { j -> filas[i].indices.sumOf { filas[i][it] * filas[j][it] } } }
        val rhs = DoubleArray(k) { i -> filas[i].indices.sumOf { filas[i][it] * r[it] } }
        val esc = m.maxOf { f -> f.maxOf { abs(it) } }.coerceAtLeast(1e-300)
        for (i in 0 until k) m[i][i] += 1e-14 * esc
        for (col in 0 until k) {
            val p = (col until k).maxByOrNull { abs(m[it][col]) }!!
            val tm = m[p]; m[p] = m[col]; m[col] = tm; val tb = rhs[p]; rhs[p] = rhs[col]; rhs[col] = tb
            for (f in col + 1 until k) { val q = m[f][col] / m[col][col]; for (j in col until k) m[f][j] -= q * m[col][j]; rhs[f] -= q * rhs[col] }
        }
        val x = DoubleArray(k)
        for (f in k - 1 downTo 0) { var s = rhs[f]; for (j in f + 1 until k) s -= m[f][j] * x[j]; x[f] = s / m[f][f] }
        return x
    }
}
