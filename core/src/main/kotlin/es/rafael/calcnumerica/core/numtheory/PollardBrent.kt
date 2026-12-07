package es.rafael.calcnumerica.core.numtheory

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.common.ContextoCalculo
import java.math.BigInteger

/** Un factor primo p con su exponente; [probable] si p ≥ 2⁶⁴ y solo es primo probable (Miller–Rabin). */
data class FactorPrimo(val primo: BigInteger, val exponente: Int, val probable: Boolean = false)

/** Cómo se halló cada factor, para la factorización paso a paso. */
enum class MetodoFactor { DIVISION, RHO, PRIMO, PROBABLE_PRIMO, SIN_FACTORIZAR }

/** Un paso: [numero] se partió en [factor] × [cofactor] con [metodo] (con PRIMO, el número es primo y no se parte). */
data class PasoFactor(val numero: BigInteger, val factor: BigInteger, val cofactor: BigInteger, val metodo: MetodoFactor, val iteraciones: Long = 0)

/**
 * La factorización de un entero n ≠ 0: [signo] (−1 o 1), los factores primos en orden creciente y, si la rho no pudo partir un compuesto
 * dentro de su límite, ese [sinFactorizar] (compuesto, pero sin factores hallados). [pasos] cuenta cómo se llegó.
 */
data class Factorizacion(val signo: Int, val factores: List<FactorPrimo>, val sinFactorizar: List<BigInteger>, val pasos: List<PasoFactor>) {
    val completa: Boolean get() = sinFactorizar.isEmpty()
}

/**
 * Factorización en primos (fase 21C): división por tentativa hasta [LIMITE_DIVISION] = 10⁴ y, para lo que queda, la **rho de Pollard en la
 * variante de Brent** (J. M. Pollard, 1975; R. P. Brent, «An improved Monte Carlo factorization algorithm», *BIT* 20, 1980): sucesión
 * x ← x² + c, detección de ciclos por potencias de 2 y productos de |x − y| acumulados en bloques de 128 para hacer un solo mcd por bloque.
 * Cada cofactor se clasifica con Miller–Rabin ([MillerRabin]) antes de partirlo.
 *
 * Con 64 bits, todo cabe en un `Long` y los productos van por Montgomery; un primo de 32 bits cuesta unos 2¹⁶ pasos, así que cualquier
 * n < 2⁶³ se factoriza en milisegundos. Con enteros mayores (el módulo) se usa `BigInteger` y un límite de iteraciones por factor: lo que no
 * se parte dentro de él queda como «compuesto sin factorizar», nunca como primo.
 */
object PollardBrent {
    const val LIMITE_DIVISION = 10_000L

    /** Iteraciones de la rho por cada intento con `BigInteger` (unos 2·10⁶: un factor de hasta ~40 bits). */
    const val ITERACIONES_GRANDES = 2_000_000L

    /** Iteraciones mínimas por intento con enteros enormes (encuentra factores de hasta unos 8 dígitos). */
    const val MIN_ITERACIONES_GRANDES = 20_000L

    private const val BLOQUE = 128

    /** Los factores primos de n ≥ 1 con su exponente, en orden creciente (vacío para 1). */
    fun factorizar(n: Long): List<Pair<Long, Int>> {
        require(n >= 1) { "factorizar necesita n ≥ 1" }
        val factores = java.util.TreeMap<Long, Int>()
        var m = n
        if (m and 1L == 0L) {
            val k = java.lang.Long.numberOfTrailingZeros(m)
            factores[2L] = k
            m = m shr k
        }
        var p = 3L
        while (p <= LIMITE_DIVISION && p * p <= m) {
            if (m % p == 0L) {
                var k = 0
                while (m % p == 0L) { m /= p; k++ }
                factores[p] = k
            }
            p += 2
        }
        if (m > 1) partir(m, factores)
        return factores.map { it.key to it.value }
    }

    private fun partir(n: Long, factores: MutableMap<Long, Int>) {
        if (n == 1L) return
        if (MillerRabin.esPrimo(n)) {
            factores[n] = (factores[n] ?: 0) + 1
            return
        }
        // n compuesto, impar y sin factores < 10⁴: n ≥ 10⁸
        val r = raizEntera(n)
        if (r * r == n) {
            partir(r, factores); partir(r, factores)
            return
        }
        var c = 1L
        while (true) {
            val d = rho(n, c, Long.MAX_VALUE)
            if (d != null && d != n) {
                partir(d, factores); partir(n / d, factores)
                return
            }
            c++
        }
    }

