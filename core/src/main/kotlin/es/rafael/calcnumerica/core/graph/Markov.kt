package es.rafael.calcnumerica.core.graph

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.linalg.LU
import java.util.ArrayDeque
import kotlin.math.abs
import kotlin.math.max

/** La distribución tras n pasos y la [trayectoria] π(0), π(1)… π(n). */
class PasosMarkov internal constructor(val distribucion: DoubleArray, val trayectoria: List<DoubleArray>) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(
        Salida("distribución", Valor.Vector(distribucion)),
        Salida("trayectoria", Valor.Tabla(listOf("paso") + distribucion.indices.map { "π${it + 1}" }, trayectoria.mapIndexed { k, p -> doubleArrayOf(k.toDouble()) + p })),
    )
}

/** La distribución estacionaria π (πP = π, Σπ = 1). */
class Estacionaria internal constructor(val pi: DoubleArray) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(Salida("estacionaria", Valor.Vector(pi)))
}

/** Una clase de estados que se comunican: [recurrente] si es cerrada; su [periodo]. */
data class ClaseMarkov(val estados: List<Int>, val recurrente: Boolean, val periodo: Int)

class ClasificacionMarkov internal constructor(val clases: List<ClaseMarkov>) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(
        Salida("clases", Valor.Tabla(listOf("estado", "clase", "recurrente", "periodo"), clases.flatMapIndexed { c, k -> k.estados.map { doubleArrayOf(it + 1.0, c + 1.0, if (k.recurrente) 1.0 else 0.0, k.periodo.toDouble()) } }.sortedBy { it[0] })),
    )
}

/**
 * La absorción: [probabilidades][i][j] = probabilidad de acabar en el absorbente j desde el transitorio i (B = N·R) y [pasosEsperados][i] = pasos
 * hasta la absorción (t = N·1), con N = (I − Q)⁻¹ la matriz fundamental.
 */
class AbsorcionMarkov internal constructor(
    val absorbentes: List<Int>,
    val transitorios: List<Int>,
    val probabilidades: Array<DoubleArray>,
    val pasosEsperados: DoubleArray,
) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(
        Salida("probabilidades de absorción", Valor.Matriz(transitorios.size, absorbentes.size, DoubleArray(transitorios.size * absorbentes.size) { probabilidades[it / absorbentes.size][it % absorbentes.size] })),
        Salida("pasos esperados", Valor.Vector(pasosEsperados)),
    )
}

/**
 * **Cadenas de Markov finitas** (fase 25E, PM12; Kemeny y Snell, *Finite Markov Chains*, 1960; Norris, *Markov Chains*, 1997): distribución a n
 * pasos, distribución estacionaria (sistema (Pᵀ − I)π = 0 con Σπ = 1 por LU), clasificación de estados (clases de comunicación por Tarjan,
 * recurrentes = cerradas, periodo por niveles de BFS) y absorción con la matriz fundamental N = (I − Q)⁻¹.
 */
object Markov {
    const val MAX_ESTADOS = 500
    const val MAX_PASOS = 100_000

    /** Un problema de la matriz P (cuadrada, entradas ≥ 0 y filas que suman 1 a 1e-9) o null. */
    private fun problema(p: Array<DoubleArray>): ErrorNumerico.ParametroInvalido? {
        val n = p.size
        if (n == 0) return ErrorNumerico.ParametroInvalido("P", "hace falta al menos un estado")
        if (n > MAX_ESTADOS) return ErrorNumerico.ParametroInvalido("P", "como mucho $MAX_ESTADOS estados")
        for ((i, f) in p.withIndex()) {
            if (f.size != n) return ErrorNumerico.ParametroInvalido("P", "debe ser cuadrada (la fila ${i + 1} tiene ${f.size} valores y hay $n estados)")
            if (f.any { !it.isFinite() || it < 0 }) return ErrorNumerico.ParametroInvalido("P", "las probabilidades de la fila ${i + 1} deben ser ≥ 0")
            val s = f.sum()
            if (abs(s - 1) > 1e-9) return ErrorNumerico.ParametroInvalido("P", "la fila ${i + 1} suma ${s}, no 1 (P debe ser estocástica por filas)")
        }
        return null
    }

