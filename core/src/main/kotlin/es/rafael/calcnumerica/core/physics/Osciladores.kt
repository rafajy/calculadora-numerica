package es.rafael.calcnumerica.core.physics

import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.linalg.Generalizado
import es.rafael.calcnumerica.core.ode.Integrador
import es.rafael.calcnumerica.core.ode.OpcionesEdo
import es.rafael.calcnumerica.core.ode.SistemaEdo
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sqrt

/** M, K y (opcional) C de un sistema de osciladores. */
class SistemaOsciladores(val m: Valor.Matriz, val k: Valor.Matriz, val c: Valor.Matriz?)

/** Qué dato de una cadena está mal. */
enum class DatoCadena { MASAS, RESORTES, AMORTIGUADORES }

/** El resultado de construir una cadena: el sistema o el error de los datos (con el dato culpable). */
class Cadena(val sistema: SistemaOsciladores?, val error: String?, val culpable: DatoCadena? = null)

/**
 * Los modos normales: ωⱼ ascendentes (rad/s), fⱼ = ωⱼ/2π, Tⱼ = 2π/ωⱼ (∞ → 0 en un modo rígido no se da: se deja el periodo en 0), los modos
 * M-ortonormales (columnas), el factor de participación Γⱼ = φⱼᵀ·M·1 y la masa efectiva Γⱼ²/Σmᵢ (fracción de la masa total que mueve cada modo en
 * una excitación uniforme), la peor ortogonalidad y los residuos.
 */
class ModosNormales internal constructor(
    val omegas: Valor.Vector,
    val frecuencias: DoubleArray,
    val periodos: DoubleArray,
    val modos: Valor.Matriz,
    val participacion: DoubleArray,
    val masaEfectiva: DoubleArray,
    val ortogonalidad: Double,
    val residuos: DoubleArray,
) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(Salida("ω", omegas), Salida("modos", modos), Salida("f", Valor.Vector(frecuencias)))
}

/** La respuesta temporal: instantes, desplazamientos qᵢ(t), velocidades, energía total y (sin amortiguamiento) la de cada modo. */
class RespuestaOsciladores internal constructor(
    val t: DoubleArray,
    val q: List<DoubleArray>,
    val v: List<DoubleArray>,
    val energia: DoubleArray,
    val energiaModal: List<DoubleArray>?,
    val integrador: MetodoId,
) : ConSalidas {
    override fun salidas(): List<Salida> {
        val n = q[0].size
        val cols = listOf("t") + (1..n).map { "q$it" } + "E"
        return listOf(
            Salida("q final", Valor.Vector(q.last())),
            Salida("tabla", Valor.Tabla(cols, t.indices.map { k -> DoubleArray(cols.size) { c -> when { c == 0 -> t[k]; c <= n -> q[k][c - 1]; else -> energia[k] } } })),
        )
    }
}

/** La curva de resonancia: para cada ω, la amplitud estacionaria |Qᵢ| de cada grado de libertad, y los picos (máximos locales de la mayor). */
class RespuestaFrecuencia internal constructor(val omega: DoubleArray, val amplitud: List<DoubleArray>, val picos: DoubleArray) : ConSalidas {
    override fun salidas(): List<Salida> {
        val n = amplitud[0].size
        val cols = listOf("ω") + (1..n).map { "|Q$it|" }
        return listOf(
            Salida("tabla", Valor.Tabla(cols, omega.indices.map { k -> DoubleArray(cols.size) { c -> if (c == 0) omega[k] else amplitud[k][c - 1] } })),
            Salida("picos", Valor.Vector(picos)),
        )
    }
}

