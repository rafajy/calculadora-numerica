package es.rafael.calcnumerica.core.symbolic

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorEstimado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.expr.ModoAngulo
import es.rafael.calcnumerica.core.linalg.Racional
import es.rafael.calcnumerica.core.quad.GaussKronrodGlobal
import es.rafael.calcnumerica.core.quad.ParametrosIntegral
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import java.math.BigInteger
import kotlin.math.abs
import kotlin.math.max

/**
 * Una primitiva F de [integrando] respecto a [variable], VERIFICADA (F′ ≡ f), con los [pasos] seguidos; [valor] es la integral definida por
 * Barrow si se pidió.
 */
class PrimitivaSimbolica internal constructor(
    val integrando: Expr,
    val variable: String,
    val primitiva: Expr,
    val pasos: List<String>,
    val valor: Double? = null,
) : ConSalidas {
    val texto: String get() = Simbolico.aTexto(primitiva)
    override fun salidas(): List<Salida> = listOfNotNull(
        valor?.let { Salida("integral definida", Valor.Escalar(it)) },
        Salida("operaciones", Valor.Escalar(Simplificador.operaciones(primitiva).toDouble())),
    )
    override fun toString() = "PrimitivaSimbolica($texto)"
}

/**
 * **Integración simbólica con verificación** (fase 27B, PM14; Cohen, *Computer Algebra and Symbolic Computation*, 2003, cap. 5; Geddes, Czapor y
 * Labahn, cap. 11). Reglas, en este orden:
 * - linealidad y constantes;
 * - funciones racionales por fracciones simples (27A): ln|x − r|, potencias y, para cuadráticos irreducibles, ln y atan;
 * - tabla de inmediatas con argumento lineal a·x + b (potencias, exponenciales, trigonométricas, hiperbólicas, atan, asin, ln);
 * - potencias de seno y coseno (pares por el ángulo doble; impares por sin²u = 1 − cos²u);
 * - sustitución u = g(x) cuando el integrando dividido por g′(x) solo depende de x a través de g;
 * - partes ∫u·dv = u·v − ∫v·du con u elegida por LIATE, con profundidad limitada.
 * **Regla de oro:** solo se da una primitiva si su derivada (M01, 22C) es equivalente al integrando (T1, comprobación en 50 puntos); si no, «no
 * encontrada». No hay algoritmo de Risch: una «no encontrada» no prueba que no exista primitiva elemental.
 */
object Integrar {
    private const val PROFUNDIDAD_PARTES = 3
    private const val PROFUNDIDAD_MAX = 8
    private val T = Expr.Sym("__t")

    private class Ctx(val v: String, val supuestos: Supuestos, val modo: ModoAngulo, val ctx: ContextoCalculo) {
        val pasos = ArrayList<String>()
        /** Supuestos internos para simplificar cocientes (x ≠ 0, x > 0): la verificación final se hace con los del usuario. */
        val interno = Supuestos(positivos = supuestos.positivos + v, noNulos = supuestos.noNulos + v)
    }

    fun primitiva(fuente: String, variable: String, supuestos: Supuestos, modo: ModoAngulo, contexto: Contexto?, ctx: ContextoCalculo): Resultado<PrimitivaSimbolica> {
        if (!Regex("[A-Za-z_][A-Za-z0-9_]*").matches(variable)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("variable", "«$variable» no es un nombre de variable"))
        val f0 = when (val r = Simbolico.leer(fuente)) {
            is Analizado.Ok -> r.valor
            is Analizado.Error -> return Resultado.fallo(r.error)
        }
        val f = if (contexto != null) Derivar.expandirFunciones(f0, contexto, 0) else f0
        return integrarExpr(f, variable, supuestos, modo, ctx)
    }

