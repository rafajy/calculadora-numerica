package es.rafael.calcnumerica.core.numtheory

import es.rafael.calcnumerica.core.SoloJvm
import java.lang.Math
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.Limites
import java.math.BigInteger
import java.util.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Fase 21C: teoría de números con enteros de 64 bits y de cualquier tamaño. El oráculo independiente es `java.math.BigInteger`
 * (`modPow`, `modInverse`, `gcd`, `isProbablePrime`) y una criba de Eratóstenes; las referencias, las del plan (600851475143, 2⁶¹ − 1…).
 */
class TeoriaNumerosTest {
    private val ctx = ContextoLimitado(Limites.Predeterminados)
    private fun big(x: Long) = BigInteger.valueOf(x)
    private fun big(s: String) = BigInteger(s)

    // ---------- aritmética modular de 64 bits ----------

    @Test
    fun `la mitad alta del producto de 128 bits coincide con BigInteger`() {
        val rnd = Random(21)
        val dos64 = BigInteger.ONE.shiftLeft(64)
        fun sinSigno(x: Long) = big(x).let { if (it.signum() < 0) it + dos64 else it }
        val casos = mutableListOf(0L to 0L, -1L to -1L, Long.MAX_VALUE to Long.MAX_VALUE, Long.MIN_VALUE to 2L, -1L to 1L, 0xFFFFFFFFL to 0xFFFFFFFFL)
        repeat(20_000) { casos.add(rnd.nextLong() to rnd.nextLong()) }
        for ((a, b) in casos) assertEquals(sinSigno(a).multiply(sinSigno(b)).shiftRight(64).toLong(), Modular.mitadAlta(a, b), "$a·$b")
    }

    @Test
    fun `producto y potencia modulares sin desbordar, con modulos pares, impares y cerca de 2 a la 63`() {
        val rnd = Random(2163)
        val modulos = mutableListOf(1L, 2L, 3L, 10L, 1_000_000_007L, 4_294_967_296L, (1L shl 61) - 1, Long.MAX_VALUE, Long.MAX_VALUE - 1, 9_223_372_036_854_775_783L)
        repeat(300) { modulos.add((rnd.nextLong() ushr 1).coerceAtLeast(1)) }
        repeat(100) { modulos.add((rnd.nextLong() ushr 33).coerceAtLeast(1)) }
        for (m in modulos) {
            val bm = big(m)
            repeat(40) {
                val a = rnd.nextLong() ushr 1
                val b = rnd.nextLong() ushr 1
                assertEquals(big(a).multiply(big(b)).mod(bm).toLong(), Modular.multiplicar(a, b, m), "$a·$b mod $m")
                val e = rnd.nextLong() ushr (1 + rnd.nextInt(62))
                assertEquals(big(a).modPow(big(e), bm).toLong(), Modular.potencia(a, e, m), "$a^$e mod $m")
            }
            // negativos: el resultado está en [0, m)
            assertEquals(big(-7).multiply(big(5)).mod(bm).toLong(), Modular.multiplicar(-7, 5, m))
        }
        assertEquals(24L, Modular.potencia(2, 10, 1000))
        assertEquals(1L, Modular.potencia(0, 0, 7))
        assertEquals(0L, Modular.potencia(5, 3, 1))
    }

    @Test
    fun `inverso modular - modinv(3, 11) = 4, y no existe si no son coprimos`() {
        assertEquals(4L, Modular.inverso(3, 11))
        assertNull(Modular.inverso(2, 4))
        assertNull(Modular.inverso(0, 7))
        assertEquals(0L, Modular.inverso(5, 1))
        assertEquals(big(-3).modInverse(big(11)).toLong(), Modular.inverso(-3, 11))
        val rnd = Random(3)
        repeat(5000) {
            val m = (rnd.nextLong() ushr 1).coerceAtLeast(2)
            val a = rnd.nextLong() ushr 1
            val esperado = if (big(a).gcd(big(m)) == BigInteger.ONE) big(a).modInverse(big(m)).toLong() else null
            assertEquals(esperado, Modular.inverso(a, m), "$a⁻¹ mod $m")
        }
    }

