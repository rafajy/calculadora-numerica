package es.rafael.calcnumerica.nativa.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.edit
import es.rafael.calcnumerica.nativa.CalculadoraApp
import es.rafael.calcnumerica.nativa.MainActivity
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.datos.EstiloInterfaz
import es.rafael.calcnumerica.nativa.dominio.Modulo
import es.rafael.calcnumerica.nativa.plataforma.Atajos

/**
 * Fase 30G (usabilidad, decisión 20): el widget de la pantalla de inicio de Android: una calculadora mínima ([CalculadoraMinima]) y hasta tres
 * módulos favoritos del proyecto abierto, que abren la app en ese módulo (como los accesos directos de la fase 28H). Con las vistas del sistema
 * (RemoteViews): sin librerías nuevas ni permisos. Lo escrito en cada widget se guarda en sus preferencias, para que siga ahí tras reiniciar.
 */
class WidgetCalculadora : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) pintar(context, manager, id)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action != ACCION_TECLA) return
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val tecla = TeclaMini.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_TECLA) } ?: return
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return
        pulsar(context, id, tecla)
        pintar(context, AppWidgetManager.getInstance(context), id)
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        preferencias(context).edit {
            for (id in ids) remove(clave(id, "expresion")).remove(clave(id, "resultado")).remove(clave(id, "valor")).remove(clave(id, "error"))
        }
    }

    companion object {
        const val ACCION_TECLA = "es.rafael.calcnumerica.nativa.widget.TECLA"
        const val EXTRA_TECLA = "tecla"
        private const val PREFERENCIAS = "widget_calculadora"

        /** Vuelve a pintar todos los widgets puestos (al cambiar los favoritos del proyecto). */
        fun actualizarTodos(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = runCatching { manager.getAppWidgetIds(ComponentName(context, WidgetCalculadora::class.java)) }.getOrNull() ?: return
            for (id in ids) pintar(context, manager, id)
        }

        /** Lo que muestra el widget [id] (lo guardado en sus preferencias). */
        fun estado(context: Context, id: Int): EstadoMini {
            val p = preferencias(context)
            return EstadoMini(
                p.getString(clave(id, "expresion"), "").orEmpty(), p.getString(clave(id, "resultado"), null),
                if (p.contains(clave(id, "valor"))) java.lang.Double.longBitsToDouble(p.getLong(clave(id, "valor"), 0)) else null, p.getBoolean(clave(id, "error"), false),
            )
        }

        /** Pulsa [tecla] en el widget [id] y guarda lo que queda escrito. */
        fun pulsar(context: Context, id: Int, tecla: TeclaMini) {
            val nuevo = CalculadoraMinima.pulsar(estado(context, id), tecla)
            preferencias(context).edit {
                putString(clave(id, "expresion"), nuevo.expresion).putBoolean(clave(id, "error"), nuevo.error)
                if (nuevo.resultado != null) putString(clave(id, "resultado"), nuevo.resultado) else remove(clave(id, "resultado"))
                if (nuevo.valor != null) putLong(clave(id, "valor"), java.lang.Double.doubleToRawLongBits(nuevo.valor)) else remove(clave(id, "valor"))
            }
        }

        private fun preferencias(context: Context) = context.applicationContext.getSharedPreferences(PREFERENCIAS, Context.MODE_PRIVATE)

        private fun clave(id: Int, que: String) = "${que}_$id"

        private fun pintar(context: Context, manager: AppWidgetManager, id: Int) = manager.updateAppWidget(id, vistas(context, id))

        /** Las vistas del widget [id] ya rellenas (lo escrito, las teclas y los favoritos); también para retratarlo en las capturas de la app. */
        fun vistas(context: Context, id: Int): RemoteViews {
            val v = RemoteViews(context.packageName, R.layout.widget_calculadora)
            val e = estado(context, id)
            v.setTextViewText(R.id.w_expresion, e.expresion)
            v.setTextViewText(
                R.id.w_resultado,
                when {
                    e.error -> context.getString(R.string.widget_error)
                    e.resultado != null -> e.resultado
                    else -> e.expresion.ifEmpty { context.getString(R.string.widget_cero) }
                },
            )
            for (t in TeclaMini.entries) {
                v.setTextViewText(vistaDe(t), t.texto)
                v.setOnClickPendingIntent(vistaDe(t), intentTecla(context, id, t))
            }
            // los favoritos del proyecto abierto; «Abrir la app» siempre
            val favoritos = FavoritosWidget.elegir(favoritosDeLaApp(context))
            val huecos = listOf(R.id.w_fav_0, R.id.w_fav_1, R.id.w_fav_2)
            for ((k, hueco) in huecos.withIndex()) {
                val m = favoritos.getOrNull(k)
                if (m == null) {
                    v.setViewVisibility(hueco, View.GONE)
                } else {
                    v.setViewVisibility(hueco, View.VISIBLE)
                    v.setTextViewText(hueco, "☆ " + context.getString(m.nombre))
                    v.setOnClickPendingIntent(hueco, PendingIntent.getActivity(context, 1000 + m.ordinal, Atajos.intent(context, m), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
                }
            }
            pintarFondos(v, FondosWidget.de(estiloDeLaApp(context)))
            val abrir = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            v.setOnClickPendingIntent(R.id.w_abrir, PendingIntent.getActivity(context, 999, abrir, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            return v
        }

        /** A-035: los fondos del estilo elegido en cada vista (el diseño XML no cambia; solo el color de sus fondos). */
        private fun pintarFondos(v: RemoteViews, f: FondosWidget) {
            v.setInt(R.id.w_raiz, "setBackgroundResource", f.fondo)
            for (t in TeclaMini.entries) {
                val fondo = when (t) {
                    TeclaMini.MAS, TeclaMini.MENOS, TeclaMini.POR, TeclaMini.ENTRE, TeclaMini.LIMPIAR -> f.operador
                    TeclaMini.IGUAL -> f.igual
                    else -> f.tecla
                }
                v.setInt(vistaDe(t), "setBackgroundResource", fondo)
            }
            for (id in listOf(R.id.w_fav_0, R.id.w_fav_1, R.id.w_fav_2, R.id.w_abrir)) v.setInt(id, "setBackgroundResource", f.favorito)
        }

        private fun estiloDeLaApp(context: Context): EstiloInterfaz =
            runCatching { (context.applicationContext as CalculadoraApp).sesion.ajustes.value.estilo }.getOrDefault(EstiloInterfaz.ACTUAL)

        private fun favoritosDeLaApp(context: Context): List<Modulo> =
            runCatching { (context.applicationContext as CalculadoraApp).sesion.favoritos.value }.getOrDefault(emptyList())

        private fun intentTecla(context: Context, id: Int, t: TeclaMini): PendingIntent {
            val i = Intent(context, WidgetCalculadora::class.java).setAction(ACCION_TECLA).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id).putExtra(EXTRA_TECLA, t.name)
            return PendingIntent.getBroadcast(context, id * 100 + t.ordinal, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }

        private fun vistaDe(t: TeclaMini): Int = when (t) {
            TeclaMini.D0 -> R.id.w_d0; TeclaMini.D1 -> R.id.w_d1; TeclaMini.D2 -> R.id.w_d2; TeclaMini.D3 -> R.id.w_d3; TeclaMini.D4 -> R.id.w_d4
            TeclaMini.D5 -> R.id.w_d5; TeclaMini.D6 -> R.id.w_d6; TeclaMini.D7 -> R.id.w_d7; TeclaMini.D8 -> R.id.w_d8; TeclaMini.D9 -> R.id.w_d9
            TeclaMini.COMA -> R.id.w_coma; TeclaMini.MAS -> R.id.w_mas; TeclaMini.MENOS -> R.id.w_menos; TeclaMini.POR -> R.id.w_por; TeclaMini.ENTRE -> R.id.w_entre
            TeclaMini.BORRAR -> R.id.w_borrar; TeclaMini.LIMPIAR -> R.id.w_limpiar; TeclaMini.IGUAL -> R.id.w_igual
        }
    }
}
