package es.rafael.calcnumerica.core.linalg

import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Residuo
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max

/**
 * El análisis de la perturbación de A·x = b: el número de condición κ₂, la cota teórica del error relativo, el cambio REAL al perturbar A y b y las
 * cifras decimales que se pierden. [cota] es `null` si κ·ε ≥ 1 (la cota no se aplica: la matriz perturbada podría ser singular).
 */
class AnalisisPerturbacion internal constructor(
    val condicion: Double,
    val epsilon: Double,
    val cota: Double?,
    /** ‖δx‖/‖x‖ real; `null` si la matriz perturbada resultó singular. */
    val cambioReal: Double?,
    val x: Valor.Vector,
    val xPerturbada: Valor.Vector?,
) : ConSalidas {
    override fun salidas(): List<Salida> = buildList {
        add(Salida("κ₂(A)", Valor.Escalar(condicion)))
        cota?.let { add(Salida("cota del error relativo", Valor.Escalar(it))) }
        cambioReal?.let { add(Salida("variación real", Valor.Escalar(it))) }
        add(Salida("cifras perdidas ≈", Valor.Escalar(log10(condicion))))
        add(Salida("x", x))
        xPerturbada?.let { add(Salida("x perturbada", it)) }
    }

    override fun toString() = "AnalisisPerturbacion(κ=$condicion, ε=$epsilon, cota=$cota, real=$cambioReal)"
}

/**
 * **Perturbación y condición** (SPEC §9; Golub y Van Loan, *Matrix Computations*, teorema 2.6.2; Higham, *Accuracy and Stability*, teorema 7.2):
 * si A·x = b y (A + δA)·(x + δx) = b + δb con ‖δA‖₂ ≤ ε‖A‖₂ y ‖δb‖₂ ≤ ε‖b‖₂, y κ₂(A)·ε < 1, entonces
 *
 *   ‖δx‖₂/‖x‖₂ ≤ κ₂(A)/(1 − κ₂(A)·ε) · (ε + ε) = 2·κ·ε/(1 − κ·ε).
 *
 * Se perturba A con una matriz de dirección pseudoaleatoria (semilla dada, SplitMix64) escalada a ‖δA‖₂ = ε‖A‖₂ y b con un vector de ‖δb‖₂ = ε‖b‖₂, se
 * resuelven las dos por LU y se compara el cambio real con la cota: el cambio nunca la supera. κ·ε ≈ 1 muestra el borde de la teoría. Es una
 * demostración de por qué importa el número de condición: se pierden ≈ log₁₀ κ cifras.
 */