    // ---------- Euclides ----------

    @Test
    fun `mcd, mcm y Bezout, con negativos, ceros y los extremos de 64 bits`() {
        assertEquals(6L, Euclides.mcd(12, 18))
        assertEquals(6L, Euclides.mcd(-12, 18))
        assertEquals(0L, Euclides.mcd(0, 0))
        assertEquals(7L, Euclides.mcd(0, -7))
        assertEquals(36L, Euclides.mcm(12, 18))
        assertEquals(0L, Euclides.mcm(0, 5))
        assertNull(Euclides.mcm(Long.MAX_VALUE, Long.MAX_VALUE - 1), "desborda")
        assertEquals(Long.MAX_VALUE, Euclides.mcm(Long.MAX_VALUE, 7)) // 2⁶³ − 1 = 7²·…: múltiplo de 7
        val e = Euclides.extendido(240, 46)
        assertEquals(Bezout(2, -9, 47), e)
        val rnd = Random(46)
        repeat(20_000) {
            val a = (rnd.nextLong() shr rnd.nextInt(63)).let { if (it == Long.MIN_VALUE) 0L else it }
            val b = (rnd.nextLong() shr rnd.nextInt(63)).let { if (it == Long.MIN_VALUE) 0L else it }
            val (g, s, t) = Euclides.extendido(a, b)
            assertEquals(big(a).gcd(big(b)).toLong(), g)
            assertEquals(big(g), big(a) * big(s) + big(b) * big(t), "Bézout de $a y $b")
        }
    }

    @Test
    fun `las filas de Euclides de 240 y 46 y de enteros enormes`() {
        val f = Euclides.filas(big(240), big(46))
        // 240 = 5·46 + 10, 46 = 4·10 + 6, 10 = 1·6 + 4, 6 = 1·4 + 2, 4 = 2·2 + 0
        assertEquals(listOf(10L, 6L, 4L, 2L, 0L), f.map { it.resto.toLong() })
        assertEquals(listOf(5L, 4L, 1L, 1L, 2L), f.map { it.cociente.toLong() })
        val ultima = f.last()
        assertEquals(big(2), ultima.divisor)
        assertEquals(big(2), big(240) * ultima.s + big(46) * ultima.t)
        for (fila in f) assertEquals(fila.divisor, big(240) * fila.s + big(46) * fila.t)
        // enteros de 200 cifras y con signo
        val rnd = Random(200)
        repeat(20) {
            val a = BigInteger(660, rnd).let { if (rnd.nextBoolean()) it.negate() else it }
            val b = BigInteger(600, rnd).let { if (rnd.nextBoolean()) it.negate() else it }
            val filas = Euclides.filas(a, b)
            val u = filas.last()
            assertEquals(a.gcd(b), u.divisor)
            assertEquals(u.divisor, a * u.s + b * u.t)
            for (fila in filas) assertEquals(fila.dividendo, fila.cociente * fila.divisor + fila.resto)
        }
    }

    // ---------- primalidad ----------

    @Test
    fun `Miller-Rabin coincide con la criba hasta un millon`() {
        val n = 1_000_000
        val compuesto = BooleanArray(n + 1)
        compuesto[0] = true; compuesto[1] = true
        for (i in 2..1000) if (!compuesto[i]) for (j in i * i..n step i) compuesto[j] = true
        for (k in 0..n) assertEquals(!compuesto[k], MillerRabin.esPrimo(k.toLong()), "$k")
        assertFalse(MillerRabin.esPrimo(-7))
    }

