package es.rafael.calcnumerica.core.sparse

import java.lang.Math
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.linalg.AutoparesGeneralizados
import es.rafael.calcnumerica.core.linalg.Generalizado
import es.rafael.calcnumerica.core.linalg.MatrizDensa
import es.rafael.calcnumerica.core.linalg.RecuentoSturm
import es.rafael.calcnumerica.core.linalg.SeleccionAutovalores
import es.rafael.calcnumerica.core.linalg.contextoPorOmision
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * **Lanczos con desplazamiento-inversión** para K x = λ M x con K y M dispersas simétricas y M definida positiva (Ericsson y Ruhe, 1980; Grimes, Lewis y
 * Simon, 1994; Parlett, cap. 13): Lanczos sobre el operador (K − σM)⁻¹M, autoadjunto en el producto escalar de M, cuyos valores propios θ = 1/(λ − σ) más
 * grandes en módulo son los λ más cercanos a σ. K − σM se factoriza UNA vez por **LDLᵀ en banda** tras reordenar con **Cuthill–McKee inverso**
 * (O(n·b²), b el ancho de banda) y cada paso es una resolución triangular. Reortogonalización COMPLETA respecto de M (dos pasadas de Gram-Schmidt), así
 * que no aparecen copias fantasma.
 *
 * **Garantía del recuento** (Sylvester): la inercia de K − σM (el número de pivotes negativos de su LDLᵀ) es el número exacto de valores propios por
 * debajo de σ. Después de converger se cuenta cuántos valores hay en el tramo encontrado; si son más de los hallados (un valor doble del que Lanczos solo
 * vio una copia), se repite Lanczos M-ortogonal a los ya hallados hasta que el recuento cuadra. Si no cuadra, es un fallo, no una lista incompleta.
 */
object Lanczos {
    /** Máximo de valores propios pedidos (la base de Lanczos crece con k). */
    const val MAX_PEDIDOS = 200

