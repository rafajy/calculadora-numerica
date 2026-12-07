package es.rafael.calcnumerica.core.poly

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorEstimado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Residuo
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.linalg.SchurReal
import es.rafael.calcnumerica.core.linalg.contextoPorOmision
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Todas las raíces de un polinomio (fase 17B): [re] e [im] con repetición (cada raíz tantas veces como su multiplicidad) y, aparte, las distintas con su
 * multiplicidad. Ordenadas por parte real y después imaginaria.
 */
class RaicesDePolinomio internal constructor(
    val re: DoubleArray,
    val im: DoubleArray,
    val distintasRe: DoubleArray,
    val distintasIm: DoubleArray,
    val multiplicidades: IntArray,
    /** Los avisos también van en el resultado; aquí, para las pruebas y la interfaz. */
    val avisos: List<Aviso>,
) : ConSalidas {
    val todasReales: Boolean get() = im.all { it == 0.0 }

    private fun vector(r: DoubleArray, i: DoubleArray): Valor = if (i.all { it == 0.0 }) Valor.Vector(r) else Valor.VectorComplejo(r, i)

    override fun salidas(): List<Salida> = listOf(
        Salida("raíces", vector(re, im)),
        Salida("raíces distintas", vector(distintasRe, distintasIm)),
        Salida("multiplicidades", Valor.Vector(DoubleArray(multiplicidades.size) { multiplicidades[it].toDouble() })),
    )

    override fun toString() = "RaicesDePolinomio(${re.size} raíces, ${multiplicidades.size} distintas)"
}

/**
 * Raíces de un polinomio real por los valores propios de su matriz COMPAÑERA (Edelman y Murakami, *Polynomial roots from companion matrix eigenvalues*,
 * Math. Comp. 64, 1995: es lo que hace `roots` de MATLAB), con:
 * - **equilibrado** previo de la compañera (Parlett y Reinsch, 1969, en base 2: no introduce redondeo) y forma de Schur real ([SchurReal]);
 * - **refinado** de cada raíz con unos pasos de Newton sobre el polinomio original (solo se acepta un paso si baja |p|);
 * - **raíces múltiples**: una raíz de multiplicidad m sale partida en m raíces a distancia ≈ ε^(1/m). Las que están a menos de 10⁻³ (relativo) se
 *   agrupan, y el grupo se acepta como raíz múltiple si p, p′, …, p^(m−1) se anulan en su centro dentro del redondeo. El centro de un grupo es preciso
 *   a O(ε) aunque cada raíz suelta no lo sea (Zeng, *Computing multiple roots of inexact polynomials*, Math. Comp. 74, 2005).
 *
 * Las raíces nulas de un factor xᵏ se separan antes y son exactas. Los grados 1 y 2 tienen fórmula (la de segundo grado, en su forma sin cancelación).
 */
object RaicesPolinomio {
    /** Grado máximo (la forma de Schur cuesta O(n³)). */
    const val GRADO_MAXIMO = 400

    private const val EPS = 2.220446049250313e-16

    /** Distancia relativa por debajo de la cual dos raíces son candidatas a ser la misma raíz múltiple. */
    private const val CERCANIA = 1e-3

