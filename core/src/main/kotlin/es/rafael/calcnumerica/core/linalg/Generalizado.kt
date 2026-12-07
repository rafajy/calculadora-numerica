package es.rafael.calcnumerica.core.linalg

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Residuo
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/** Qué valores propios se piden de K x = λ M x (fase 23A). */
sealed interface SeleccionAutovalores {
    /** Todos (solo en los caminos denso y tridiagonal). */
    data object Todos : SeleccionAutovalores

    /** Los [k] menores. */
    data class Menores(val k: Int) : SeleccionAutovalores

    /** Los que están en [desde, hasta]. */
    data class Intervalo(val desde: Double, val hasta: Double) : SeleccionAutovalores

    /** Los [k] más cercanos a [sigma] (desplazamiento). */
    data class CercaDe(val sigma: Double, val k: Int) : SeleccionAutovalores
}

/** El recuento de Sturm: cuántos valores propios hay por debajo de [sigma] (la inercia de K − σM, ley de Sylvester). */
data class RecuentoSturm(val sigma: Double, val porDebajo: Int)

/**
 * Valores propios ascendentes de K x = λ M x, sus vectores M-ORTONORMALES (columnas de [vectores]: xᵢᵀMxⱼ = δᵢⱼ), el residuo relativo de cada par
 * ‖Kx − λMx‖∞/((‖K‖∞ + |λ|‖M‖∞)‖x‖∞), la peor ortogonalidad máx|xᵢᵀMxⱼ − δᵢⱼ| y, si la selección tiene un desplazamiento o un intervalo, el recuento de
 * Sturm de su extremo.
 */
class AutoparesGeneralizados internal constructor(
    val valores: Valor.Vector,
    val vectores: Valor.Matriz,
    val residuos: DoubleArray,
    val ortogonalidad: Double,
    val recuento: RecuentoSturm?,
) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(Salida("valores propios", valores), Salida("vectores propios", vectores), Salida("residuos", Valor.Vector(residuos)))
    override fun toString() = "AutoparesGeneralizados(λ=${valores.aArray().toList()})"
}

/**
 * **Autoproblema generalizado simétrico** K x = λ M x con K simétrica y M simétrica DEFINIDA POSITIVA (Golub y Van Loan, §8.7; Parlett, *The Symmetric
 * Eigenvalue Problem*, 1998). Es el motor común de Sturm–Liouville (23B), Schrödinger (23C), los modos normales Kφ = ω²Mφ (23E) y el modal de los
 * elementos finitos (23H). Dos caminos aquí:
 *
 * - **Denso** ([denso]): Cholesky M = L·Lᵀ, el problema estándar C = L⁻¹·K·L⁻ᵀ (simétrico) por Jacobi (6C) y x = L⁻ᵀ·y. Los y son ortonormales, así
 *   que los x son M-ortonormales por construcción.
 * - **Tridiagonal** ([tridiagonal]: K tridiagonal y M diagonal o tridiagonal): **bisección con la sucesión de Sturm** (Givens, 1954; Barth, Martin y
 *   Wilkinson, 1967) sobre la inercia de K − σM, que da el número EXACTO de valores por debajo de σ (con garantía: ningún valor se pierde ni se repite) y
 *   cada valor por separado en O(n) por paso; los vectores por **iteración inversa** (K − λM)x₊ = Mx con LU tridiagonal con pivoteo, M-ortogonalizando
 *   dentro de cada grupo de valores próximos (como `dstein` de LAPACK), y λ afinado con el cociente de Rayleigh.
 *
 * El signo de cada vector se fija con su primera componente apreciable positiva. Los dispersos (CSR) van por Lanczos ([es.rafael.calcnumerica.core.sparse.Lanczos]).
 */
object Generalizado {
    /** Máximo de valores pedidos en una selección (memoria n·k de los vectores). */
    const val MAX_PEDIDOS = 2000

