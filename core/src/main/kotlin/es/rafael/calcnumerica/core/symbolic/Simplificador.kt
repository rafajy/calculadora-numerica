package es.rafael.calcnumerica.core.symbolic

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.ModoAngulo
import es.rafael.calcnumerica.core.linalg.Racional
import java.math.BigInteger

enum class Formato { DESARROLLADO, FACTORIZADO }

/**
 * Una simplificación (fase 22B): el [original] y el [resultado], los [pasos] con su regla y su condición, las [condiciones] de validez (lo que se
 * ha cancelado: «x ≠ 1»; o los supuestos usados: «x > 0»), el número de operaciones antes y después, y la [comprobacion] por evaluación.
 */
class ResultadoSimplificacion internal constructor(
    val original: Expr,
    val resultado: Expr,
    val pasos: List<Paso>,
    val condiciones: List<String>,
    val operacionesAntes: Int,
    val operacionesDespues: Int,
    val comprobacion: ComprobacionEquivalencia,
) : ConSalidas {
    val texto: String get() = Simbolico.aTexto(resultado)

    override fun salidas() = listOf(
        Salida("operaciones (después)", Valor.Escalar(operacionesDespues.toDouble())),
        Salida("operaciones (antes)", Valor.Escalar(operacionesAntes.toDouble())),
    )

    override fun toString() = "ResultadoSimplificacion($texto)"
}

/**
 * Simplificación algebraica con equivalencia local (fase 22B). Tres clases de transformaciones:
 * 1. **Siempre válidas** (las del constructor canónico, sin² + cos² = 1, la paridad de las funciones trigonométricas y sus ángulos notables según el
 *    modo de ángulo).
 * 2. **Que solo amplían el dominio**: cancelar (x − 1)/(x − 1), x·x⁻¹, (√x)², e^(c·ln x) = x^c. Valen donde la expresión ORIGINAL está definida y
 *    se hacen siempre, con su condición («x ≠ 1», «x > 0»): es la «equivalencia local» del fichero.
 * 3. **Que cambian el valor fuera de su hipótesis**: √(x²) = x, ln(xy) = ln x + ln y, (x²)^(1/3) = x^(2/3)… solo con los supuestos que lo garantizan.
 *
 * Las fracciones racionales en UNA variable se reducen por el MCD exacto de numerador y denominador; con varias variables, se cancelan los factores
 * monomios comunes. El resultado SIEMPRE se contrasta por evaluación ([Equivalencia]); si no pasara, se devuelve la expresión original con un aviso.
 */
object Simplificador {
    /** Más términos que esto al desarrollar no se desarrolla (se avisa). */
    const val MAX_TERMINOS = 2000

    private fun t(e: Expr) = Simbolico.aTexto(e)

    fun reglas(modo: ModoAngulo): List<Regla> = Reglas.TODAS + listOf(CANCELAR_POTENCIAS, POTENCIA_DE_RAIZ, EXP_DE_C_LN, LN_DE_PRODUCTO, LN_DE_POTENCIA, PITAGORAS, PARIDAD, notables(modo))

