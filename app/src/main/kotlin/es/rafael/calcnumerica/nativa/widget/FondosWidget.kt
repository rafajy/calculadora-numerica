package es.rafael.calcnumerica.nativa.widget

import androidx.annotation.DrawableRes
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.datos.EstiloInterfaz

/**
 * Propuestas de A (A-035): los fondos del widget según el estilo de la app. Con Actual, los de siempre; con Atlas, los mismos dibujos (mismas
 * esquinas y medidas) con los colores de Azul mineral, claros u oscuros según el tema del sistema. Solo cambia el color: teclas, acciones y
 * tamaños son los mismos.
 */
data class FondosWidget(
    @param:DrawableRes val fondo: Int,
    @param:DrawableRes val tecla: Int,
    @param:DrawableRes val operador: Int,
    @param:DrawableRes val igual: Int,
    @param:DrawableRes val favorito: Int,
) {
    companion object {
        /** Los fondos para el [estilo] elegido en Ajustes. */
        fun de(estilo: EstiloInterfaz): FondosWidget = when (estilo) {
            EstiloInterfaz.ACTUAL -> FondosWidget(R.drawable.widget_fondo, R.drawable.widget_tecla, R.drawable.widget_operador, R.drawable.widget_igual, R.drawable.widget_favorito)
            EstiloInterfaz.ATLAS -> FondosWidget(
                R.drawable.widget_fondo_atlas, R.drawable.widget_tecla_atlas, R.drawable.widget_operador_atlas, R.drawable.widget_igual_atlas, R.drawable.widget_favorito_atlas,
            )
        }
    }
}
