package es.rafael.calcnumerica.core.symbolic

import es.rafael.calcnumerica.core.linalg.Racional
import java.math.BigInteger

/**
 * Una expresión simbólica en FORMA CANÓNICA (fase 22A): números racionales exactos, las constantes π y e, símbolos, sumas y productos n-arios
 * aplanados y ordenados, potencias y funciones. Solo se construye con [Expr.suma], [Expr.prod], [Expr.pot] y [Expr.fun], que aplican las
 * identidades válidas SIN hipótesis (asociatividad, conmutatividad, agrupar términos semejantes, xᵃ·xᵇ = x^(a+b) cuando no cambia el dominio,
 * números exactos); todo lo que necesita un supuesto es una regla de [Reglas]. Así dos expresiones iguales por esas identidades dan el mismo árbol
 * (Cohen, *Computer Algebra and Symbolic Computation: Mathematical Methods*, 2003, cap. 3, «forma algebraica simplificada»).
 */
sealed class Expr : Comparable<Expr> {
    data class Num(val v: Racional) : Expr()

    /** π o e. */
    data class Const(val nombre: String) : Expr()
    data class Sym(val nombre: String) : Expr()
    @ConsistentCopyVisibility
    data class Suma internal constructor(val terminos: List<Expr>) : Expr()
    @ConsistentCopyVisibility
    data class Prod internal constructor(val factores: List<Expr>) : Expr()
    @ConsistentCopyVisibility
    data class Pot internal constructor(val base: Expr, val exp: Expr) : Expr()
    @ConsistentCopyVisibility
    data class Fun internal constructor(val nombre: String, val args: List<Expr>) : Expr()

    override fun compareTo(other: Expr): Int = Orden.comparar(this, other)