    /** ⌊√n⌋ exacta para 0 ≤ n ≤ 2⁶³ − 1. */
    internal fun raizEntera(n: Long): Long {
        var r = Math.sqrt(n.toDouble()).toLong()
        while (r > 0 && r > n / r) r--
        while ((r + 1) <= n / (r + 1)) r++
        return r
    }

    /** Un divisor no trivial de n (impar, compuesto, no cuadrado), o `null` si la sucesión con este c se cierra sin dar ninguno. */
    private fun rho(n: Long, c: Long, maxIteraciones: Long): Long? {
        val mg = Modular.Montgomery(n)
        val cm = mg.entrar(c % n)
        var y = mg.entrar(2L)
        var x = y
        var ys = y
        var g = 1L
        var q = mg.uno
        var r = 1L
        var iter = 0L
        while (g == 1L) {
            x = y
            for (i in 0 until r) y = mg.sumar(mg.mul(y, y), cm)
            var k = 0L
            while (k < r && g == 1L) {
                ys = y
                val lim = minOf(BLOQUE.toLong(), r - k)
                for (i in 0 until lim) {
                    y = mg.sumar(mg.mul(y, y), cm)
                    q = mg.mul(q, if (x >= y) x - y else y - x)
                }
                g = Euclides.mcd(mg.salir(q), n)
                k += lim
                iter += lim
            }
            if (iter > maxIteraciones) return null
            r *= 2
        }
        if (g == n) {
            // el bloque juntó todos los factores: se repite paso a paso desde ys
            do {
                ys = mg.sumar(mg.mul(ys, ys), cm)
                g = Euclides.mcd(mg.salir(if (x >= ys) x - ys else ys - x), n)
            } while (g == 1L)
        }
        return if (g == n || g == 1L) null else g
    }

    /** Los divisores positivos de n ≠ 0, en orden creciente. */
    fun divisores(n: Long): List<Long> {
        require(n != 0L && n != Long.MIN_VALUE) { "divisores de un entero no nulo" }
        var ds = listOf(1L)
        for ((p, e) in factorizar(kotlin.math.abs(n))) {
            val nuevos = ArrayList<Long>(ds.size * (e + 1))
            for (d in ds) {
                var pk = 1L
                for (k in 0..e) {
                    nuevos.add(d * pk)
                    if (k < e) pk *= p
                }
            }
            ds = nuevos
        }
        return ds.sorted()
    }

    /** φ(n) de Euler para n ≥ 1: n·Π(1 − 1/p). */
    fun totient(n: Long): Long {
        require(n >= 1) { "φ(n) necesita n ≥ 1" }
        var r = n
        for ((p, _) in factorizar(n)) r = r / p * (p - 1)
        return r
    }

    // ---------- enteros de cualquier tamaño (el módulo «Números enteros») ----------

    private val LIMITE_LONG: BigInteger = BigInteger.valueOf(Long.MAX_VALUE)

    /** La factorización de n ≠ 0 de cualquier tamaño, paso a paso; [ctx] permite cancelarla. */
    fun factorizar(n: BigInteger, ctx: ContextoCalculo, iteracionesPorFactor: Long = ITERACIONES_GRANDES): Factorizacion {
        require(n.signum() != 0) { "factorizar un entero no nulo" }
        val pasos = ArrayList<PasoFactor>()
        val factores = java.util.TreeMap<BigInteger, Int>()
        val probables = HashSet<BigInteger>()
        val sinFactorizar = ArrayList<BigInteger>()
        var m = n.abs()
        var p = 2L
        while (p <= LIMITE_DIVISION && BigInteger.valueOf(p * p) <= m) {
            val bp = BigInteger.valueOf(p)
            while (m.mod(bp).signum() == 0) {
                val q = m.divide(bp)
                pasos.add(PasoFactor(m, bp, q, MetodoFactor.DIVISION))
                factores[bp] = (factores[bp] ?: 0) + 1
                m = q
            }
            p = if (p == 2L) 3L else p + 2
            if (p % 1000L == 1L) ctx.punto()
        }
        val pendientes = ArrayDeque<BigInteger>()
        if (m > BigInteger.ONE) pendientes.add(m)
        while (pendientes.isNotEmpty()) {
            ctx.punto()
            val x = pendientes.removeFirst()
            when (MillerRabin.primalidad(x)) {
                Primalidad.PRIMO -> {
                    pasos.add(PasoFactor(x, x, BigInteger.ONE, MetodoFactor.PRIMO))
                    factores[x] = (factores[x] ?: 0) + 1
                }
                Primalidad.PROBABLE_PRIMO -> {
                    pasos.add(PasoFactor(x, x, BigInteger.ONE, MetodoFactor.PROBABLE_PRIMO))
                    factores[x] = (factores[x] ?: 0) + 1
                    probables.add(x)
                }
                Primalidad.COMPUESTO -> {
                    val (d, iter) = divisorGrande(x, ctx, iteracionesPorFactor)
                    if (d == null) {
                        pasos.add(PasoFactor(x, x, BigInteger.ONE, MetodoFactor.SIN_FACTORIZAR, iter))
                        sinFactorizar.add(x)
                    } else {
                        val q = x.divide(d)
                        pasos.add(PasoFactor(x, d.min(q), d.max(q), MetodoFactor.RHO, iter))
                        pendientes.add(d.min(q)); pendientes.add(d.max(q))
                    }
                }
            }
        }
        return Factorizacion(
            n.signum(),
            factores.map { (q, e) -> FactorPrimo(q, e, q in probables) },
            sinFactorizar.sorted(),
            pasos,
        )
    }

