package es.rafael.calcnumerica.core.symbolic

import es.rafael.calcnumerica.core.linalg.Racional
import java.math.BigInteger

/**
 * Un polinomio en una variable con coeficientes racionales EXACTOS (fase 22B), del término independiente al de mayor grado, sin ceros al final.
 * División con resto, MCD de Euclides (mónico) y derivada (Knuth, *The Art of Computer Programming* 2, §4.6.1; von zur Gathen y Gerhard, *Modern
 * Computer Algebra*, 3.ª ed., cap. 3). Con coeficientes racionales el algoritmo de Euclides no necesita pseudo-restos.
 */
class Polinomio(c: List<Racional>) {
    val coef: List<Racional> = c.dropLastWhile { it.esCero }
    override fun equals(other: Any?) = other is Polinomio && coef == other.coef
    override fun hashCode() = coef.hashCode()
    val grado: Int get() = coef.size - 1
    val esCero: Boolean get() = coef.isEmpty()
    val principal: Racional get() = coef.lastOrNull() ?: Racional.CERO

    operator fun get(i: Int): Racional = coef.getOrElse(i) { Racional.CERO }

    operator fun plus(o: Polinomio) = Polinomio(List(maxOf(coef.size, o.coef.size)) { this[it] + o[it] })
    operator fun minus(o: Polinomio) = Polinomio(List(maxOf(coef.size, o.coef.size)) { this[it] - o[it] })
    operator fun times(o: Polinomio): Polinomio {
        if (esCero || o.esCero) return CERO
        val r = Array(coef.size + o.coef.size - 1) { Racional.CERO }
        for (i in coef.indices) for (j in o.coef.indices) r[i + j] = r[i + j] + coef[i] * o.coef[j]
        return Polinomio(r.toList())
    }
    fun por(k: Racional) = Polinomio(coef.map { it * k })

    /** (cociente, resto) con grado(resto) < grado(divisor). */
    fun dividir(d: Polinomio): Pair<Polinomio, Polinomio> {
        require(!d.esCero) { "división por el polinomio 0" }
        val q = Array(maxOf(coef.size - d.coef.size + 1, 0)) { Racional.CERO }
        val r = coef.toMutableList()
        for (k in q.indices.reversed()) {
            val f = r[k + d.grado] / d.principal
            q[k] = f
            if (!f.esCero) for (j in d.coef.indices) r[k + j] = r[k + j] - f * d.coef[j]
        }
        return Polinomio(q.toList()) to Polinomio(r)
    }

    fun monico(): Polinomio = if (esCero || principal == Racional.UNO) this else por(Racional.UNO / principal)
    fun derivada(): Polinomio = Polinomio(List(maxOf(coef.size - 1, 0)) { coef[it + 1] * Racional.de((it + 1).toLong()) })
    fun evaluar(x: Racional): Racional = coef.foldRight(Racional.CERO) { a, acc -> acc * x + a }

    /** Como expresión simbólica en [variable]. */
    fun aExpr(variable: Expr): Expr = Expr.suma(coef.mapIndexed { i, a -> Expr.prod(Expr.Num(a), Expr.pot(variable, Expr.num(i.toLong()))) })

    override fun toString() = "Polinomio(${coef.joinToString()})"

    companion object {
        val CERO = Polinomio(emptyList())
        val UNO = Polinomio(listOf(Racional.UNO))
        val X = Polinomio(listOf(Racional.CERO, Racional.UNO))

        /** El MCD mónico (0 si los dos son 0). */
        fun mcd(a0: Polinomio, b0: Polinomio): Polinomio {
            var a = a0
            var b = b0
            while (!b.esCero) {
                val r = a.dividir(b).second
                a = b
                b = r.monico()
            }
            return a.monico()
        }

        /** El polinomio de [e] en la variable [v] (con coeficientes racionales), o `null` si no lo es. */
        fun de(e: Expr, v: String): Polinomio? = when (e) {
            is Expr.Num -> Polinomio(listOf(e.v))
            is Expr.Sym -> if (e.nombre == v) X else null
            is Expr.Suma -> e.terminos.fold<Expr, Polinomio?>(CERO) { acc, t -> acc?.let { a -> de(t, v)?.let { a + it } } }
            is Expr.Prod -> e.factores.fold<Expr, Polinomio?>(UNO) { acc, t -> acc?.let { a -> de(t, v)?.let { a * it } } }
            is Expr.Pot -> {
                val n = (e.exp as? Expr.Num)?.v
                if (n != null && n.esEntero && n.signo >= 0 && n.p < BigInteger.valueOf(500)) de(e.base, v)?.let { b -> var r = UNO; repeat(n.p.toInt()) { r *= b }; r } else null
            }
            else -> null
        }
    }
}

