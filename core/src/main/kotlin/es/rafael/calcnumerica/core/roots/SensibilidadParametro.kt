package es.rafael.calcnumerica.core.roots

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.abs
import kotlin.math.cbrt
import kotlin.math.max

/** Una función de x que depende de un parámetro λ: `g(x; λ)`. Mismo contrato que [FuncionEscalar] (NaN si no está definida). */
fun interface FuncionConParametro {
    fun evaluar(x: Double, lambda: Double): Double
}

/**
 * La raíz x*(λ) a lo largo de un barrido de λ. [raices], [derivadas] y [condiciones] llevan NaN donde no hay valor (la raíz desapareció,
 * la derivada no existe, x* o λ son 0 y la condición relativa no está definida); [Traza] los lleva igual, pero las salidas guardables
 * solo contienen valores finitos.
 */
class SensibilidadRaiz(val lambdas: DoubleArray, val raices: DoubleArray, val derivadas: DoubleArray, val condiciones: DoubleArray) : ConSalidas {
    private val convergidos get() = lambdas.indices.filter { !raices[it].isNaN() }

    override fun salidas(): List<Salida> {
        val c = convergidos
        val s = arrayListOf(
            Salida("Raíz x*(λ)", Valor.Vector(DoubleArray(c.size) { raices[c[it]] })),
            Salida("λ", Valor.Vector(DoubleArray(c.size) { lambdas[c[it]] })),
        )
        if (c.all { derivadas[it].isFinite() }) s.add(Salida("dx*/dλ", Valor.Vector(DoubleArray(c.size) { derivadas[c[it]] })))
        return s
    }

    override fun toString() = "SensibilidadRaiz(${lambdas.size} valores de λ)"
}

/**
 * **Sensibilidad de la raíz a un parámetro** (SPEC §4, laboratorio): para `g(x; λ) = 0` se sigue la raíz x*(λ) a lo largo de un barrido
 * de λ (continuación: cada raíz se busca desde la anterior, con Newton y, si falla, con el método automático) y en cada punto se calcula
 *
 *  - `x*′(λ) = −g_λ / g_x` (teorema de la función implícita; las dos parciales por diferencias centrales de paso ε^(1/3));
 *  - la **condición relativa** `κ = |λ·(x*′(λ)) / x*|`: cuántas veces se amplifica un error relativo del parámetro en x*
 *    (Trefethen y Bau, *Numerical Linear Algebra*, cap. 12; para `√λ` vale ½). Si g_x → 0 (raíz doble, bifurcación) κ → ∞.
 *
 * No prueba que la rama seguida sea «la misma» raíz: si dos raíces están a menos de lo que avanza el barrido, puede saltar de una a otra.
 */
object SensibilidadParametro {
    const val PASOS_MAXIMOS = 100_000
    private const val CONDICION_ALTA = 1e4
    private val H = cbrt(EPS)

    fun barrido(
        g: FuncionConParametro,
        desde: Double,
        hasta: Double,
        pasos: Int,
        x0: Double,
        p: ParametrosRaiz,
        ctx: ContextoCalculo,
    ): Resultado<SensibilidadRaiz> {
        if (!desde.isFinite() || !hasta.isFinite() || desde == hasta) return Resultado.fallo(ErrorNumerico.ParametroInvalido("parámetro λ", "hace falta un intervalo de λ finito con inicio ≠ fin"))
        if (pasos !in 1..PASOS_MAXIMOS) return Resultado.fallo(ErrorNumerico.ParametroInvalido("pasos", "deben estar entre 1 y $PASOS_MAXIMOS"))
        if (!x0.isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("punto inicial", "debe ser un número finito"))
        p.problema()?.let { return Resultado.fallo(it) }
        val inicio = ctx.evaluaciones
        val m = pasos + 1
        ctx.reservarCeldas(5L * m)
        val lambdas = DoubleArray(m) { if (it == m - 1) hasta else desde + (hasta - desde) * it / pasos }
        val raices = DoubleArray(m) { Double.NaN }
        val derivadas = DoubleArray(m) { Double.NaN }
        val condiciones = DoubleArray(m) { Double.NaN }
        val residuos = DoubleArray(m) { Double.NaN }
        var anterior = x0
        var iteraciones = 0
        val avisos = ArrayList<Aviso>()
        val sinRaiz = ArrayList<Double>()
        val malCondicionadas = ArrayList<Double>()
        for (j in 0 until m) {
            ctx.punto()
            if (j % 4 == 0) ctx.progreso(j.toDouble() / m, "barrido de λ")
            val l = lambdas[j]
            val f = FuncionEscalar { x -> g.evaluar(x, l) }
            var r: Resultado<Raiz> = NewtonNumerico.resolver(f, anterior, p, ctx)
            if (r !is Resultado.Exito) r = Automatico.resolver(f, null, null, anterior, p, ctx)
            iteraciones += r.iteraciones
            if (r !is Resultado.Exito) {
                sinRaiz.add(l)
                continue
            }
            val x = r.valor.x
            raices[j] = x
            residuos[j] = r.valor.fx
            anterior = x
            // x*′(λ) = −g_λ / g_x
            ctx.contarEvaluaciones(4)
            val hx = H * max(1.0, abs(x))
            val hl = H * max(1.0, abs(l))
            val gx = (g.evaluar(x + hx, l) - g.evaluar(x - hx, l)) / (2.0 * hx)
            val gl = (g.evaluar(x, l + hl) - g.evaluar(x, l - hl)) / (2.0 * hl)
            val d = -gl / gx
            if (gx.isFinite() && gl.isFinite() && gx != 0.0 && d.isFinite()) {
                derivadas[j] = d
                if (x != 0.0 && l != 0.0) condiciones[j] = abs(l * d / x)
            }
            val k = condiciones[j]
            if ((gx == 0.0 || !k.isNaN() && k > CONDICION_ALTA) && malCondicionadas.size < 3) malCondicionadas.add(l)
        }
        if (raices.all { it.isNaN() }) return Resultado.fallo(ErrorNumerico.SinRaices(desde, hasta, m), iteraciones = iteraciones, evaluaciones = ctx.evaluaciones - inicio)
        if (sinRaiz.isNotEmpty()) {
            val lista = sinRaiz.take(3).joinToString(", ") { formato(it) } + if (sinRaiz.size > 3) ", …" else ""
            avisos.add(Aviso(CodigoAviso.GENERAL, "En ${sinRaiz.size} de $m valores de λ no se halló una raíz cerca de la anterior (λ = $lista): la raíz puede haber desaparecido."))
        }
        if (malCondicionadas.isNotEmpty()) {
            avisos.add(
                Aviso(
                    CodigoAviso.PRECISION_LIMITADA,
                    "La raíz está mal condicionada cerca de λ = ${malCondicionadas.joinToString(", ") { formato(it) }}: g_x ≈ 0 (raíz múltiple o bifurcación), y un pequeño error en λ se amplifica mucho en x*.",
                ),
            )
        }
        val traza = Traza(listOf("λ", "x*", "f(x*)", "dx*/dλ", "κ"), List(m) { doubleArrayOf(lambdas[it], raices[it], residuos[it], derivadas[it], condiciones[it]) })
        return Resultado.exito(
            SensibilidadRaiz(lambdas, raices, derivadas, condiciones),
            CriterioParada.PasosFijos(m.toLong()),
            MetodoId.SENSIBILIDAD_RAIZ,
            iteraciones = iteraciones,
            evaluaciones = ctx.evaluaciones - inicio,
            avisos = avisos,
            traza = traza,
        )
    }

    private fun formato(x: Double) = "%.6g".formatearRaiz(x)
}