    /** Un divisor no trivial de un compuesto x (y las iteraciones gastadas), o `null` si no se halla dentro del límite. */
    private fun divisorGrande(x: BigInteger, ctx: ContextoCalculo, limite: Long): Pair<BigInteger?, Long> {
        val r = x.sqrt8()
        if (r * r == x) return r to 0L
        if (x <= LIMITE_LONG) {
            val n = x.toLong()
            var c = 1L
            var total = 0L
            while (c < 64) {
                ctx.punto()
                val d = rho(n, c, limite)
                if (d != null) return BigInteger.valueOf(d) to total
                total += limite
                c++
            }
            return null to total
        }
        // cada iteración cuesta ∝ bits²: por encima de 128 bits el presupuesto baja en esa proporción (un compuesto de 1000 bits sin
        // factores pequeños termina en segundos como «sin factorizar», en vez de agotar el límite de tiempo)
        val bits = x.bitLength().toLong()
        val porIntento = if (bits <= 128) limite else maxOf(MIN_ITERACIONES_GRANDES, limite * 128 * 128 / (bits * bits))
        var total = 0L
        for (c in 1L..3L) {
            val (d, iter) = rhoGrande(x, BigInteger.valueOf(c), porIntento, ctx)
            total += iter
            if (d != null) return d to total
        }
        return null to total
    }

    private fun rhoGrande(n: BigInteger, c: BigInteger, limite: Long, ctx: ContextoCalculo): Pair<BigInteger?, Long> {
        var y = BigInteger.valueOf(2)
        var x: BigInteger
        var ys = y
        var g = BigInteger.ONE
        var q = BigInteger.ONE
        var r = 1L
        var iter = 0L
        fun f(v: BigInteger) = v.multiply(v).add(c).mod(n)
        while (g == BigInteger.ONE) {
            x = y
            for (i in 0 until r) y = f(y)
            var k = 0L
            while (k < r && g == BigInteger.ONE) {
                ys = y
                val lim = minOf(BLOQUE.toLong(), r - k)
                for (i in 0 until lim) {
                    y = f(y)
                    q = q.multiply(x.subtract(y).abs()).mod(n)
                }
                g = q.gcd(n)
                k += lim
                iter += lim
                ctx.punto()
            }
            if (g == BigInteger.ONE && iter > limite) return null to iter
            if (g == n) {
                do {
                    ys = f(ys)
                    g = x.subtract(ys).abs().gcd(n)
                } while (g == BigInteger.ONE)
                return (if (g == n) null else g) to iter
            }
            r *= 2
        }
        return (if (g == n) null else g) to iter
    }

    /** ⌊√x⌋ de un BigInteger (Newton entero; `BigInteger.sqrt` es de Java 9). */
    private fun BigInteger.sqrt8(): BigInteger {
        if (signum() == 0) return BigInteger.ZERO
        var r = BigInteger.ONE.shiftLeft((bitLength() + 1) / 2)
        while (true) {
            val s = r.add(divide(r)).shiftRight(1)
            if (s >= r) return r
            r = s
        }
    }
}
