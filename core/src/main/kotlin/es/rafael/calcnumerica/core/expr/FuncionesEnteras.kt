package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.Exacto
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.numtheory.Bases
import es.rafael.calcnumerica.core.numtheory.Euclides
import es.rafael.calcnumerica.core.numtheory.Fraccion
import es.rafael.calcnumerica.core.numtheory.FraccionContinua
import es.rafael.calcnumerica.core.numtheory.MillerRabin
import es.rafael.calcnumerica.core.numtheory.Modular
import es.rafael.calcnumerica.core.numtheory.PollardBrent
import es.rafael.calcnumerica.core.numtheory.ResultadoCrt
import es.rafael.calcnumerica.core.numtheory.RestoChino
import java.math.BigInteger
import kotlin.math.abs
import kotlin.math.floor

/**
 * Teoría de números y aritmética entera en el lenguaje (fase 21C), sobre el paquete `numtheory`.
 *
 * **Enteros exactos hasta 2⁶³ − 1.** Un argumento vale si es un entero EXACTO: con la etiqueta exacta (los literales enteros, `2^61-1`,
 * los resultados de estas funciones) o un double entero de valor absoluto ≤ 2⁵³, donde todos los enteros se representan. Un double mayor
 * sin etiqueta (`1e19`, `2.0^60`) no se acepta, porque ya no se sabe qué entero es; el error lo explica. Los resultados enteros llevan la
 * etiqueta exacta, así que `nextprime(2^61)` se muestra entero aunque pase de 2⁵³. Los enteros mayores, en el módulo «Números enteros».
 *
 * - `gcd(a, b, …)`, `lcm(a, b, …)` y `egcd(a, b)` → [g, s, t] con a·s + b·t = g;
 * - `isprime(n)` (1 o 0; Miller–Rabin determinista), `nextprime(n)`, `factor(n)` → matriz [primo, exponente] (con una fila [−1, 1] si
 *   n < 0) y `divisors(n)`;
 * - `totient(n)` (φ de Euler), `modpow(a, e, m)` (e < 0 usa el inverso), `modinv(a, m)` y `crt([r…], [m…])` → la menor solución x ≥ 0;
 * - `cf(x[, n])` (los n primeros términos de la fracción continua, 20 por omisión) y `rat(x[, N])` (la fracción más cercana con
 *   denominador ≤ N, 10⁶ por omisión, con etiqueta exacta: `rat(pi, 1000)` se ve como 355/113);
 * - `band`, `bor`, `bxor`, `shl` y `shr`: bits de enteros de 64 bits en complemento a dos.
 */
internal object FuncionesEnteras {
    /** Las que devuelven un número (se compilan para métodos y gráficos). */
    val ESCALARES: Set<String> = setOf("gcd", "lcm", "isprime", "nextprime", "totient", "modpow", "modinv", "rat", "band", "bor", "bxor", "shl", "shr")

    /** Las que devuelven un vector o una matriz (o leen vectores). */
    val VECTORIALES: Set<String> = setOf("egcd", "factor", "divisors", "crt", "cf")

    val NOMBRES: Set<String> = ESCALARES + VECTORIALES

    /** 2⁵³: hasta aquí un double representa todos los enteros. */
    const val MAX_DOUBLE_EXACTO = 9_007_199_254_740_992.0

    const val TERMINOS_CF = 20
    const val MAX_TERMINOS_CF = 1000
    const val DENOMINADOR_RAT = 1_000_000L

    /** Por encima de esta diferencia relativa entre x y rat(x) se avisa de que la fracción es una aproximación. */
    const val AVISO_RAT = 1e-12

