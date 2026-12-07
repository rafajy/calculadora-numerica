package es.rafael.calcnumerica.core.finance

import es.rafael.calcnumerica.core.plataforma.toDouble
import kotlin.math.exp
import kotlin.math.expm1
import kotlin.math.ln1p

/** Régimen de capitalización. */
enum class Regimen { SIMPLE, COMPUESTA, CONTINUA }

/**
 * Capitalización y tipos de interés (fase 21F; Brealey, Myers y Allen, *Principles of Corporate Finance*, cap. 2; Circular 5/2012 del Banco
 * de España, anexo V, para la TAE). Los tipos se escriben en tanto por uno (3 % = 0.03).
 */
object Capitalizacion {
    /** El capital final de [capital] al tipo anual [tipo] durante [anos] años: C(1 + i·t), C(1 + i)ᵗ o C·e^(i·t). */
    fun montante(capital: Double, tipo: Double, anos: Double, regimen: Regimen): Double {
        require(anos >= 0.0) { "el tiempo no puede ser negativo" }
        require(tipo > -1.0 || regimen != Regimen.COMPUESTA) { "el tipo compuesto debe ser mayor que −100 %" }
        return when (regimen) {
            Regimen.SIMPLE -> capital * (1 + tipo * anos)
            Regimen.COMPUESTA -> capital * exp(anos * ln1p(tipo))
            Regimen.CONTINUA -> capital * exp(tipo * anos)
        }
    }

    /** TAE de un tipo nominal anual [tin] capitalizable [periodos] veces al año: (1 + TIN/m)ᵐ − 1 (con log1p y expm1, sin perder cifras). */
    fun taeDeTin(tin: Double, periodos: Int): Double {
        require(periodos >= 1) { "la periodicidad debe ser de al menos un periodo al año" }
        require(tin / periodos > -1.0) { "el tipo de cada periodo debe ser mayor que −100 %" }
        return expm1(periodos * ln1p(tin / periodos))
    }

    /** El tipo nominal anual con [periodos] al año que da la TAE [tae]: m·((1 + TAE)^(1/m) − 1). */
    fun tinDeTae(tae: Double, periodos: Int): Double {
        require(periodos >= 1) { "la periodicidad debe ser de al menos un periodo al año" }
        require(tae > -1.0) { "la TAE debe ser mayor que −100 %" }
        return periodos * expm1(ln1p(tae) / periodos)
    }

    /** TAE de un tipo continuo: e^r − 1. */
    fun taeContinua(r: Double): Double = expm1(r)
}

/** Rentas constantes de [n] términos (pospagables: al final de cada periodo; prepagables: al principio). */
object Rentas {
    /** a·(1 − (1 + i)⁻ⁿ)/i, por (1 + i) si es prepagable; con i = 0, n·a. */
    fun valorActual(cuota: Double, i: Double, n: Int, prepagable: Boolean): Double {
        require(n >= 1) { "al menos un término" }
        require(i > -1.0) { "el tipo debe ser mayor que −100 %" }
        val factor = if (i == 0.0) n.toDouble() else -expm1(-n * ln1p(i)) / i
        return cuota * factor * (if (prepagable) 1 + i else 1.0)
    }

    /** El valor actual llevado al final: VA·(1 + i)ⁿ. */
    fun valorFinal(cuota: Double, i: Double, n: Int, prepagable: Boolean): Double =
        valorActual(cuota, i, n, prepagable) * exp(n * ln1p(i))
}