    fun simplificar(e: Expr, supuestos: Supuestos, formato: Formato, modo: ModoAngulo): Resultado<ResultadoSimplificacion> {
        val pasos = ArrayList<Paso>()
        val avisos = ArrayList<Aviso>()
        val r = Simbolico.simplificar(e, supuestos, reglas(modo))
        pasos.addAll(r.pasos)
        var actual = r.expr
        val vars = Simbolico.simbolos(actual)
        val fraccion = if (vars.size <= 1) fraccion(actual, vars.firstOrNull() ?: "x") else null
        if (fraccion != null) {
            actual = racional(fraccion, vars.firstOrNull() ?: "x", formato, pasos)
        } else {
            actual = cancelarMonomios(actual, pasos)
            actual = when (formato) {
                Formato.DESARROLLADO -> desarrollar(actual, avisos)
                Formato.FACTORIZADO -> sacarFactorComun(actual)
            }
            // tras desarrollar pueden aparecer más cosas que simplificar (sin² + cos² con coeficientes…)
            val otra = Simbolico.simplificar(actual, supuestos, reglas(modo))
            pasos.addAll(otra.pasos)
            actual = otra.expr
        }
        var comprobacion = Equivalencia.comprobar(e, actual, supuestos, modo = modo)
        if (!comprobacion.equivalentes) {
            avisos.add(Aviso(CodigoAviso.GENERAL, "La simplificación no pasó la comprobación por evaluación: se deja la expresión original."))
            actual = e
            pasos.clear()
            comprobacion = Equivalencia.comprobar(e, e, supuestos, modo = modo)
        }
        val condiciones = pasos.mapNotNull { it.condicion }.distinct()
        return Resultado.exito(
            ResultadoSimplificacion(e, actual, pasos, condiciones, operaciones(e), operaciones(actual), comprobacion),
            CriterioParada.MetodoDirecto, MetodoId.SIMB_SIMPLIFICAR, avisos = avisos,
            comprobacion = Comprobacion(if (comprobacion.exacta) "evaluación exacta en ${comprobacion.puntos} puntos racionales" else "evaluación en ${comprobacion.puntos} puntos", comprobacion.equivalentes, 0.0),
        )
    }

    /** Operaciones de la expresión: n − 1 por cada suma o producto de n, 1 por cada potencia y cada función. */
    fun operaciones(e: Expr): Int = when (e) {
        is Expr.Num, is Expr.Const, is Expr.Sym -> 0
        is Expr.Suma -> e.terminos.size - 1 + e.terminos.sumOf { operaciones(it) }
        is Expr.Prod -> e.factores.size - 1 + e.factores.sumOf { operaciones(it) }
        is Expr.Pot -> 1 + operaciones(e.base) + operaciones(e.exp)
        is Expr.Fun -> 1 + e.args.sumOf { operaciones(it) }
    }

    // ------------------------------------------------------------------------------------------------ fracciones racionales

    /** N/D en la variable [v] con coeficientes racionales, o `null` si no es una función racional de [v]. */
    internal fun fraccion(e: Expr, v: String): Pair<Polinomio, Polinomio>? = when (e) {
        is Expr.Num -> Polinomio(listOf(e.v)) to Polinomio.UNO
        is Expr.Sym -> if (e.nombre == v) Polinomio.X to Polinomio.UNO else null
        is Expr.Suma -> e.terminos.fold<Expr, Pair<Polinomio, Polinomio>?>(Polinomio.CERO to Polinomio.UNO) { acc, t ->
            val a = acc ?: return@fold null
            val b = fraccion(t, v) ?: return@fold null
            (a.first * b.second + b.first * a.second) to (a.second * b.second)
        }
        is Expr.Prod -> e.factores.fold<Expr, Pair<Polinomio, Polinomio>?>(Polinomio.UNO to Polinomio.UNO) { acc, t ->
            val a = acc ?: return@fold null
            val b = fraccion(t, v) ?: return@fold null
            (a.first * b.first) to (a.second * b.second)
        }
        is Expr.Pot -> {
            val n = (e.exp as? Expr.Num)?.v
            val b = fraccion(e.base, v)
            if (n == null || !n.esEntero || b == null || n.p.abs() > BigInteger.valueOf(200)) null else {
                val k = n.p.abs().toInt()
                var num = Polinomio.UNO
                var den = Polinomio.UNO
                repeat(k) { num *= b.first; den *= b.second }
                if (n.signo >= 0) num to den else if (num.esCero) null else den to num
            }
        }
        else -> null
    }

