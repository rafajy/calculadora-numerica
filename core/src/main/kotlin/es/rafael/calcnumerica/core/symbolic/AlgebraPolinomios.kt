package es.rafael.calcnumerica.core.symbolic

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.linalg.Racional
import es.rafael.calcnumerica.core.poly.RaicesPolinomio
import java.math.BigInteger
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sqrt
import es.rafael.calcnumerica.core.poly.Polinomio as PolinomioNumerico

/** Un término A(x)/q(x)ᵏ de las fracciones simples, con grado(A) < grado(q). */
data class TerminoSimple(val numerador: Polinomio, val factor: Polinomio, val potencia: Int)

/** P/Q = [parteEntera] + Σ [terminos]; [numerador] y [denominador] son los originales (reducidos). */
class FraccionesSimples internal constructor(val numerador: Polinomio, val denominador: Polinomio, val parteEntera: Polinomio, val terminos: List<TerminoSimple>) : ConSalidas {
    /** Recompone la suma como una sola fracción (numerador, denominador mónico). */
    fun recomponer(): Pair<Polinomio, Polinomio> {
        var n = parteEntera
        var d = Polinomio.UNO
        for (t in terminos) {
            var qk = Polinomio.UNO
            repeat(t.potencia) { qk *= t.factor }
            n = n * qk + t.numerador * d
            d *= qk
        }
        val g = Polinomio.mcd(n, d)
        val nn = n.dividir(g).first
        val dd = d.dividir(g).first
        return nn.por(Racional.UNO / dd.principal) to dd.monico()
    }

    override fun salidas(): List<Salida> = listOf(
        Salida("términos", Valor.Escalar(terminos.size.toDouble())),
        Salida("parte entera", Valor.Vector(DoubleArray(maxOf(parteEntera.coef.size, 1)) { parteEntera[it].aDouble() })),
    )
}

/** La factorización como resultado: [f] y su [texto]. */
class FactorizacionExacta internal constructor(val f: FactorizacionPoli, val texto: String) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(
        Salida("contenido", Valor.Escalar(f.contenido.aDouble())),
        Salida("factores", Valor.Tabla(listOf("grado", "multiplicidad"), f.factores.map { doubleArrayOf(it.first.grado.toDouble(), it.second.toDouble()) }.ifEmpty { listOf(doubleArrayOf(0.0, 0.0)) })),
    )
}

/** mcd, mcm y Bézout s·a + t·b = mcd. */
class McdPolinomios internal constructor(val mcd: Polinomio, val mcm: Polinomio, val s: Polinomio, val t: Polinomio) : ConSalidas {
    private fun v(p: Polinomio) = Valor.Vector(DoubleArray(maxOf(p.coef.size, 1)) { p[it].aDouble() })
    override fun salidas(): List<Salida> = listOf(Salida("mcd (coeficientes)", v(mcd)), Salida("mcm (coeficientes)", v(mcm)))
}

/** Una raíz: su [texto] exacto (o decimal si no lo es), su valor y si es [exacta]. */
data class RaizExacta(val texto: String, val re: Double, val im: Double, val exacta: Boolean, val multiplicidad: Int = 1)

class RaicesExactas internal constructor(val raices: List<RaizExacta>, /** máx |raíz exacta − raíz numérica de la 17B| */ val comprobacion: Double) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(
        if (raices.all { it.im == 0.0 }) Salida("raíces", Valor.Vector(raices.map { it.re }.toDoubleArray()))
        else Salida("raíces", Valor.VectorComplejo(raices.map { it.re }.toDoubleArray(), raices.map { it.im }.toDoubleArray())),
    )
}