/** Una factorización: [contenido]·Π factorᵢ^multiplicidadᵢ con factores mónicos (de grado ≥ 1). */
class FactorizacionPoli(val contenido: Racional, val factores: List<Pair<Polinomio, Int>>)

/**
 * Factorización sobre ℚ (fase 22B): primero la descomposición libre de cuadrados de Yun (1976), después las raíces racionales de cada factor por el
 * teorema de la raíz racional (p/q con p | a₀ y q | aₙ de los coeficientes enteros; se prueban con aritmética exacta). Lo que queda (sin raíces
 * racionales) se deja como factor; NO se intenta la factorización completa sobre ℚ (Berlekamp–Zassenhaus), así que un producto de dos cuadráticos
 * irreducibles sale como un solo factor de grado 4 (lo dice el KDoc de la decisión 3 de la fase 22).
 */
object Factorizar {
    /** Los divisores solo se enumeran hasta aquí (con tamaño mayor, los coeficientes no se factorizan y no se buscan raíces racionales). */
    private val MAX_ENUMERAR = BigInteger.valueOf(1_000_000_000_000L)

    fun factorizar(p: Polinomio): FactorizacionPoli {
        if (p.grado < 1) return FactorizacionPoli(p.principal, emptyList())
        val contenido = p.principal
        val factores = ArrayList<Pair<Polinomio, Int>>()
        for ((f, m) in libreDeCuadrados(p.monico())) for (g in raicesRacionales(f)) factores.add(g to m)
        return FactorizacionPoli(contenido, factores.sortedWith(compareBy<Pair<Polinomio, Int>>({ it.first.grado }, { -it.second }).thenComparator { a, b -> comparar(a.first, b.first) }))
    }

    private fun comparar(a: Polinomio, b: Polinomio): Int {
        for (i in a.coef.indices.reversed()) { val c = a[i].compareTo(b[i]); if (c != 0) return c }
        return 0
    }

    /** Yun: f mónico → [(a₁, 1), (a₂, 2), …] con f = Π aᵢⁱ y cada aᵢ libre de cuadrados y primo con los demás. */
    fun libreDeCuadrados(f: Polinomio): List<Pair<Polinomio, Int>> {
        val r = ArrayList<Pair<Polinomio, Int>>()
        val df = f.derivada()
        val a0 = Polinomio.mcd(f, df)
        var b = f.dividir(a0).first
        var c = df.dividir(a0).first
        var d = c - b.derivada()
        var i = 1
        while (b.grado >= 1) {
            val a = Polinomio.mcd(b, d)
            b = b.dividir(a).first
            c = d.dividir(a).first
            d = c - b.derivada()
            if (a.grado >= 1) r.add(a.monico() to i)
            i++
            if (i > 10_000) break
        }
        return r
    }

    /** Un factor libre de cuadrados partido en (x − r) por cada raíz racional r, y lo que queda. */
    private fun raicesRacionales(f0: Polinomio): List<Polinomio> {
        var f = f0
        val lineales = ArrayList<Polinomio>()
        if (f[0].esCero) { lineales.add(Polinomio.X); f = f.dividir(Polinomio.X).first }
        if (f.grado >= 1) {
            // coeficientes enteros: × mcm de los denominadores
            var mcm = BigInteger.ONE
            for (a in f.coef) mcm = mcm.divide(mcm.gcd(a.q)).multiply(a.q)
            val enteros = f.coef.map { (it.p * (mcm / it.q)) }
            val a0 = enteros.first().abs()
            val an = enteros.last().abs()
            if (a0 <= MAX_ENUMERAR && an <= MAX_ENUMERAR && a0.signum() != 0) {
                for (p in divisores(a0)) for (q in divisores(an)) for (s in listOf(1L, -1L)) {
                    if (f.grado < 1) break
                    val r = Racional(p * BigInteger.valueOf(s), q)
                    if (f.evaluar(r).esCero) {
                        val lin = Polinomio(listOf(-r, Racional.UNO))
                        lineales.add(lin)
                        f = f.dividir(lin).first
                    }
                }
            }
        }
        return lineales + if (f.grado >= 1) listOf(f.monico()) else emptyList()
    }

    private fun divisores(n: BigInteger): List<BigInteger> {
        val r = java.util.TreeSet<BigInteger>()
        var d = BigInteger.ONE
        val lim = BigInteger.valueOf(1_000_001L)
        while (d * d <= n && d < lim) {
            if (n.mod(d).signum() == 0) { r.add(d); r.add(n / d) }
            d += BigInteger.ONE
        }
        if (d >= lim && d * d <= n) return listOf(BigInteger.ONE, n) // demasiado grande: solo los triviales
        return r.toList()
    }
}