    /** π(n) = π(0)·Pⁿ. */
    fun pasos(p: Array<DoubleArray>, inicial: DoubleArray, n: Int): Resultado<PasosMarkov> {
        problema(p)?.let { return Resultado.fallo(it) }
        if (inicial.size != p.size || inicial.any { !it.isFinite() || it < 0 } || abs(inicial.sum() - 1) > 1e-9) {
            return Resultado.fallo(ErrorNumerico.ParametroInvalido("distribución inicial", "${p.size} probabilidades ≥ 0 que sumen 1"))
        }
        if (n !in 0..MAX_PASOS) return Resultado.fallo(ErrorNumerico.ParametroInvalido("pasos", "entre 0 y $MAX_PASOS"))
        val m = p.size
        val tray = ArrayList<DoubleArray>()
        var pi = inicial.copyOf()
        tray.add(pi)
        repeat(n) {
            val nuevo = DoubleArray(m)
            for (i in 0 until m) if (pi[i] != 0.0) for (j in 0 until m) nuevo[j] += pi[i] * p[i][j]
            pi = nuevo
            tray.add(pi)
        }
        val guardada = if (tray.size <= 2001) tray else tray.filterIndexed { k, _ -> k % ((tray.size + 1999) / 2000) == 0 || k == tray.size - 1 }
        return Resultado.exito(PasosMarkov(pi, guardada), CriterioParada.PasosFijos(n.toLong()), MetodoId.MARKOV_PASOS, iteraciones = n)
    }

    /** La distribución estacionaria; si hay varias clases cerradas no es única (se avisa y se da la de partir de la uniforme). */
    fun estacionaria(p: Array<DoubleArray>): Resultado<Estacionaria> {
        problema(p)?.let { return Resultado.fallo(it) }
        val n = p.size
        val clases = clases(p)
        val cerradas = clases.count { it.recurrente }
        val avisos = ArrayList<Aviso>()
        val pi: DoubleArray
        if (cerradas == 1) {
            // (Pᵀ − I)π = 0 con la última ecuación cambiada por Σπ = 1
            val a = DoubleArray(n * n)
            for (i in 0 until n) for (j in 0 until n) a[i * n + j] = p[j][i] - if (i == j) 1.0 else 0.0
            for (j in 0 until n) a[(n - 1) * n + j] = 1.0
            val b = DoubleArray(n).also { it[n - 1] = 1.0 }
            val f = LU.factorizar(Valor.Matriz(n, n, a))
            if (f is Resultado.Fallo) return f
            pi = LU.resolver((f as Resultado.Exito).valor, b)
            for (k in pi.indices) if (abs(pi[k]) < 1e-15) pi[k] = 0.0
        } else {
            avisos.add(Aviso(CodigoAviso.GENERAL, "hay $cerradas clases cerradas: la distribución estacionaria no es única; se da el límite de Cesàro partiendo de la uniforme"))
            var x = DoubleArray(n) { 1.0 / n }
            val suma = DoubleArray(n)
            val pasos = 20_000
            repeat(pasos) {
                val y = DoubleArray(n)
                for (i in 0 until n) if (x[i] != 0.0) for (j in 0 until n) y[j] += x[i] * p[i][j]
                x = y
                for (j in 0 until n) suma[j] += x[j]
            }
            pi = DoubleArray(n) { suma[it] / pasos }
        }
        // comprobación: ‖πP − π‖∞
        val res = (0 until n).maxOf { j -> abs((0 until n).sumOf { i -> pi[i] * p[i][j] } - pi[j]) }
        if (clases.any { it.recurrente && it.periodo > 1 }) avisos.add(Aviso(CodigoAviso.GENERAL, "la cadena es periódica: π(n) no converge a la estacionaria, aunque esta existe"))
        return Resultado.exito(
            Estacionaria(pi), CriterioParada.MetodoDirecto, MetodoId.MARKOV_ESTACIONARIA, avisos = avisos,
            comprobacion = Comprobacion("‖πP − π‖∞", res <= 1e-12 * max(1.0, n.toDouble()), res),
        )
    }