    @Test
    fun `pseudoprimos fuertes conocidos no engañan a las 7 bases`() {
        // 2047 (base 2), 1373653 (bases 2 y 3), 25326001 (2, 3 y 5), 3215031751 (2, 3, 5 y 7), 2152302898747 (2 a 11),
        // 3474749660383 (2 a 13), 341550071728321 (2 a 17), 3825123056546413051 (2 a 23)
        val spsp = longArrayOf(2047, 1373653, 25326001, 3215031751, 2152302898747, 3474749660383, 341550071728321, 3825123056546413051)
        for (n in spsp) {
            assertFalse(MillerRabin.esPrimo(n), "$n es compuesto")
            assertFalse(big(n).isProbablePrime(60))
        }
        // 3215031751 = 151·751·28351, y es pseudoprimo fuerte para 2, 3, 5 y 7 (comprobado aquí con BigInteger)
        assertEquals(listOf(151L to 1, 751L to 1, 28351L to 1), PollardBrent.factorizar(3215031751))
        for (b in listOf(2L, 3L, 5L, 7L)) assertTrue(esPseudoprimoFuerte(3215031751, b), "base $b")
    }

    private fun esPseudoprimoFuerte(n: Long, b: Long): Boolean {
        val nm1 = big(n - 1)
        val s = nm1.lowestSetBit
        var x = big(b).modPow(nm1.shiftRight(s), big(n))
        if (x == BigInteger.ONE || x == nm1) return true
        repeat(s - 1) {
            x = x.multiply(x).mod(big(n))
            if (x == nm1) return true
        }
        return false
    }

    @Test
    fun `numeros de Carmichael son compuestos y cumplen el criterio de Korselt`() {
        val carmichael = longArrayOf(561, 1105, 1729, 2465, 2821, 6601, 8911, 41041, 825265, 321197185, 5394826801, 232250619601, 9746347772161)
        for (n in carmichael) {
            assertFalse(MillerRabin.esPrimo(n), "$n")
            val f = PollardBrent.factorizar(n)
            assertTrue(f.size >= 3 && f.all { it.second == 1 }, "$n libre de cuadrados con ≥ 3 primos: $f")
            for ((p, _) in f) assertEquals(0L, (n - 1) % (p - 1), "Korselt: $p − 1 divide a $n − 1")
            // y sí engañan al test de Fermat en base 2 (por eso hace falta el fuerte)
            assertEquals(BigInteger.ONE, big(2).modPow(big(n - 1), big(n)))
        }
    }

    @Test
    fun `primos conocidos - 2 a la 61 menos 1, el mayor primo de 63 bits, Mersenne y aleatorios contra BigInteger`() {
        for (p in longArrayOf(2, 3, (1L shl 31) - 1, (1L shl 61) - 1, 1_000_000_007, 999_999_999_989, 9_223_372_036_854_775_783, 4_294_967_291))
            assertTrue(MillerRabin.esPrimo(p), "$p")
        assertFalse(MillerRabin.esPrimo(Long.MAX_VALUE)) // 7²·73·127·337·92737·649657
        val rnd = Random(64)
        repeat(20_000) {
            val n = (rnd.nextLong() ushr (1 + rnd.nextInt(40))) or 1L
            assertEquals(big(n).isProbablePrime(80), MillerRabin.esPrimo(n), "$n")
        }
        assertEquals(9_223_372_036_854_775_783L, MillerRabin.siguiente(9_223_372_036_854_775_700L))
        assertNull(MillerRabin.siguiente(9_223_372_036_854_775_783L), "no hay primo mayor que quepa en 63 bits")
        assertEquals(2L, MillerRabin.siguiente(-5))
        assertEquals(11L, MillerRabin.siguiente(7))
        assertEquals(1_000_000_007L, MillerRabin.siguiente(1_000_000_000))
    }