/**
 * **Álgebra exacta de polinomios sobre ℚ** (fase 27A, PM13; von zur Gathen y Gerhard, *Modern Computer Algebra*, 3.ª ed., caps. 3, 14 y 15;
 * Geddes, Czapor y Labahn, *Algorithms for Computer Algebra*, cap. 6):
 * - factorización: libre de cuadrados (Yun) y raíces racionales (22B), y después factores de grado ≥ 2 buscados entre los productos de grupos de
 *   raíces numéricas (17B) conjugadas, con los coeficientes redondeados a racionales: un candidato solo se acepta si DIVIDE EXACTAMENTE (así un
 *   factor nunca es falso; como mucho alguno queda sin partir, y se dice);
 * - mcd, mcm y Euclides extendido (Bézout);
 * - fracciones simples por Bézout entre los factores del denominador y desarrollo de cada numerador en potencias de su factor;
 * - raíces exactas de los factores de grado 1 y 2 (racionales, con radicales y complejas), comparadas con las numéricas.
 */
object AlgebraPolinomios {
    private const val MAX_GRADO_BUSQUEDA = 12
    private const val MAX_DENOMINADOR = 1_000_000L

    // ---------- mcd y Bézout ----------

    fun mcd(a: Polinomio, b: Polinomio): Polinomio = Polinomio.mcd(a, b)

    fun mcm(a: Polinomio, b: Polinomio): Polinomio {
        if (a.esCero || b.esCero) return Polinomio.CERO
        return (a * b).dividir(mcd(a, b)).first.monico()
    }

    /** (g, s, t) con s·a + t·b = g = mcd(a, b) mónico. */
    fun euclidesExtendido(a: Polinomio, b: Polinomio): Triple<Polinomio, Polinomio, Polinomio> {
        var r0 = a; var r1 = b
        var s0 = Polinomio.UNO; var s1 = Polinomio.CERO
        var t0 = Polinomio.CERO; var t1 = Polinomio.UNO
        while (!r1.esCero) {
            val (q, r) = r0.dividir(r1)
            r0 = r1; r1 = r
            val ns = s0 - q * s1; s0 = s1; s1 = ns
            val nt = t0 - q * t1; t0 = t1; t1 = nt
        }
        if (r0.esCero) return Triple(Polinomio.CERO, Polinomio.CERO, Polinomio.CERO)
        val k = Racional.UNO / r0.principal
        return Triple(r0.por(k), s0.por(k), t0.por(k))
    }

    // ---------- factorización ----------

    /** La factorización sobre ℚ: contenido · Π factorᵢ^mᵢ (mónicos). */
    fun factorizar(p: Polinomio): FactorizacionPoli {
        val base = Factorizar.factorizar(p)
        val factores = ArrayList<Pair<Polinomio, Int>>()
        for ((f, m) in base.factores) for (g in partir(f)) factores.add(g to m)
        val orden = factores.groupBy { it.first }.map { (g, l) -> g to l.sumOf { it.second } }
            .sortedWith(compareBy<Pair<Polinomio, Int>>({ it.first.grado }, { -it.second }).thenComparator { x, y -> comparar(x.first, y.first) })
        return FactorizacionPoli(base.contenido, orden)
    }

    private fun comparar(a: Polinomio, b: Polinomio): Int {
        for (i in a.coef.indices.reversed()) { val c = a[i].compareTo(b[i]); if (c != 0) return c }
        return 0
    }

    /** La factorización como resultado del módulo, comprobada al recomponerla. */
    fun factorizarResultado(p: Polinomio, v: String = "x"): Resultado<FactorizacionExacta> {
        if (p.esCero) return Resultado.fallo(ErrorNumerico.ParametroInvalido("polinomio", "el polinomio 0 no se factoriza"))
        if (p.grado > 60) return Resultado.fallo(ErrorNumerico.ParametroInvalido("polinomio", "grado ≤ 60"))
        val f = factorizar(p)
        val rec = f.factores.fold(Polinomio(listOf(f.contenido))) { acc, (g, m) -> var a = acc; repeat(m) { a *= g }; a }
        val avisos = if (f.factores.any { it.first.grado > MAX_GRADO_BUSQUEDA }) listOf(Aviso(CodigoAviso.GENERAL, "los factores de grado > $MAX_GRADO_BUSQUEDA no se intentan partir: pueden no ser irreducibles")) else emptyList()
        return Resultado.exito(
            FactorizacionExacta(f, texto(f, v)), CriterioParada.MetodoDirecto, MetodoId.POLI_FACTORIZAR_EXACTO, avisos = avisos,
            comprobacion = Comprobacion("recomponer los factores da el polinomio exacto", rec == p, if (rec == p) 0.0 else 1.0),
        )
    }

