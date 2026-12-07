package es.rafael.calcnumerica.core.quad

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorEstimado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.interp.FormulaLegible
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import kotlin.math.abs
import kotlin.math.sqrt

/** Cómo se eligen los puntos: pseudoaleatorios con semilla ([Rng], reproducibles) o la sucesión cuasialeatoria de Halton (deterministas). */
enum class Muestreo { ALEATORIO, HALTON }

/** [muestras]: N; [semilla]: la del generador (no se usa con Halton); [comprobar]: repetir con el otro muestreo y contrastar. */
data class OpcionesMonteCarlo(
    val muestras: Int = 100_000,
    val semilla: Long = 1L,
    val muestreo: Muestreo = Muestreo.ALEATORIO,
    val comprobar: Boolean = true,
) {
    fun problema(): ErrorNumerico.ParametroInvalido? =
        if (muestras !in MIN_MUESTRAS..MAX_MUESTRAS) ErrorNumerico.ParametroInvalido("número de puntos", "debe estar entre $MIN_MUESTRAS y $MAX_MUESTRAS") else null

    companion object {
        const val MIN_MUESTRAS = 100

        /** Con la comprobación son 2N evaluaciones: 10⁷, el límite por omisión. */
        const val MAX_MUESTRAS = 5_000_000
    }
}

/**
 * La sucesión de **Halton** (1960): el punto i-ésimo tiene por coordenada j el inverso radical de i en la base pⱼ (2, 3, 5), φ_p(i) = Σ dₖ p^(−k−1)
 * si i = Σ dₖ pᵏ. Es de baja discrepancia: el error de una media con N puntos es O((ln N)^d / N) para un integrando de variación acotada
 * (desigualdad de Koksma-Hlawka), frente a O(N^(−½)) del azar. Se empieza en i = 1, así que ninguna coordenada vale 0 ni 1.
 */
internal object Halton {
    private val BASES = intArrayOf(2, 3, 5)

    fun inversoRadical(i: Long, base: Int): Double {
        var n = i
        var f = 1.0 / base
        var r = 0.0
        while (n > 0) {
            r += f * (n % base)
            n /= base
            f /= base
        }
        return r
    }

    fun punto(i: Long, u: DoubleArray) {
        for (j in u.indices) u[j] = inversoRadical(i, BASES[j])
    }
}

/** Lo que estima el núcleo: la media de g (ya multiplicada por el volumen), su error y la tabla N → estimación → error. */
internal class EstimacionMonteCarlo(val valor: Double, val error: Double, val filas: List<DoubleArray>)

/** Un punto del cubo unidad donde la función ponderada no es un número finito. */
internal class NoDefinidaEn(val punto: DoubleArray) : ExcepcionLigera(null)

/**
 * El núcleo común de Monte Carlo en 1, 2 o 3 dimensiones: la media de g(u) con u en (0, 1)^d, g ya transformada (por el cambio a la región y
 * su volumen). Media y varianza por el algoritmo de Welford (1962), estable aunque la media sea grande frente a la desviación. Se anota la
 * estimación con N, N/2, N/4… puntos (las mismas, en orden): su error estimado es
 * - aleatorio: 1,96·s/√n, el semiancho del intervalo de confianza del 95 % por el teorema central del límite;
 * - Halton: 2·|Iₙ − I_{n/2}|, el doble de la diferencia con la mitad de los puntos (no hay varianza que valga: los puntos no son
 *   independientes). Si el error bajara como 1/n, la diferencia sería justo el error de Iₙ (e_{n/2} − eₙ = 2eₙ − eₙ); el factor 2 cubre una
 *   convergencia más lenta, hasta n^(−0,58) (la de Halton en 3D con pocos puntos, (ln n)³/n, lo es).
 */
internal object NucleoMonteCarlo {
    fun estimar(dim: Int, op: OpcionesMonteCarlo, muestreo: Muestreo, ctx: ContextoCalculo, g: (DoubleArray) -> Double): EstimacionMonteCarlo {
        val n = op.muestras
        val marcas = generateSequence(n) { it / 2 }.takeWhile { it >= 50 }.toList().reversed()
        val rng = Rng(op.semilla)
        val u = DoubleArray(dim)
        var media = 0.0
        var m2 = 0.0
        var siguiente = 0
        val filas = ArrayList<DoubleArray>()
        var anterior = Double.NaN
        var pendientes = 0
        for (k in 1..n) {
            if (muestreo == Muestreo.HALTON) Halton.punto(k.toLong(), u) else for (j in 0 until dim) u[j] = rng.siguienteAbierto()
            val y = g(u)
            if (!y.isFinite()) throw NoDefinidaEn(u.copyOf())
            val d = y - media
            media += d / k
            m2 += d * (y - media)
            if (++pendientes == CADA) {
                ctx.contarEvaluaciones(pendientes)
                pendientes = 0
                ctx.punto()
                ctx.progreso(k.toDouble() / n, "$k puntos")
            }
            if (siguiente < marcas.size && k == marcas[siguiente]) {
                val error = if (muestreo == Muestreo.HALTON) (if (anterior.isNaN()) 0.0 else 2 * abs(media - anterior)) else 1.96 * sqrt(maxOf(m2, 0.0) / (k - 1)) / sqrt(k.toDouble())
                filas.add(doubleArrayOf(k.toDouble(), media, error))
                anterior = media
                siguiente++
            }
        }
        ctx.contarEvaluaciones(pendientes)
        ctx.punto()
        // en Halton la primera marca no tiene con qué compararse: se queda fuera de la tabla de errores
        val tabla = if (muestreo == Muestreo.HALTON && filas.size > 1) filas.drop(1) else filas
        return EstimacionMonteCarlo(media, filas.last()[2], tabla)
    }