    companion object {
        val CERO = Num(Racional.CERO)
        val UNO = Num(Racional.UNO)
        val MENOS_UNO = Num(-Racional.UNO)
        val PI = Const("pi")
        val E = Const("e")
        fun num(n: Long) = Num(Racional.de(n))
        fun num(r: Racional) = Num(r)
        fun sym(nombre: String) = Sym(nombre)

        /** Exponentes de más de esto no se calculan con racionales (2^100000 no se escribe entero). */
        private const val MAX_EXPONENTE = 2000

        fun suma(vararg t: Expr) = suma(t.toList())

        /** Aplana, suma los números y agrupa los términos semejantes (c₁·m + c₂·m = (c₁ + c₂)·m); ordena. */
        fun suma(terminos: List<Expr>): Expr {
            val coef = LinkedHashMap<Expr, Racional>()
            var constante = Racional.CERO
            fun anadir(t: Expr) {
                when (t) {
                    is Suma -> t.terminos.forEach { anadir(it) }
                    is Num -> constante += t.v
                    // un término c·(a + b) se reparte DENTRO de la suma (así (x + 1) − (1 + x) = 0 sea cual sea el orden en que se construya);
                    // fuera de una suma, 2(x + 1) se queda como producto
                    is Prod -> if (t.factores.size == 2 && t.factores[0] is Num && t.factores[1] is Suma) {
                        val c = (t.factores[0] as Num).v
                        (t.factores[1] as Suma).terminos.forEach { anadir(prod(Num(c), it)) }
                    } else {
                        val (c, resto) = separarCoeficiente(t)
                        coef[resto] = (coef[resto] ?: Racional.CERO) + c
                    }
                    else -> {
                        val (c, resto) = separarCoeficiente(t)
                        coef[resto] = (coef[resto] ?: Racional.CERO) + c
                    }
                }
            }
            terminos.forEach { anadir(it) }
            val lista = ArrayList<Expr>()
            if (!constante.esCero) lista.add(Num(constante))
            for ((m, c) in coef) if (!c.esCero) lista.add(if (c == Racional.UNO) m else prod(listOf(Num(c), m)))
            return when (lista.size) {
                0 -> CERO
                1 -> lista[0]
                else -> Suma(lista.sortedWith(Orden))
            }
        }

        fun prod(vararg f: Expr) = prod(f.toList())

        /**
         * Aplana, multiplica los números y junta las potencias de la misma base: siempre con exponentes enteros del mismo signo (o cuyo total siga
         * siendo negativo: el 0 sigue fuera del dominio) y con exponentes racionales del mismo signo; con bases que son números positivos o constantes,
         * siempre. Lo demás (x·x⁻¹, √x·x⁻¹ᐟ²…) cambiaría el dominio y es una regla con hipótesis.
         */
        fun prod(factores: List<Expr>): Expr {
            var c = Racional.UNO
            val porBase = LinkedHashMap<Expr, MutableList<Expr>>()
            fun anadir(f: Expr) {
                when (f) {
                    is Prod -> f.factores.forEach { anadir(it) }
                    is Num -> c *= f.v
                    else -> {
                        val (b, e) = if (f is Pot) f.base to f.exp else f to UNO
                        porBase.getOrPut(b) { ArrayList() }.add(e)
                    }
                }
            }
            factores.forEach { anadir(it) }
            if (c.esCero) return CERO
            val lista = ArrayList<Expr>()
            for ((b, exps) in porBase) {
                for (e in combinarExponentes(b, exps)) {
                    val p = pot(b, e)
                    if (p is Num) c *= p.v else if (p is Prod) {
                        for (g in p.factores) if (g is Num) c *= g.v else lista.add(g)
                    } else lista.add(p)
                }
            }
            if (c.esCero) return CERO
            val ordenados = lista.sortedWith(Orden)
            if (ordenados.isEmpty()) return Num(c)
            if (c == Racional.UNO) return if (ordenados.size == 1) ordenados[0] else Prod(ordenados)
            return Prod(listOf(Num(c)) + ordenados)
        }

        private fun esBaseSiemprePositiva(b: Expr) = (b is Num && b.v.signo > 0) || b is Const

        /** Los exponentes de una base, agrupados según lo que se puede sumar sin cambiar el dominio. */
        private fun combinarExponentes(base: Expr, exps: List<Expr>): List<Expr> {
            if (exps.size == 1) return exps
            if (esBaseSiemprePositiva(base)) return listOf(suma(exps))
            val enteros = exps.filter { it is Num && it.v.esEntero }
            val racionales = exps.filter { it is Num && !it.v.esEntero }
            val otros = exps.filter { it !is Num }
            val res = ArrayList<Expr>()
            if (enteros.isNotEmpty()) {
                val pos = enteros.filter { (it as Num).v.signo > 0 }
                val neg = enteros.filter { (it as Num).v.signo < 0 }
                val total = suma(enteros)
                // del mismo signo, o con total negativo (el 0 seguía y sigue fuera): se juntan; si no, positivos y negativos por separado
                if (pos.isEmpty() || neg.isEmpty() || (total is Num && total.v.signo < 0)) res.add(total)
                else { res.add(suma(pos)); res.add(suma(neg)) }
            }
            if (racionales.isNotEmpty()) {
                val pos = racionales.filter { (it as Num).v.signo > 0 }
                val neg = racionales.filter { (it as Num).v.signo < 0 }
                if (pos.isNotEmpty()) res.add(suma(pos))
                if (neg.isNotEmpty()) res.add(suma(neg))
            }
            res.addAll(otros)
            return res.filter { it != CERO }.ifEmpty { listOf(CERO) }
        }

        /** El coeficiente numérico de un término y el resto (2x → (2, x); x → (1, x)). */
        internal fun separarCoeficiente(t: Expr): Pair<Racional, Expr> {
            if (t is Prod && t.factores[0] is Num) {
                val resto = t.factores.drop(1)
                return (t.factores[0] as Num).v to (if (resto.size == 1) resto[0] else Prod(resto))
            }
            return Racional.UNO to t
        }

        /**
         * xᵉ: x⁰ = 1 (el convenio de la calculadora), x¹ = x, 1ᵉ = 1, números con exponente entero (y raíces exactas de positivos), (xᵃ)ᵇ = x^(ab) con a
         * y b enteros, (x·y)ⁿ = xⁿ·yⁿ con n entero. Lo demás queda como potencia.
         */
        fun pot(base: Expr, exp: Expr): Expr {
            if (exp == CERO) return UNO
            if (exp == UNO) return base
            if (base == UNO) return UNO
            if (base is Num && exp is Num) potenciaNumerica(base.v, exp.v)?.let { return it }
            val be = (base as? Pot)?.exp
            if (base is Pot && exp is Num && exp.v.esEntero && be is Num && be.v.esEntero) return pot(base.base, Num(be.v * exp.v))
            // (x^a)ⁿ con a no entero y n entero: x^(an) si an tampoco es entero y no son los dos negativos (el dominio es el mismo: x ≥ 0 o x > 0);
            // (√x)² = x o (x^(-1/2))^(-2) = x cambiarían el dominio y son reglas
            if (base is Pot && exp is Num && exp.v.esEntero && be is Num && !be.v.esEntero) {
                val an = be.v * exp.v
                if (!an.esEntero && !(be.v.signo < 0 && exp.v.signo < 0)) return pot(base.base, Num(an))
            }
            if (base is Prod && exp is Num && exp.v.esEntero) return prod(base.factores.map { pot(it, exp) })
            return Pot(base, exp)
        }

        /** rⁿ exacto con n entero (si no es enorme) y r^(p/q) si r > 0 y su raíz q-ésima es exacta; si no, `null`. */
        private fun potenciaNumerica(r: Racional, e: Racional): Expr? {
            if (r.esCero) return if (e.signo > 0) CERO else null
            if (e.esEntero) {
                val n = e.p
                if (n.abs() > BigInteger.valueOf(MAX_EXPONENTE.toLong()) || maxOf(r.p.bitLength(), r.q.bitLength()).toLong() * n.abs().toLong() > 20_000) return null
                val k = n.abs().toInt()
                val v = Racional(r.p.pow(k), r.q.pow(k))
                return Num(if (n.signum() < 0) Racional.UNO / v else v)
            }
            if (r.signo < 0 || e.q > BigInteger.valueOf(64)) return null
            val q = e.q.toInt()
            val rp = raizExacta(r.p, q) ?: return null
            val rq = raizExacta(r.q, q) ?: return null
            return potenciaNumerica(Racional(rp, rq), Racional(e.p, BigInteger.ONE))
        }

        private fun raizExacta(n: BigInteger, q: Int): BigInteger? {
            if (n.signum() == 0) return BigInteger.ZERO
            // Newton entero para ⌊n^(1/q)⌋ y comprobación exacta
            var x = BigInteger.ONE.shiftLeft(n.bitLength() / q + 1)
            while (true) {
                val y = (x * BigInteger.valueOf((q - 1).toLong()) + n / x.pow(q - 1)) / BigInteger.valueOf(q.toLong())
                if (y >= x) break
                x = y
            }
            return x.takeIf { it.pow(q) == n }
        }

        /** Una función: con argumentos que la dejan en un número exacto independiente del modo de ángulo (sin 0 = 0, ln 1 = 0, |−3| = 3…), ese número. */
        fun `fun`(nombre: String, args: List<Expr>): Expr {
            val a = args.singleOrNull()
            if (a == CERO) when (nombre) {
                "sin", "tan", "sinh", "tanh", "asin", "atan", "asinh", "atanh", "abs", "sign", "erf" -> return CERO
                "cos", "cosh" -> return UNO
            }
            if (a == UNO) when (nombre) {
                "ln", "log", "log2", "acos", "acosh" -> return CERO
            }
            if (nombre == "ln" && a == E) return UNO
            if (nombre == "abs" && a is Num) return Num(if (a.v.signo < 0) -a.v else a.v)
            if (nombre == "abs" && a is Fun && a.nombre == "abs") return a
            if (nombre == "sign" && a is Num) return num(a.v.signo.toLong())
            if (nombre == "fact" && a is Num && a.v.esEntero && a.v.signo >= 0 && a.v.p < BigInteger.valueOf(171)) {
                var f = BigInteger.ONE
                for (i in 2..a.v.p.toInt()) f *= BigInteger.valueOf(i.toLong())
                return Num(Racional(f, BigInteger.ONE))
            }
            return Fun(nombre, args)
        }

        fun neg(x: Expr) = prod(MENOS_UNO, x)
        fun resta(a: Expr, b: Expr) = suma(a, neg(b))
        fun div(a: Expr, b: Expr) = prod(a, pot(b, MENOS_UNO))
    }
}

