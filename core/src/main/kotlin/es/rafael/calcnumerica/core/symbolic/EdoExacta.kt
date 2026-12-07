package es.rafael.calcnumerica.core.symbolic

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.plataforma.textoDouble
import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.expr.ModoAngulo
import es.rafael.calcnumerica.core.linalg.Racional
import java.math.BigInteger
import kotlin.math.abs
import kotlin.math.max

/**
 * La solución exacta de una EDO lineal: [base] = soluciones fundamentales de la homogénea, [forzada] = una solución particular (null si es
 * homogénea), [general] = Σ Cᵢ·baseᵢ + forzada (con los símbolos C1, C2…) y [particular] la que cumple las condiciones iniciales (si se dieron).
 */
class SolucionEdoExacta internal constructor(
    val orden: Int,
    val base: List<Expr>,
    val forzada: Expr?,
    val general: Expr,
    val particular: Expr?,
    val metodo: String,
) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(Salida("orden", Valor.Escalar(orden.toDouble())), Salida("soluciones fundamentales", Valor.Escalar(base.size.toDouble())))
}

/**
 * **EDO lineales con solución exacta** (fase 27C, PM15; Boyce y DiPrima, *Elementary Differential Equations*, 10.ª ed., caps. 2, 3 y 4):
 * - coeficientes constantes de cualquier orden: polinomio característico factorizado sobre ℚ (27A), raíces múltiples (tʲ·e^(rt)), reales
 *   irracionales (α ± √d) y complejas (e^(αt)·cos βt, e^(αt)·sin βt); solución particular por **coeficientes indeterminados** para
 *   forzamientos Σ P(t)·e^(at)·{cos bt, sin bt}: con λ = a + ib y s su multiplicidad como raíz, u = tˢ·R(t) cumple Σₖ p⁽ᵏ⁾(λ)/k!·u⁽ᵏ⁾ = F(t),
 *   un sistema triangular en racionales gaussianos exactos (así se cubren las resonancias);
 * - primer orden con coeficientes variables y′ + p(t)y = q(t) por el **factor integrante** μ = e^(∫p), con las primitivas verificadas de la 27B;
 * - las condiciones iniciales se imponen resolviendo el sistema de las constantes en el árbol simbólico.
 * La solución se **comprueba sustituyéndola en la ecuación** (derivación simbólica, 22C) y en las condiciones iniciales.
 */
object EdoExacta {
    private const val MAX_ORDEN = 6

    /** Un racional gaussiano re + i·im. */
    private data class Cq(val re: Racional, val im: Racional) {
        operator fun plus(o: Cq) = Cq(re + o.re, im + o.im)
        operator fun minus(o: Cq) = Cq(re - o.re, im - o.im)
        operator fun times(o: Cq) = Cq(re * o.re - im * o.im, re * o.im + im * o.re)
        operator fun div(o: Cq): Cq { val d = o.re * o.re + o.im * o.im; return Cq((re * o.re + im * o.im) / d, (im * o.re - re * o.im) / d) }
        val esCero get() = re.esCero && im.esCero
        companion object { val CERO = Cq(Racional.CERO, Racional.CERO); fun de(r: Racional) = Cq(r, Racional.CERO) }
    }

    private class Fallido(val mensaje: String) : ExcepcionLigera(null)

    private fun derivSym(y: String, k: Int) = if (k == 0) y else "${y}__d$k"