    @Test
    fun `primalidad de enteros grandes - demostrada bajo 2 a la 64 y probable por encima`() {
        assertEquals(Primalidad.PRIMO, MillerRabin.primalidad(big("18446744073709551557"))) // el mayor primo < 2⁶⁴
        assertEquals(Primalidad.COMPUESTO, MillerRabin.primalidad(big("18446744073709551617"))) // 2⁶⁴ + 1 = 274177·67280421310721
        assertEquals(Primalidad.PROBABLE_PRIMO, MillerRabin.primalidad(BigInteger.ONE.shiftLeft(127) - BigInteger.ONE)) // M127
        assertEquals(Primalidad.COMPUESTO, MillerRabin.primalidad(BigInteger.ONE.shiftLeft(128) + BigInteger.ONE)) // F7
        assertEquals(Primalidad.COMPUESTO, MillerRabin.primalidad(big("318665857834031151167461"))) // pseudoprimo fuerte para 2…37
        val (p, v) = MillerRabin.siguiente(BigInteger.TEN.pow(30))
        assertEquals(BigInteger.TEN.pow(30).nextProbablePrime(), p)
        assertEquals(Primalidad.PROBABLE_PRIMO, v)
    }

    // ---------- factorización ----------

    @Test
    fun `factorizaciones de referencia del plan y casos duros de 64 bits`() {
        assertEquals(listOf(71L to 1, 839L to 1, 1471L to 1, 6857L to 1), PollardBrent.factorizar(600851475143))
        assertEquals(listOf(7L to 2, 73L to 1, 127L to 1, 337L to 1, 92737L to 1, 649657L to 1), PollardBrent.factorizar(Long.MAX_VALUE))
        assertEquals(listOf(2147483647L to 2), PollardBrent.factorizar(4611686014132420609)) // (2³¹ − 1)²
        assertEquals(listOf(2147483629L to 1, 2147483647L to 1), PollardBrent.factorizar(2147483629L * 2147483647L))
        assertEquals(listOf(2L to 62), PollardBrent.factorizar(1L shl 62))
        assertEquals(listOf(3L to 39), PollardBrent.factorizar(4052555153018976267)) // 3³⁹
        assertEquals(listOf(1_000_003L to 3), PollardBrent.factorizar(1_000_003L * 1_000_003L * 1_000_003L))
        assertEquals(emptyList(), PollardBrent.factorizar(1))
        assertEquals(listOf(9_223_372_036_854_775_783L to 1), PollardBrent.factorizar(9_223_372_036_854_775_783))
    }

    @Test
    fun `factorizaciones aleatorias se recomponen y sus factores son primos`() {
        val rnd = Random(600)
        repeat(3000) {
            val n = (rnd.nextLong() ushr (1 + rnd.nextInt(62))).coerceAtLeast(1)
            val f = PollardBrent.factorizar(n)
            var prod = BigInteger.ONE
            for ((p, e) in f) {
                assertTrue(big(p).isProbablePrime(80), "$p de $n")
                prod *= big(p).pow(e)
            }
            assertEquals(big(n), prod, "$n = $f")
            assertEquals(f.map { it.first }.sorted(), f.map { it.first })
        }
        // semiprimos de dos primos de 31 bits: el caso más caro para la rho
        repeat(30) {
            val p = BigInteger.probablePrime(31, rnd).toLong()
            val q = BigInteger.probablePrime(31, rnd).toLong()
            assertEquals(listOf(minOf(p, q), maxOf(p, q)).let { if (p == q) listOf(p to 2) else it.map { x -> x to 1 } }, PollardBrent.factorizar(p * q))
        }
    }

    @Test
    fun `divisores y totient - phi(36) = 12 y contra el recuento directo`() {
        assertEquals(12L, PollardBrent.totient(36))
        assertEquals(listOf(1L, 2L, 3L, 4L, 6L, 12L), PollardBrent.divisores(12))
        assertEquals(listOf(1L, 2L, 3L, 4L, 6L, 12L), PollardBrent.divisores(-12))
        assertEquals(listOf(1L), PollardBrent.divisores(1))
        assertEquals(1L, PollardBrent.totient(1))
        for (n in 1L..2000L) {
            assertEquals((1L..n).count { big(it).gcd(big(n)) == BigInteger.ONE }.toLong(), PollardBrent.totient(n), "φ($n)")
            assertEquals((1L..n).filter { n % it == 0L }, PollardBrent.divisores(n), "divisores de $n")
        }
        assertEquals((1L shl 61) - 2, PollardBrent.totient((1L shl 61) - 1))
        // 963761198400 tiene 6720 divisores
        assertEquals(6720, PollardBrent.divisores(963761198400).size)
    }

