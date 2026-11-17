package es.rafael.calcnumerica.core.numtheory

/**
 * Aritmética modular con enteros de 64 bits (fase 21C) para módulos 1 ≤ m ≤ 2⁶³ − 1, sin desbordamientos.
 *
 * El producto a·b mod m necesita los 128 bits de a·b. `Math.multiplyHigh` no existe en Java 8 ni en Android API 24 (y `Long.compareUnsigned`
 * llega en API 26), así que la mitad alta se calcula a mano con mitades de 32 bits ([mitadAlta]) y se reduce con la **multiplicación de
 * Montgomery** (P. L. Montgomery, «Modular multiplication without trial division», *Math. Comp.* 44, 1985) cuando m es impar, que es el caso
 * de Miller–Rabin y de la rho de Pollard. Para un m par se usa la duplicación y suma («multiplicación rusa»), más lenta pero exacta.
 */
object Modular {
    private const val SIGNO = Long.MIN_VALUE

    /** a < b sin signo (los dos como enteros de 0 a 2⁶⁴ − 1). */
    internal fun menorSinSigno(a: Long, b: Long): Boolean = (a xor SIGNO) < (b xor SIGNO)

    /** Los 64 bits altos del producto SIN SIGNO de a y b (lo que haría `Math.unsignedMultiplyHigh` de Java 18). */
    internal fun mitadAlta(a: Long, b: Long): Long {
        val a0 = a and 0xFFFFFFFFL
        val a1 = a ushr 32
        val b0 = b and 0xFFFFFFFFL
        val b1 = b ushr 32
        val p00 = a0 * b0
        val p01 = a0 * b1
        val p10 = a1 * b0
        val p11 = a1 * b1
        // la columna central: (p00 >>> 32) + low32(p01) + low32(p10) cabe en 34 bits
        val medio = (p00 ushr 32) + (p01 and 0xFFFFFFFFL) + (p10 and 0xFFFFFFFFL)
        return p11 + (p01 ushr 32) + (p10 ushr 32) + (medio ushr 32)
    }

    /** a mod m en [0, m), con m > 0. */
    fun reducir(a: Long, m: Long): Long {
        val r = a % m
        return if (r < 0) r + m else r
    }

    /** (a + b) mod m para 0 ≤ a, b < m ≤ 2⁶³ − 1, sin desbordar. */
    fun sumar(a: Long, b: Long, m: Long): Long = if (a >= m - b) a - (m - b) else a + b

    /** a·b mod m para cualquier a, b y 1 ≤ m ≤ 2⁶³ − 1. */
    fun multiplicar(a: Long, b: Long, m: Long): Long {
        require(m > 0) { "el módulo debe ser positivo" }
        if (m == 1L) return 0L
        var x = reducir(a, m)
        var y = reducir(b, m)
        if (x < 3_037_000_499L && y < 3_037_000_499L) return (x * y) % m // x·y < 2⁶³
        if (m and 1L == 1L) return Montgomery(m).let { it.salir(it.mul(it.entrar(x), it.entrar(y))) }
        var r = 0L
        if (x < y) { val t = x; x = y; y = t }
        while (y > 0) {
            if (y and 1L == 1L) r = sumar(r, x, m)
            x = sumar(x, x, m)
            y = y shr 1
        }
        return r
    }

    /** aᵉ mod m con e ≥ 0 (exponenciación binaria); 0⁰ = 1 y todo es 0 módulo 1. */
    fun potencia(a: Long, e: Long, m: Long): Long {
        require(m > 0 && e >= 0) { "potencia modular: módulo positivo y exponente no negativo" }
        if (m == 1L) return 0L
        if (m and 1L == 1L && m > 3_037_000_499L) {
            val mg = Montgomery(m)
            return mg.salir(mg.potencia(mg.entrar(reducir(a, m)), e))
        }
        var base = reducir(a, m)
        var exp = e
        var r = 1L
        while (exp > 0) {
            if (exp and 1L == 1L) r = multiplicar(r, base, m)
            base = multiplicar(base, base, m)
            exp = exp shr 1
        }
        return r
    }

    /** El inverso de a módulo m (m ≥ 1) en [0, m), o `null` si mcd(a, m) ≠ 1. Por el algoritmo de Euclides extendido. */
    fun inverso(a: Long, m: Long): Long? {
        require(m > 0) { "el módulo debe ser positivo" }
        if (m == 1L) return 0L
        val (g, s, _) = Euclides.extendido(reducir(a, m), m)
        return if (g != 1L) null else reducir(s, m)
    }

    /**
     * Multiplicación de Montgomery con R = 2⁶⁴ para un módulo IMPAR 3 ≤ m ≤ 2⁶³ − 1. Los números se guardan como x·R mod m; [mul] devuelve
     * a·b·R⁻¹ mod m con una reducción REDC (dos productos de 64 bits y una resta), sin ninguna división.
     */
    internal class Montgomery(val m: Long) {
        /** −m⁻¹ mod 2⁶⁴, por Newton–Hensel (cada paso duplica los bits correctos: 5 pasos desde 3 bits dan 96). */
        private val mPrima: Long
        /** R² mod m, para entrar en la forma de Montgomery. */
        private val r2: Long

        init {
            require(m and 1L == 1L && m > 1) { "Montgomery necesita un módulo impar mayor que 1" }
            var inv = m // correcto en 3 bits: m·m ≡ 1 (mod 8) para m impar
            repeat(5) { inv *= 2 - m * inv }
            mPrima = -inv
            // R mod m = 2·(2⁶³ mod m) mod m, con 2⁶³ = (2⁶³ − 1) + 1
            val dosA63 = sumar(Long.MAX_VALUE % m, 1L, m)
            val rModM = sumar(dosA63, dosA63, m)
            r2 = multiplicarLento(rModM, rModM)
        }

        /** a·b mod m por duplicación y suma (solo al construir). */
        private fun multiplicarLento(a: Long, b: Long): Long {
            var r = 0L
            var x = a
            var y = b
            while (y > 0) {
                if (y and 1L == 1L) r = sumar(r, x, m)
                x = sumar(x, x, m)
                y = y shr 1
            }
            return r
        }

        /** REDC(alto·2⁶⁴ + bajo) = (alto·2⁶⁴ + bajo)·R⁻¹ mod m, para alto < m. */
        private fun redc(alto: Long, bajo: Long): Long {
            val t = bajo * mPrima
            // bajo + bajo(t·m) ≡ 0 (mod 2⁶⁴): hay acarreo salvo que bajo sea 0
            val acarreo = if (bajo != 0L) 1L else 0L
            val u = alto + mitadAlta(t, m) + acarreo // < 2m ≤ 2⁶⁴ − 2: sin signo no desborda
            return if (!menorSinSigno(u, m)) u - m else u
        }

        fun mul(a: Long, b: Long): Long = redc(mitadAlta(a, b), a * b)

        fun entrar(x: Long): Long = mul(x, r2)

        fun salir(x: Long): Long = redc(0L, x)

        /** 1 en forma de Montgomery. */
        val uno: Long get() = entrar(1L)

        fun potencia(base: Long, e: Long): Long {
            var r = uno
            var b = base
            var exp = e
            while (exp > 0) {
                if (exp and 1L == 1L) r = mul(r, b)
                b = mul(b, b)
                exp = exp shr 1
            }
            return r
        }

        /** (a − b) mod m en forma de Montgomery (la resta conserva la forma). */
        fun restar(a: Long, b: Long): Long = if (a >= b) a - b else a - b + m

        fun sumar(a: Long, b: Long): Long = Modular.sumar(a, b, m)
    }
}