    fun anadir(m: MutableMap<String, Funcion>) {
        m["gcd"] = Funcion("gcd", 2, Int.MAX_VALUE) { a, p, aj -> entero(a.indices.map { entero("gcd", a[it], p) }.reduce(Euclides::mcd), aj, p) }
        m["lcm"] = Funcion("lcm", 2, Int.MAX_VALUE) { a, p, aj ->
            val r = a.map { entero("lcm", it, p) }.reduce { x, y -> Euclides.mcm(x, y) ?: falla(p, "«lcm»: el mínimo común múltiplo supera 2⁶³ − 1") }
            entero(r, aj, p)
        }
        m["egcd"] = Funcion("egcd", 2, 2) { a, p, _ ->
            val (g, s, t) = Euclides.extendido(entero("egcd", a[0], p), entero("egcd", a[1], p))
            Valor.Vector(doubleArrayOf(g.toDouble(), s.toDouble(), t.toDouble()))
        }
        m["isprime"] = Funcion("isprime", 1, 1) { a, p, aj -> FuncionesLogicas.booleano(MillerRabin.esPrimo(entero("isprime", a[0], p)), aj) }
        m["nextprime"] = Funcion("nextprime", 1, 1) { a, p, aj ->
            entero(MillerRabin.siguiente(entero("nextprime", a[0], p)) ?: falla(p, "«nextprime»: el siguiente primo no cabe en 2⁶³ − 1 (el mayor primo representable es 2⁶³ − 25)"), aj, p)
        }
        m["factor"] = Funcion("factor", 1, 1) { a, p, _ ->
            val n = entero("factor", a[0], p)
            if (n == 0L) falla(p, "«factor»: 0 no tiene factorización (es múltiplo de todos los primos)")
            if (n == 1L) falla(p, "«factor»: 1 no tiene factores primos (es el producto vacío)")
            val filas = PollardBrent.factorizar(abs(n)).map { (q, e) -> doubleArrayOf(q.toDouble(), e.toDouble()) }.toMutableList()
            if (n < 0) filas.add(0, doubleArrayOf(-1.0, 1.0))
            Valor.Matriz(filas.size, 2, DoubleArray(filas.size * 2) { filas[it / 2][it % 2] })
        }
        m["divisors"] = Funcion("divisors", 1, 1) { a, p, _ ->
            val n = entero("divisors", a[0], p)
            if (n == 0L) falla(p, "«divisors»: 0 tiene infinitos divisores")
            Valor.Vector(PollardBrent.divisores(n).map { it.toDouble() }.toDoubleArray())
        }
        m["totient"] = Funcion("totient", 1, 1) { a, p, aj ->
            val n = entero("totient", a[0], p)
            if (n < 1) falla(p, "«totient»: φ(n) está definida para n ≥ 1")
            entero(PollardBrent.totient(n), aj, p)
        }
        m["modpow"] = Funcion("modpow", 3, 3) { a, p, aj ->
            val b = entero("modpow", a[0], p)
            val e = entero("modpow", a[1], p)
            val md = modulo("modpow", a[2], p)
            val base = if (e >= 0) b else Modular.inverso(b, md) ?: falla(p, "«modpow»: con exponente negativo hace falta el inverso de $b módulo $md, y no existe (mcd = ${Euclides.mcd(b, md)})")
            entero(Modular.potencia(base, abs(e), md), aj, p)
        }
        m["modinv"] = Funcion("modinv", 2, 2) { a, p, aj ->
            val x = entero("modinv", a[0], p)
            val md = modulo("modinv", a[1], p)
            entero(Modular.inverso(x, md) ?: falla(p, "«modinv»: $x no tiene inverso módulo $md porque mcd($x, $md) = ${Euclides.mcd(x, md)} ≠ 1"), aj, p)
        }
        m["crt"] = Funcion("crt", 2, 2) { a, p, aj -> crt(a[0], a[1], p, aj) }
        m["cf"] = Funcion("cf", 1, 2) { a, p, _ ->
            val x = fraccion("cf", a[0], p)
            val n = if (a.size == 2) entero("cf", a[1], p) else TERMINOS_CF.toLong()
            if (n < 1 || n > MAX_TERMINOS_CF) falla(p, "«cf»: el número de términos va de 1 a $MAX_TERMINOS_CF")
            Valor.Vector(FraccionContinua.convergentes(x, n.toInt()).map { it.termino.toDouble() }.toDoubleArray())
        }
        m["rat"] = Funcion("rat", 1, 2) { a, p, aj ->
            val x = fraccion("rat", a[0], p)
            val n = if (a.size == 2) entero("rat", a[1], p) else DENOMINADOR_RAT
            if (n < 1) falla(p, "«rat»: el denominador máximo debe ser al menos 1")
            val f = FraccionContinua.mejorAproximacion(x, BigInteger.valueOf(n)).fraccion
            if (f.p.bitLength() > 63 || f.q.bitLength() > 63) falla(p, "«rat»: la fracción no cabe en enteros de 64 bits")
            val v = f.aDouble()
            Valor.Escalar(Mat.finito(v, p), if (aj.exactos) Exacto.racional(f.p.toLong(), f.q.toLong()) else null)
        }
        fun bits(nombre: String, op: (Long, Long) -> Long) {
            m[nombre] = Funcion(nombre, 2, 2) { a, p, aj -> entero(op(entero(nombre, a[0], p), entero(nombre, a[1], p)), aj, p) }
        }
        bits("band", Bases::y)
        bits("bor", Bases::o)
        bits("bxor", Bases::oExclusivo)
        m["shl"] = Funcion("shl", 2, 2) { a, p, aj ->
            val x = entero("shl", a[0], p)
            val k = desplazamiento("shl", a[1], p)
            entero(Bases.izquierda(x, k) ?: falla(p, "«shl»: $x·2^$k no cabe en un entero de 64 bits con signo"), aj, p)
        }
        m["shr"] = Funcion("shr", 2, 2) { a, p, aj -> entero(Bases.derecha(entero("shr", a[0], p), desplazamiento("shr", a[1], p)), aj, p) }
    }