    /** Reduce N/D por su MCD (anotando lo cancelado y sus condiciones) y lo escribe desarrollado o factorizado. */
    private fun racional(f: Pair<Polinomio, Polinomio>, v: String, formato: Formato, pasos: MutableList<Paso>): Expr {
        val (n0, d0) = f
        val x = Expr.Sym(v)
        val antes = Expr.prod(n0.aExpr(x), Expr.pot(d0.aExpr(x), Expr.MENOS_UNO))
        val g = Polinomio.mcd(n0, d0)
        var n = n0.dividir(g).first
        var d = d0.dividir(g).first
        // denominador mónico
        val lc = d.principal
        n = n.por(Racional.UNO / lc)
        d = d.por(Racional.UNO / lc)
        if (g.grado >= 1) {
            val cond = condicionesDeCeros(g, x)
            val despues = Expr.prod(n.aExpr(x), Expr.pot(d.aExpr(x), Expr.MENOS_UNO))
            pasos.add(Paso("simplificar la fracción: se cancela ${t(g.aExpr(x))}", cond.joinToString(", ").ifEmpty { null }, antes, despues))
            // una condición por cero cancelado (para listarlas por separado)
            if (cond.size > 1) for (c in cond.drop(1)) pasos.add(Paso("simplificar la fracción", c, despues, despues))
        }
        return when (formato) {
            Formato.DESARROLLADO -> if (d.grado == 0) n.aExpr(x) else Expr.prod(n.aExpr(x), Expr.pot(d.aExpr(x), Expr.MENOS_UNO))
            Formato.FACTORIZADO -> Expr.prod(factorizado(n, x), Expr.pot(factorizado(d, x), Expr.MENOS_UNO))
        }
    }

    /** «x ≠ r» por cada raíz racional del factor cancelado; «p(x) ≠ 0» por cada factor sin raíces racionales que pueda anularse. */
    private fun condicionesDeCeros(g: Polinomio, x: Expr): List<String> {
        val r = ArrayList<String>()
        for ((h, _) in Factorizar.factorizar(g).factores) {
            if (h.grado == 1) r.add("${t(x)} ≠ ${t(Expr.Num(-h[0]))}")
            else if (!(h.grado == 2 && h[1] * h[1] - Racional.de(4) * h[0] * h[2] < Racional.CERO)) r.add("${t(h.aExpr(x))} ≠ 0")
        }
        return r
    }

    /** Factorizado con factores ENTEROS primitivos: 6x² − x − 2 = (2x + 1)(3x − 2), no 6(x + 1/2)(x − 2/3). */
    private fun factorizado(p: Polinomio, x: Expr): Expr {
        if (p.grado < 1) return Expr.Num(p.principal)
        val f = Factorizar.factorizar(p)
        var contenido = f.contenido
        val factores = f.factores.map { (h, k) ->
            // h·m con coeficientes enteros primos entre sí (m = mcm de los denominadores / mcd de los numeradores)
            var mcm = BigInteger.ONE
            for (a in h.coef) mcm = mcm.divide(mcm.gcd(a.q)).multiply(a.q)
            val enteros = h.coef.map { it.p * (mcm / it.q) }
            val mcd = enteros.fold(BigInteger.ZERO) { g, v -> g.gcd(v) }.let { if (it.signum() == 0) BigInteger.ONE else it }
            val m = Racional(mcm, mcd)
            var mk = Racional.UNO
            repeat(k) { mk *= m }
            contenido /= mk
            Expr.pot(h.por(m).aExpr(x), Expr.num(k.toLong()))
        }
        return Expr.prod(listOf(Expr.Num(contenido)) + factores)
    }

    // ------------------------------------------------------------------------------------------------ varias variables

    /** Numerador y denominador (los factores con exponente entero negativo) de un producto. */
    private fun partes(e: Expr): Pair<List<Expr>, List<Expr>> {
        val fs = if (e is Expr.Prod) e.factores else listOf(e)
        val num = ArrayList<Expr>()
        val den = ArrayList<Expr>()
        for (f in fs) {
            val k = ((f as? Expr.Pot)?.exp as? Expr.Num)?.v
            if (f is Expr.Pot && k != null && k.esEntero && k.signo < 0) den.add(Expr.pot(f.base, Expr.Num(-k))) else num.add(f)
        }
        return num to den
    }

