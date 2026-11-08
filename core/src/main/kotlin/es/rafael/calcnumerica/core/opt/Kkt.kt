package es.rafael.calcnumerica.core.opt

import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.linalg.MinimaNorma
import es.rafael.calcnumerica.core.linalg.contextoPorOmision
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * El resultado de la comprobación KKT: si [cumple], la [estacionariedad] (residuo relativo ‖∇f + Σ multiplicadores·∇restricciones‖∞·máx(1, ‖x‖∞) en unidades
 * normalizadas), la [factibilidad] (violación/(1 + ‖x‖∞)), los multiplicadores en las unidades ORIGINALES (λ de las igualdades, μ de las desigualdades y, por
 * variable, el de su cota activa) y, si no cumple, el [motivo].
 */
class ResultadoKkt internal constructor(
    val cumple: Boolean,
    val estacionariedad: Double,
    val factibilidad: Double,
    val multiplicadoresIgualdad: DoubleArray,
    val multiplicadoresDesigualdad: DoubleArray,
    val multiplicadoresCotas: DoubleArray,
    val motivo: String?,
) {
    override fun toString() = "KKT(cumple=$cumple, estacionariedad=$estacionariedad, factibilidad=$factibilidad, λ=${multiplicadoresIgualdad.toList()}, μ=${multiplicadoresDesigualdad.toList()}${motivo?.let { ", $it" } ?: ""})"
}

/**
 * **Comprobación de Karush-Kuhn-Tucker** (Nocedal y Wright, teorema 12.1), OBLIGATORIA en todo resultado con restricciones e INDEPENDIENTE del método: en x se
 * toman como activas todas las igualdades, las desigualdades con g̃ⱼ ≥ −τ y las cotas a menos de τ (τ = 10⁻⁶·(1 + ‖x‖∞), con las restricciones normalizadas por
 * su gradiente) y se obtienen los multiplicadores por mínimos cuadrados de norma mínima de ∇f + Σ mₖ∇cₖ = 0 (SVD). Se exige
 *
 * 1. estacionariedad: ‖∇f + Σ mₖ∇cₖ‖∞·máx(1, ‖x‖∞) ≤ 10⁻⁵ (con el gradiente normalizado; los gradientes son numéricos);
 * 2. factibilidad primal: violación ≤ 10⁻⁶·(1 + ‖x‖∞);
 * 3. factibilidad dual: los multiplicadores de las desigualdades y de las cotas activas ≥ −10⁻⁶ (uno negativo dice que f baja entrando en la región);
 * 4. complementariedad: automática, porque las inactivas tienen multiplicador 0 y las activas valen ≈ 0.
 */
object Kkt {
    private const val TOL_ESTACIONARIEDAD = 1e-5
    private const val TOL_FACTIBILIDAD = 1e-6
    private const val TOL_DUAL = 1e-6

    /** Comprueba KKT en [x] para el problema [p] (las escalas se toman en el propio x). */
    fun verificar(p: ProblemaRestringido, x: DoubleArray, ctx: ContextoCalculo = contextoPorOmision()): ResultadoKkt {
        val pi = ProblemaInterno(p, x.size, ctx)
        pi.escalar(x)?.let { return ResultadoKkt(false, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, DoubleArray(pi.mE), DoubleArray(pi.mI), DoubleArray(x.size), it.mensaje) }
        return evaluar(pi, x, ctx)
    }

    internal fun evaluar(pi: ProblemaInterno, x: DoubleArray, ctx: ContextoCalculo): ResultadoKkt {
        val n = pi.n
        val vacio = { motivo: String -> ResultadoKkt(false, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, DoubleArray(pi.mE), DoubleArray(pi.mI), DoubleArray(n), motivo) }
        val gf = pi.gradF(x) ?: return vacio("no se pudo calcular el gradiente de f en x")
        val hv = pi.h(x)
        val gv = pi.g(x)
        val jh = pi.jacH(x) ?: return vacio("no se pudo calcular el gradiente de alguna igualdad")
        val jg = pi.jacG(x) ?: return vacio("no se pudo calcular el gradiente de alguna desigualdad")
        val v = pi.violacionDe(x, hv, gv)
        val escalaX = 1.0 + normaInf(x)
        val tau = max(1e-6 * escalaX, 10.0 * v)
        // columnas activas: igualdades, desigualdades, cota inferior (−eᵢ) y superior (+eᵢ)
        val columnas = ArrayList<DoubleArray>()
        val tipo = ArrayList<Pair<Char, Int>>()
        for (k in 0 until pi.mE) { columnas.add(jh[k]); tipo.add('E' to k) }
        for (k in 0 until pi.mI) if (gv[k] >= -tau) { columnas.add(jg[k]); tipo.add('I' to k) }
        for (i in 0 until n) {
            if (pi.lo[i].isFinite() && x[i] - pi.lo[i] <= tau) { columnas.add(DoubleArray(n).also { it[i] = -1.0 }); tipo.add('L' to i) }
            else if (pi.hi[i].isFinite() && pi.hi[i] - x[i] <= tau) { columnas.add(DoubleArray(n).also { it[i] = 1.0 }); tipo.add('U' to i) }
        }
        val k = columnas.size
        val m = if (k == 0) DoubleArray(0) else {
            val a = Valor.Matriz(n, k, DoubleArray(n * k) { idx -> columnas[idx % k][idx / k] })
            (MinimaNorma.de(a, DoubleArray(n) { -gf[it] }, ctx) as? Resultado.Exito)?.valor?.x?.aArray() ?: return vacio("no se pudieron estimar los multiplicadores")
        }
        val r = DoubleArray(n) { i -> gf[i] + (0 until k).sumOf { c -> columnas[c][i] * m[c] } }
        val estacionariedad = normaInf(r) * max(1.0, normaInf(x))
        val factibilidad = v / escalaX
        val lam = DoubleArray(pi.mE)
        val mu = DoubleArray(pi.mI)
        val z = DoubleArray(n)
        var dualMin = Double.POSITIVE_INFINITY
        for ((c, t) in tipo.withIndex()) {
            when (t.first) {
                'E' -> lam[t.second] = m[c] * pi.escalaIgualdad(t.second)
                'I' -> { mu[t.second] = m[c] * pi.escalaDesigualdad(t.second); dualMin = min(dualMin, m[c]) }
                else -> { z[t.second] = m[c] * pi.sf; dualMin = min(dualMin, m[c]) }
            }
        }
        val motivos = ArrayList<String>()
        if (estacionariedad > TOL_ESTACIONARIEDAD) motivos.add("el gradiente de f no es combinación de los de las restricciones activas: residuo ${f3(estacionariedad)}")
        if (factibilidad > TOL_FACTIBILIDAD) motivos.add("x incumple las restricciones: violación ${f3(v)}")
        if (dualMin < -TOL_DUAL) motivos.add("algún multiplicador de una desigualdad o cota activa es negativo (${f3(dualMin)}): f baja entrando en la región factible")
        return ResultadoKkt(motivos.isEmpty(), estacionariedad, factibilidad, lam, mu, z, motivos.takeIf { it.isNotEmpty() }?.joinToString("; "))
    }

}