    fun mcdResultado(a: Polinomio, b: Polinomio): Resultado<McdPolinomios> {
        if (a.esCero && b.esCero) return Resultado.fallo(ErrorNumerico.ParametroInvalido("polinomios", "los dos son 0"))
        val (g, s, t) = euclidesExtendido(a, b)
        val ok = s * a + t * b == g
        return Resultado.exito(McdPolinomios(g, mcm(a, b), s, t), CriterioParada.MetodoDirecto, MetodoId.POLI_MCD, comprobacion = Comprobacion("s·a + t·b = mcd (Bézout)", ok, if (ok) 0.0 else 1.0))
    }

    /** ¿Es irreducible sobre ℚ (con la búsqueda de factores hasta grado [MAX_GRADO_BUSQUEDA])? */
    fun irreducible(p: Polinomio): Boolean {
        if (p.grado < 1) return false
        val f = factorizar(p)
        return f.factores.size == 1 && f.factores[0].second == 1
    }

    /** Un factor mónico sin raíces racionales ni cuadrados, partido en factores de grado ≥ 2 si los hay. */
    private fun partir(f: Polinomio): List<Polinomio> {
        if (f.grado < 4 || f.grado > MAX_GRADO_BUSQUEDA) return listOf(f)
        val raices = raicesNumericas(f) ?: return listOf(f)
        val n = raices.size
        // grupos de tamaño k = 2 … n/2 cerrados por conjugación
        for (k in 2..n / 2) {
            for (grupo in combinaciones(n, k)) {
                val cand = candidato(grupo.map { raices[it] }) ?: continue
                val (q, r) = f.dividir(cand)
                if (r.esCero) return partir(cand) + partir(q.monico())
            }
        }
        return listOf(f)
    }

    private fun raicesNumericas(f: Polinomio): List<Pair<Double, Double>>? {
        val num = PolinomioNumerico.de(DoubleArray(f.coef.size) { f[it].aDouble() })
        val r = RaicesPolinomio.calcular(num) as? Resultado.Exito ?: return null
        return r.valor.re.indices.map { r.valor.re[it] to r.valor.im[it] }
    }

    private fun combinaciones(n: Int, k: Int): Sequence<List<Int>> = sequence {
        val idx = IntArray(k) { it }
        while (true) {
            yield(idx.toList())
            var i = k - 1
            while (i >= 0 && idx[i] == n - k + i) i--
            if (i < 0) break
            idx[i]++
            for (j in i + 1 until k) idx[j] = idx[j - 1] + 1
        }
    }

    /** El polinomio mónico de raíces [rs] con los coeficientes redondeados a racionales, o null si no es real. */
    private fun candidato(rs: List<Pair<Double, Double>>): Polinomio? {
        var cr = doubleArrayOf(1.0); var ci = doubleArrayOf(0.0)
        for ((a, b) in rs) {
            val nr = DoubleArray(cr.size + 1); val ni = DoubleArray(cr.size + 1)
            for (j in cr.indices) {
                nr[j + 1] += cr[j]; ni[j + 1] += ci[j]
                nr[j] -= a * cr[j] - b * ci[j]; ni[j] -= a * ci[j] + b * cr[j]
            }
            cr = nr; ci = ni
        }
        val escala = cr.maxOf { abs(it) }.coerceAtLeast(1.0)
        if (ci.any { abs(it) > 1e-6 * escala }) return null
        val c = cr.map { racionalCercano(it) ?: return null }
        return Polinomio(c)
    }