    /** Un resultado entero, con su etiqueta exacta si la sentencia las usa. */
    private fun entero(n: Long, aj: Ajustes, p: Int): Valor {
        if (n == Long.MIN_VALUE) falla(p, "el resultado −2⁶³ queda fuera de los enteros admitidos (|n| ≤ 2⁶³ − 1)")
        return Valor.Escalar(n.toDouble(), if (aj.exactos) Exacto.Racional(n, 1) else null)
    }

    /**
     * Un argumento que debe ser un entero EXACTO (ver la cabecera): con etiqueta exacta entera o un double entero ≤ 2⁵³ en valor absoluto.
     */
    fun entero(nombre: String, v: Valor, p: Int): Long = when (v) {
        is Valor.Escalar -> {
            val e = v.exacto
            when {
                e is Exacto.Racional && e.den == 1L && e.num != Long.MIN_VALUE -> e.num
                e is Exacto.Racional && e.den != 1L -> falla(p, "«$nombre» necesita números enteros, y ${e.num}/${e.den} no lo es")
                else -> deDouble(nombre, v.valor, p)
            }
        }
        is Valor.Complejo -> falla(p, "«$nombre» solo admite números enteros (reales)")
        else -> falla(p, "«$nombre» necesita números enteros, no ${Tipos.nombre(v)}")
    }

    private fun deDouble(nombre: String, x: Double, p: Int): Long {
        if (!x.isFinite() || x != floor(x)) falla(p, "«$nombre» necesita números enteros, y ${Mat.texto(x)} no lo es")
        if (abs(x) > MAX_DOUBLE_EXACTO) {
            falla(
                p,
                "«$nombre»: ${Mat.texto(x)} no es un entero exacto: por encima de 2⁵³ ≈ 9,007·10¹⁵ un número decimal no representa todos los " +
                    "enteros. Escribe el entero con todas sus cifras (hasta 2⁶³ − 1 = 9223372036854775807) o usa el módulo «Números enteros»",
            )
        }
        return x.toLong()
    }

    private fun modulo(nombre: String, v: Valor, p: Int): Long {
        val m = entero(nombre, v, p)
        if (m < 1) falla(p, "«$nombre»: el módulo debe ser un entero positivo")
        return m
    }

    private fun desplazamiento(nombre: String, v: Valor, p: Int): Int {
        val k = entero(nombre, v, p)
        if (k < 0 || k > 63) falla(p, "«$nombre»: el desplazamiento va de 0 a 63 bits")
        return k.toInt()
    }

    /** El valor racional de x: su etiqueta exacta (`0.1` escrito es 1/10) o el valor exacto del double guardado. */
    private fun fraccion(nombre: String, v: Valor, p: Int): Fraccion = when (v) {
        is Valor.Escalar -> {
            val e = v.exacto
            if (e is Exacto.Racional) Fraccion.de(BigInteger.valueOf(e.num), BigInteger.valueOf(e.den))
            else if (v.valor.isFinite()) Fraccion.deDouble(v.valor)
            else falla(p, "«$nombre» necesita un número finito")
        }
        is Valor.Complejo -> falla(p, "«$nombre» solo admite números reales")
        else -> falla(p, "«$nombre» necesita un número, no ${Tipos.nombre(v)}")
    }

    /** Los elementos de un vector (o un número suelto) como enteros. */
    private fun enteros(nombre: String, v: Valor, p: Int): List<Long> = when (v) {
        is Valor.Vector -> (0 until v.tamano).map { deDouble(nombre, v[it], p) }
        is Valor.Matriz -> if (v.filas == 1 || v.columnas == 1) (0 until v.filas * v.columnas).map { deDouble(nombre, v[it / v.columnas, it % v.columnas], p) }
        else falla(p, "«$nombre» necesita un vector, no una matriz ${v.filas}×${v.columnas}")
        is Valor.Escalar -> listOf(entero(nombre, v, p))
        else -> falla(p, "«$nombre» necesita un vector de enteros, no ${Tipos.nombre(v)}")
    }