    @Test
    fun `factorizacion de enteros grandes paso a paso, con primos probables y lo que no se parte`() {
        // 2⁶⁷ − 1 = 193707721 · 761838257287 (Cole, 1903)
        val m67 = BigInteger.ONE.shiftLeft(67) - BigInteger.ONE
        val f = PollardBrent.factorizar(m67, ctx)
        assertTrue(f.completa)
        assertEquals(listOf(big(193707721), big(761838257287)), f.factores.map { it.primo })
        assertEquals(MetodoFactor.RHO, f.pasos.first().metodo)
        // 10²⁰ + negativo: −(2²⁰·5²⁰)
        val g = PollardBrent.factorizar(BigInteger.TEN.pow(20).negate(), ctx)
        assertEquals(-1, g.signo)
        assertEquals(listOf(FactorPrimo(big(2), 20), FactorPrimo(big(5), 20)), g.factores)
        assertTrue(g.pasos.all { it.metodo == MetodoFactor.DIVISION })
        // un primo probable de 127 bits por 3
        val h = PollardBrent.factorizar((BigInteger.ONE.shiftLeft(127) - BigInteger.ONE) * big(3), ctx)
        assertEquals(listOf(false, true), h.factores.map { it.probable })
        // F7 = 2¹²⁸ + 1: su menor factor tiene 17 cifras (≈ 2⁵⁶), fuera del alcance de la rho con un límite pequeño: queda sin factorizar
        val f7 = BigInteger.ONE.shiftLeft(128) + BigInteger.ONE
        val r = PollardBrent.factorizar(f7, ctx, iteracionesPorFactor = 20_000)
        assertFalse(r.completa)
        assertEquals(listOf(f7), r.sinFactorizar)
        assertTrue(r.factores.isEmpty(), "nunca se presenta como primo")
        // recomposición en 40 productos aleatorios de primos pequeños y medianos
        val rnd = Random(40)
        repeat(40) {
            var n = BigInteger.ONE
            repeat(1 + rnd.nextInt(6)) { n *= BigInteger.probablePrime(2 + rnd.nextInt(36), rnd) }
            val fac = PollardBrent.factorizar(n, ctx)
            assertTrue(fac.completa, "$n")
            assertEquals(n, fac.factores.fold(BigInteger.ONE) { acc, x -> acc * x.primo.pow(x.exponente) })
        }
    }

    @Test
    // rendimiento: en la web los enteros grandes (kotlin-multiplatform-bignum) son más lentos y este caso pasa del límite de tiempo (el
    // motor lo corta con su aviso, como debe)
    @SoloJvm
    fun `un compuesto de 1000 bits sin factores pequenos termina pronto como sin factorizar`() {
        val rnd = Random(1000)
        val n = BigInteger.probablePrime(500, rnd) * BigInteger.probablePrime(500, rnd)
        // tiempo de CPU del hilo, no de reloj: con la máquina cargada (emuladores, otra compilación) el reloj llegó a 13 s y la CPU sigue en ~2 s
        val cpu = java.lang.management.ManagementFactory.getThreadMXBean()
        val inicio = cpu.currentThreadCpuTime
        val f = PollardBrent.factorizar(n, ctx)
        val ms = (cpu.currentThreadCpuTime - inicio) / 1_000_000
        assertFalse(f.completa)
        assertEquals(listOf(n), f.sinFactorizar)
        assertTrue(ms < 10_000, "tardó $ms ms de CPU (el presupuesto de la rho baja con el tamaño)")
        // y con un factor pequeño escondido lo encuentra: 1000003 · (primo de 900 bits)
        val g = PollardBrent.factorizar(BigInteger.valueOf(1_000_003L) * BigInteger.probablePrime(900, rnd), ctx)
        assertTrue(g.completa)
        assertEquals(BigInteger.valueOf(1_000_003L), g.factores[0].primo)
        assertTrue(g.factores[1].probable)
    }