    /** El racional de denominador ≤ 10⁶ más cercano a [x] por fracciones continuas (null si no está cerca de ninguno). */
    internal fun racionalCercano(x: Double): Racional? {
        if (!x.isFinite() || abs(x) > 1e12) return null
        var h0 = 0L; var h1 = 1L; var k0 = 1L; var k1 = 0L
        var y = x
        for (it in 0 until 40) {
            val a = floor(y)
            val h2 = a.toLong() * h1 + h0; val k2 = a.toLong() * k1 + k0
            if (k2 > MAX_DENOMINADOR) break
            h0 = h1; h1 = h2; k0 = k1; k1 = k2
            if (abs(h1.toDouble() / k1 - x) <= 1e-9 * maxOf(1.0, abs(x))) return Racional(BigInteger.valueOf(h1), BigInteger.valueOf(k1))
            val fr = y - a
            if (fr < 1e-15) break
            y = 1 / fr
        }
        return if (k1 != 0L && abs(h1.toDouble() / k1 - x) <= 1e-9 * maxOf(1.0, abs(x))) Racional(BigInteger.valueOf(h1), BigInteger.valueOf(k1)) else null
    }

    // ---------- fracciones simples ----------

    fun fraccionesSimples(num: Polinomio, den: Polinomio): Resultado<FraccionesSimples> {
        if (den.esCero) return Resultado.fallo(ErrorNumerico.ParametroInvalido("denominador", "no puede ser el polinomio 0"))
        if (den.grado > 40) return Resultado.fallo(ErrorNumerico.ParametroInvalido("denominador", "grado ≤ 40"))
        // reducir
        val g = mcd(num, den)
        val n0 = if (g.grado >= 1) num.dividir(g).first else num
        val d0 = if (g.grado >= 1) den.dividir(g).first else den
        val (entera, resto) = n0.dividir(d0)
        val fac = factorizar(d0)
        // R/(c·Π Fᵢ): partir por Bézout
        var r = resto.por(Racional.UNO / fac.contenido)
        val potencias = fac.factores.map { (q, m) -> var a = Polinomio.UNO; repeat(m) { a *= q }; a }
        val terminos = ArrayList<TerminoSimple>()
        for (i in fac.factores.indices) {
            if (r.esCero) break
            val fi = potencias[i]
            val resto2 = potencias.drop(i + 1).fold(Polinomio.UNO) { a, b -> a * b }
            val ai: Polinomio
            if (resto2.grado < 1) { ai = r; r = Polinomio.CERO }
            else {
                val (_, s, t) = euclidesExtendido(fi, resto2) // s·Fi + t·resto = 1
                ai = (r * t).dividir(fi).second
                r = (r * s).dividir(resto2).second
            }
            // Ai/q^m = Σ cⱼ/q^(m−j): Ai = c₀ + q(c₁ + q(c₂ + …))
            val (q, m) = fac.factores[i]
            var a = ai
            var j = 0
            while (!a.esCero && j < m) {
                val (cociente, c) = a.dividir(q)
                if (!c.esCero) terminos.add(TerminoSimple(c, q, m - j))
                a = cociente; j++
            }
        }
        val fs = FraccionesSimples(n0, d0, entera, terminos.sortedWith(compareBy<TerminoSimple>({ it.factor.grado }).thenComparator { x, y -> comparar(x.factor, y.factor) }.thenBy { it.potencia }))
        val (rn, rd) = fs.recomponer()
        val ok = rn to rd == n0.por(Racional.UNO / d0.principal) to d0.monico()
        return Resultado.exito(fs, CriterioParada.MetodoDirecto, MetodoId.POLI_FRACCIONES_SIMPLES, comprobacion = Comprobacion("recomponer la suma da la fracción original exacta", ok, if (ok) 0.0 else 1.0))
    }