    fun denso(k: Valor.Matriz, m: Valor.Matriz?, seleccion: SeleccionAutovalores = SeleccionAutovalores.Todos, ctx: ContextoCalculo = contextoPorOmision()): Resultado<AutoparesGeneralizados> {
        (Entrada.problema(k, "K") ?: Entrada.cuadrada(k, "K"))?.let { return Resultado.fallo(it) }
        val n = k.filas
        if (m != null) {
            (Entrada.problema(m, "M") ?: Entrada.cuadrada(m, "M"))?.let { return Resultado.fallo(it) }
            if (m.filas != n) return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("K es ${n}×$n y M es ${m.filas}×${m.columnas}: deben tener el mismo tamaño"))
        }
        validarSeleccion(seleccion, n, permiteTodos = true)?.let { return Resultado.fallo(it) }
        ctx.reservarCeldas(6L * n * n)
        val kd = MatrizDensa.de(k)
        if (!kd.esSimetrica(TOL_SIMETRIA)) return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("K no es simétrica (kᵢⱼ ≠ kⱼᵢ): el autoproblema generalizado simétrico necesita K = Kᵀ"))
        for (i in 0 until n) for (j in i + 1 until n) kd[i, j] = kd[j, i]
        // Cholesky de M (o M = I)
        val l: MatrizDensa? = if (m == null) null else when (val c = Cholesky.factorizar(m, ctx)) {
            is Resultado.Exito -> MatrizDensa.de(c.valor.l)
            is Resultado.Fallo -> return Resultado.fallo(if (c.error is ErrorNumerico.NoSPD) ErrorNumerico.NoSPD("M ${c.error.detalle}") else c.error)
        }
        val cMat: MatrizDensa = if (l == null) kd.copia() else {
            // W = L⁻¹·K (columna a columna) y C = L⁻¹·Wᵀ = L⁻¹·K·L⁻ᵀ
            val w = MatrizDensa(n, n)
            for (j in 0 until n) {
                ctx.punto()
                for (i in 0 until n) {
                    var s = kd[i, j]
                    for (p in 0 until i) s -= l[i, p] * w[p, j]
                    w[i, j] = s / l[i, i]
                }
            }
            val c = MatrizDensa(n, n)
            for (j in 0 until n) {
                ctx.punto()
                for (i in 0 until n) {
                    var s = w[j, i]
                    for (p in 0 until i) s -= l[i, p] * c[p, j]
                    c[i, j] = s / l[i, i]
                }
            }
            for (i in 0 until n) for (j in 0 until i) { val v = 0.5 * (c[i, j] + c[j, i]); c[i, j] = v; c[j, i] = v }
            c
        }
        val jac = when (val r = JacobiSimetrica.de(cMat.aValor(), ctx)) {
            is Resultado.Exito -> r.valor
            is Resultado.Fallo -> return Resultado.fallo(r.error)
        }
        val todos = jac.valores.aArray()
        val y = jac.vectores
        val elegidos = elegir(todos, seleccion)
        val x = MatrizDensa(n, elegidos.size)
        for ((col, idx) in elegidos.withIndex()) {
            val v = DoubleArray(n) { y[it, idx] }
            if (l != null) for (i in n - 1 downTo 0) {          // Lᵀ·x = y
                var s = v[i]
                for (p in i + 1 until n) s -= l[p, i] * v[p]
                v[i] = s / l[i, i]
            }
            fijarSigno(v)
            for (i in 0 until n) x[i, col] = v[i]
        }
        val valores = DoubleArray(elegidos.size) { todos[elegidos[it]] }
        val md = m?.let { MatrizDensa.de(it) }
        val porK = { v: DoubleArray -> DoubleArray(n) { i -> var s = 0.0; for (j in 0 until n) s += kd[i, j] * v[j]; s } }
        val porM = { v: DoubleArray -> if (md == null) v.copyOf() else DoubleArray(n) { i -> var s = 0.0; for (j in 0 until n) s += md[i, j] * v[j]; s } }
        val recuento = sigmaDe(seleccion)?.let { s -> RecuentoSturm(s, todos.count { it < s }) }
        return cerrar(valores, x, porK, porM, Normas.normaInf(kd), md?.let { Normas.normaInf(it) } ?: 1.0, recuento, MetodoId.MATRICES_EIG_GENERALIZADA, jac.barridos, emptyList())
    }

    /**
     * K tridiagonal simétrica ([kDiag], [kSub]) y M diagonal ([mDiag], con [mSub] = null) o tridiagonal SPD. Coste O(n) por paso de bisección y por
     * iteración inversa.
     */
    fun tridiagonal(
        kDiag: DoubleArray, kSub: DoubleArray, mDiag: DoubleArray, mSub: DoubleArray?,
        seleccion: SeleccionAutovalores = SeleccionAutovalores.Todos, ctx: ContextoCalculo = contextoPorOmision(),
    ): Resultado<AutoparesGeneralizados> {
        val n = kDiag.size
        if (n == 0) return Resultado.fallo(ErrorNumerico.ParametroInvalido("K", "está vacía"))
        if (kSub.size != n - 1 || mDiag.size != n || (mSub != null && mSub.size != n - 1)) {
            return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("las diagonales no tienen la longitud de una matriz $n×$n (diagonal n, subdiagonal n − 1)"))
        }
        if (!(kDiag.all { it.isFinite() } && kSub.all { it.isFinite() } && mDiag.all { it.isFinite() } && (mSub?.all { it.isFinite() } ?: true))) {
            return Resultado.fallo(ErrorNumerico.ParametroInvalido("K, M", "tienen elementos no finitos"))
        }
        validarSeleccion(seleccion, n, permiteTodos = true)?.let { return Resultado.fallo(it) }
        // M debe ser SPD: los pivotes de su LDLᵀ (tridiagonal) son positivos
        run {
            var d = 0.0
            for (i in 0 until n) {
                val s = if (i > 0 && mSub != null) mSub[i - 1] else 0.0
                d = mDiag[i] - (if (i > 0 && s != 0.0) s * s / d else 0.0)
                if (!(d > n * EPS * abs(mDiag[i]))) return Resultado.fallo(ErrorNumerico.NoSPD("M no es definida positiva: el pivote ${i + 1} de su factorización es ${"%.3g".formatearRaiz(d)} (≤ 0 o casi)"))
            }
        }
        val t = Tridiagonal(kDiag, kSub, mDiag, mSub)
        ctx.reservarCeldas(8L * n)
        // cotas de todo el espectro: se duplican hasta encerrar los n valores
        var cota = max(t.normaK / max(t.normaM, 1e-300), 1e-300)
        while (t.contar(-cota) > 0 || t.contar(cota) < n) {
            cota *= 2.0
            if (!cota.isFinite()) return Resultado.fallo(ErrorNumerico.ResultadoNoFinito("los valores propios desbordan el rango de los doubles"))
        }
        val indices: List<Int> = when (seleccion) {
            SeleccionAutovalores.Todos -> (0 until n).toList()
            is SeleccionAutovalores.Menores -> (0 until seleccion.k).toList()
            is SeleccionAutovalores.Intervalo -> (t.contar(seleccion.desde) until t.contar(nextUp(seleccion.hasta))).toList()
            is SeleccionAutovalores.CercaDe -> {
                // los k más cercanos a σ: a ambos lados del recuento de σ
                val c = t.contar(seleccion.sigma)
                var izq = c - 1
                var der = c
                val r = ArrayList<Int>()
                val valorDe = HashMap<Int, Double>()
                fun v(i: Int) = valorDe.getOrPut(i) { t.biseccion(i, -cota, cota, ctx) }
                while (r.size < seleccion.k) {
                    val elegirIzq = when {
                        izq < 0 -> false
                        der >= n -> true
                        else -> abs(v(izq) - seleccion.sigma) <= abs(v(der) - seleccion.sigma)
                    }
                    if (elegirIzq) r.add(izq--) else r.add(der++)
                }
                r.sorted()
            }
        }
        if (indices.size > MAX_PEDIDOS) return Resultado.fallo(ErrorNumerico.ParametroInvalido("selección", "pide ${indices.size} valores propios; como mucho $MAX_PEDIDOS"))
        if (indices.isEmpty()) return Resultado.fallo(ErrorNumerico.SinHallazgos("valores propios", (seleccion as SeleccionAutovalores.Intervalo).desde, seleccion.hasta, n))
        ctx.reservarCeldas(indices.size.toLong() * n)
        val lambdas = DoubleArray(indices.size) { j -> t.biseccion(indices[j], -cota, cota, ctx) }
        val x = MatrizDensa(n, indices.size)
        val escala = max(abs(lambdas.first()), abs(lambdas.last())).let { max(it, t.normaK / max(t.normaM, 1e-300) * EPS) }
        val rng = Rng(0x23A)
        val calculados = ArrayList<DoubleArray>()
        val avisos = ArrayList<Aviso>()
        var inicioGrupo = 0
        for (j in lambdas.indices) {
            ctx.punto()
            if (j > 0 && lambdas[j] - lambdas[j - 1] > 1e-3 * escala) inicioGrupo = j
            val v = t.iteracionInversa(lambdas[j], rng, calculados.subList(inicioGrupo, j))
            if (v == null) return Resultado.fallo(ErrorNumerico.RupturaMetodo("la iteración inversa no pudo calcular el vector propio de λ = ${lambdas[j]}"))
            // cociente de Rayleigh (xᵀMx = 1): afina λ hasta O(residuo²) sin salir de su encierro de Sturm
            val kv = t.porK(v)
            val rq = v.indices.sumOf { v[it] * kv[it] }
            if (rq.isFinite() && abs(rq - lambdas[j]) <= 1e-6 * max(escala, abs(lambdas[j]))) lambdas[j] = rq
            calculados.add(v)
            fijarSigno(v)
            for (i in 0 until n) x[i, j] = v[i]
        }
        val recuento = sigmaDe(seleccion)?.let { RecuentoSturm(it, t.contar(it)) }
        return cerrar(lambdas, x, t::porK, t::porM, t.normaK, t.normaM, recuento, MetodoId.MATRICES_EIG_TRIDIAGONAL, 0, avisos)
    }

    /** El recuento de Sturm de la pareja tridiagonal: cuántos valores propios de K x = λ M x hay por debajo de [sigma]. */
    fun recuento(kDiag: DoubleArray, kSub: DoubleArray, mDiag: DoubleArray, mSub: DoubleArray?, sigma: Double): Int = Tridiagonal(kDiag, kSub, mDiag, mSub).contar(sigma)

    private fun nextUp(x: Double) = Math.nextUp(x)

    internal fun validarSeleccion(s: SeleccionAutovalores, n: Int, permiteTodos: Boolean): ErrorNumerico? = when (s) {
        SeleccionAutovalores.Todos -> if (permiteTodos) null else ErrorNumerico.ParametroInvalido("selección", "Lanczos calcula unos pocos valores propios: pide los k menores, los k más cercanos a σ o un intervalo")
        is SeleccionAutovalores.Menores -> if (s.k in 1..n) null else ErrorNumerico.ParametroInvalido("número de valores propios", "debe estar entre 1 y $n (es ${s.k})")
        is SeleccionAutovalores.CercaDe -> if (s.k !in 1..n) ErrorNumerico.ParametroInvalido("número de valores propios", "debe estar entre 1 y $n (es ${s.k})")
        else if (!s.sigma.isFinite()) ErrorNumerico.ParametroInvalido("σ", "no es finito") else null
        is SeleccionAutovalores.Intervalo -> if (!(s.desde.isFinite() && s.hasta.isFinite() && s.desde < s.hasta)) ErrorNumerico.ParametroInvalido("intervalo", "debe ser [a, b] con a < b finitos") else null
    }

    internal fun sigmaDe(s: SeleccionAutovalores): Double? = when (s) {
        is SeleccionAutovalores.CercaDe -> s.sigma
        is SeleccionAutovalores.Intervalo -> s.hasta
        else -> null
    }

    private fun elegir(todos: DoubleArray, s: SeleccionAutovalores): List<Int> = when (s) {
        SeleccionAutovalores.Todos -> todos.indices.toList()
        is SeleccionAutovalores.Menores -> (0 until s.k).toList()
        is SeleccionAutovalores.Intervalo -> todos.indices.filter { todos[it] >= s.desde && todos[it] <= s.hasta }
        is SeleccionAutovalores.CercaDe -> todos.indices.sortedBy { abs(todos[it] - s.sigma) }.take(s.k).sorted()
    }

    /** La primera componente apreciable (> 1e-3·máx) positiva: un signo reproducible. */
    internal fun fijarSigno(v: DoubleArray) {
        var m = 0.0
        for (x in v) m = max(m, abs(x))
        val i = v.indexOfFirst { abs(it) > 1e-3 * m }
        if (i >= 0 && v[i] < 0) for (j in v.indices) v[j] = -v[j]
    }

    /** Residuos, ortogonalidad y comprobación comunes (también para Lanczos). */
    internal fun cerrar(
        valores: DoubleArray, x: MatrizDensa, porK: (DoubleArray) -> DoubleArray, porM: (DoubleArray) -> DoubleArray,
        normaK: Double, normaM: Double, recuento: RecuentoSturm?, metodo: MetodoId, iteraciones: Int, avisos: List<Aviso>,
    ): Resultado<AutoparesGeneralizados> {
        val n = x.filas
        val k = x.columnas
        val cols = Array(k) { j -> DoubleArray(n) { x[it, j] } }
        val mCols = Array(k) { porM(cols[it]) }
        val residuos = DoubleArray(k) { j ->
            val kx = porK(cols[j])
            var r = 0.0
            var nx = 0.0
            for (i in 0 until n) { r = max(r, abs(kx[i] - valores[j] * mCols[j][i])); nx = max(nx, abs(cols[j][i])) }
            val esc = (normaK + abs(valores[j]) * normaM) * nx
            if (esc > 0) r / esc else 0.0
        }
        var ort = 0.0
        for (i in 0 until k) for (j in 0..i) {
            var p = 0.0
            for (f in 0 until n) p += cols[j][f] * mCols[i][f]
            ort = max(ort, abs(p - if (i == j) 1.0 else 0.0))
        }
        val peor = residuos.maxOrNull() ?: 0.0
        val tol = 1000.0 * EPS * max(1, n).toDouble().let { sqrt(it) }
        val av = ArrayList(avisos)
        if (ort > 1e-8) av.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "los vectores propios no son M-ortogonales del todo: máx|xᵢᵀMxⱼ − δᵢⱼ| = ${"%.1e".formatearRaiz(ort)}"))
        return Resultado.exito(
            AutoparesGeneralizados(Valor.Vector(valores), x.aValor(), residuos, ort, recuento), CriterioParada.MetodoDirecto, metodo,
            iteraciones = iteraciones,
            residuo = Residuo(peor, 1.0, "máx ‖Kx − λMx‖∞/((‖K‖∞ + |λ|‖M‖∞)‖x‖∞)"),
            comprobacion = Comprobacion("residuo relativo ≤ 1000·√n·ε y máx|xᵢᵀMxⱼ − δᵢⱼ| ≤ 1e-8", peor <= tol && ort <= 1e-8, max(peor, ort)),
            avisos = av,
        )
    }
}