    fun resolver(ecuacion: String, tVar: String, yVar: String, t0: Double?, valores: List<Double>, ctx: ContextoCalculo): Resultado<SolucionEdoExacta> {
        val nombre = Regex("[A-Za-z][A-Za-z0-9]*")
        if (!nombre.matches(tVar) || !nombre.matches(yVar) || tVar == yVar) return Resultado.fallo(ErrorNumerico.ParametroInvalido("variables", "dos nombres distintos de letras y cifras"))
        // y''' → y__d3
        var orden = 0
        val texto = Regex("\\b${Regex.escape(yVar)}((?:'|′|″)+)").replace(ecuacion) { m ->
            val k = m.groupValues[1].fold(0) { acc, c -> acc + if (c == '″') 2 else 1 }
            orden = max(orden, k)
            derivSym(yVar, k)
        }
        val partes = texto.split("=")
        if (partes.size != 2) return Resultado.fallo(ErrorNumerico.ParametroInvalido("ecuación", "escribe una igualdad con un solo «=», como y'' + y = 0"))
        if (orden == 0) return Resultado.fallo(ErrorNumerico.ParametroInvalido("ecuación", "no aparece ninguna derivada de $yVar"))
        if (orden > MAX_ORDEN) return Resultado.fallo(ErrorNumerico.ParametroInvalido("ecuación", "orden ≤ $MAX_ORDEN"))
        if (t0 != null && valores.size != orden) return Resultado.fallo(ErrorNumerico.ParametroInvalido("condiciones iniciales", "hacen falta $orden valores: $yVar(t0)" + (if (orden > 1) " … $yVar^(${orden - 1})(t0)" else "")))
        val lhs = (Simbolico.leer(partes[0]) as? Analizado.Ok)?.valor ?: return Resultado.fallo(ErrorNumerico.ParametroInvalido("ecuación", "no se puede leer el lado izquierdo"))
        val rhs = (Simbolico.leer(partes[1]) as? Analizado.Ok)?.valor ?: return Resultado.fallo(ErrorNumerico.ParametroInvalido("ecuación", "no se puede leer el lado derecho"))
        return try {
            resolverExpr(Expr.resta(lhs, rhs), tVar, yVar, orden, t0, valores, ctx)
        } catch (f: Fallido) {
            Resultado.fallo(ErrorNumerico.ProblemaIncompatible(f.mensaje))
        }
    }

    private fun simp(e: Expr, sup: Supuestos = Supuestos()) = Simbolico.simplificar(e, sup, Simplificador.reglas(ModoAngulo.RADIANES)).expr

    private fun derivar(e: Expr, v: String, ctx: ContextoCalculo, sup: Supuestos = Supuestos()): Expr =
        (Derivar.derivar(e, v, 1, sup, ModoAngulo.RADIANES, null, ctx) as? Resultado.Exito)?.valor?.resultado ?: throw Fallido("no se puede derivar ${Simbolico.aTexto(e)}")

    private fun resolverExpr(E: Expr, t: String, y: String, n: Int, t0: Double?, valores: List<Double>, ctx: ContextoCalculo): Resultado<SolucionEdoExacta> {
        val simbolosY = (0..n).map { derivSym(y, it) }
        // linealidad: E = Σ aₖ·y⁽ᵏ⁾ − g con aₖ sin y
        val a = simbolosY.map { simp(derivar(E, it, ctx)) }
        if (a.any { ak -> Simbolico.simbolos(ak).any { it in simbolosY } }) throw Fallido("la ecuación no es lineal en $y y sus derivadas: solo se resuelven exactamente las lineales")
        var sinY = E
        for (s in simbolosY) sinY = Simbolico.sustituir(sinY, s, Expr.CERO)
        val g = simp(Expr.neg(sinY))
        if (a[n] == Expr.CERO) throw Fallido("el coeficiente de la derivada de mayor orden es 0")
        val otros = Simbolico.simbolos(E) - simbolosY.toSet() - t
        if (otros.isNotEmpty()) throw Fallido("aparecen símbolos sin valor: ${otros.joinToString()} (define sus valores o escríbelos como números)")
        val constantes = a.all { !Simbolico.simbolos(it).contains(t) && it is Expr.Num }
        val tSym = Expr.Sym(t)
        val avisos = ArrayList<Aviso>()
        var supuestos = Supuestos()
        val (base, forzada, metodo) = when {
            constantes -> coeficientesConstantes(a.map { (it as Expr.Num).v }, g, tSym, t)
            n == 1 -> {
                val r = factorIntegrante(a[0], a[1], g, t, ctx, Supuestos())
                    ?: factorIntegrante(a[0], a[1], g, t, ctx, Supuestos(positivos = setOf(t)))?.also { supuestos = Supuestos(positivos = setOf(t)); avisos.add(Aviso(CodigoAviso.GENERAL, "la solución vale para $t > 0 (aparecen logaritmos de $t)")) }
                    ?: throw Fallido("no se encuentra la primitiva del factor integrante (27B)")
                r
            }
            else -> throw Fallido("solo se resuelven exactamente las de coeficientes constantes (y las de primer orden): los coeficientes dependen de $t")
        }
        val cs = base.indices.map { Expr.Sym("C${it + 1}") }
        val general = simp(Expr.suma(base.indices.map { Expr.prod(cs[it], base[it]) } + listOfNotNull(forzada)), supuestos)
        // condiciones iniciales
        var particular: Expr? = null
        if (t0 != null) {
            val t0r = Racional.leer(textoDouble(t0)) ?: Racional.deDouble(t0)
            val pt = Expr.Num(t0r)
            fun derivadas(e: Expr): List<Expr> { val l = ArrayList<Expr>(); var d = e; repeat(n) { l.add(simp(Simbolico.sustituir(d, t, pt), supuestos)); d = derivar(d, t, ctx, supuestos) }; return l }
            val phi = base.map { derivadas(it) } // phi[i][k]
            val yp = forzada?.let { derivadas(it) }
            val m = Array(n) { k -> Array(n) { i -> phi[i][k] } }
            val b = Array(n) { k -> simp(Expr.resta(Expr.Num(Racional.leer(valores[k].toString()) ?: Racional.deDouble(valores[k])), yp?.get(k) ?: Expr.CERO), supuestos) }
            val c = resolverSistema(m, b, supuestos)
            particular = simp(Expr.suma(base.indices.map { Expr.prod(c[it], base[it]) } + listOfNotNull(forzada)), supuestos)
        }
        // comprobación: sustituir en la ecuación y en las condiciones
        val residuo = sustituirEnEcuacion(E, simbolosY, general, t, ctx, supuestos)
        val okEc = Equivalencia.comprobar(residuo, Expr.CERO, supuestos).equivalentes
        var okCi = true
        var disc = 0.0
        if (particular != null && t0 != null) {
            var d: Expr = particular
            for (k in 0 until n) {
                val v = evaluar(d, t, t0)
                val e = abs(v - valores[k]) / max(1.0, abs(valores[k]))
                disc = max(disc, e)
                if (!(e <= 1e-10)) okCi = false
                d = derivar(d, t, ctx, supuestos)
            }
        }
        val ok = okEc && okCi
        return Resultado.exito(
            SolucionEdoExacta(n, base, forzada, general, particular, metodo), CriterioParada.MetodoDirecto, MetodoId.EDO_EXACTA, avisos = avisos,
            comprobacion = Comprobacion("sustituida en la ecuación" + (if (particular != null) " y en las condiciones iniciales" else ""), ok, if (okEc) disc else 1.0),
        )
    }

