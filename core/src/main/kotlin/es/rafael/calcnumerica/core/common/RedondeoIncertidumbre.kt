package es.rafael.calcnumerica.core.common

import es.rafael.calcnumerica.core.plataforma.textoDouble
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10

/**
 * Un valor con incertidumbre preparado para mostrarlo: los dos números con PUNTO decimal (la app pone su separador) y, si hace falta, el exponente
 * común ([exponente] = k: se lee (valor ± incertidumbre)·10ᵏ).
 */
data class Redondeo(val valor: String, val incertidumbre: String, val exponente: Int?)

/**
 * Cómo se escribe un resultado con incertidumbre (fase 19G; JCGM 100:2008, §7.2.6): la incertidumbre con **2 cifras significativas** (redondeada,
 * que puede ganar una cifra: 0,0996 → 0,10) y el valor redondeado a la MISMA posición decimal: 9,81 ± 0,02 → «9,810 ± 0,020». Si el mayor de los
 * dos queda fuera de 10⁻⁴…10⁷ se saca un exponente común (como la notación automática de la app). Una incertidumbre nula deja el valor entero.
 */
object RedondeoIncertidumbre {
    private val DOS_CIFRAS = MathContext(2, RoundingMode.HALF_UP)

    fun redondear(x: Double, u: Double): Redondeo {
        if (u == 0.0 || !u.isFinite() || !x.isFinite()) return Redondeo(textoDouble(x).removeSuffix(".0").let { if (it == "-0") "0" else it }, if (u == 0.0) "0" else u.toString(), null)
        val mayor = maxOf(abs(x), abs(u))
        val k = floor(log10(mayor)).toInt()
        val exponente = if (k >= 7 || k < -4) k else null
        var bx = BigDecimal(x)
        var bu = BigDecimal(abs(u))
        if (exponente != null) {
            bx = bx.movePointLeft(exponente)
            bu = bu.movePointLeft(exponente)
        }
        // siempre 2 cifras: 2 → 2,0 (BigDecimal no las añade al redondear)
        val r2 = bu.round(DOS_CIFRAS)
        val escala = r2.scale() - r2.precision() + 2
        val uR = r2.setScale(escala, RoundingMode.HALF_UP)
        val xR = bx.setScale(escala, RoundingMode.HALF_UP)
        // con escala negativa (u = 560) los dos se escriben sin decimales
        val texto = { b: BigDecimal -> if (escala < 0) b.setScale(0, RoundingMode.HALF_UP).toPlainString() else b.toPlainString() }
        val tx = texto(xR).let { if (xR.signum() == 0) it.removePrefix("-") else it }
        return Redondeo(tx, texto(uR), exponente)
    }
}