/** La pareja tridiagonal K, M: el recuento de Sturm, la bisección y la iteración inversa. */
private class Tridiagonal(val kd: DoubleArray, val ks: DoubleArray, val md: DoubleArray, val ms: DoubleArray?) {
    val n = kd.size
    val normaK: Double = (0 until n).maxOf { i -> abs(kd[i]) + (if (i > 0) abs(ks[i - 1]) else 0.0) + (if (i < n - 1) abs(ks[i]) else 0.0) }
    val normaM: Double = (0 until n).maxOf { i -> abs(md[i]) + (if (ms != null && i > 0) abs(ms[i - 1]) else 0.0) + (if (ms != null && i < n - 1) abs(ms[i]) else 0.0) }
    private val pivMin = 1e-290

    /** Número de pivotes negativos de LDLᵀ de K − σM = número de valores propios < σ (Sylvester: K − σM = L(C − σI)Lᵀ). */
    fun contar(sigma: Double): Int {
        var c = 0
        var d = 1.0
        for (i in 0 until n) {
            val a = kd[i] - sigma * md[i]
            d = if (i == 0) a else {
                val b = ks[i - 1] - sigma * (ms?.get(i - 1) ?: 0.0)
                a - b * b / d
            }
            if (abs(d) < pivMin) d = -pivMin
            if (d < 0) c++
        }
        return c
    }