/**
 * **Osciladores acoplados** M q″ + C q′ + K q = F(t) (fase 23E; Goldstein, *Classical Mechanics*, cap. 6; Géradin y Rixen, *Mechanical Vibrations*,
 * 2015):
 * - **Modos normales** K φ = ω² M φ con el motor generalizado de la 23A (Cholesky de M + Jacobi): φ M-ortonormales.
 * - **Respuesta temporal**: sin amortiguamiento, Störmer–Verlet de la 23D (la energía no deriva); con C ≠ 0, RK45 de la 10A. La energía
 *   ½q′ᵀMq′ + ½qᵀKq y, sin C, la de cada modo ½(η̇ⱼ² + ωⱼ²ηⱼ²) con η = Φᵀ·M·q.
 * - **Curva de resonancia** para F = F₀·cos(ωt): la amplitud estacionaria |Q| de (K − ω²M + iωC)·Q = F₀, resuelta como sistema real de 2n.
 */
object Osciladores {
    /**
     * Una cadena de masas y resortes en línea: [resortes] y [amortiguadores] (opcionales) van de izquierda a derecha, incluidos los que unen a las
     * paredes; con los dos extremos fijos hay n + 1, con uno fijo n y con ninguno n − 1.
     */
    fun cadena(masas: DoubleArray, resortes: DoubleArray, amortiguadores: DoubleArray?, izquierdaFija: Boolean, derechaFija: Boolean): Cadena {
        val n = masas.size
        if (n == 0) return Cadena(null, "hace falta al menos una masa", DatoCadena.MASAS)
        if (masas.any { !(it > 0 && it.isFinite()) }) return Cadena(null, "las masas deben ser positivas", DatoCadena.MASAS)
        val esperados = n - 1 + (if (izquierdaFija) 1 else 0) + (if (derechaFija) 1 else 0)
        if (resortes.size != esperados) return Cadena(null, "con $n masas y ${if (izquierdaFija && derechaFija) "los dos extremos fijos" else if (izquierdaFija || derechaFija) "un extremo fijo" else "los dos extremos libres"} hacen falta $esperados resortes (hay ${resortes.size})", DatoCadena.RESORTES)
        if (resortes.any { !it.isFinite() || it < 0 }) return Cadena(null, "las rigideces deben ser ≥ 0", DatoCadena.RESORTES)
        if (amortiguadores != null && amortiguadores.size != esperados) return Cadena(null, "hacen falta $esperados amortiguadores, uno por resorte (hay ${amortiguadores.size})", DatoCadena.AMORTIGUADORES)
        if (amortiguadores != null && amortiguadores.any { !it.isFinite() || it < 0 }) return Cadena(null, "los amortiguamientos deben ser ≥ 0", DatoCadena.AMORTIGUADORES)
        fun ensamblar(coef: DoubleArray): DoubleArray {
            val a = DoubleArray(n * n)
            var s = 0
            // resorte s une la masa izquierda i y la derecha i+1 (−1: la pared izquierda; n: la derecha)
            val pares = ArrayList<Pair<Int, Int>>()
            if (izquierdaFija) pares.add(-1 to 0)
            for (i in 0 until n - 1) pares.add(i to i + 1)
            if (derechaFija) pares.add(n - 1 to n)
            for ((i, j) in pares) {
                val kk = coef[s++]
                if (i >= 0) a[i * n + i] += kk
                if (j < n) a[j * n + j] += kk
                if (i >= 0 && j < n) { a[i * n + j] -= kk; a[j * n + i] -= kk }
            }
            return a
        }
        val m = DoubleArray(n * n).also { for (i in 0 until n) it[i * n + i] = masas[i] }
        val c = amortiguadores?.takeIf { d -> d.any { it != 0.0 } }?.let { Valor.Matriz(n, n, ensamblar(it)) }
        return Cadena(SistemaOsciladores(Valor.Matriz(n, n, m), Valor.Matriz(n, n, ensamblar(resortes)), c), null)
    }

    private fun validar(m: Valor.Matriz, k: Valor.Matriz, c: Valor.Matriz?): ErrorNumerico? {
        val n = m.filas
        if (m.columnas != n || k.filas != n || k.columnas != n || (c != null && (c.filas != n || c.columnas != n))) {
            return ErrorNumerico.ProblemaIncompatible("M, K${if (c != null) " y C" else ""} deben ser cuadradas del mismo tamaño")
        }
        return null
    }