/**
 * El orden total de la forma canónica (Cohen, 2003, §3.1, orden «O»): números por su valor, constantes y símbolos por su nombre, una potencia se
 * compara por su base y luego por su exponente (así x < x² < y), sumas y productos término a término desde el último, funciones por su nombre y sus
 * argumentos. Entre clases distintas, número < constante < lo demás.
 */
internal object Orden : Comparator<Expr> {
    private fun rango(e: Expr) = when (e) {
        is Expr.Num -> 0
        is Expr.Const -> 1
        else -> 2
    }

    private fun base(e: Expr): Expr = if (e is Expr.Pot) e.base else e
    private fun exponente(e: Expr): Expr = if (e is Expr.Pot) e.exp else Expr.UNO

    override fun compare(a: Expr, b: Expr): Int = comparar(a, b)

    fun comparar(a: Expr, b: Expr): Int {
        if (a === b) return 0
        val ra = rango(a)
        val rb = rango(b)
        if (ra != rb) return ra.compareTo(rb)
        if (a is Expr.Num && b is Expr.Num) return a.v.compareTo(b.v)
        if (a is Expr.Const && b is Expr.Const) return a.nombre.compareTo(b.nombre)
        if (a is Expr.Pot || b is Expr.Pot) {
            val c = comparar(base(a), base(b))
            if (c != 0) return c
            val d = comparar(exponente(a), exponente(b))
            if (d != 0) return d
            // xⁿ frente a x con el mismo exponente 1 solo si son el mismo nodo; si no, por la clase
            return clase(a).compareTo(clase(b))
        }
        val ca = clase(a)
        val cb = clase(b)
        if (ca != cb) return ca.compareTo(cb)
        return when (a) {
            is Expr.Sym -> a.nombre.compareTo((b as Expr.Sym).nombre)
            is Expr.Suma -> listas(a.terminos, (b as Expr.Suma).terminos)
            is Expr.Prod -> listas(a.factores, (b as Expr.Prod).factores)
            is Expr.Fun -> { val f = b as Expr.Fun; val c = a.nombre.compareTo(f.nombre); if (c != 0) c else listas(a.args, f.args) }
            else -> 0
        }
    }

    private fun clase(e: Expr) = when (e) {
        is Expr.Num -> 0
        is Expr.Const -> 1
        is Expr.Sym -> 2
        is Expr.Pot -> 3
        is Expr.Prod -> 4
        is Expr.Suma -> 5
        is Expr.Fun -> 6
    }

    /** Desde el último elemento (el «mayor»), como en Cohen: a + x < b + x si a < b. */
    private fun listas(x: List<Expr>, y: List<Expr>): Int {
        var i = x.size - 1
        var j = y.size - 1
        while (i >= 0 && j >= 0) {
            val c = comparar(x[i], y[j])
            if (c != 0) return c
            i--; j--
        }
        return (i + 1).compareTo(j + 1)
    }
}