    /** El valor propio de índice [j] (0 = el menor) por bisección del recuento en [lo, hi]. */
    fun biseccion(j: Int, lo0: Double, hi0: Double, ctx: ContextoCalculo): Double {
        var lo = lo0
        var hi = hi0
        val tolAbs = EPS * max(abs(lo0), abs(hi0)) * 0.5
        var it = 0
        while (it < 400) {
            val mid = 0.5 * (lo + hi)
            if (mid <= lo || mid >= hi || hi - lo <= 2 * EPS * max(abs(lo), abs(hi)) + tolAbs) break
            if (contar(mid) <= j) lo = mid else hi = mid
            it++
            if (it % 64 == 0) ctx.punto()
        }
        return 0.5 * (lo + hi)
    }

    fun porK(v: DoubleArray) = DoubleArray(n) { i -> kd[i] * v[i] + (if (i > 0) ks[i - 1] * v[i - 1] else 0.0) + (if (i < n - 1) ks[i] * v[i + 1] else 0.0) }
    fun porM(v: DoubleArray) = DoubleArray(n) { i ->
        md[i] * v[i] + (if (ms != null && i > 0) ms[i - 1] * v[i - 1] else 0.0) + (if (ms != null && i < n - 1) ms[i] * v[i + 1] else 0.0)
    }