    /** El monomio común a los términos de una suma (los símbolos con su menor exponente entero positivo) y la suma dividida por él. */
    private fun monomioComun(s: Expr.Suma): Pair<Map<Expr, Int>, Expr>? {
        fun potencias(t: Expr): Map<Expr, Int> {
            val fs = if (t is Expr.Prod) t.factores else listOf(t)
            val m = HashMap<Expr, Int>()
            for (f in fs) {
                if (f is Expr.Sym) m[f] = (m[f] ?: 0) + 1
                else if (f is Expr.Pot && f.base is Expr.Sym) { val k = (f.exp as? Expr.Num)?.v; if (k != null && k.esEntero && k.signo > 0 && k.p.bitLength() < 31) m[f.base] = (m[f.base] ?: 0) + k.p.toInt() }
            }
            return m
        }
        val todas = s.terminos.map { potencias(it) }
        val comun = todas.first().filterKeys { k -> todas.all { k in it } }.mapValues { (k, _) -> todas.minOf { it.getValue(k) } }
        if (comun.isEmpty()) return null
        // dividir cada término restando exponentes (multiplicar por y⁻¹ dejaría y·y⁻¹ sin cancelar: el constructor no cambia el dominio)
        fun dividir(t: Expr): Expr {
            val fs = if (t is Expr.Prod) t.factores else listOf(t)
            return Expr.prod(fs.map { f ->
                val (b, k) = baseEntera(f) ?: return@map f
                val q = comun[b] ?: return@map f
                Expr.pot(b, Expr.num((k - q).toLong()))
            })
        }
        return comun to Expr.suma(s.terminos.map { dividir(it) })
    }

    /** Saca el monomio común de las sumas del numerador y cancela los símbolos que se repiten arriba y abajo («y ≠ 0»). */
    private fun cancelarMonomios(e: Expr, pasos: MutableList<Paso>): Expr {
        val (num0, den0) = partes(e)
        if (den0.isEmpty()) return e
        val num = ArrayList<Expr>()
        for (f in num0) {
            val d = if (f is Expr.Suma) Simbolico.expandir(f) else f
            val mc = (d as? Expr.Suma)?.let { monomioComun(it) }
            if (mc != null) { num.add(mc.second); for ((b, k) in mc.first) num.add(Expr.pot(b, Expr.num(k.toLong()))) } else num.add(d)
        }
        val arriba = HashMap<Expr, Int>()
        for (f in num) { val (b, k) = baseEntera(f) ?: continue; arriba[b] = (arriba[b] ?: 0) + k }
        val abajo = HashMap<Expr, Int>()
        for (f in den0) { val (b, k) = baseEntera(f) ?: continue; abajo[b] = (abajo[b] ?: 0) + k }
        val cancelar = arriba.keys.filter { it in abajo }
        if (cancelar.isEmpty()) return e
        val antes = e
        val r = Expr.prod(num.map { quitar(it, cancelar) } + den0.map { Expr.pot(quitar(it, cancelar), Expr.MENOS_UNO) } +
            cancelar.map { b -> Expr.pot(b, Expr.num((arriba.getValue(b) - abajo.getValue(b)).toLong())) })
        for (b in cancelar) pasos.add(Paso("cancelar ${t(b)} arriba y abajo", "${t(b)} ≠ 0", antes, r))
        return r
    }

    private fun baseEntera(f: Expr): Pair<Expr, Int>? = when {
        f is Expr.Sym -> f to 1
        f is Expr.Pot && f.base is Expr.Sym -> (f.exp as? Expr.Num)?.v?.takeIf { it.esEntero && it.signo > 0 && it.p.bitLength() < 31 }?.let { f.base to it.p.toInt() }
        else -> null
    }

    private fun quitar(f: Expr, bases: List<Expr>): Expr = if (baseEntera(f)?.first in bases) Expr.UNO else f