    fun resolver(k: Csr, m: Csr?, seleccion: SeleccionAutovalores, ctx: ContextoCalculo = contextoPorOmision(), maxPasos: Int = 0): Resultado<AutoparesGeneralizados> {
        val n = k.filas
        if (k.columnas != n) return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("K debe ser cuadrada (es ${k.filas}×${k.columnas})"))
        if (m != null && (m.filas != n || m.columnas != n)) return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("K es ${n}×$n y M es ${m.filas}×${m.columnas}: deben tener el mismo tamaño"))
        if (!k.esSimetrica(1e-10)) return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("K no es simétrica: Lanczos necesita K = Kᵀ"))
        if (m != null && !m.esSimetrica(1e-10)) return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("M no es simétrica: Lanczos necesita M = Mᵀ"))
        Generalizado.validarSeleccion(seleccion, n, permiteTodos = false)?.let { return Resultado.fallo(it) }
        val estructura = Estructura(k, m)
        ctx.reservarCeldas(estructura.celdas)
        val normaK = k.normaInf()
        val normaM = m?.normaInf() ?: 1.0
        // M debe ser SPD
        if (m != null) {
            val f = estructura.factorizar(0.0, soloM = true) ?: return Resultado.fallo(ErrorNumerico.NoSPD("M no es definida positiva (un pivote de su factorización es ≈ 0)"))
            if (f.negativos > 0) return Resultado.fallo(ErrorNumerico.NoSPD("M no es definida positiva (${f.negativos} pivotes negativos en su factorización)"))
        }
        val escalaL = max(normaK / normaM, 1e-300)
        /** La inercia de K − sM; si s es (casi) un valor propio, la de un s apenas menor (el recuento «λ < s» no cambia). */
        fun contar(s: Double): Int? {
            estructura.factorizar(s)?.let { return it.negativos }
            val d = 1e-10 * max(abs(s), escalaL * 1e-6)
            for (f in doubleArrayOf(1.0, 10.0, 100.0)) estructura.factorizar(s - f * d)?.let { return it.negativos }
            return null
        }
        // el desplazamiento y cuántos valores se buscan
        val (sigma0, cuantos) = when (seleccion) {
            is SeleccionAutovalores.Menores -> {
                var s = 0.0
                var c = contar(s)
                var b = escalaL * 1e-8
                var vueltas = 0
                while (c == null || c > 0) {
                    s = -b
                    b *= 4.0
                    c = contar(s)
                    if (++vueltas > 200) return Resultado.fallo(ErrorNumerico.ResultadoNoFinito("no se encontró una cota inferior del espectro"))
                }
                s to seleccion.k
            }
            is SeleccionAutovalores.CercaDe -> seleccion.sigma to seleccion.k
            is SeleccionAutovalores.Intervalo -> {
                val ca = contar(seleccion.desde) ?: contar(Math.nextDown(seleccion.desde))
                val cb = contar(Math.nextUp(seleccion.hasta)) ?: contar(seleccion.hasta)
                if (ca == null || cb == null) return Resultado.fallo(ErrorNumerico.RupturaMetodo("no se pudo factorizar K − σM en los extremos del intervalo"))
                val c = cb - ca
                if (c == 0) return Resultado.fallo(ErrorNumerico.SinHallazgos("valores propios", seleccion.desde, seleccion.hasta, n))
                0.5 * (seleccion.desde + seleccion.hasta) to c
            }
            SeleccionAutovalores.Todos -> error("validado antes")
        }
        if (cuantos > MAX_PEDIDOS) return Resultado.fallo(ErrorNumerico.ParametroInvalido("número de valores propios", "son $cuantos; Lanczos calcula como mucho $MAX_PEDIDOS"))
        // factorización en σ (perturbado si es singular)
        var sigma = sigma0
        var fact = estructura.factorizar(sigma)
        var intentos = 0
        while (fact == null) {
            sigma += (if (intentos % 2 == 0) 1 else -1) * 1e-7 * (1 + intentos) * max(abs(sigma), escalaL * 1e-6)
            fact = estructura.factorizar(sigma)
            if (++intentos > 8) return Resultado.fallo(ErrorNumerico.RupturaMetodo("K − σM es singular para σ ≈ $sigma0 (σ coincide con un valor propio): cambia σ"))
        }
        val f = fact
        val porM: (DoubleArray) -> DoubleArray = { v -> m?.multiplicar(v) ?: v.copyOf() }
        // la base ocupa 2·n·pasos celdas: con n grande se acorta (sin bajar de 2k + 40)
        val pasosMax = if (maxPasos > 0) min(maxPasos, n) else min(n, max(2 * cuantos + 40, minOf(20 * cuantos + 100, 600, 2_000_000 / n)))
        ctx.reservarCeldas(2L * n * pasosMax)
        val hallados = ArrayList<Pair<Double, DoubleArray>>()
        val rng = Rng(0x1A4C205)
        var pasosTotales = 0
        val avisos = ArrayList<Aviso>()
        for (ronda in 0 until 6) {
            ctx.punto()
            val bloqueados = hallados.map { it.second }
            val pedir = if (ronda == 0) cuantos else max(2, cuantos - hallados.size + 2)
            val r = lanczos(n, f, porM, sigma, pedir, pasosMax, bloqueados, rng, ctx) ?: return Resultado.fallo(ErrorNumerico.NoConverge(pasosMax, pasosMax, "Lanczos no convergió a $pedir valores propios en $pasosMax pasos"))
            pasosTotales += r.second
            // cociente de Rayleigh en el problema original (xᵀMx = 1): λ con error O(residuo²), sin depender de la precisión de las resoluciones
            val afinados = r.first.map { (l, x) ->
                val kx = k.multiplicar(x)
                val mx = porM(x)
                var num = 0.0
                var den = 0.0
                for (i in 0 until n) { num += x[i] * kx[i]; den += x[i] * mx[i] }
                val rq = num / den
                (if (rq.isFinite() && abs(rq - l) <= 1e-6 * max(abs(l), escalaL * 1e-8)) rq else l) to x
            }
            for (par in afinados) if (hallados.none { abs(it.first - par.first) <= 1e-10 * max(abs(par.first), escalaL * 1e-8) && abs(productoM(it.second, par.second, porM)) > 0.5 }) hallados.add(par)
            hallados.sortBy { it.first }
            // ¿qué subconjunto se devuelve, y cuadra el recuento?
            val elegidos = elegir(hallados, seleccion, sigma0, cuantos)
            if (elegidos.size < cuantos) continue
            val lo = elegidos.first().first
            val hi = elegidos.last().first
            val delta = 1e-8 * max(max(abs(lo), abs(hi)), escalaL * 1e-6)
            val cHi = contar(hi + delta)
            val cLo = contar(lo - delta)
            if (cHi == null || cLo == null) break
            val enTramo = hallados.count { it.first >= lo - delta && it.first <= hi + delta }
            if (cHi - cLo == enTramo) {
                val x = MatrizDensa(n, elegidos.size)
                val valores = DoubleArray(elegidos.size)
                for ((j, par) in elegidos.withIndex()) {
                    valores[j] = par.first
                    val v = par.second.copyOf()
                    Generalizado.fijarSigno(v)
                    for (i in 0 until n) x[i, j] = v[i]
                }
                if (ronda > 0) avisos.add(Aviso(CodigoAviso.GENERAL, "el recuento de Sturm encontró valores propios múltiples: Lanczos se repitió $ronda ${if (ronda == 1) "vez" else "veces"} ortogonal a los ya hallados"))
                val recuento = Generalizado.sigmaDe(seleccion)?.let { s -> contar(s)?.let { RecuentoSturm(s, it) } }
                return Generalizado.cerrar(valores, x, { k.multiplicar(it) }, porM, normaK, normaM, recuento, MetodoId.SPARSE_EIGS, pasosTotales, avisos)
            }
        }
        return Resultado.fallo(ErrorNumerico.NoConverge(pasosTotales, pasosTotales, "el recuento de Sturm no cuadra con los valores propios hallados (faltan valores múltiples o muy próximos)"))
    }

    private fun elegir(h: List<Pair<Double, DoubleArray>>, s: SeleccionAutovalores, sigma: Double, k: Int): List<Pair<Double, DoubleArray>> = when (s) {
        is SeleccionAutovalores.Menores -> h.take(k)
        is SeleccionAutovalores.Intervalo -> h.filter { it.first >= s.desde && it.first <= s.hasta }
        is SeleccionAutovalores.CercaDe -> h.sortedBy { abs(it.first - sigma) }.take(k).sortedBy { it.first }
        SeleccionAutovalores.Todos -> h
    }

    private fun productoM(a: DoubleArray, b: DoubleArray, porM: (DoubleArray) -> DoubleArray): Double {
        val mb = porM(b)
        var s = 0.0
        for (i in a.indices) s += a[i] * mb[i]
        return s
    }

    /**
     * Una pasada de Lanczos (M-producto) con reortogonalización completa y M-ortogonal a [bloqueados]. Devuelve los pares de Ritz convergidos (|β·sⱼ| ≤
     * 1e-12·|θ|) de mayor |θ| y el número de pasos, o `null` si no converge.
     */
    private fun lanczos(
        n: Int, f: LdltBanda, porM: (DoubleArray) -> DoubleArray, sigma: Double, pedir: Int, pasosMax: Int,
        bloqueados: List<DoubleArray>, rng: Rng, ctx: ContextoCalculo,
    ): Pair<List<Pair<Double, DoubleArray>>, Int>? {
        val mBloq = bloqueados.map { porM(it) }
        fun desbloquear(w: DoubleArray) {
            repeat(2) { for (b in bloqueados.indices) { var p = 0.0; for (i in 0 until n) p += mBloq[b][i] * w[i]; for (i in 0 until n) w[i] -= p * bloqueados[b][i] } }
        }
        val q = ArrayList<DoubleArray>()
        val mq = ArrayList<DoubleArray>()
        val alfa = ArrayList<Double>()
        val beta = ArrayList<Double>()   // beta[j] acopla q_j y q_{j+1}
        fun nuevoInicial(): DoubleArray? {
            repeat(5) {
                val v = DoubleArray(n) { rng.siguienteDouble() - 0.5 }
                f.resolver(porM(v), v)   // un paso del operador: favorece los θ grandes
                desbloquear(v)
                repeat(2) { for (j in q.indices) { var p = 0.0; for (i in 0 until n) p += mq[j][i] * v[i]; for (i in 0 until n) v[i] -= p * q[j][i] } }
                val mv = porM(v)
                var nm = 0.0
                for (i in 0 until n) nm += v[i] * mv[i]
                if (nm > 0 && nm.isFinite()) {
                    val s = sqrt(nm)
                    for (i in 0 until n) { v[i] /= s }
                    return v
                }
            }
            return null
        }
        val disponible = n - bloqueados.size
        val limite = min(pasosMax, disponible)
        if (limite <= 0) return null
        var v = nuevoInicial() ?: return null
        var j = 0
        while (j < limite) {
            ctx.punto()
            q.add(v)
            mq.add(porM(v))
            val w = DoubleArray(n)
            f.resolver(mq[j], w)
            var a = 0.0
            for (i in 0 until n) a += mq[j][i] * w[i]
            alfa.add(a)
            // reortogonalización completa (dos pasadas) contra toda la base y los bloqueados
            repeat(2) { for (p in q.indices) { var c = 0.0; for (i in 0 until n) c += mq[p][i] * w[i]; for (i in 0 until n) w[i] -= c * q[p][i] } }
            desbloquear(w)
            val mw = porM(w)
            var nb = 0.0
            for (i in 0 until n) nb += w[i] * mw[i]
            val b = sqrt(max(nb, 0.0))
            j++
            val revisar = j >= pedir && (j % 5 == 0 || j == limite || b <= 1e-13 * max(abs(a), 1e-300))
            if (revisar) {
                val ritz = ritz(alfa, beta, b, pedir, ctx)
                if (ritz != null) {
                    val pares = ritz.map { (theta, s) ->
                        val x = DoubleArray(n)
                        for (p in 0 until j) { val c = s[p]; if (c != 0.0) for (i in 0 until n) x[i] += c * q[p][i] }
                        (sigma + 1.0 / theta) to x
                    }
                    return pares to j
                }
            }
            if (j >= limite) break
            if (b <= 1e-13 * max(abs(a), 1e-300) || !b.isFinite()) {
                // subespacio invariante: se sigue con un vector nuevo ortogonal (β = 0 desacopla T)
                beta.add(0.0)
                v = nuevoInicial() ?: break
            } else {
                beta.add(b)
                v = DoubleArray(n) { w[it] / b }
            }
        }
        return null
    }

    /** Los [pedir] pares de Ritz de mayor |θ| de la tridiagonal T, si todos han convergido: |β·s_último| ≤ 1e-12·|θ|. */
    private fun ritz(alfa: List<Double>, beta: List<Double>, bUltimo: Double, pedir: Int, ctx: ContextoCalculo): List<Pair<Double, DoubleArray>>? {
        val j = alfa.size
        if (j < pedir) return null
        // los θ de mayor módulo están en los dos extremos del espectro de T: los menores de T y los menores de −T
        val q = min(pedir, j)
        val a = alfa.toDoubleArray()
        val b = DoubleArray(j - 1) { beta[it] }
        val bajos = (Generalizado.tridiagonal(a, b, DoubleArray(j) { 1.0 }, null, SeleccionAutovalores.Menores(q), ctx) as? Resultado.Exito)?.valor ?: return null
        val altos = (Generalizado.tridiagonal(DoubleArray(j) { -a[it] }, DoubleArray(j - 1) { -b[it] }, DoubleArray(j) { 1.0 }, null, SeleccionAutovalores.Menores(q), ctx) as? Resultado.Exito)?.valor ?: return null
        val candidatos = ArrayList<Pair<Double, DoubleArray>>()
        for (i in 0 until q) candidatos.add(bajos.valores[i] to DoubleArray(j) { bajos.vectores[it, i] })
        for (i in 0 until q) candidatos.add(-altos.valores[i] to DoubleArray(j) { altos.vectores[it, i] })
        // sin repetir (si j es pequeño los dos extremos se solapan): por índice de Sturm, aquí por valor y vector
        val unicos = ArrayList<Pair<Double, DoubleArray>>()
        for (c in candidatos) if (unicos.none { u -> abs(u.first - c.first) <= 1e-14 * max(abs(c.first), 1e-300) && abs(u.second.indices.sumOf { u.second[it] * c.second[it] }) > 0.5 }) unicos.add(c)
        val orden = unicos.sortedByDescending { abs(it.first) }.take(pedir)
        if (orden.size < pedir) return null
        for ((theta, s) in orden) if (theta == 0.0 || abs(bUltimo * s[j - 1]) > 1e-12 * abs(theta)) return null
        return orden
    }
}