    fun modos(m: Valor.Matriz, k: Valor.Matriz, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<ModosNormales> {
        validar(m, k, null)?.let { return Resultado.fallo(it) }
        val g = when (val r = Generalizado.denso(k, m, ctx = ctx)) {
            is Resultado.Exito -> r
            is Resultado.Fallo -> return Resultado.fallo(r.error)
        }
        val e = g.valor
        val n = m.filas
        val escala = max(abs(e.valores[0]), abs(e.valores[n - 1]))
        val avisos = ArrayList<Aviso>()
        val omegas = DoubleArray(n)
        for (j in 0 until n) {
            val l = e.valores[j]
            if (l < -1e-10 * max(escala, 1e-300)) {
                return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("K no es semidefinida positiva: ω² = ${"%.4g".formatearRaiz(l)} < 0 en el modo ${j + 1} (el equilibrio es inestable)"))
            }
            omegas[j] = sqrt(max(l, 0.0))
            if (omegas[j] <= 1e-6 * sqrt(max(escala, 0.0))) avisos.add(Aviso(CodigoAviso.GENERAL, "el modo ${j + 1} es de sólido rígido (ω ≈ 0): el sistema puede moverse entero sin deformarse"))
        }
        val total = (0 until n).sumOf { i -> (0 until n).sumOf { jj -> m[i, jj] } }
        val gamma = DoubleArray(n) { j -> (0 until n).sumOf { i -> e.vectores[i, j] * (0 until n).sumOf { jj -> m[i, jj] } } }
        val modos = ModosNormales(
            Valor.Vector(omegas), DoubleArray(n) { omegas[it] / (2 * PI) }, DoubleArray(n) { if (omegas[it] > 0) 2 * PI / omegas[it] else 0.0 },
            e.vectores, gamma, DoubleArray(n) { gamma[it] * gamma[it] / total }, e.ortogonalidad, e.residuos,
        )
        return Resultado.exito(modos, CriterioParada.MetodoDirecto, MetodoId.FIS_MODOS_NORMALES, residuo = g.residuo, comprobacion = g.comprobacion, avisos = avisos)
    }

    /** M⁻¹ por Cholesky (n pequeño: es lo que se usa en cada evaluación del campo). */
    private fun inversa(m: Valor.Matriz): Array<DoubleArray>? {
        val n = m.filas
        val l = Array(n) { DoubleArray(n) }
        for (j in 0 until n) {
            var d = m[j, j]
            for (p in 0 until j) d -= l[j][p] * l[j][p]
            if (!(d > n * 2.2e-16 * abs(m[j, j]))) return null
            l[j][j] = sqrt(d)
            for (i in j + 1 until n) {
                var s = m[i, j]
                for (p in 0 until j) s -= l[i][p] * l[j][p]
                l[i][j] = s / l[j][j]
            }
        }
        val inv = Array(n) { DoubleArray(n) }
        for (col in 0 until n) {
            val y = DoubleArray(n)
            for (i in 0 until n) { var s = if (i == col) 1.0 else 0.0; for (p in 0 until i) s -= l[i][p] * y[p]; y[i] = s / l[i][i] }
            for (i in n - 1 downTo 0) { var s = y[i]; for (p in i + 1 until n) s -= l[p][i] * y[p]; y[i] = s / l[i][i] }
            for (i in 0 until n) inv[i][col] = y[i]
        }
        return inv
    }