    private fun evaluar(e: Expr, t: String, x: Double): Double {
        val f = (CompiladorReal.compilar(Simbolico.aTexto(e), listOf(t), Contexto()) as? Analizado.Ok)?.valor ?: return Double.NaN
        return f.evaluar(doubleArrayOf(x))
    }

    private fun sustituirEnEcuacion(E: Expr, simbolosY: List<String>, sol: Expr, t: String, ctx: ContextoCalculo, sup: Supuestos): Expr {
        var r = E
        var d = sol
        for (s in simbolosY) { r = Simbolico.sustituir(r, s, d); d = derivar(d, t, ctx, sup) }
        return simp(r, sup)
    }

    /** Gauss con pivote elegido por su valor numérico, en el árbol simbólico. */
    private fun resolverSistema(m: Array<Array<Expr>>, b: Array<Expr>, sup: Supuestos): List<Expr> {
        val n = b.size
        fun valor(e: Expr): Double = (CompiladorReal.compilar(Simbolico.aTexto(e), emptyList(), Contexto()) as? Analizado.Ok)?.valor?.evaluar(DoubleArray(0)) ?: Double.NaN
        for (col in 0 until n) {
            val piv = (col until n).maxByOrNull { abs(valor(m[it][col])).takeIf { v -> v.isFinite() } ?: 0.0 }!!
            if (!(abs(valor(m[piv][col])) > 1e-300)) throw Fallido("las condiciones iniciales no determinan las constantes (wronskiano nulo en t0)")
            if (piv != col) { val tm = m[piv]; m[piv] = m[col]; m[col] = tm; val tb = b[piv]; b[piv] = b[col]; b[col] = tb }
            for (r in col + 1 until n) {
                val f = simp(Expr.div(m[r][col], m[col][col]), sup)
                if (f == Expr.CERO) continue
                for (k in col until n) m[r][k] = simp(Expr.resta(m[r][k], Expr.prod(f, m[col][k])), sup)
                b[r] = simp(Expr.resta(b[r], Expr.prod(f, b[col])), sup)
            }
        }
        val x = Array<Expr>(n) { Expr.CERO }
        for (r in n - 1 downTo 0) {
            var s = b[r]
            for (k in r + 1 until n) s = Expr.resta(s, Expr.prod(m[r][k], x[k]))
            x[r] = simp(Expr.div(s, m[r][r]), sup)
        }
        return x.toList()
    }

    // ---------- coeficientes constantes ----------