    // ---------- resto chino ----------

    @Test
    fun `resto chino - el problema de Sunzi da 23 y los modulos no coprimos`() {
        val r = RestoChino.resolver(listOf(big(2), big(3), big(2)), listOf(big(3), big(5), big(7)))
        assertEquals(ResultadoCrt.Solucion(big(23), big(105)), r)
        // no coprimos y compatibles: x ≡ 2 (mod 4), x ≡ 4 (mod 6) → x ≡ 10 (mod 12)
        assertEquals(ResultadoCrt.Solucion(big(10), big(12)), RestoChino.resolver(listOf(big(2), big(4)), listOf(big(4), big(6))))
        // incompatibles: x ≡ 1 (mod 4) y x ≡ 2 (mod 6) (1 y 2 difieren módulo 2)
        assertEquals(ResultadoCrt.SinSolucion(0, 1, big(2)), RestoChino.resolver(listOf(big(1), big(2)), listOf(big(4), big(6))))
        // la tercera choca con la primera
        assertEquals(ResultadoCrt.SinSolucion(0, 2, big(3)), RestoChino.resolver(listOf(big(1), big(0), big(2)), listOf(big(3), big(5), big(9))))
        // restos negativos y una sola congruencia
        assertEquals(ResultadoCrt.Solucion(big(4), big(7)), RestoChino.resolver(listOf(big(-3)), listOf(big(7))))
        // aleatorios: la solución cumple todas y el módulo es el mcm
        val rnd = Random(105)
        repeat(500) {
            val k = 1 + rnd.nextInt(5)
            val ms = List(k) { big(1L + rnd.nextInt(1000)) }
            val x0 = BigInteger(40, rnd)
            val res = RestoChino.resolver(ms.map { x0.mod(it) }, ms)
            val sol = assertIs<ResultadoCrt.Solucion>(res)
            assertEquals(ms.fold(BigInteger.ONE) { a, m -> a / a.gcd(m) * m }, sol.modulo)
            assertEquals(x0.mod(sol.modulo), sol.x)
        }
    }

    // ---------- fracciones continuas ----------

    @Test
    fun `fracciones continuas - raiz de 2 es 1 2 2 2 y los convergentes de pi`() {
        val raiz2 = FraccionContinua.convergentes(Fraccion.deDouble(Math.sqrt(2.0)), 15)
        assertEquals(listOf(1L) + List(14) { 2L }, raiz2.map { it.termino.toLong() })
        val pi = FraccionContinua.convergentes(Fraccion.deDouble(Math.PI), 5)
        assertEquals(listOf(3L, 7L, 15L, 1L, 292L), pi.map { it.termino.toLong() })
        assertEquals(listOf("3", "22/7", "333/106", "355/113", "103993/33102"), pi.map { Fraccion.de(it.p, it.q).toString() })
        // un racional exacto termina: 0.1 escrito como 1/10 es [0; 10]; el double 0.1 no es 1/10
        assertEquals(listOf(0L, 10L), FraccionContinua.convergentes(Fraccion.de(big(1), big(10)), 50).map { it.termino.toLong() })
        assertTrue(FraccionContinua.convergentes(Fraccion.deDouble(0.1), 50).size > 2)
        // negativos: a₀ = ⌊x⌋
        assertEquals(listOf(-4L, 4L), FraccionContinua.convergentes(Fraccion.de(big(-15), big(4)), 10).map { it.termino.toLong() }) // −3,75 = −4 + 1/4
        // el último convergente de un racional es él mismo
        val r = Fraccion.de(big(415), big(93))
        assertEquals(listOf(4L, 2L, 6L, 7L), FraccionContinua.convergentes(r, 10).map { it.termino.toLong() })
        assertEquals(r, FraccionContinua.convergentes(r, 10).last().let { Fraccion.de(it.p, it.q) })
    }