    fun traza(e: EstimacionMonteCarlo) = Traza(listOf("muestras", "integral", "error estimado"), e.filas.map { it.copyOf() })

    fun origen(m: Muestreo) = if (m == Muestreo.HALTON) OrigenError.DIFERENCIA_ENTRE_MUESTRAS else OrigenError.INTERVALO_CONFIANZA

    fun aviso(m: Muestreo, n: Int): Aviso = Aviso(
        CodigoAviso.GENERAL,
        if (m == Muestreo.HALTON) "Halton con $n puntos: el error estimado es el doble de la diferencia con la mitad de los puntos, una estimación, no una cota"
        else "Monte Carlo con $n puntos: el error estimado es el semiancho del intervalo de confianza del 95 % (en 1 de cada 20 cálculos el error real lo supera)",
    )

    /**
     * Contraste con el OTRO muestreo y los mismos N puntos: pasa si |Δ| ≤ 3·σ_aleatorio + 3·e_Halton (σ = e/1,96), así que con un integrando
     * razonable falla solo un 0,3 % de las veces por azar; si falla, la varianza es enorme o el integrando tiene picos que los puntos no ven.
     */
    fun comprobacion(principal: Muestreo, valor: Double, error: Double, otroValor: Double, otroError: Double): Comprobacion {
        val (eAleatorio, eHalton) = if (principal == Muestreo.HALTON) otroError to error else error to otroError
        val discrepancia = abs(valor - otroValor)
        val ok = discrepancia <= 3 * eAleatorio / 1.96 + 3 * eHalton + 64 * EPS * maxOf(abs(valor), abs(otroValor))
        val otro = if (principal == Muestreo.HALTON) "puntos pseudoaleatorios" else "los puntos de Halton"
        return Comprobacion("los mismos N con $otro", ok, discrepancia)
    }

    fun errorEstimado(m: Muestreo, valor: Double, error: Double) = ErrorEstimado(error, if (valor != 0.0) error / abs(valor) else null, origen(m))
}

/**
 * **Integración por Monte Carlo** en [a, b] (fase 19F; Metropolis y Ulam, JASA 44 (1949) 335–341; Press et al., *Numerical Recipes*, §7.7):
 * I ≈ (b − a)·(1/N)·Σ f(a + (b − a)·uᵢ), con uᵢ pseudoaleatorios en (0, 1) (semilla fija: el mismo resultado siempre) o de Halton. Su error baja
 * como N^(−½) con independencia de la suavidad de f (con Halton, casi como 1/N si f es suave). Es la idea más simple y la que se generaliza a
 * muchas dimensiones; para una integral 1D suave los métodos de Gauss-Kronrod son muchísimo más precisos con muchos menos puntos.
 */
object MonteCarlo {
    fun integrar(f: FuncionEscalar, a: Double, b: Double, op: OpcionesMonteCarlo, ctx: ContextoCalculo): Resultado<Integral> {
        op.problema()?.let { return Resultado.fallo(it) }
        if (!a.isFinite() || !b.isFinite()) {
            return Resultado.fallo(ErrorNumerico.ParametroInvalido("intervalo", "los extremos deben ser finitos (Monte Carlo toma puntos de un intervalo acotado; para ∞ usa «Límites infinitos»)"))
        }
        // los puntos se toman siempre de izquierda a derecha: ∫ᵇₐ = −∫ₐᵇ exactamente (los mismos puntos)
        val signo = if (a <= b) 1.0 else -1.0
        val izq = minOf(a, b)
        val ancho = maxOf(a, b) - izq
        val g = { u: DoubleArray -> ancho * f.evaluar(izq + ancho * u[0]) }
        try {
            val e = NucleoMonteCarlo.estimar(1, op, op.muestreo, ctx, g)
            var evaluaciones = op.muestras.toLong()
            var comprobacion: Comprobacion? = null
            val avisos = arrayListOf(NucleoMonteCarlo.aviso(op.muestreo, op.muestras))
            if (op.comprobar) {
                val otro = if (op.muestreo == Muestreo.HALTON) Muestreo.ALEATORIO else Muestreo.HALTON
                val o = NucleoMonteCarlo.estimar(1, op, otro, ctx, g)
                evaluaciones += op.muestras
                comprobacion = NucleoMonteCarlo.comprobacion(op.muestreo, e.valor, e.error, o.valor, o.error)
                if (!comprobacion.superada) {
                    avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "con ${if (otro == Muestreo.HALTON) "Halton" else "puntos pseudoaleatorios"} la integral cambia ${FormulaLegible.corto(comprobacion.discrepancia)}, más que el error estimado: ¿un pico estrecho o una varianza enorme?"))
                }
            }
            return Resultado.exito(
                Integral(signo * e.valor), CriterioParada.PasosFijos(op.muestras.toLong()), MetodoId.INTEG_MONTE_CARLO,
                errorEstimado = NucleoMonteCarlo.errorEstimado(op.muestreo, e.valor, e.error), iteraciones = 1, evaluaciones = evaluaciones,
                avisos = avisos, comprobacion = comprobacion, traza = NucleoMonteCarlo.traza(e),
            )
        } catch (x: NoDefinidaEn) {
            val punto = izq + ancho * x.punto[0]
            return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(punto, "el integrando no es un número real finito en x = ${FormulaLegible.corto(punto)}"))
        }
    }
}