    /** Clases de comunicación, recurrentes (cerradas) o transitorias, con su periodo. */
    fun clasificar(p: Array<DoubleArray>): Resultado<ClasificacionMarkov> {
        problema(p)?.let { return Resultado.fallo(it) }
        return Resultado.exito(ClasificacionMarkov(clases(p)), CriterioParada.MetodoDirecto, MetodoId.MARKOV_CLASIFICACION)
    }

    private fun clases(p: Array<DoubleArray>): List<ClaseMarkov> {
        val n = p.size
        val aristas = ArrayList<Arista>()
        for (i in 0 until n) for (j in 0 until n) if (p[i][j] > 0) aristas.add(Arista(i, j, p[i][j]))
        val g = Grafo(n, aristas, dirigido = true)
        val comps = Grafos.tarjan(g)
        val claseDe = IntArray(n)
        for ((c, k) in comps.withIndex()) for (v in k) claseDe[v] = c
        return comps.mapIndexed { c, estados ->
            val cerrada = estados.all { u -> g.salientes[u].all { claseDe[g.aristas[it].hasta] == c } }
            // periodo: mcd de nivel(u) + 1 − nivel(v) sobre las aristas internas (BFS desde un estado de la clase)
            val nivel = HashMap<Int, Int>()
            val cola = ArrayDeque<Int>()
            nivel[estados[0]] = 0; cola.add(estados[0])
            var periodo = 0
            while (cola.isNotEmpty()) {
                val u = cola.poll()!!
                for (k in g.salientes[u]) {
                    val v = g.aristas[k].hasta
                    if (claseDe[v] != c) continue
                    val nv = nivel[v]
                    if (nv == null) { nivel[v] = nivel[u]!! + 1; cola.add(v) } else periodo = mcd(periodo, abs(nivel[u]!! + 1 - nv))
                }
            }
            ClaseMarkov(estados, cerrada, if (periodo == 0) 1 else periodo)
        }
    }

    private fun mcd(a: Int, b: Int): Int { var x = a; var y = b; while (y != 0) { val t = x % y; x = y; y = t }; return x }

    /** Absorción: B = N·R y t = N·1 con N = (I − Q)⁻¹ (Q entre transitorios, R de transitorios a absorbentes). */
    fun absorcion(p: Array<DoubleArray>): Resultado<AbsorcionMarkov> {
        problema(p)?.let { return Resultado.fallo(it) }
        val n = p.size
        val absorb = (0 until n).filter { p[it][it] == 1.0 }
        if (absorb.isEmpty()) return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("la cadena no tiene estados absorbentes (P_ii = 1)"))
        val tr = (0 until n).filter { it !in absorb }
        if (tr.isEmpty()) return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("todos los estados son absorbentes"))
        val m = tr.size
        val a = DoubleArray(m * m)
        for (i in 0 until m) for (j in 0 until m) a[i * m + j] = (if (i == j) 1.0 else 0.0) - p[tr[i]][tr[j]]
        val f = LU.factorizar(Valor.Matriz(m, m, a))
        if (f is Resultado.Fallo) return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("desde algún estado no absorbente no se llega nunca a uno absorbente: I − Q es singular"))
        val lu = (f as Resultado.Exito).valor
        val probs = Array(m) { DoubleArray(absorb.size) }
        for ((k, j) in absorb.withIndex()) {
            val col = LU.resolver(lu, DoubleArray(m) { p[tr[it]][j] })
            for (i in 0 until m) probs[i][k] = col[i]
        }
        val t = LU.resolver(lu, DoubleArray(m) { 1.0 })
        // comprobación: cada fila de B suma 1
        val dif = probs.maxOf { abs(it.sum() - 1) }
        if (t.any { it < 0 || !it.isFinite() } || dif > 1e-6) return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("desde algún estado no absorbente no se llega nunca a uno absorbente"))
        return Resultado.exito(
            AbsorcionMarkov(absorb, tr, probs, t), CriterioParada.MetodoDirecto, MetodoId.MARKOV_ABSORCION,
            comprobacion = Comprobacion("cada fila de B = N·R suma 1", dif <= 1e-10, dif),
        )
    }
}