    /** Desarrolla numerador y denominador por separado, si el número de términos no se dispara. */
    private fun desarrollar(e: Expr, avisos: MutableList<Aviso>): Expr {
        val (num, den) = partes(e)
        if (terminos(Expr.prod(num)) > MAX_TERMINOS || terminos(Expr.prod(den)) > MAX_TERMINOS) {
            avisos.add(Aviso(CodigoAviso.GENERAL, "Desarrollarla daría más de $MAX_TERMINOS términos: se deja sin desarrollar."))
            return e
        }
        val n = Simbolico.expandir(Expr.prod(num))
        return if (den.isEmpty()) n else Expr.prod(n, Expr.pot(Simbolico.expandir(Expr.prod(den)), Expr.MENOS_UNO))
    }

    /** Una cota del número de términos al desarrollar. */
    private fun terminos(e: Expr): Long = when (e) {
        is Expr.Suma -> e.terminos.sumOf { terminos(it) }
        is Expr.Prod -> e.factores.fold(1L) { acc, f -> minOf(Long.MAX_VALUE / 4, acc * terminos(f)) }
        is Expr.Pot -> {
            val n = (e.exp as? Expr.Num)?.v
            val b = terminos(e.base)
            if (n != null && n.esEntero && n.signo > 0 && b > 1) {
                // C(b + n − 1, n): los monomios de grado n en b variables
                var c = 1.0
                val k = n.p.toDouble().coerceAtMost(1e6)
                for (i in 1..minOf(k.toInt(), 400)) c = c * (b + i - 1) / i
                if (c > 1e15) Long.MAX_VALUE / 4 else c.toLong()
            } else 1
        }
        else -> 1
    }

    private fun sacarFactorComun(e: Expr): Expr {
        val (num, den) = partes(e)
        fun saca(fs: List<Expr>) = fs.map { f -> (f as? Expr.Suma)?.let { s -> monomioComun(s)?.let { (m, resto) -> Expr.prod(listOf(resto) + m.map { (b, k) -> Expr.pot(b, Expr.num(k.toLong())) }) } } ?: f }
        return Expr.prod(saca(num) + saca(den).map { Expr.pot(it, Expr.MENOS_UNO) })
    }

    // ------------------------------------------------------------------------------------------------ reglas de la 22B

    /** Lo que una potencia exige a su base: no ser 0 (exponente negativo) y no ser negativa (exponente no entero). */
    private fun exige(exp: Expr): Pair<Boolean, Boolean> {
        val k = (exp as? Expr.Num)?.v ?: return true to true
        return (k.signo < 0) to !k.esEntero
    }

    private fun condicion(base: Expr, noCero: Boolean, noNegativa: Boolean): String? = when {
        noCero && noNegativa -> "${t(base)} > 0"
        noCero -> "${t(base)} ≠ 0"
        noNegativa -> "${t(base)} ≥ 0"
        else -> null
    }

    /** xᵃ·xᵇ = x^(a+b) donde la original está definida: con la condición de lo que el resultado ya no exige. */
    val CANCELAR_POTENCIAS = Regla("xᵃ·xᵇ = x^(a+b) donde la original está definida", null, "x/x" to "1") { e, _ ->
        if (e !is Expr.Prod) return@Regla null
        val grupos = e.factores.filter { it !is Expr.Num }.groupBy { if (it is Expr.Pot) it.base else it }
        val (base, fs) = grupos.entries.firstOrNull { it.value.size > 1 && it.key !is Expr.Num }?.toPair() ?: return@Regla null
        val exps = fs.map { if (it is Expr.Pot) it.exp else Expr.UNO }
        if (exps.any { it !is Expr.Num }) return@Regla null
        var noCero = false
        var noNeg = false
        for (x in exps) { val (a, b) = exige(x); noCero = noCero || a; noNeg = noNeg || b }
        val total = Expr.suma(exps)
        val (rc, rn) = exige(total)
        val resto = e.factores.filter { it !in fs }
        Expr.prod(resto + Expr.pot(base, total)) to condicion(base, noCero && !rc, noNeg && !rn)
    }