/**
 * La estructura de K y M para factorizar K − σM en banda: la permutación de **Cuthill–McKee inverso** (Cuthill y McKee, 1969; George, 1971) sobre el
 * grafo de K ∪ M, que reduce el ancho de banda (en una malla 2D de n nodos, b ≈ √n), y el ancho resultante.
 */
private class Estructura(val k: Csr, val m: Csr?) {
    val n = k.filas
    val perm: IntArray          // perm[nuevo] = viejo
    val inv: IntArray           // inv[viejo] = nuevo
    val banda: Int
    val celdas: Long

    init {
        val vecinos = Array(n) { HashSet<Int>() }
        for (a in listOfNotNull(k, m)) for (i in 0 until n) for (p in a.ptrFila[i] until a.ptrFila[i + 1]) {
            val c = a.colInd[p]
            if (c != i && a.valores[p] != 0.0) { vecinos[i].add(c); vecinos[c].add(i) }
        }
        val grado = IntArray(n) { vecinos[it].size }
        val visto = BooleanArray(n)
        val orden = ArrayList<Int>(n)
        fun bfs(desde: Int, marcar: Boolean): List<Int> {
            val local = BooleanArray(n)
            val cola = ArrayList<Int>()
            cola.add(desde); local[desde] = true
            var i = 0
            while (i < cola.size) {
                val u = cola[i++]
                for (w in vecinos[u].sortedBy { grado[it] }) if (!local[w] && !visto[w]) { local[w] = true; cola.add(w) }
            }
            if (marcar) for (u in cola) visto[u] = true
            return cola
        }
        while (orden.size < n) {
            // nodo de grado mínimo no visitado y un nodo pseudoperiférico de su componente
            var inicio = -1
            for (i in 0 until n) if (!visto[i] && (inicio < 0 || grado[i] < grado[inicio])) inicio = i
            val lejano = bfs(inicio, false).last()
            orden.addAll(bfs(lejano, true))
        }
        orden.reverse()
        perm = orden.toIntArray()
        inv = IntArray(n).also { for (i in 0 until n) it[perm[i]] = i }
        var b = 0
        for (i in 0 until n) for (w in vecinos[i]) b = max(b, abs(inv[i] - inv[w]))
        banda = b
        celdas = n.toLong() * (b + 2) + 4L * n
    }

