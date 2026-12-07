package es.rafael.calcnumerica.core.finance

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.expm1
import kotlin.math.ln1p

/** Francés (cuota constante), alemán (amortización constante) o americano (solo intereses y el capital al final). */
enum class SistemaAmortizacion { FRANCES, ALEMAN, AMERICANO }

/** Una fila del cuadro: lo que se paga en el [periodo], cuánto es interés y cuánto amortiza, y lo que queda pendiente. */
class FilaAmortizacion(val periodo: Int, val cuota: BigDecimal, val interes: BigDecimal, val amortizacion: BigDecimal, val pendiente: BigDecimal)

/** El cuadro de amortización completo, con sus totales. */
class CuadroAmortizacion(val sistema: SistemaAmortizacion, val capital: BigDecimal, val filas: List<FilaAmortizacion>) {
    val totalCuotas: BigDecimal get() = filas.fold(BigDecimal.ZERO) { s, f -> s + f.cuota }
    val totalIntereses: BigDecimal get() = filas.fold(BigDecimal.ZERO) { s, f -> s + f.interes }
    val totalAmortizado: BigDecimal get() = filas.fold(BigDecimal.ZERO) { s, f -> s + f.amortizacion }
}

/**
 * Préstamos (fase 21F; Brealey, Myers y Allen, cap. 2). Con céntimos ([decimales] = 2) cada cuota e interés se redondea al céntimo (mitad
 * hacia arriba, como los bancos) y la ÚLTIMA cuota se ajusta para que el pendiente quede exactamente en 0: el cuadro suma el capital al
 * céntimo. Sin redondeo ([decimales] = `null`) se calcula con 16 cifras decimales y el mismo ajuste final.
 */
object Amortizacion {
    const val MAX_PERIODOS = 1200

    /** La cuota francesa sin redondear: C·i/(1 − (1 + i)⁻ⁿ) (C/n con i = 0). */
    fun cuota(capital: Double, i: Double, n: Int): Double {
        require(n >= 1) { "al menos un periodo" }
        require(i > -1.0) { "el tipo de cada periodo debe ser mayor que −100 %" }
        return if (i == 0.0) capital / n else capital * i / -expm1(-n * ln1p(i))
    }

    fun cuadro(capital: Double, i: Double, n: Int, sistema: SistemaAmortizacion, decimales: Int? = 2): CuadroAmortizacion {
        require(n in 1..MAX_PERIODOS) { "el número de cuotas debe estar entre 1 y $MAX_PERIODOS" }
        require(capital.isFinite() && capital > 0.0) { "el capital debe ser un importe positivo" }
        require(i.isFinite() && i >= 0.0) { "el tipo de interés no puede ser negativo" }
        val ajustar: (BigDecimal) -> BigDecimal =
            if (decimales == null) { x -> x.round(MathContext.DECIMAL64) } else { x -> x.setScale(decimales, RoundingMode.HALF_UP) }
        val c = ajustar(BigDecimal.valueOf(capital))
        require(c.signum() > 0) { "el capital es menor que un céntimo: usa el cuadro sin redondeo" }
        val tipo = BigDecimal.valueOf(i)
        val filas = ArrayList<FilaAmortizacion>(n)
        var pendiente = c
        val cuotaFija = ajustar(BigDecimal.valueOf(cuota(c.toDouble(), i, n)))
        val amortizacionFija = ajustar(c.divide(BigDecimal.valueOf(n.toLong()), MathContext.DECIMAL64))
        for (k in 1..n) {
            val interes = ajustar(pendiente * tipo)
            val amortizacion = if (k == n) {
                pendiente // la última se ajusta: el pendiente queda exactamente en 0
            } else {
                when (sistema) {
                    SistemaAmortizacion.FRANCES -> (cuotaFija - interes).max(BigDecimal.ZERO).min(pendiente)
                    SistemaAmortizacion.ALEMAN -> amortizacionFija.min(pendiente)
                    SistemaAmortizacion.AMERICANO -> BigDecimal.ZERO
                }
            }
            pendiente -= amortizacion
            filas.add(FilaAmortizacion(k, interes + amortizacion, interes, amortizacion, pendiente))
        }
        return CuadroAmortizacion(sistema, c, filas)
    }
}