    private fun crt(r: Valor, m: Valor, p: Int, aj: Ajustes): Valor {
        val restos = enteros("crt", r, p)
        val modulos = enteros("crt", m, p)
        if (restos.size != modulos.size) falla(p, "«crt»: hay ${restos.size} restos y ${modulos.size} módulos (debe haber tantos restos como módulos)")
        if (modulos.any { it < 1 }) falla(p, "«crt»: los módulos deben ser enteros positivos")
        return when (val s = RestoChino.resolver(restos.map { BigInteger.valueOf(it) }, modulos.map { BigInteger.valueOf(it) })) {
            is ResultadoCrt.Solucion -> {
                if (s.x.bitLength() > 63) falla(p, "«crt»: la solución no cabe en 2⁶³ − 1 (el módulo combinado es ${s.modulo})")
                entero(s.x.toLong(), aj, p)
            }
            is ResultadoCrt.SinSolucion -> falla(
                p,
                "«crt»: no tiene solución: x ≡ ${restos[s.i]} (mod ${modulos[s.i]}) y x ≡ ${restos[s.j]} (mod ${modulos[s.j]}) son incompatibles " +
                    "(${restos[s.i]} y ${restos[s.j]} no son congruentes módulo mcd = ${s.mcd})",
            )
        }
    }

    /** El aviso de una llamada, o `null`: `rat` avisa si la fracción no reproduce x (diferencia relativa > 1e-12). */
    fun aviso(nombre: String, args: List<Valor>, r: Valor): String? {
        if (nombre != "rat") return null
        val x = (args.getOrNull(0) as? Valor.Escalar)?.valor ?: return null
        if (r !is Valor.Escalar) return null
        val y = r.valor
        val d = abs(x - y)
        if (d <= AVISO_RAT * abs(x)) return null
        val e = r.exacto
        val fr = if (e != null) "${e.num}/${e.den}" else Mat.texto(y)
        return "rat: $fr es una aproximación de ${Mat.texto(x)} (difieren en ${Mat.texto(d)}); con un denominador máximo mayor, rat(x, N), puede acercarse más"
    }

    // ---------- compilación (métodos y gráficos): NaN si un argumento no es un entero exacto ----------

    private fun aEntero(x: Double): Long? = if (x.isFinite() && x == floor(x) && abs(x) <= MAX_DOUBLE_EXACTO) x.toLong() else null

    fun compilar(nombre: String, a: List<NodoReal>): NodoReal {
        val args = a.toTypedArray()
        return NodoReal { x ->
            val v = DoubleArray(args.size) { args[it].ev(x) }
            if (nombre == "rat") return@NodoReal rat(v)
            val n = LongArray(v.size)
            for (k in v.indices) n[k] = aEntero(v[k]) ?: return@NodoReal Double.NaN
            evaluar(nombre, n)?.toDouble() ?: Double.NaN
        }
    }

    private fun rat(v: DoubleArray): Double {
        if (!v[0].isFinite()) return Double.NaN
        val n = if (v.size == 2) aEntero(v[1]) ?: return Double.NaN else DENOMINADOR_RAT
        if (n < 1) return Double.NaN
        val f = FraccionContinua.mejorAproximacion(Fraccion.deDouble(v[0]), BigInteger.valueOf(n)).fraccion
        return f.aDouble()
    }

    private fun evaluar(nombre: String, n: LongArray): Long? = when (nombre) {
        "gcd" -> n.reduce(Euclides::mcd)
        "lcm" -> {
            var acc: Long? = n[0]
            for (k in 1 until n.size) acc = acc?.let { Euclides.mcm(it, n[k]) }
            acc
        }
        "isprime" -> if (MillerRabin.esPrimo(n[0])) 1L else 0L
        "nextprime" -> MillerRabin.siguiente(n[0])
        "totient" -> if (n[0] >= 1) PollardBrent.totient(n[0]) else null
        "modpow" -> if (n[2] < 1) null else if (n[1] >= 0) Modular.potencia(n[0], n[1], n[2]) else Modular.inverso(n[0], n[2])?.let { Modular.potencia(it, -n[1], n[2]) }
        "modinv" -> if (n[1] < 1) null else Modular.inverso(n[0], n[1])
        "band" -> Bases.y(n[0], n[1])
        "bor" -> Bases.o(n[0], n[1])
        "bxor" -> Bases.oExclusivo(n[0], n[1])
        "shl" -> if (n[1] in 0..63) Bases.izquierda(n[0], n[1].toInt()) else null
        "shr" -> if (n[1] in 0..63) Bases.derecha(n[0], n[1].toInt()) else null
        else -> null
    }
}