    /** LDLᵀ en banda de K − σM (o de M sola), sin pivoteo; `null` si un pivote es ≈ 0 (σ casi un valor propio). */
    fun factorizar(sigma: Double, soloM: Boolean = false): LdltBanda? {
        val w = banda + 1
        val a = DoubleArray(n * w)                    // a[i*w + (j − i + banda)], j ∈ [i − banda, i]
        fun sumar(c: Csr, factor: Double) {
            for (i in 0 until n) for (p in c.ptrFila[i] until c.ptrFila[i + 1]) {
                val ii = inv[i]
                val jj = inv[c.colInd[p]]
                if (jj <= ii) a[ii * w + (jj - ii + banda)] += factor * c.valores[p]
            }
        }
        if (soloM) sumar(m!!, 1.0) else {
            sumar(k, 1.0)
            if (sigma != 0.0) { if (m != null) sumar(m, -sigma) else for (i in 0 until n) a[i * w + banda] -= sigma }
        }
        var escala = 0.0
        for (i in 0 until n) escala = max(escala, abs(a[i * w + banda]))
        for (x in a) escala = max(escala, abs(x))
        val d = DoubleArray(n)
        var negativos = 0
        for (i in 0 until n) {
            val j0 = max(0, i - banda)
            for (j in j0..i) {
                var s = a[i * w + (j - i + banda)]
                val k0 = max(j0, j - banda)
                for (kk in k0 until j) s -= a[i * w + (kk - i + banda)] * d[kk] * a[j * w + (kk - j + banda)]
                if (j < i) a[i * w + (j - i + banda)] = s / d[j] else {
                    if (abs(s) <= 1e3 * 2.220446049250313E-16 * escala || !s.isFinite()) return null
                    d[i] = s
                    if (s < 0) negativos++
                }
            }
        }
        return LdltBanda(n, banda, a, d, perm, inv, negativos)
    }
}

/** L·D·Lᵀ en banda (en el orden permutado) con su inercia. */
private class LdltBanda(val n: Int, val banda: Int, val l: DoubleArray, val d: DoubleArray, val perm: IntArray, val inv: IntArray, val negativos: Int) {
    /** x = (K − σM)⁻¹·b. */
    fun resolver(b: DoubleArray, x: DoubleArray) {
        val w = banda + 1
        val y = DoubleArray(n) { b[perm[it]] }
        for (i in 0 until n) {
            var s = y[i]
            for (j in max(0, i - banda) until i) s -= l[i * w + (j - i + banda)] * y[j]
            y[i] = s
        }
        for (i in 0 until n) y[i] /= d[i]
        for (i in n - 1 downTo 0) {
            var s = y[i]
            for (r in i + 1..min(n - 1, i + banda)) s -= l[r * w + (i - r + banda)] * y[r]
            y[i] = s
        }
        for (i in 0 until n) x[perm[i]] = y[i]
    }
}
