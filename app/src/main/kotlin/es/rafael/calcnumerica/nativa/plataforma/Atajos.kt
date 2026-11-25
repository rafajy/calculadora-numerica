package es.rafael.calcnumerica.nativa.plataforma

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import es.rafael.calcnumerica.nativa.MainActivity
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.dominio.Modulo

/**
 * Fase 28H: los accesos directos de Android (pulsación larga en el icono). Raíces e Integrales son estáticos (`res/xml-v25/atajos.xml`); el del
 * último módulo usado es dinámico y se rehace cada vez que se abre otro. Todos abren [MainActivity] con la ruta del módulo en [EXTRA_RUTA].
 */
object Atajos {
    const val EXTRA_RUTA = "ruta"
    const val ID_ULTIMO = "ultimo"

    /** Los módulos que no tienen sentido como acceso: la calculadora es la pantalla de inicio. */
    private val SIN_ATAJO = setOf(Modulo.CALCULADORA)

    /** La ruta que pide un intent, solo si es la de un módulo del catálogo (el intent puede venir de fuera: no se abre cualquier cosa). */
    fun rutaPedida(intent: Intent?): String? {
        val ruta = intent?.getStringExtra(EXTRA_RUTA) ?: return null
        return moduloDe(ruta)?.ruta
    }

    fun moduloDe(ruta: String?): Modulo? = Modulo.entries.firstOrNull { it.ruta == ruta && it !in SIN_ATAJO }

    /** El intent de un acceso a [modulo]. */
    fun intent(context: Context, modulo: Modulo): Intent =
        Intent(Intent.ACTION_VIEW, null, context, MainActivity::class.java).putExtra(EXTRA_RUTA, modulo.ruta).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP) // con la app abierta, a la misma actividad (onNewIntent)

    /** Pone (o cambia) el acceso dinámico «último módulo» a [modulo]. En la API 24 no hace nada (no hay accesos directos). */
    fun actualizarUltimo(context: Context, modulo: Modulo) {
        if (modulo in SIN_ATAJO) return
        val nombre = context.getString(modulo.nombre)
        val info = ShortcutInfoCompat.Builder(context, ID_ULTIMO)
            .setShortLabel(nombre.take(25))
            .setLongLabel(context.getString(R.string.atajo_ultimo_largo, nombre))
            .setIcon(IconCompat.createWithResource(context, R.mipmap.ic_launcher))
            .setIntent(intent(context, modulo))
            .setRank(0)
            .build()
        runCatching { ShortcutManagerCompat.pushDynamicShortcut(context, info) }
    }
}