    @Test
    fun `mejor aproximacion racional - rat(pi, 1000) = 355 113 y rat(0,1 + 0,2) = 3 10`() {
        assertEquals("355/113", FraccionContinua.mejorAproximacion(Fraccion.deDouble(Math.PI), big(1000)).fraccion.toString())
        assertEquals("3/10", FraccionContinua.mejorAproximacion(Fraccion.deDouble(0.1 + 0.2), big(1_000_000)).fraccion.toString())
        assertEquals("1/2", FraccionContinua.mejorAproximacion(Fraccion.deDouble(0.5), big(10)).fraccion.toString())
        assertTrue(FraccionContinua.mejorAproximacion(Fraccion.deDouble(0.5), big(10)).exacta)
        assertEquals("-3/4", FraccionContinua.mejorAproximacion(Fraccion.deDouble(-0.75), big(100)).fraccion.toString())
        assertEquals("3", FraccionContinua.mejorAproximacion(Fraccion.deDouble(Math.PI), big(1)).fraccion.toString())
        assertEquals("0", FraccionContinua.mejorAproximacion(Fraccion.deDouble(0.0), big(5)).fraccion.toString())
        // contra la fuerza bruta: para cada q ≤ N el mejor p es round(x·q); la más cercana gana (empate: menor q)
        val rnd = Random(113)
        repeat(300) {
            val x = (rnd.nextDouble() - 0.5) * 20
            val n = 1 + rnd.nextInt(300)
            val xf = Fraccion.deDouble(x)
            var mejor: Fraccion? = null
            for (q in 1..n) for (p in listOf(Math.floor(x * q).toLong(), Math.ceil(x * q).toLong())) {
                val c = Fraccion.de(big(p), big(q.toLong()))
                if (mejor == null || distancia(c, xf) < distancia(mejor, xf)) mejor = c
            }
            assertEquals(mejor, FraccionContinua.mejorAproximacion(xf, big(n.toLong())).fraccion, "x = $x, N = $n")
        }
    }

    /** |a − b| como (numerador, denominador) para comparar con productos cruzados. */
    private fun distancia(a: Fraccion, b: Fraccion): Pair<BigInteger, BigInteger> = (a.p * b.q - b.p * a.q).abs() to a.q * b.q

    private operator fun Pair<BigInteger, BigInteger>.compareTo(o: Pair<BigInteger, BigInteger>): Int = (first * o.second).compareTo(o.first * second)

    // ---------- bases y bits ----------

    @Test
    fun `bases de 2 a 36 ida y vuelta, y errores con la posicion`() {
        assertEquals(LecturaBase.Ok(big(255)), Bases.leer("ff", 16))
        assertEquals(LecturaBase.Ok(big(255)), Bases.leer("FF", 16))
        assertEquals("11111111", Bases.escribir(big(255), 2))
        assertEquals(LecturaBase.Ok(big(-240)), Bases.leer("-1111_0000", 2))
        assertEquals(LecturaBase.Ok(big(46655)), Bases.leer("zzz", 36))
        val e = assertIs<LecturaBase.Error>(Bases.leer("10201", 2))
        assertEquals(2, e.posicion)
        assertTrue("base 2" in e.mensaje, e.mensaje)
        assertIs<LecturaBase.Error>(Bases.leer("", 10))
        assertIs<LecturaBase.Error>(Bases.leer("12,5", 10))
        val rnd = Random(36)
        repeat(500) {
            val n = BigInteger(1 + rnd.nextInt(300), rnd).let { if (rnd.nextBoolean()) it.negate() else it }
            val b = 2 + rnd.nextInt(35)
            assertEquals(LecturaBase.Ok(n), Bases.leer(Bases.escribir(n, b), b))
        }
    }

