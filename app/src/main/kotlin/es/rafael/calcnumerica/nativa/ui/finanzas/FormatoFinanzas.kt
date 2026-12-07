package es.rafael.calcnumerica.nativa.ui.finanzas

import java.lang.Math
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/** Importes y tipos como se escriben en España: 100.000,00 € y 3,0416 %. */
object FormatoFinanzas {
    private val simbolos = DecimalFormatSymbols(Locale.forLanguageTag("es-ES")).apply { minusSign = '−' }

    /** Un importe con dos decimales y separador de miles (sin redondear más de lo que ya esté). */
    fun importe(x: BigDecimal): String {
        val f = DecimalFormat("#,##0.00", simbolos).apply { isGroupingUsed = true; groupingSize = 3 }
        // un cuadro sin redondeo tiene más decimales: se muestran hasta 6
        return if (x.stripTrailingZeros().scale() > 2) DecimalFormat("#,##0.00####", simbolos).format(x) else f.format(x.setScale(2, RoundingMode.HALF_UP))
    }

    fun importe(x: Double): String = if (!x.isFinite()) x.toString() else if (Math.abs(x) >= 1e15 || (x != 0.0 && Math.abs(x) < 1e-4)) DecimalFormat("0.######E0", simbolos).format(x) else DecimalFormat("#,##0.00####", simbolos).format(x)

    fun euros(x: BigDecimal): String = importe(x) + " €"
    fun euros(x: Double): String = importe(x) + " €"

    /** Un tanto por uno como porcentaje con hasta 6 decimales: 0.030415957 → «3,041596 %». */
    fun porcentaje(x: Double): String = DecimalFormat("0.######", simbolos).format(x * 100) + " %"

    /** Un número con hasta 6 decimales (duraciones, convexidad). */
    fun numero(x: Double): String = DecimalFormat("0.######", simbolos).format(x)
}