    private fun e(exp: Expr) = Expr.pot(Expr.E, exp)
    private fun f(nombre: String, u: Expr) = Expr.`fun`(nombre, listOf(u))
    private fun q(p: Long, d: Long = 1) = Racional(BigInteger.valueOf(p), BigInteger.valueOf(d))

    private fun coeficientesConstantes(a: List<Racional>, g: Expr, tSym: Expr, t: String): Triple<List<Expr>, Expr?, String> {
        val p = Polinomio(a) // p(r) = Σ aₖ rᵏ
        val fac = AlgebraPolinomios.factorizar(p)
        val base = ArrayList<Expr>()
        for ((fa, mult) in fac.factores) {
            val bases = when (fa.grado) {
                1 -> listOf(e(Expr.prod(Expr.Num(-fa[0]), tSym)))
                2 -> {
                    val alfa = -fa[1] / Racional.de(2)
                    val d = fa[1] * fa[1] / Racional.de(4) - fa[0] // (raíz − α)² = d
                    val ea = if (alfa.esCero) Expr.UNO else e(Expr.prod(Expr.Num(alfa), tSym))
                    val raiz = Expr.pot(Expr.Num(if (d.signo > 0) d else -d), Expr.Num(q(1, 2)))
                    if (d.signo > 0) listOf(e(Expr.prod(Expr.suma(Expr.Num(alfa), raiz), tSym)), e(Expr.prod(Expr.resta(Expr.Num(alfa), raiz), tSym)))
                    else listOf(Expr.prod(ea, f("cos", Expr.prod(raiz, tSym))), Expr.prod(ea, f("sin", Expr.prod(raiz, tSym))))
                }
                else -> throw Fallido("el polinomio característico tiene un factor irreducible de grado ${fa.grado}: sus raíces no se escriben exactamente")
            }
            for (j in 0 until mult) for (b0 in bases) base.add(if (j == 0) b0 else Expr.prod(Expr.pot(tSym, Expr.num(j.toLong())), b0))
        }
        val forzada = if (g == Expr.CERO) null else particularIndeterminados(p, g, tSym, t)
        return Triple(base, forzada, if (forzada == null) "polinomio característico" else "polinomio característico y coeficientes indeterminados")
    }

    /** El forzamiento como Σ claves (a, b ≥ 0) → F(t) complejo, con P cos bt + Q sin bt = Re((P − iQ)e^(ibt)). */
    private fun terminosForzamiento(g: Expr, t: String): Map<Pair<Racional, Racional>, Array<Cq>> {
        val r = LinkedHashMap<Pair<Racional, Racional>, Array<Cq>>()
        val ge = Simbolico.expandir(g)
        val terminos = if (ge is Expr.Suma) ge.terminos else listOf(ge)
        for (term in terminos) {
            var coef = Racional.UNO; var k = 0; var aa = Racional.CERO; var bb = Racional.CERO; var trig = 0 // 0: ninguna, 1: cos, 2: sin
            val factores = if (term is Expr.Prod) term.factores else listOf(term)
            for (fac in factores) {
                when {
                    fac is Expr.Num -> coef *= fac.v
                    fac is Expr.Sym && fac.nombre == t -> k += 1
                    fac is Expr.Pot && fac.base == Expr.Sym(t) && (fac.exp as? Expr.Num)?.v?.let { it.esEntero && it.signo > 0 } == true -> k += fac.exp.v.p.toInt()
                    fac is Expr.Pot && fac.base == Expr.E -> {
                        val pl = Polinomio.de(fac.exp, t) ?: throw Fallido("forzamiento no cubierto: ${Simbolico.aTexto(fac)}")
                        if (pl.grado != 1 || !pl[0].esCero) throw Fallido("forzamiento no cubierto: ${Simbolico.aTexto(fac)} (se admite e^(a·t))")
                        aa += pl[1]
                    }
                    fac is Expr.Fun && (fac.nombre == "cos" || fac.nombre == "sin") && trig == 0 -> {
                        val pl = Polinomio.de(fac.args[0], t) ?: throw Fallido("forzamiento no cubierto: ${Simbolico.aTexto(fac)}")
                        if (pl.grado != 1 || !pl[0].esCero) throw Fallido("forzamiento no cubierto: ${Simbolico.aTexto(fac)} (se admite cos(b·t) y sin(b·t))")
                        bb = pl[1]; trig = if (fac.nombre == "cos") 1 else 2
                    }
                    else -> throw Fallido("forzamiento no cubierto por los coeficientes indeterminados: ${Simbolico.aTexto(fac)}")
                }
            }
            // b < 0: cos(−bt) = cos bt, sin(−bt) = −sin bt
            if (bb.signo < 0) { bb = -bb; if (trig == 2) coef = -coef }
            val clave = aa to bb
            val arr = r.getOrPut(clave) { Array(21) { Cq.CERO } }
            if (k > 20) throw Fallido("grado del forzamiento > 20")
            val c = when { trig == 2 -> Cq(Racional.CERO, -coef); else -> Cq.de(coef) } // sin → −i
            arr[k] = arr[k] + c
        }
        return r
    }