    /** (x^a)^b = x^(ab) cuando a no es entero (la original ya exige x ≥ 0): con la condición de lo que el resultado deja de exigir. */
    val POTENCIA_DE_RAIZ = Regla("(xᵃ)ᵇ = x^(ab) con a no entero", null, "sqrt(x)^2" to "x") { e, _ ->
        val b = (e as? Expr.Pot)?.base
        val a = (b as? Expr.Pot)?.exp as? Expr.Num
        val c = (e as? Expr.Pot)?.exp
        if (e is Expr.Pot && b is Expr.Pot && a != null && !a.v.esEntero && c is Expr.Num) {
            val total = Expr.prod(a, c)
            val noCero = a.v.signo < 0 || c.v.signo < 0
            val (rc, rn) = exige(total)
            Expr.pot(b.base, total) to condicion(b.base, noCero && !rc, !rn)
        } else null
    }

    /** e^(c·ln x) = x^c: la original exige x > 0. */
    val EXP_DE_C_LN = Regla("e^(c·ln x) = x^c", null, "exp(2*ln(x))" to "x^2") { e, _ ->
        if (e !is Expr.Pot || e.base != Expr.E) return@Regla null
        val (c, resto) = Expr.separarCoeficiente(e.exp)
        if (resto !is Expr.Fun || resto.nombre != "ln") return@Regla null
        val x = resto.args[0]
        Expr.pot(x, Expr.Num(c)) to "${t(x)} > 0"
    }

    val LN_DE_PRODUCTO = Regla("ln(xy) = ln x + ln y si x, y > 0", "cada factor es positivo", "ln(x*y)" to "ln(x) + ln(y)", Supuestos(positivos = setOf("x", "y"))) { e, s ->
        val p = (e as? Expr.Fun)?.args?.singleOrNull()
        if (e is Expr.Fun && e.nombre == "ln" && p is Expr.Prod && p.factores.all { s.positivo(it) }) {
            Expr.suma(p.factores.map { Expr.`fun`("ln", listOf(it)) }) to p.factores.filter { it !is Expr.Num }.joinToString(", ") { "${t(it)} > 0" }
        } else null
    }

    val LN_DE_POTENCIA = Regla("ln(xᵃ) = a·ln x si x > 0", "la base es positiva", "ln(x^3)" to "3*ln(x)", Supuestos(positivos = setOf("x"))) { e, s ->
        val p = (e as? Expr.Fun)?.args?.singleOrNull()
        if (e is Expr.Fun && e.nombre == "ln" && p is Expr.Pot && p.base != Expr.E && s.positivo(p.base)) Expr.prod(p.exp, Expr.`fun`("ln", listOf(p.base))) to "${t(p.base)} > 0" else null
    }

    /** c·sin²u + c·cos²u = c (en una suma, con el mismo coeficiente y el mismo argumento). */
    val PITAGORAS = Regla("sin²u + cos²u = 1", null, "sin(x)^2 + cos(x)^2" to "1") { e, _ ->
        if (e !is Expr.Suma) return@Regla null
        data class Cuadrado(val termino: Expr, val c: Racional, val fun_: String, val arg: Expr)
        val cuadrados = e.terminos.mapNotNull { term ->
            val (c, resto) = Expr.separarCoeficiente(term)
            val f = (resto as? Expr.Pot)?.takeIf { it.exp == Expr.num(2) }?.base as? Expr.Fun
            if (f != null && (f.nombre == "sin" || f.nombre == "cos") && f.args.size == 1) Cuadrado(term, c, f.nombre, f.args[0]) else null
        }
        for (s in cuadrados.filter { it.fun_ == "sin" }) {
            val co = cuadrados.firstOrNull { it.fun_ == "cos" && it.arg == s.arg && it.c == s.c } ?: continue
            return@Regla Expr.suma(e.terminos.filter { it != s.termino && it != co.termino } + Expr.Num(s.c)) to null
        }
        null
    }