    private fun normaM(v: DoubleArray): Double {
        val mv = porM(v)
        var s = 0.0
        for (i in 0 until n) s += v[i] * mv[i]
        return sqrt(max(s, 0.0))
    }

    /**
     * Iteración inversa (K − λM)x₊ = Mx (Peters y Wilkinson, 1971; `dstein`): LU tridiagonal con pivoteo parcial de K − μM, μ = λ (perturbado si el
     * pivote es exactamente 0), 4 pasos desde un vector aleatorio con semilla, M-ortogonalizando contra los vectores ya calculados del mismo grupo.
     */
    fun iteracionInversa(lambda: Double, rng: Rng, grupo: List<DoubleArray>): DoubleArray? {
        // LU con pivoteo de la tridiagonal T = K − λM: U tiene dos superdiagonales
        val d = DoubleArray(n) { kd[it] - lambda * md[it] }
        val sup = DoubleArray(n) { if (it < n - 1) ks[it] - lambda * (ms?.get(it) ?: 0.0) else 0.0 }
        val inf = DoubleArray(n) { if (it < n - 1) ks[it] - lambda * (ms?.get(it) ?: 0.0) else 0.0 }
        val sup2 = DoubleArray(n)
        val mult = DoubleArray(n)
        val cambio = BooleanArray(n)
        val tiny = EPS * max(normaK, abs(lambda) * normaM).let { if (it > 0) it else 1.0 }
        for (i in 0 until n - 1) {
            if (abs(d[i]) >= abs(inf[i])) {
                if (d[i] == 0.0) d[i] = tiny
                val l = inf[i] / d[i]
                mult[i] = l
                d[i + 1] -= l * sup[i]
                // sup2[i] = 0
            } else {
                cambio[i] = true
                val l = d[i] / inf[i]
                mult[i] = l
                // filas i e i+1 intercambiadas
                val di1 = d[i + 1]
                d[i] = inf[i]
                val s1 = sup[i]
                sup[i] = di1
                sup2[i] = if (i + 1 < n - 1) sup[i + 1] else 0.0
                d[i + 1] = s1 - l * di1
                if (i + 1 < n - 1) sup[i + 1] = -l * sup2[i]
            }
        }
        if (d[n - 1] == 0.0) d[n - 1] = tiny
        for (i in 0 until n) if (abs(d[i]) < tiny) d[i] = if (d[i] < 0) -tiny else tiny
        fun resolver(b: DoubleArray) {
            for (i in 0 until n - 1) {
                if (cambio[i]) { val t = b[i]; b[i] = b[i + 1]; b[i + 1] = t - mult[i] * b[i + 1] } else b[i + 1] -= mult[i] * b[i]
            }
            for (i in n - 1 downTo 0) {
                var s = b[i]
                if (i + 1 < n) s -= sup[i] * b[i + 1]
                if (i + 2 < n) s -= sup2[i] * b[i + 2]
                b[i] = s / d[i]
            }
        }
        var x = DoubleArray(n) { rng.siguienteDouble() - 0.5 }
        repeat(4) {
            val b = porM(x)
            resolver(b)
            for (g in grupo) {
                val mg = porM(g)
                var p = 0.0
                for (i in 0 until n) p += b[i] * mg[i]
                for (i in 0 until n) b[i] -= p * g[i]
            }
            val nm = normaM(b)
            if (!(nm > 0 && nm.isFinite())) return null
            for (i in 0 until n) b[i] /= nm
            x = b
        }
        // una reortogonalización final (por si el grupo es grande)
        for (g in grupo) {
            val mg = porM(g)
            var p = 0.0
            for (i in 0 until n) p += x[i] * mg[i]
            for (i in 0 until n) x[i] -= p * g[i]
        }
        val nm = normaM(x)
        if (!(nm > 0 && nm.isFinite())) return null
        for (i in 0 until n) x[i] /= nm
        return x
    }
}