    private fun particularIndeterminados(p: Polinomio, g: Expr, tSym: Expr, t: String): Expr {
        val partes = ArrayList<Expr>()
        val n = p.grado
        for ((clave, F) in terminosForzamiento(g, t)) {
            val (aa, bb) = clave
            val lambda = Cq(aa, bb)
            // cₖ = p⁽ᵏ⁾(λ)/k!
            val c = ArrayList<Cq>()
            var dp = p
            var fact = Racional.UNO
            for (k in 0..n) {
                if (k > 0) fact *= Racional.de(k.toLong())
                c.add(evaluarC(dp, lambda) / Cq.de(fact))
                dp = dp.derivada()
            }
            val s = c.indexOfFirst { !it.esCero }
            val d = F.indexOfLast { !it.esCero }
            if (d < 0) continue
            // A[i][j] = coeficiente de tⁱ en M[t^(s+j)] = Σₖ cₖ·(s+j)!/(s+j−k)!·t^(s+j−k)
            val A = Array(d + 1) { Array(d + 1) { Cq.CERO } }
            for (j in 0..d) for (k in 0..n) {
                val pot = s + j - k
                if (pot < 0 || pot > d) continue
                var ff = Racional.UNO
                for (m in 0 until k) ff *= Racional.de((s + j - m).toLong())
                A[pot][j] = A[pot][j] + c[k] * Cq.de(ff)
            }
            // sustitución hacia atrás (A triangular superior con diagonal c_s·(s+j)!/j!)
            val R = Array(d + 1) { Cq.CERO }
            for (i in d downTo 0) {
                var acc = F[i]
                for (j in i + 1..d) acc -= A[i][j] * R[j]
                R[i] = acc / A[i][i]
            }
            val re = Polinomio(List(d + 1) { R[it].re })
            val im = Polinomio(List(d + 1) { R[it].im })
            val ts = if (s == 0) Expr.UNO else Expr.pot(tSym, Expr.num(s.toLong()))
            val ea = if (aa.esCero) Expr.UNO else e(Expr.prod(Expr.Num(aa), tSym))
            if (bb.esCero) partes.add(Expr.prod(ea, ts, re.aExpr(tSym)))
            else {
                val bt = Expr.prod(Expr.Num(bb), tSym)
                partes.add(Expr.prod(ea, ts, Expr.resta(Expr.prod(re.aExpr(tSym), f("cos", bt)), Expr.prod(im.aExpr(tSym), f("sin", bt)))))
            }
        }
        return Simbolico.expandir(Expr.suma(partes))
    }

    private fun evaluarC(p: Polinomio, x: Cq): Cq = p.coef.foldRight(Cq.CERO) { a, acc -> acc * x + Cq.de(a) }

    // ---------- primer orden ----------

    private fun factorIntegrante(a0: Expr, a1: Expr, g: Expr, t: String, ctx: ContextoCalculo, sup: Supuestos): Triple<List<Expr>, Expr?, String>? {
        val pE = simp(Expr.div(a0, a1), sup)
        val qE = simp(Expr.div(g, a1), sup)
        val P = (Integrar.integrarExpr(pE, t, sup, ModoAngulo.RADIANES, ctx) as? Resultado.Exito)?.valor?.primitiva ?: return null
        val mu = simp(e(P), sup)
        val inv = simp(e(Expr.neg(P)), sup)
        val forzada = if (qE == Expr.CERO) null else {
            val I = (Integrar.integrarExpr(simp(Expr.prod(mu, qE), sup), t, sup, ModoAngulo.RADIANES, ctx) as? Resultado.Exito)?.valor?.primitiva ?: return null
            simp(Expr.prod(inv, I), sup)
        }
        return Triple(listOf(inv), forzada, "factor integrante μ = ${Simbolico.aTexto(mu)}")
    }
}
