package es.rafael.calcnumerica.core.linalg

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
import kotlin.math.max

/**
 * El diagnóstico de una x dada para A·x = b: el [residuo] r = b − A·x y sus normas, el [errorHaciaAtras] η, κ₂(A), la [cotaError] ‖A⁻¹‖₂‖r‖₂/‖x‖₂ del
 * error relativo y, si A es cuadrada y no singular, la solución de referencia por LU y el [errorRelativoReal] ‖x − x*‖₂/‖x*‖₂.
 */
class DiagnosticoSistema internal constructor(
    val residuo: Valor.Vector,
    val residuoNorma2: Double,
    val residuoNormaInf: Double,
    val residuoRelativo: Double?,
    val errorHaciaAtras: Double,
    val condicion: Double?,
    val cotaError: Double?,
    val xReferencia: Valor.Vector?,
    val errorRelativoReal: Double?,
) : ConSalidas {
    override fun salidas(): List<Salida> = buildList {
        add(Salida("error hacia atrás η", Valor.Escalar(errorHaciaAtras)))
        add(Salida("residuo r = b − A·x", residuo))
        add(Salida("‖r‖₂", Valor.Escalar(residuoNorma2)))
        add(Salida("‖r‖∞", Valor.Escalar(residuoNormaInf)))
        residuoRelativo?.let { add(Salida("‖r‖₂/‖b‖₂", Valor.Escalar(it))) }
        condicion?.let { add(Salida("κ₂(A)", Valor.Escalar(it))) }
        cotaError?.let { add(Salida("cota del error relativo", Valor.Escalar(it))) }
        xReferencia?.let { add(Salida("x de referencia", it)) }
        errorRelativoReal?.let { add(Salida("error relativo real", Valor.Escalar(it))) }
    }

    override fun toString() = "DiagnosticoSistema(η=$errorHaciaAtras, cota=$cotaError, real=$errorRelativoReal)"
}

/**
 * **Diagnóstico de una solución dada** (SPEC §10): ¿es x una buena solución de A·x = b? Se calculan
 *
 * - el residuo r = b − A·x y su norma relativa ‖r‖₂/‖b‖₂;
 * - el **error hacia atrás** η = ‖r‖∞/(‖A‖∞‖x‖∞ + ‖b‖∞) (Rigal y Gaches, 1967): x es la solución EXACTA de (A + δA)x = b + δb con ‖δA‖/‖A‖, ‖δb‖/‖b‖ ≤ η.
 *   Si η ≈ ε, x es todo lo buena que permite la aritmética; es la medida que no depende de la escala;
 * - el error hacia delante: de A·e = −r (e = x − x*) sale ‖e‖ ≤ ‖A⁻¹‖₂‖r‖₂, es decir, ‖e‖/‖x‖ ≲ ‖r‖₂/(σ_mín‖x‖₂) = κ₂·‖r‖₂/(‖A‖₂‖x‖₂): un residuo
 *   pequeño NO basta si κ es grande (Higham, *Accuracy and Stability*, §7.1);
 * - con A cuadrada no singular, la solución de referencia por LU y el error relativo real.
 *
 * Para una A alta o singular solo hay residuo (un residuo no nulo es lo normal en un sistema incompatible: lo que se anula en los mínimos cuadrados es Aᵀr).
 */
object DiagnosticoSolucion {
    fun de(a: Valor.Matriz, b: DoubleArray, x: DoubleArray, ctx: ContextoCalculo = contextoPorOmision()): Resultado<DiagnosticoSistema> {
        SistemasComunes.validar(a, b, cuadrada = false)?.let { return Resultado.fallo(it) }
        if (x.size != a.columnas) return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("x tiene ${x.size} elementos y A tiene ${a.columnas} columnas"))
        if (x.any { !it.isFinite() }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("x", "contiene NaN o infinitos"))
        val m = a.filas
        val n = a.columnas
        ctx.reservarCeldas(3L * m * n)
        val densa = MatrizDensa.de(a)
        val r = SistemasComunes.residuo(densa, x, b)
        val eta = SistemasComunes.errorHaciaAtras(densa, r, x, b)
        val r2 = Normas.norma2(r)
        val rInf = Normas.normaInf(r)
        val b2 = Normas.norma2(b)
        val x2 = Normas.norma2(x)
        val avisos = ArrayList<Aviso>()
        var kappa: Double? = null
        var cota: Double? = null
        var referencia: DoubleArray? = null
        var real: Double? = null
        if (m == n && n <= SistemasComunes.LADO_MAXIMO_CONDICION) {
            val svd = (SVD.factorizar(a, ctx) as? Resultado.Exito)?.valor
            val smax = svd?.s?.get(0) ?: 0.0
            val smin = svd?.let { it.s[it.k - 1] } ?: 0.0
            if (svd != null && smax > 0.0 && smin > max(m, n) * EPS * smax) {
                kappa = smax / smin
                if (x2 > 0.0) cota = r2 / (smin * x2)
                referencia = LU.resolver(LU.factorizarDensa(densa, ctx), b)
                val norma = Normas.norma2(referencia)
                if (norma > 0.0) real = Normas.norma2(DoubleArray(n) { x[it] - referencia[it] }) / norma
            }
        } else if (m == n) {
            val f = LU.factorizarDensa(densa, ctx)
            if (!f.singular) {
                referencia = LU.resolver(f, b)
                val norma = Normas.norma2(referencia)
                if (norma > 0.0) real = Normas.norma2(DoubleArray(n) { x[it] - referencia[it] }) / norma
            }
        }
        if (referencia == null) {
            avisos.add(Aviso(CodigoAviso.GENERAL, if (m != n) "A no es cuadrada: no hay una solución única con la que comparar; solo se informa del residuo (en un sistema incompatible un residuo no nulo es lo normal)." else "A es singular: no tiene solución única con la que comparar; solo se informa del residuo."))
        }
        SistemasComunes.avisoCondicion(kappa)?.let { if (eta < 1e-10) avisos.add(it) }
        val tolerancia = 100.0 * max(m, n) * EPS
        return Resultado.exito(
            DiagnosticoSistema(Valor.Vector(r), r2, rInf, if (b2 > 0.0) r2 / b2 else null, eta, kappa, cota, referencia?.let { Valor.Vector(it) }, real),
            CriterioParada.MetodoDirecto, MetodoId.SISTEMAS_DIAGNOSTICO,
            errorEstimado = cota?.takeIf { it.isFinite() }?.let { ErrorEstimado(null, it, OrigenError.COTA_TEORICA) },
            residuo = Residuo(r2, b2, "‖b − A·x‖₂"),
            avisos = avisos,
            comprobacion = Comprobacion("error hacia atrás η ≤ 100·máx(m,n)·ε: x resuelve el sistema a precisión de máquina", eta <= tolerancia, eta),
        )
    }
}