    fun integrarExpr(f: Expr, variable: String, supuestos: Supuestos, modo: ModoAngulo, ctx: ContextoCalculo): Resultado<PrimitivaSimbolica> {
        val c = Ctx(variable, supuestos, modo, ctx)
        val bruto = try { integ(f, c, 0, 0) } catch (e: NoIntegrable) { null }
        val noEncontrada = Resultado.fallo(ErrorNumerico.ProblemaIncompatible(
            "primitiva no encontrada con las reglas disponibles (inmediatas, sustitución, partes, fracciones simples, potencias trigonométricas); eso no prueba que no exista",
        ))
        if (bruto == null) return noEncontrada
        val F = Simbolico.simplificar(bruto, supuestos, Simplificador.reglas(modo)).expr
        // verificación: F′ ≡ f
        val dF = (Derivar.derivar(F, variable, 1, supuestos, modo, null, ctx) as? Resultado.Exito)?.valor?.resultado ?: return noEncontrada
        val eq = Equivalencia.comprobar(dF, f, supuestos, modo = modo)
        if (!eq.equivalentes) return noEncontrada
        return Resultado.exito(
            PrimitivaSimbolica(f, variable, F, c.pasos.toList()), CriterioParada.MetodoDirecto, MetodoId.SIMB_PRIMITIVA,
            comprobacion = Comprobacion("la derivada de la primitiva es el integrando (" + (if (eq.exacta) "exacta" else "en ${eq.puntos} puntos") + ")", true, 0.0),
        )
    }