    @Test
    fun `operaciones de bits en complemento a dos`() {
        assertEquals(8L, Bases.y(12, 10))
        assertEquals(14L, Bases.o(12, 10))
        assertEquals(6L, Bases.oExclusivo(12, 10))
        assertEquals(1L shl 62, Bases.izquierda(1, 62))
        assertNull(Bases.izquierda(1, 63), "2⁶³ no cabe")
        assertNull(Bases.izquierda(3, 62))
        assertEquals(-8L, Bases.izquierda(-1, 3))
        assertEquals(-4L, Bases.derecha(-8, 1))
        assertEquals(-1L, Bases.derecha(-1, 63))
        assertEquals(0L, Bases.izquierda(0, 63))
    }

    // ---------- enteros grandes escritos como expresión (el módulo) ----------

    private fun entero(t: String) = assertIs<LecturaEntera.Ok<BigInteger>>(EnteroGrande.leer(t), t).valor

    @Test
    fun `enteros grandes como expresion - 2 a la 67 menos 1, precedencia y errores con la posicion`() {
        assertEquals(BigInteger.ONE.shiftLeft(67) - BigInteger.ONE, entero("2^67 - 1"))
        assertEquals(big(-4), entero("-2^2"))
        assertEquals(big(512), entero("2^3^2"))
        assertEquals(big(14), entero("2 + 3 * 4"))
        assertEquals(big(20), entero("(2 + 3) × 4"))
        assertEquals(big(1_000_000), entero("1 000 000"))
        assertEquals(big(1_000_000), entero("1_000_000"))
        assertEquals(big("600851475143"), entero(" 600851475143 "))
        assertEquals(BigInteger.ONE, entero("0^0"))
        assertEquals(big(-1), entero("(-1)^99"))
        assertEquals(BigInteger.TEN.pow(100) + big(267), entero("10^100 + 267"))
        val e1 = assertIs<LecturaEntera.Error>(EnteroGrande.leer("12 + x"))
        assertEquals(5, e1.posicion)
        val e2 = assertIs<LecturaEntera.Error>(EnteroGrande.leer("2^-1"))
        assertTrue("negativo" in e2.mensaje)
        assertIs<LecturaEntera.Error>(EnteroGrande.leer("(2 + 3"))
        assertIs<LecturaEntera.Error>(EnteroGrande.leer("2.5"))
        assertIs<LecturaEntera.Error>(EnteroGrande.leer(""))
        val enorme = assertIs<LecturaEntera.Error>(EnteroGrande.leer("2^100000"))
        assertTrue("demasiado grande" in enorme.mensaje)
        assertIs<LecturaEntera.Error>(EnteroGrande.leer("(2^5000)^3"))
    }

    @Test
    fun `fracciones exactas - p q, decimales y expresiones enteras`() {
        fun fr(t: String) = assertIs<LecturaEntera.Ok<Fraccion>>(EnteroGrande.leerFraccion(t), t).valor.toString()
        assertEquals("355/113", fr("355/113"))
        // la división del teclado ABC (÷) y la barra de división Unicode (∕) son la misma «/», como en la calculadora
        assertEquals("355/113", fr("355÷113"))
        assertEquals("355/113", fr("355∕113"))
        assertEquals("1/8", fr("1÷2^3"))
        assertEquals("1/10", fr("0.1"))
        assertEquals("1/10", fr("0,1"))
        assertEquals("314159/100000", fr("3.14159"))
        assertEquals("-3/4", fr("-6/8"))
        assertEquals("1/8", fr("1/2^3"))
        assertEquals("7", fr("7"))
        assertEquals("3/2", fr("1.5e0"))
        assertEquals("150", fr("1.5e2"))
        val e = assertIs<LecturaEntera.Error>(EnteroGrande.leerFraccion("1/0"))
        assertEquals(2, e.posicion)
        assertIs<LecturaEntera.Error>(EnteroGrande.leerFraccion("pi"))
    }
}