    private val IMPARES = setOf("sin", "tan", "sinh", "tanh", "asin", "atan", "asinh", "atanh")
    private val PARES = setOf("cos", "cosh", "abs")

    /** f(−u) = −f(u) en las impares y f(−u) = f(u) en las pares. */
    val PARIDAD = Regla("paridad: sin(−u) = −sin u, cos(−u) = cos u", null, "sin(-x)" to "-sin(x)") { e, _ ->
        val u = (e as? Expr.Fun)?.args?.singleOrNull() ?: return@Regla null
        val f = e
        val negativo = (u is Expr.Num && u.v.signo < 0) || Expr.separarCoeficiente(u).first.signo < 0
        if (!negativo) return@Regla null
        when (f.nombre) {
            in IMPARES -> Expr.neg(Expr.`fun`(f.nombre, listOf(Expr.neg(u)))) to null
            in PARES -> Expr.`fun`(f.nombre, listOf(Expr.neg(u))) to null
            else -> null
        }
    }

    /** sin, cos y tan en los múltiplos de π/6 y π/4 (o de 30° y 45° en grados): valores exactos (la tabla de la 1B). */
    fun notables(modo: ModoAngulo) = Regla("ángulos notables", null, "sin(pi/6)" to "1/2") { e, _ ->
        val u = (e as? Expr.Fun)?.args?.singleOrNull() ?: return@Regla null
        val f = e
        if (f.nombre !in setOf("sin", "cos", "tan")) return@Regla null
        val k = vecesPi(u, modo) ?: return@Regla null
        val valor = when (f.nombre) {
            "sin" -> senoDe(k)
            "cos" -> senoDe(k + MEDIO)
            else -> { val s = senoDe(k); val c = senoDe(k + MEDIO); if (s == null || c == null || c == Expr.CERO) null else Expr.div(s, c) }
        } ?: return@Regla null
        valor to null
    }

    private val MEDIO = Racional(BigInteger.ONE, BigInteger.valueOf(2))

    /** El ángulo como múltiplo racional de π: r·π en radianes, d/180 en grados. */
    private fun vecesPi(u: Expr, modo: ModoAngulo): Racional? = when (modo) {
        ModoAngulo.GRADOS -> (u as? Expr.Num)?.v?.let { it / Racional.de(180) }
        else -> when {
            u == Expr.PI -> Racional.UNO
            u is Expr.Prod && u.factores.size == 2 && u.factores[0] is Expr.Num && u.factores[1] == Expr.PI -> (u.factores[0] as Expr.Num).v
            else -> null
        }
    }

    /** sin(kπ) exacto para k múltiplo de 1/6 o de 1/4. */
    private fun senoDe(k0: Racional): Expr? {
        // k₀ = n + k con n = ⌊k₀⌋ y k ∈ [0, 1): sin(k₀π) = (−1)ⁿ·sin(kπ), y sin(kπ) ≥ 0
        val n = k0.p.divide(k0.q).let { if (k0.signo < 0 && !k0.esEntero) it - BigInteger.ONE else it }
        val k = k0 - Racional(n, BigInteger.ONE)
        val enteroPar = n.mod(BigInteger.valueOf(2)).signum() == 0
        val raiz = { r: Long -> Expr.pot(Expr.num(r), Expr.Num(MEDIO)) }
        val base: Expr = when (k) {
            Racional.CERO -> Expr.CERO
            Racional.leer("1/6"), Racional.leer("5/6") -> Expr.Num(MEDIO)
            Racional.leer("1/4"), Racional.leer("3/4") -> Expr.prod(Expr.Num(MEDIO), raiz(2))
            Racional.leer("1/3"), Racional.leer("2/3") -> Expr.prod(Expr.Num(MEDIO), raiz(3))
            Racional.leer("1/2") -> Expr.UNO
            else -> return null
        }
        return if (enteroPar) base else Expr.neg(base)
    }
}