object Perturbacion {
    fun de(a: Valor.Matriz, b: DoubleArray, epsilon: Double, semilla: Long, ctx: ContextoCalculo = contextoPorOmision()): Resultado<AnalisisPerturbacion> {
        (Entrada.problema(a) ?: Entrada.cuadrada(a))?.let { return Resultado.fallo(it) }
        val n = a.filas
        if (b.size != n) return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("b tiene ${b.size} elementos y A es $n×$n"))
        if (b.any { !it.isFinite() }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("b", "contiene NaN o infinitos"))
        if (!epsilon.isFinite() || epsilon <= 0.0 || epsilon >= 1.0) return Resultado.fallo(ErrorNumerico.ParametroInvalido("perturbación ε", "debe estar entre 0 y 1 (por ejemplo 1e-8)"))
        val normaB = Normas.norma2(b)
        if (normaB == 0.0) return Resultado.fallo(ErrorNumerico.ParametroInvalido("b", "b = 0: la solución es x = 0 y el error relativo no está definido"))
        val cond = when (val c = Condicion.de(a, TipoNorma.DOS, ctx)) {
            is Resultado.Fallo -> return Resultado.fallo(c.error, avisos = c.avisos)
            is Resultado.Exito -> c.valor.valor
        }
        val lu = (LU.factorizar(a, ctx) as? Resultado.Exito)?.valor ?: return Resultado.fallo(ErrorNumerico.MatrizSingular("la matriz es singular: A·x = b no tiene solución única"))
        val x = LU.resolver(lu, b)
        // dirección pseudoaleatoria de δA y δb, escaladas a las normas pedidas
        val rng = Rng(semilla)
        val e = Valor.Matriz(n, n, DoubleArray(n * n) { rng.siguienteDouble(-1.0, 1.0) })
        val normaE = ((Operaciones.norma(e, TipoNorma.DOS, ctx) as? Resultado.Exito)?.valor?.valor as? Valor.Escalar)?.valor ?: return Resultado.fallo(ErrorNumerico.ErrorInterno("no se pudo calcular ‖E‖₂", null))
        val normaA = ((Operaciones.norma(a, TipoNorma.DOS, ctx) as? Resultado.Exito)?.valor?.valor as? Valor.Escalar)?.valor ?: 0.0
        val escalaA = epsilon * normaA / normaE
        val ap = MatrizDensa.de(a)
        for (i in 0 until n) for (j in 0 until n) ap[i, j] += escalaA * e[i, j]
        val db = DoubleArray(n) { rng.siguienteDouble(-1.0, 1.0) }
        val escalaB = epsilon * normaB / Normas.norma2(db)
        val bp = DoubleArray(n) { b[it] + escalaB * db[it] }
        val avisos = ArrayList<Aviso>()
        val luP = (LU.factorizar(ap.aValor(), ctx) as? Resultado.Exito)?.valor
        var xp: DoubleArray? = null
        var cambio = Double.NaN
        if (luP != null && !luP.singular) {
            xp = LU.resolver(luP, bp)
            val dx = DoubleArray(n) { xp[it] - x[it] }
            cambio = Normas.norma2(dx) / max(Normas.norma2(x), 1e-300)
            if (!cambio.isFinite()) xp = null
        }
        if (xp == null) {
            avisos.add(Aviso(CodigoAviso.MATRIZ_MAL_CONDICIONADA, "La matriz perturbada A + δA es singular (κ·ε = ${"%.3g".format(java.util.Locale.ROOT, cond * epsilon)} ≥ 1): ya no tiene solución única."))
            return Resultado.exito(
                AnalisisPerturbacion(cond, epsilon, null, null, Valor.Vector(x), null),
                CriterioParada.MetodoDirecto, MetodoId.MATRICES_PERTURBACION, avisos = avisos,
                comprobacion = Comprobacion("κ·ε < 1 para que la cota sea válida", false, cond * epsilon),
            )
        }
        val producto = cond * epsilon
        val cota = if (producto < 1.0) 2.0 * producto / (1.0 - producto) else null
        if (cota == null) avisos.add(Aviso(CodigoAviso.MATRIZ_MAL_CONDICIONADA, "κ·ε = ${"%.3g".format(java.util.Locale.ROOT, producto)} ≥ 1: la cota teórica no se aplica (la perturbación es mayor que la distancia a la singularidad)."))
        avisos.add(Aviso(CodigoAviso.GENERAL, "κ₂(A) = ${"%.4g".format(java.util.Locale.ROOT, cond)}: con una perturbación relativa ε = ${"%.1e".format(java.util.Locale.ROOT, epsilon)} se pierden ≈ ${"%.1f".format(java.util.Locale.ROOT, log10(cond))} cifras decimales."))
        val superada = cota == null || cambio <= cota * (1.0 + 1e-8)
        return Resultado.exito(
            AnalisisPerturbacion(cond, epsilon, cota, cambio, Valor.Vector(x), Valor.Vector(xp)), CriterioParada.MetodoDirecto, MetodoId.MATRICES_PERTURBACION,
            residuo = Residuo(cambio, max(cota ?: cambio, 1e-300), "‖δx‖/‖x‖ real frente a la cota"),
            avisos = avisos,
            comprobacion = Comprobacion("variación real ≤ cota 2·κ·ε/(1 − κ·ε)", superada, if (cota != null && cota > 0.0) cambio / cota else 0.0),
        )
    }
}