    /**
     * La respuesta en [0, t1] desde q(0) = [q0], q′(0) = [v0] con la fuerza [fuerza](t, F) (o sin fuerza). Sin [c] (o C = 0): Verlet con paso [h];
     * con C: RK45 (rtol 1e-10, 1001 puntos).
     */
    fun respuesta(
        m: Valor.Matriz, k: Valor.Matriz, c: Valor.Matriz?, fuerza: ((Double, DoubleArray) -> Unit)?, q0: DoubleArray, v0: DoubleArray, t1: Double, h: Double,
        ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados),
    ): Resultado<RespuestaOsciladores> {
        validar(m, k, c)?.let { return Resultado.fallo(it) }
        val n = m.filas
        if (q0.size != n || v0.size != n) return Resultado.fallo(ErrorNumerico.ParametroInvalido("condiciones iniciales", "hacen falta $n desplazamientos y $n velocidades"))
        if (!(t1 > 0 && t1.isFinite())) return Resultado.fallo(ErrorNumerico.ParametroInvalido("t₁", "debe ser positivo"))
        val minv = inversa(m) ?: return Resultado.fallo(ErrorNumerico.NoSPD("M no es definida positiva"))
        val amortiguado = c != null && c.aArray().any { it != 0.0 }
        val f = DoubleArray(n)
        val aux = DoubleArray(n)
        val sistema = SistemaEdo((1..n).flatMap { listOf("q$it", "q$it′") }, autonomo = fuerza == null, mecanico = !amortiguado) { t, y, dy ->
            if (fuerza != null) fuerza(t, f) else f.fill(0.0)
            for (i in 0 until n) {
                var s = f[i]
                for (j in 0 until n) { s -= k[i, j] * y[2 * j]; if (amortiguado) s -= c[i, j] * y[2 * j + 1] }
                aux[i] = s
            }
            for (i in 0 until n) {
                var s = 0.0
                for (j in 0 until n) s += minv[i][j] * aux[j]
                dy[2 * i] = y[2 * i + 1]
                dy[2 * i + 1] = s
            }
        }
        val y0 = DoubleArray(2 * n) { if (it % 2 == 0) q0[it / 2] else v0[it / 2] }
        val metodo = if (amortiguado) MetodoId.EDO_RK45 else MetodoId.EDO_VERLET
        val opciones = if (amortiguado) OpcionesEdo(rtol = 1e-10, puntosSalida = 1001) else OpcionesEdo(paso = h)
        val r = when (val s = Integrador.resolver(metodo, sistema, 0.0, t1, y0, opciones, ctx)) {
            is Resultado.Exito -> s
            is Resultado.Fallo -> return Resultado.fallo(s.error, s.mejorParcial, s.iteraciones, s.evaluaciones, s.avisos)
        }
        val sol = r.valor
        val ts = sol.t
        val ys = sol.y
        val q = ys.map { y -> DoubleArray(n) { y[2 * it] } }
        val v = ys.map { y -> DoubleArray(n) { y[2 * it + 1] } }
        fun forma(a: Valor.Matriz, x: DoubleArray) = (0 until n).sumOf { i -> x[i] * (0 until n).sumOf { j -> a[i, j] * x[j] } }
        val energia = DoubleArray(ts.size) { 0.5 * forma(m, v[it]) + 0.5 * forma(k, q[it]) }
        // sin amortiguamiento: la energía de cada modo (η = Φᵀ·M·q)
        val modal = if (!amortiguado) (modos(m, k, ctx) as? Resultado.Exito)?.valor?.let { md ->
            ts.indices.map { kk ->
                DoubleArray(n) { j ->
                    var eta = 0.0
                    var deta = 0.0
                    for (i in 0 until n) for (l in 0 until n) { eta += md.modos[i, j] * m[i, l] * q[kk][l]; deta += md.modos[i, j] * m[i, l] * v[kk][l] }
                    0.5 * (deta * deta + md.omegas[j] * md.omegas[j] * eta * eta)
                }
            }
        } else null
        return Resultado.exito(
            RespuestaOsciladores(ts, q, v, energia, modal, metodo), r.criterioParada, MetodoId.FIS_RESPUESTA_OSCILADORES,
            errorEstimado = r.errorEstimado, iteraciones = r.iteraciones, evaluaciones = r.evaluaciones, avisos = r.avisos, comprobacion = r.comprobacion,
        )
    }

    /** La curva de resonancia en [puntos] frecuencias equiespaciadas de [desde, hasta] para F = [f0]·cos(ωt). */
    fun frecuencia(
        m: Valor.Matriz, k: Valor.Matriz, c: Valor.Matriz?, f0: DoubleArray, desde: Double, hasta: Double, puntos: Int,
        ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados),
    ): Resultado<RespuestaFrecuencia> {
        validar(m, k, c)?.let { return Resultado.fallo(it) }
        val n = m.filas
        if (f0.size != n) return Resultado.fallo(ErrorNumerico.ParametroInvalido("F₀", "hacen falta $n amplitudes de fuerza"))
        if (!(desde >= 0 && hasta > desde && hasta.isFinite())) return Resultado.fallo(ErrorNumerico.ParametroInvalido("ω", "hace falta 0 ≤ ω desde < ω hasta"))
        if (puntos !in 2..100_000) return Resultado.fallo(ErrorNumerico.ParametroInvalido("puntos", "entre 2 y 100000"))
        ctx.reservarCeldas(puntos.toLong() * (n + 1) + 8L * n * n)
        val omega = DoubleArray(puntos) { desde + (hasta - desde) * it / (puntos - 1) }
        val amp = ArrayList<DoubleArray>(puntos)
        val avisos = ArrayList<Aviso>()
        var singulares = 0
        for (w in omega) {
            if (amp.size % 256 == 0) ctx.punto()
            // [[A, −B], [B, A]]·[Qr; Qi] = [F₀; 0], A = K − ω²M, B = ωC
            val dim = 2 * n
            val a = Array(dim) { DoubleArray(dim + 1) }
            for (i in 0 until n) for (j in 0 until n) {
                val av = k[i, j] - w * w * m[i, j]
                val bv = if (c != null) w * c[i, j] else 0.0
                a[i][j] = av; a[i][j + n] = -bv
                a[i + n][j] = bv; a[i + n][j + n] = av
            }
            for (i in 0 until n) a[i][dim] = f0[i]
            val x = resolver(a)
            if (x == null) { singulares++; amp.add(DoubleArray(n) { 0.0 }); continue }
            amp.add(DoubleArray(n) { hypot(x[it], x[it + n]) })
        }
        if (singulares > 0) avisos.add(Aviso(CodigoAviso.GENERAL, "en $singulares frecuencias el sistema es singular (resonancia exacta sin amortiguamiento): la amplitud es infinita y se ha dejado en 0"))
        // picos: máximos locales estrictos de la amplitud mayor
        val mayor = DoubleArray(puntos) { amp[it].maxOrNull() ?: 0.0 }
        val picos = ArrayList<Double>()
        for (i in 1 until puntos - 1) if (mayor[i] > mayor[i - 1] && mayor[i] >= mayor[i + 1]) picos.add(omega[i])
        return Resultado.exito(RespuestaFrecuencia(omega, amp, picos.toDoubleArray()), CriterioParada.MetodoDirecto, MetodoId.FIS_RESPUESTA_FRECUENCIA, avisos = avisos)
    }

    /** Eliminación gaussiana con pivoteo parcial de la matriz ampliada; `null` si es singular. */
    private fun resolver(a: Array<DoubleArray>): DoubleArray? {
        val n = a.size
        var escala = 0.0
        for (f in a) for (j in 0 until n) escala = max(escala, abs(f[j]))
        for (col in 0 until n) {
            var p = col
            for (i in col + 1 until n) if (abs(a[i][col]) > abs(a[p][col])) p = i
            if (abs(a[p][col]) <= 1e-14 * escala) return null
            val t = a[p]; a[p] = a[col]; a[col] = t
            for (i in col + 1 until n) {
                val f = a[i][col] / a[col][col]
                if (f != 0.0) for (j in col..n) a[i][j] -= f * a[col][j]
            }
        }
        val x = DoubleArray(n)
        for (i in n - 1 downTo 0) {
            var s = a[i][n]
            for (j in i + 1 until n) s -= a[i][j] * x[j]
            x[i] = s / a[i][i]
        }
        return x
    }
}