    /** ∫ₐᵇ f por Barrow con la primitiva verificada, contrastada con Gauss-Kronrod (4B). */
    fun definida(fuente: String, variable: String, a: Double, b: Double, supuestos: Supuestos, modo: ModoAngulo, contexto: Contexto?, ctx: ContextoCalculo): Resultado<PrimitivaSimbolica> {
        if (!a.isFinite() || !b.isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("límites", "finitos (los infinitos, en Integrales 1D)"))
        val p = primitiva(fuente, variable, supuestos, modo, contexto, ctx)
        if (p !is Resultado.Exito) return p
        val cx = (contexto ?: Contexto()).also { if (contexto == null) it.modoAngulo = modo }
        val F = (CompiladorReal.compilar(p.valor.texto, listOf(variable), cx) as? Analizado.Ok)?.valor ?: return Resultado.fallo(ErrorNumerico.ExpresionInvalida(0, "la primitiva no se puede evaluar"))
        val f = (CompiladorReal.compilar(fuente, listOf(variable), cx) as? Analizado.Ok)?.valor ?: return Resultado.fallo(ErrorNumerico.ExpresionInvalida(0, "el integrando no se puede evaluar"))
        // la primitiva debe estar definida y ser continua en [a, b]: se comprueba en una malla (un polo dentro invalida Barrow)
        val n = 400
        for (k in 0..n) {
            val x = a + (b - a) * k / n
            val y = F.evaluar(doubleArrayOf(x)); val fx = f.evaluar(doubleArrayOf(x))
            if (!y.isFinite() || (!fx.isFinite())) return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(x, "el integrando o la primitiva no están definidos en x = $x: no se puede aplicar Barrow en [$a, $b]"))
        }
        val valor = F.evaluar(doubleArrayOf(b)) - F.evaluar(doubleArrayOf(a))
        val gk = GaussKronrodGlobal.integrar(FuncionEscalar { x -> f.evaluar(doubleArrayOf(x)) }, a, b, ParametrosIntegral(tolRel = 1e-13), ctx)
        val comp = (gk as? Resultado.Exito)?.let {
            val d = abs(it.valor.valor - valor)
            val esc = max(abs(valor), max(abs(F.evaluar(doubleArrayOf(a))), abs(F.evaluar(doubleArrayOf(b)))))
            Comprobacion("Gauss-Kronrod global (4B)", d <= 1e-11 * max(esc, 1e-300) + 10 * (it.errorEstimado?.absoluto ?: 0.0), d)
        }
        return Resultado.exito(
            PrimitivaSimbolica(p.valor.integrando, variable, p.valor.primitiva, p.valor.pasos, valor), CriterioParada.MetodoDirecto, MetodoId.SIMB_PRIMITIVA,
            errorEstimado = comp?.let { ErrorEstimado(it.discrepancia, null, OrigenError.DIFERENCIA_ENTRE_METODOS) }, comprobacion = comp,
        )
    }

    private class NoIntegrable : ExcepcionLigera(null)

    // ---------- utilidades ----------

    private fun contiene(e: Expr, v: String): Boolean = v in Simbolico.simbolos(e)

    private fun num(p: Long, q: Long = 1) = Expr.Num(Racional(BigInteger.valueOf(p), BigInteger.valueOf(q)))

    private fun f(nombre: String, u: Expr) = Expr.`fun`(nombre, listOf(u))

    private fun simp(e: Expr, c: Ctx) = Simbolico.simplificar(e, c.interno, Simplificador.reglas(c.modo)).expr

    /** u = a·x + b con a, b racionales (a ≠ 0): (a, b), o null. */
    private fun lineal(u: Expr, v: String): Pair<Racional, Racional>? {
        val p = Polinomio.de(u, v) ?: return null
        if (p.grado != 1) return null
        return p[1] to p[0]
    }

    private fun derivada(u: Expr, c: Ctx): Expr? = (Derivar.derivar(u, c.v, 1, c.interno, c.modo, null, c.ctx) as? Resultado.Exito)?.valor?.resultado

    private fun reemplazar(e: Expr, objetivo: Expr, por: Expr): Expr = if (e == objetivo) por else Simbolico.reconstruir(e) { reemplazar(it, objetivo, por) }

    private fun subexpresiones(e: Expr): List<Expr> = listOf(e) + Simbolico.reconstruirHijos(e).flatMap { subexpresiones(it) }

    // ---------- el integrador ----------

    private fun integ(e: Expr, c: Ctx, profundidad: Int, partes: Int): Expr? {
        c.ctx.punto()
        if (profundidad > PROFUNDIDAD_MAX) return null
        val v = c.v
        val x = Expr.Sym(v)
        // constante
        if (!contiene(e, v)) return Expr.prod(e, x)
        // linealidad
        if (e is Expr.Suma) {
            c.pasos.add("linealidad: se integra término a término")
            return Expr.suma(e.terminos.map { integ(it, c, profundidad + 1, partes) ?: return null })
        }
        if (e is Expr.Prod) {
            val (constantes, resto) = e.factores.partition { !contiene(it, v) }
            if (constantes.isNotEmpty()) {
                val r = integ(Expr.prod(resto), c, profundidad + 1, partes) ?: return null
                return Expr.prod(Expr.prod(constantes), r)
            }
        }
        racional(e, c)?.let { return it }
        tabla(e, c)?.let { return it }
        trigonometricas(e, c, profundidad, partes)?.let { return it }
        sustitucion(e, c, profundidad, partes)?.let { return it }
        if (partes < PROFUNDIDAD_PARTES) porPartes(e, c, profundidad, partes)?.let { return it }
        return null
    }

    // ---------- racionales ----------

    private fun racional(e: Expr, c: Ctx): Expr? {
        val v = c.v
        val (n, d) = AlgebraPolinomios.fraccion(e, v) ?: return null
        if (d.esCero) return null
        val x = Expr.Sym(v)
        if (d.grado == 0) {
            // un polinomio: término a término
            val p = n.por(Racional.UNO / d.principal)
            c.pasos.add("polinomio: ∫xⁿ = xⁿ⁺¹/(n + 1)")
            return Expr.suma(p.coef.mapIndexed { i, a -> Expr.prod(Expr.Num(a / Racional.de((i + 1).toLong())), Expr.pot(x, Expr.num((i + 1).toLong()))) })
        }
        val fs = (AlgebraPolinomios.fraccionesSimples(n, d) as? Resultado.Exito)?.valor ?: return null
        c.pasos.add("función racional: fracciones simples (27A)")
        val terminos = ArrayList<Expr>()
        if (!fs.parteEntera.esCero) terminos.add(integ(fs.parteEntera.aExpr(x), c, 0, 0) ?: return null)
        for (t in fs.terminos) {
            val q = t.factor
            when (q.grado) {
                1 -> {
                    val a = t.numerador[0] // constante
                    val base = q.aExpr(x) // x − r
                    if (t.potencia == 1) terminos.add(Expr.prod(Expr.Num(a), ln(base, c)))
                    else terminos.add(Expr.prod(Expr.Num(-a / Racional.de((t.potencia - 1).toLong())), Expr.pot(base, Expr.num((1 - t.potencia).toLong()))))
                }
                2 -> {
                    if (t.potencia != 1) return null
                    val bb = t.numerador[1]; val cc = t.numerador[0]
                    val p = q[1]; val qq = q[0]
                    val disc = Racional.de(4) * qq - p * p // > 0 (irreducible)
                    val raiz = Expr.pot(Expr.Num(disc), num(1, 2))
                    val lnParte = Expr.prod(Expr.Num(bb / Racional.de(2)), f("ln", q.aExpr(x)))
                    val k = cc - bb * p / Racional.de(2)
                    val atanParte = Expr.prod(Expr.Num(k * Racional.de(2)), Expr.pot(raiz, Expr.MENOS_UNO), f("atan", Expr.prod(Expr.suma(Expr.prod(Expr.num(2), x), Expr.Num(p)), Expr.pot(raiz, Expr.MENOS_UNO))))
                    terminos.add(Expr.suma(lnParte, atanParte))
                }
                else -> return null
            }
        }
        return Expr.suma(terminos)
    }

    /** ln|u|, o ln u si u es positiva por los supuestos. */
    private fun ln(u: Expr, c: Ctx): Expr = if (c.supuestos.positivo(u)) f("ln", u) else f("ln", f("abs", u))

    // ---------- tabla ----------

    private fun tabla(e: Expr, c: Ctx): Expr? {
        val v = c.v
        when (e) {
            is Expr.Pot -> {
                // (a·x + b)ⁿ con n constante
                val lb = lineal(e.base, v)
                if (lb != null && !contiene(e.exp, v)) {
                    val a = Expr.Num(lb.first)
                    if (e.exp == Expr.MENOS_UNO) { c.pasos.add("inmediata: ∫1/u = ln|u|"); return Expr.prod(Expr.pot(a, Expr.MENOS_UNO), ln(e.base, c)) }
                    val n1 = Expr.suma(e.exp, Expr.UNO)
                    c.pasos.add("inmediata: ∫uⁿ = uⁿ⁺¹/(n + 1)")
                    return Expr.prod(Expr.pot(Expr.prod(a, n1), Expr.MENOS_UNO), Expr.pot(e.base, n1))
                }
                // c^(a·x + b) con c constante
                val le = lineal(e.exp, v)
                if (le != null && !contiene(e.base, v)) {
                    val a = Expr.Num(le.first)
                    c.pasos.add("inmediata: ∫c^u = c^u/ln c")
                    val lnc = if (e.base == Expr.E) Expr.UNO else f("ln", e.base)
                    return Expr.prod(Expr.pot(Expr.prod(a, lnc), Expr.MENOS_UNO), e)
                }
                // 1/cos(u)² y 1/sin(u)²
                val b = e.base
                if (b is Expr.Fun && b.args.size == 1 && e.exp == Expr.num(-2)) {
                    val l = lineal(b.args[0], v) ?: return null
                    val ia = Expr.Num(Racional.UNO / l.first)
                    if (b.nombre == "cos") { c.pasos.add("inmediata: ∫1/cos²u = tan u"); return Expr.prod(ia, f("tan", b.args[0])) }
                    if (b.nombre == "sin") { c.pasos.add("inmediata: ∫1/sin²u = −1/tan u"); return Expr.prod(Expr.neg(ia), Expr.pot(f("tan", b.args[0]), Expr.MENOS_UNO)) }
                }
                // 1/(1 + u²) y 1/√(1 − u²)
                val p = Polinomio.de(e.base, v)
                if (p != null && p.grado == 2 && p[1].esCero && p[0] == Racional.UNO) {
                    if (e.exp == num(-1, 2) && p[2] == -Racional.UNO) { c.pasos.add("inmediata: ∫1/√(1 − x²) = asin x"); return f("asin", Expr.Sym(v)) }
                }
                return null
            }
            is Expr.Fun -> {
                if (e.args.size != 1) return null
                val u = e.args[0]
                val l = lineal(u, v) ?: return null
                val ia = Expr.Num(Racional.UNO / l.first)
                val r = when (e.nombre) {
                    "sin" -> Expr.neg(f("cos", u))
                    "cos" -> f("sin", u)
                    "tan" -> Expr.neg(ln(f("cos", u), c))
                    "sinh" -> f("cosh", u)
                    "cosh" -> f("sinh", u)
                    "tanh" -> f("ln", f("cosh", u))
                    else -> return null
                }
                c.pasos.add("inmediata: ∫${e.nombre}")
                return Expr.prod(ia, r)
            }
            else -> return null
        }
    }

    // ---------- potencias de seno y coseno ----------

    private fun trigonometricas(e: Expr, c: Ctx, profundidad: Int, partes: Int): Expr? {
        if (e !is Expr.Pot) return null
        val b = e.base as? Expr.Fun ?: return null
        if (b.nombre != "sin" && b.nombre != "cos" || b.args.size != 1) return null
        val n = (e.exp as? Expr.Num)?.v ?: return null
        if (!n.esEntero || n.signo <= 0 || n.p > BigInteger.valueOf(20)) return null
        val k = n.p.toInt()
        val u = b.args[0]
        val otra = f(if (b.nombre == "sin") "cos" else "sin", u)
        val reescrita = if (k % 2 == 0) {
            // sin²u = (1 − cos 2u)/2, cos²u = (1 + cos 2u)/2
            val signo = if (b.nombre == "sin") -1L else 1L
            c.pasos.add("potencia par: ángulo doble")
            Expr.pot(Expr.prod(num(1, 2), Expr.suma(Expr.UNO, Expr.prod(Expr.num(signo), f("cos", Expr.prod(Expr.num(2), u))))), Expr.num((k / 2).toLong()))
        } else {
            // sin^(2m+1)u = sin u·(1 − cos²u)^m
            c.pasos.add("potencia impar: sin²u = 1 − cos²u")
            Expr.prod(b, Expr.pot(Expr.resta(Expr.UNO, Expr.pot(otra, Expr.num(2))), Expr.num((k / 2).toLong())))
        }
        return integ(Simbolico.expandir(reescrita), c, profundidad + 1, partes)
    }

    // ---------- sustitución ----------

    private fun sustitucion(e: Expr, c: Ctx, profundidad: Int, partes: Int): Expr? {
        val v = c.v
        val x = Expr.Sym(v)
        val candidatos = subexpresiones(e).filter { it != e && it != x && contiene(it, v) && it !is Expr.Num }.distinct().sortedByDescending { Simplificador.operaciones(it) }
        for (u in candidatos.take(30)) {
            c.ctx.punto()
            val du = derivada(u, c) ?: continue
            if (du == Expr.CERO) continue
            val q = simp(Expr.prod(e, Expr.pot(du, Expr.MENOS_UNO)), c)
            val enT = reemplazar(q, u, T)
            if (contiene(enT, v)) continue
            if (enT == q) continue
            val ct = Ctx(T.nombre, c.supuestos, c.modo, c.ctx)
            val g = try { integ(enT, ct, profundidad + 1, partes) } catch (x: NoIntegrable) { null } ?: continue
            c.pasos.add("sustitución u = ${Simbolico.aTexto(u)}, du = (${Simbolico.aTexto(du)}) dx")
            c.pasos.addAll(ct.pasos)
            return Simbolico.sustituir(g, T.nombre, u)
        }
        return null
    }

    // ---------- partes ----------

    private fun liate(f0: Expr, v: String): Int = when {
        f0 is Expr.Fun && f0.nombre in setOf("ln", "log") -> 5
        f0 is Expr.Fun && f0.nombre in setOf("asin", "acos", "atan") -> 4
        Polinomio.de(f0, v) != null -> 3
        f0 is Expr.Fun && f0.nombre in setOf("sin", "cos", "tan", "sinh", "cosh") -> 2
        f0 is Expr.Pot && !contiene(f0.base, v) -> 1
        else -> 0
    }

    private fun porPartes(e: Expr, c: Ctx, profundidad: Int, partes: Int): Expr? {
        val v = c.v
        val factores = if (e is Expr.Prod) e.factores else listOf(e)
        val u = factores.maxByOrNull { liate(it, v) } ?: return null
        if (liate(u, v) == 0) return null
        val dv = if (factores.size == 1) Expr.UNO else Expr.prod(factores.filter { it !== u })
        if (factores.size == 1 && liate(u, v) < 4) return null // ∫1·u solo para ln y las inversas
        val V = integ(dv, c, profundidad + 1, partes + 1) ?: return null
        val du = derivada(u, c) ?: return null
        val resto = integ(simp(Expr.prod(du, V), c), c, profundidad + 1, partes + 1) ?: return null
        c.pasos.add("partes: u = ${Simbolico.aTexto(u)}, dv = ${Simbolico.aTexto(dv)} dx")
        return Expr.resta(Expr.prod(u, V), resto)
    }
}
