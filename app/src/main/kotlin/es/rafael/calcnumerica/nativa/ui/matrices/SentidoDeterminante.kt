package es.rafael.calcnumerica.nativa.ui.matrices

import androidx.annotation.StringRes
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.nativa.R
import kotlin.math.abs
import kotlin.math.ln

/**
 * «Qué significa» un determinante: si la matriz es invertible, casi singular o singular, con la [frase] que lo dice en la tarjeta.
 *
 * Se compara |det(A)| con la cota de Hadamard Π‖aᵢ‖₂ (el mayor valor que puede tener con esas filas: Golub y Van Loan, *Matrix Computations*,
 * 4.ª ed., §2.6), así que el veredicto no depende de la escala de los datos (con 1e-8 o con 1e8 se dice lo mismo).
 */
enum class SentidoDeterminante(@StringRes val frase: Int) {
    INVERTIBLE(R.string.mt_det_invertible),
    CASI_SINGULAR(R.string.mt_det_casi_singular),
    SINGULAR(R.string.mt_det_singular),
    ;

    companion object {
        /** Por debajo de esta fracción de la cota de Hadamard, el determinante se considera indistinguible de cero (casi singular). */
        const val UMBRAL_RELATIVO = 1e-10

        /** El sentido del determinante [det] de la matriz cuadrada [a]. */
        fun de(det: Double, a: Valor.Matriz): SentidoDeterminante {
            if (det == 0.0) return SINGULAR
            // en logaritmos: el producto de muchas normas se desbordaría (o se haría cero) con matrices grandes de datos muy grandes o pequeños
            var logHadamard = 0.0
            for (i in 0 until a.filas) {
                var suma = 0.0
                for (j in 0 until a.columnas) suma += a[i, j] * a[i, j]
                if (suma == 0.0) return SINGULAR
                logHadamard += 0.5 * ln(suma)
            }
            return if (ln(abs(det)) <= ln(UMBRAL_RELATIVO) + logHadamard) CASI_SINGULAR else INVERTIBLE
        }
    }
}