    fun calcular(p: Polinomio, ctx: ContextoCalculo = contextoPorOmision()): Resultado<RaicesDePolinomio> {
        if (p.esCero) return Resultado.fallo(ErrorNumerico.SinUnicidad("el polinomio nulo se anula en todo x: cualquier número es raíz"))
        if (p.grado == 0) return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("un polinomio constante no nulo no tiene raíces"))
        if (p.grado > GRADO_MAXIMO) return Resultado.fallo(ErrorNumerico.ParametroInvalido("grado", "como máximo $GRADO_MAXIMO (es ${p.grado})"))
        // raíces nulas exactas: el factor xᵏ
        var ceros = 0
        while (p[ceros] == 0.0) ceros++
        val reducido = Polinomio.de(DoubleArray(p.grado + 1 - ceros) { p[it + ceros] })
        val (re, im) = when (reducido.grado) {
            0 -> DoubleArray(0) to DoubleArray(0)
            1 -> doubleArrayOf(-reducido[0] / reducido[1]) to doubleArrayOf(0.0)
            2 -> segundoGrado(reducido[2], reducido[1], reducido[0])
            else -> companera(reducido, ctx) ?: return Resultado.fallo(
                ErrorNumerico.NoConverge(SchurReal.MAX_ITERACIONES_POR_VALOR * reducido.grado, SchurReal.MAX_ITERACIONES_POR_VALOR * reducido.grado, "el QR de la matriz compañera no convergió"),
            )
        }
        ctx.punto()
        // primero se agrupa (con los valores propios tal cual: el centro de un grupo es preciso porque los errores de sus miembros se compensan) y
        // después se refina cada raíz distinta: las simples con Newton sobre p y las de multiplicidad m sobre p^(m−1), donde son simples
        val grupos = agrupar(p, re, im, ceros).map { refinar(p, it) }.sortedWith(compareBy({ it.re }, { it.im }))
        return construir(p, grupos, ceros)
    }

    /** ax² + bx + c = 0 sin cancelación: q = −(b + sign(b)·√Δ)/2, x₁ = q/a, x₂ = c/q; complejas si Δ < 0. Se escala para no desbordar b². */
    private fun segundoGrado(a0: Double, b0: Double, c0: Double): Pair<DoubleArray, DoubleArray> {
        val s = maxOf(abs(a0), abs(b0), abs(c0))
        val a = a0 / s
        val b = b0 / s
        val c = c0 / s
        val disc = b * b - 4 * a * c
        if (disc >= 0) {
            val q = -0.5 * (b + Math.copySign(sqrt(disc), b))
            val x1 = q / a
            val x2 = if (q != 0.0) c / q else -b / a - x1
            return doubleArrayOf(x1, x2) to doubleArrayOf(0.0, 0.0)
        }
        val r = -b / (2 * a)
        val i = sqrt(-disc) / (2 * abs(a))
        return doubleArrayOf(r, r) to doubleArrayOf(-i, i)
    }

    /** Valores propios de la compañera equilibrada del polinomio mónico. */
    private fun companera(p: Polinomio, ctx: ContextoCalculo): Pair<DoubleArray, DoubleArray>? {
        val n = p.grado
        val lider = p[n]
        val m = Array(n) { DoubleArray(n) }
        for (j in 0 until n) m[0][j] = -p[n - 1 - j] / lider
        for (i in 1 until n) m[i][i - 1] = 1.0
        equilibrar(m)
        val datos = DoubleArray(n * n) { m[it / n][it % n] }
        val r = SchurReal.factorizar(Valor.Matriz(n, n, datos), ctx)
        val schur = (r as? Resultado.Exito)?.valor ?: return null
        val v = schur.valores
        return DoubleArray(n) { v.re(it) } to DoubleArray(n) { v.im(it) }
    }

    /**
     * Equilibrado de Parlett y Reinsch (1969) en base 2: D⁻¹·A·D con D diagonal de potencias de 2 que iguala las normas de filas y columnas. Los valores
     * propios no cambian y el QR posterior es mucho más preciso cuando los coeficientes tienen escalas muy distintas.
     */
    private fun equilibrar(a: Array<DoubleArray>) {
        val n = a.size
        var hecho = false
        var vueltas = 0
        while (!hecho && vueltas++ < 200) {
            hecho = true
            for (i in 0 until n) {
                var c = 0.0
                var r = 0.0
                for (j in 0 until n) if (j != i) {
                    c += abs(a[j][i])
                    r += abs(a[i][j])
                }
                if (c == 0.0 || r == 0.0) continue
                val s = c + r
                var f = 1.0
                var g = r / 2
                while (c < g) { f *= 2; c *= 4 }
                g = r * 2
                while (c > g) { f /= 2; c /= 4 }
                if ((c + r) / f < 0.95 * s) {
                    hecho = false
                    for (j in 0 until n) a[i][j] /= f
                    for (j in 0 until n) a[j][i] *= f
                }
            }
        }
    }

    /**
     * Unos pasos de Newton sobre q = p^(m−1) (p si la raíz es simple), en complejo para las no reales; solo se acepta un paso si baja |q|. Una raíz
     * real sigue siendo real.
     */
    private fun refinar(p: Polinomio, g: Grupo): Grupo {
        if (g.re == 0.0 && g.im == 0.0) return g // las nulas exactas del factor xᵏ, o ya exacta
        var q = p
        repeat(g.m - 1) { q = q.derivada() }
        val dq = q.derivada()
        var zr = g.re
        var zi = g.im
        var (fr, fi) = q.evaluarComplejo(zr, zi)
        var f = hypot(fr, fi)
        for (paso in 0 until 6) {
            if (f == 0.0) break
            val (dr, di) = dq.evaluarComplejo(zr, zi)
            val d2 = dr * dr + di * di
            if (d2 == 0.0) break
            val nr = zr - (fr * dr + fi * di) / d2
            val ni = if (g.im == 0.0) 0.0 else zi - (fi * dr - fr * di) / d2
            val (gr, gi) = q.evaluarComplejo(nr, ni)
            val nuevo = hypot(gr, gi)
            if (!(nuevo < f)) break
            zr = nr; zi = ni; fr = gr; fi = gi; f = nuevo
        }
        return Grupo(zr, zi, g.m)
    }

    private class Grupo(val re: Double, val im: Double, val m: Int)

    /** Agrupa las raíces cercanas cuyo centro anula p y sus derivadas (raíz múltiple numérica); las demás quedan sueltas. */
    private fun agrupar(p: Polinomio, re: DoubleArray, im: DoubleArray, ceros: Int): List<Grupo> {
        val n = re.size
        // unión por cercanía relativa
        val padre = IntArray(n) { it }
        fun raiz(i: Int): Int { var x = i; while (padre[x] != x) x = padre[x]; return x }
        for (i in 0 until n) for (j in i + 1 until n) {
            val escala = max(hypot(re[i], im[i]), hypot(re[j], im[j]))
            if (hypot(re[i] - re[j], im[i] - im[j]) <= CERCANIA * escala) padre[raiz(i)] = raiz(j)
        }
        val grupos = ArrayList<Grupo>()
        if (ceros > 0) grupos.add(Grupo(0.0, 0.0, ceros))
        for ((_, miembros) in (0 until n).groupBy { raiz(it) }) {
            if (miembros.size == 1) {
                grupos.add(Grupo(re[miembros[0]], im[miembros[0]], 1))
                continue
            }
            val m = miembros.size
            val cr = miembros.sumOf { re[it] } / m
            var ci = miembros.sumOf { im[it] } / m
            if (abs(ci) <= 1e-12 * hypot(cr, ci)) ci = 0.0
            if (esMultiple(p, cr, ci, m)) grupos.add(Grupo(cr, ci, m))
            else for (k in miembros) grupos.add(Grupo(re[k], im[k], 1))
        }
        return grupos
    }

    /** ¿p, p′, …, p^(m−1) se anulan en c dentro del redondeo (10⁴·n·ε frente a Σ|aₖ^(j)||c|ᵏ)? */
    private fun esMultiple(p: Polinomio, cr: Double, ci: Double, m: Int): Boolean {
        val modulo = hypot(cr, ci)
        var d = p
        val tol = 1e4 * p.grado * EPS
        for (j in 0 until m) {
            val (vr, vi) = d.evaluarComplejo(cr, ci)
            if (hypot(vr, vi) > tol * d.escalaEn(modulo)) return false
            d = d.derivada()
        }
        return true
    }

    private fun construir(p: Polinomio, grupos: List<Grupo>, ceros: Int): Resultado<RaicesDePolinomio> {
        val n = p.grado
        val re = DoubleArray(n)
        val im = DoubleArray(n)
        var k = 0
        for (g in grupos) repeat(g.m) { re[k] = g.re + 0.0; im[k] = g.im + 0.0; k++ } // + 0.0: sin −0
        val avisos = ArrayList<Aviso>()
        var peorAtras = 0.0
        var errAbs = 0.0
        var errRel = 0.0
        var peorCondicion = 0.0
        var raizPeor = 0.0 to 0.0
        val dp = p.derivada()
        for (g in grupos) {
            val modulo = hypot(g.re, g.im)
            val (vr, vi) = p.evaluarComplejo(g.re, g.im)
            val escala = p.escalaEn(modulo)
            if (hypot(vr, vi) > 0.0) peorAtras = max(peorAtras, hypot(vr, vi) / escala) // p(r) = 0 exacto (p. ej. la raíz 0 de x·q(x)): error hacia atrás nulo
            if (g.m == 1) {
                val (dr, di) = dp.evaluarComplejo(g.re, g.im)
                val dmod = hypot(dr, di)
                if (dmod > 0) {
                    val paso = hypot(vr, vi) / dmod
                    errAbs = max(errAbs, paso)
                    if (modulo > 0) errRel = max(errRel, paso / modulo)
                    // número de condición relativo de la raíz: Σ|aₖ||r|ᵏ / (|r|·|p′(r)|)
                    if (modulo > 0) {
                        val kappa = escala / (modulo * dmod)
                        if (kappa > peorCondicion) { peorCondicion = kappa; raizPeor = g.re to g.im }
                    }
                }
            } else if (!(g.re == 0.0 && g.im == 0.0 && ceros == g.m)) {
                avisos.add(
                    Aviso(
                        CodigoAviso.RAIZ_MULTIPLE_SOSPECHADA,
                        "Raíz de multiplicidad ${g.m} en ${texto(g.re, g.im)}: el cálculo la da partida en ${g.m} raíces muy próximas, que se han agrupado. " +
                            "El centro del grupo es preciso; una perturbación de ε en los coeficientes movería cada raíz suelta ≈ ε^(1/${g.m}).",
                    ),
                )
            }
        }
        if (peorCondicion * EPS > 1e-8) {
            val cifras = maxOf(0, (-Math.log10(peorCondicion * EPS)).toInt())
            avisos.add(
                Aviso(
                    CodigoAviso.PRECISION_LIMITADA,
                    "Raíces mal condicionadas: un cambio relativo de ε en los coeficientes puede mover la raíz ${texto(raizPeor.first, raizPeor.second)} un factor κ ≈ " +
                        "%.1e".formatearRaiz(peorCondicion) + " veces más (quedan ≈ $cifras cifras fiables). Ocurre cuando hay raíces próximas o muchas raíces de tamaños parecidos (polinomio de Wilkinson).",
                ),
            )
        }
        val tol = 1e3 * n * EPS
        val distintas = grupos.size
        return Resultado.exito(
            RaicesDePolinomio(
                re, im,
                DoubleArray(distintas) { grupos[it].re + 0.0 }, DoubleArray(distintas) { grupos[it].im + 0.0 }, IntArray(distintas) { grupos[it].m },
                avisos,
            ),
            CriterioParada.MetodoDirecto, MetodoId.POLI_RAICES,
            errorEstimado = if (errAbs > 0 || errRel > 0) ErrorEstimado(errAbs, errRel.takeIf { it > 0 }, OrigenError.PASO_SUCESIVO) else null,
            residuo = Residuo(peorAtras, 1.0, "máx |p(r)| / Σ|aₖ||r|ᵏ (error hacia atrás de cada raíz)"),
            avisos = avisos,
            comprobacion = Comprobacion("error hacia atrás de cada raíz ≤ 1000·n·ε", peorAtras <= tol, peorAtras),
        )
    }

    private fun texto(re: Double, im: Double): String =
        if (im == 0.0) "%.6g".formatearRaiz(re) else "%.6g %s %.6gi".formatearRaiz(re, if (im < 0) "−" else "+", abs(im))
}