    // ---------- raíces exactas ----------

    /** √(r) como texto simplificado: a√b/c (b libre de cuadrados), o null si r < 0. */
    private fun raizTexto(r: Racional): String? {
        if (r.signo < 0) return null
        // √(p/q) = √(p·q)/q
        val n = r.p * r.q
        var a = BigInteger.ONE; var b = n
        var k = BigInteger.valueOf(2)
        while (k * k <= b && k < BigInteger.valueOf(100_000)) {
            val kk = k * k
            while (b.mod(kk).signum() == 0) { b /= kk; a *= k }
            k += BigInteger.ONE
        }
        val g = a.gcd(r.q)
        val num = a / g; val den = r.q / g
        val base = if (b == BigInteger.ONE) "$num" else (if (num == BigInteger.ONE) "√$b" else "$num√$b")
        return if (den == BigInteger.ONE) base else "$base/$den"
    }

    private fun rTexto(r: Racional) = r.toString().replace("-", "−")

    fun raicesExactas(p: Polinomio): Resultado<RaicesExactas> {
        if (p.grado < 1) return Resultado.fallo(ErrorNumerico.ParametroInvalido("polinomio", "grado ≥ 1"))
        val f = factorizar(p)
        val raices = ArrayList<RaizExacta>()
        var hayNumericas = false
        for ((q, m) in f.factores) {
            when (q.grado) {
                1 -> { val x = -q[0]; raices.add(RaizExacta(rTexto(x), x.aDouble(), 0.0, true, m)) }
                2 -> {
                    // x² + bx + c: (−b ± √(b² − 4c))/2
                    val b = q[1]; val c = q[0]
                    val disc = b * b - Racional.de(4) * c
                    val centro = -b / Racional.de(2)
                    val mitad = disc / Racional.de(4) // (√disc/2)² = disc/4
                    val ct = if (centro.esCero) "" else rTexto(centro)
                    if (disc.signo >= 0) {
                        val s = raizTexto(mitad)!!
                        val v = sqrt(mitad.aDouble())
                        raices.add(RaizExacta(if (ct.isEmpty()) s else "$ct + $s", centro.aDouble() + v, 0.0, true, m))
                        raices.add(RaizExacta(if (ct.isEmpty()) "−$s" else "$ct − $s", centro.aDouble() - v, 0.0, true, m))
                    } else {
                        val s = raizTexto(-mitad)!!
                        val v = sqrt((-mitad).aDouble())
                        val si = if (s.contains('/') || s.contains('√') && s.length > 2) "($s)i" else "${s}i"
                        raices.add(RaizExacta(if (ct.isEmpty()) si else "$ct + $si", centro.aDouble(), v, true, m))
                        raices.add(RaizExacta(if (ct.isEmpty()) "−$si" else "$ct − $si", centro.aDouble(), -v, true, m))
                    }
                }
                else -> {
                    hayNumericas = true
                    for ((a, b) in raicesNumericas(q).orEmpty()) {
                        val t = if (b == 0.0) "%.15g".formatearRaiz(a) else "%.15g %s %.15gi".formatearRaiz(a, if (b < 0) "−" else "+", abs(b))
                        raices.add(RaizExacta(t.replace('.', ',').replace("-", "−"), a, b, false, m))
                    }
                }
            }
        }
        raices.sortWith(compareBy({ it.re }, { it.im }))
        // comparación con las raíces numéricas del polinomio original (17B)
        val num = raicesNumericas(p.monico()).orEmpty()
        val dif = raices.filter { it.exacta }.maxOfOrNull { r -> num.minOf { hypot(it.first - r.re, it.second - r.im) } } ?: 0.0
        val avisos = if (hayNumericas) listOf(Aviso(CodigoAviso.GENERAL, "hay factores irreducibles de grado ≥ 3: sus raíces se dan solo en forma numérica")) else emptyList()
        return Resultado.exito(RaicesExactas(raices, dif), CriterioParada.MetodoDirecto, MetodoId.POLI_RAICES_EXACTAS, avisos = avisos)
    }

    // ---------- lectura ----------

    /** (numerador, denominador) de una expresión racional en [v] escrita en el lenguaje, o null si no lo es. */
    fun leerFraccion(texto: String, v: String): Pair<Polinomio, Polinomio>? {
        val e = (Simbolico.leer(texto) as? Analizado.Ok)?.valor ?: return null
        val (n, d) = fraccion(e, v) ?: return null
        if (d.esCero) return null
        val g = mcd(n, d)
        val nn = if (g.grado >= 1) n.dividir(g).first else n
        val dd = if (g.grado >= 1) d.dividir(g).first else d
        val k = Racional.UNO / dd.principal
        return nn.por(k) to dd.por(k)
    }

    internal fun fraccion(e: Expr, v: String): Pair<Polinomio, Polinomio>? = when (e) {
        is Expr.Num -> Polinomio(listOf(e.v)) to Polinomio.UNO
        is Expr.Sym -> if (e.nombre == v) Polinomio.X to Polinomio.UNO else null
        is Expr.Suma -> e.terminos.fold<Expr, Pair<Polinomio, Polinomio>?>(Polinomio.CERO to Polinomio.UNO) { acc, t ->
            acc?.let { (an, ad) -> fraccion(t, v)?.let { (bn, bd) -> (an * bd + bn * ad) to (ad * bd) } }
        }
        is Expr.Prod -> e.factores.fold<Expr, Pair<Polinomio, Polinomio>?>(Polinomio.UNO to Polinomio.UNO) { acc, t ->
            acc?.let { (an, ad) -> fraccion(t, v)?.let { (bn, bd) -> (an * bn) to (ad * bd) } }
        }
        is Expr.Pot -> {
            val k = (e.exp as? Expr.Num)?.v
            if (k == null || !k.esEntero || k.p.abs() > BigInteger.valueOf(200)) null
            else fraccion(e.base, v)?.let { (bn, bd) ->
                var pn = Polinomio.UNO; var pd = Polinomio.UNO
                repeat(k.p.abs().toInt()) { pn *= bn; pd *= bd }
                if (k.signo >= 0) pn to pd else pd to pn
            }
        }
        else -> null
    }

    /** El texto de un polinomio en [v] (como el lenguaje de la calculadora). */
    fun texto(p: Polinomio, v: String = "x"): String = Simbolico.aTexto(p.aExpr(Expr.Sym(v)))

    /** El texto de una factorización: «3·(x − 1)²·(x² + 1)». */
    fun texto(f: FactorizacionPoli, v: String = "x"): String {
        val partes = ArrayList<String>()
        if (f.contenido != Racional.UNO || f.factores.isEmpty()) partes.add(f.contenido.toString())
        for ((g, m) in f.factores) {
            val t = texto(g, v)
            val conPar = if (f.factores.size > 1 || m > 1 || partes.isNotEmpty()) "($t)" else t
            partes.add(if (m == 1) conPar else "$conPar^$m")
        }
        return partes.joinToString("*")
    }

    /** El texto de las fracciones simples: «1/2/(x - 1) - 1/2/(x + 1)». */
    fun texto(f: FraccionesSimples, v: String = "x"): String {
        val partes = ArrayList<String>()
        if (!f.parteEntera.esCero) partes.add(texto(f.parteEntera, v))
        for (t in f.terminos) {
            val n = texto(t.numerador, v)
            val d = texto(t.factor, v)
            val den = if (t.potencia == 1) "($d)" else "($d)^${t.potencia}"
            partes.add("($n)/$den")
        }
        if (partes.isEmpty()) return "0"
        return partes.joinToString(" + ").replace("+ (-", "- (")
    }
}
