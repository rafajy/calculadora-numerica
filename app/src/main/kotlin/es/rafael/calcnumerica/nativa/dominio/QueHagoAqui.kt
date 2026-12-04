package es.rafael.calcnumerica.nativa.dominio

import androidx.annotation.StringRes
import es.rafael.calcnumerica.nativa.R

/** Fase 30G: las pantallas con su «¿Qué hago aquí?» propio (las demás llevan el general). */
enum class PantallaAyuda { MODULO, CALCULADORA, INICIO, CATALOGO, MIS_DATOS, BUSCAR, AJUSTES, AYUDA, OTRA }

/** Fase 30G: el dibujo de un paso de «¿Qué hago aquí?» (un icono sencillo en un círculo del color del tema). */
enum class DibujoPaso { ESCRIBIR, ELEGIR, CALCULAR, LEER, BUSCAR, TOCAR, GUARDAR, AJUSTAR, ESTRELLA }

/** Un paso de «¿Qué hago aquí?»: su [texto] (en un módulo, con la tarea del módulo en `%1$s`) y su [dibujo]. */
data class PasoAyuda(@StringRes val texto: Int, val dibujo: DibujoPaso)

/**
 * Fase 30G (usabilidad, estudio §«Ayuda por pantalla»): «¿Qué hago aquí?» en tres pasos con un dibujo sencillo, para la pantalla en la que se
 * está. La ayuda larga (con índice y buscador) queda como referencia.
 */
object QueHagoAqui {
    /** La pantalla de la ruta [ruta] (de navegación); [esModulo]: la ruta es la de un módulo del catálogo (no la calculadora). */
    fun pantalla(ruta: String?, esModulo: Boolean): PantallaAyuda = when {
        esModulo -> PantallaAyuda.MODULO
        ruta == null -> PantallaAyuda.OTRA
        ruta == RUTA_AJUSTES -> PantallaAyuda.AJUSTES
        ruta == RUTA_AYUDA -> PantallaAyuda.AYUDA
        ruta.startsWith("calculadora") -> PantallaAyuda.CALCULADORA
        ruta.startsWith("inicio") -> PantallaAyuda.INICIO
        ruta.startsWith("catalogo") || ruta.startsWith("modulos") -> PantallaAyuda.CATALOGO
        ruta.startsWith("busqueda") -> PantallaAyuda.BUSCAR
        ruta.startsWith("mis_datos") || ruta.startsWith("variables") || ruta.startsWith("funciones") || ruta.startsWith("proyectos") -> PantallaAyuda.MIS_DATOS
        else -> PantallaAyuda.OTRA
    }

    /** Los tres pasos de la pantalla [p]. */
    fun pasos(p: PantallaAyuda): List<PasoAyuda> = when (p) {
        PantallaAyuda.MODULO -> listOf(
            PasoAyuda(R.string.qh_modulo_1, DibujoPaso.ESCRIBIR), PasoAyuda(R.string.qh_modulo_2, DibujoPaso.ELEGIR), PasoAyuda(R.string.qh_modulo_3, DibujoPaso.CALCULAR),
        )
        PantallaAyuda.CALCULADORA -> listOf(
            PasoAyuda(R.string.qh_calc_1, DibujoPaso.ESCRIBIR), PasoAyuda(R.string.qh_calc_2, DibujoPaso.CALCULAR), PasoAyuda(R.string.qh_calc_3, DibujoPaso.GUARDAR),
        )
        PantallaAyuda.INICIO -> listOf(
            PasoAyuda(R.string.qh_inicio_1, DibujoPaso.BUSCAR), PasoAyuda(R.string.qh_inicio_2, DibujoPaso.TOCAR), PasoAyuda(R.string.qh_inicio_3, DibujoPaso.ESTRELLA),
        )
        PantallaAyuda.CATALOGO -> listOf(
            PasoAyuda(R.string.qh_catalogo_1, DibujoPaso.BUSCAR), PasoAyuda(R.string.qh_catalogo_2, DibujoPaso.TOCAR), PasoAyuda(R.string.qh_catalogo_3, DibujoPaso.ESTRELLA),
        )
        PantallaAyuda.MIS_DATOS -> listOf(
            PasoAyuda(R.string.qh_datos_1, DibujoPaso.LEER), PasoAyuda(R.string.qh_datos_2, DibujoPaso.ESCRIBIR), PasoAyuda(R.string.qh_datos_3, DibujoPaso.CALCULAR),
        )
        PantallaAyuda.BUSCAR -> listOf(
            PasoAyuda(R.string.qh_buscar_1, DibujoPaso.ESCRIBIR), PasoAyuda(R.string.qh_buscar_2, DibujoPaso.LEER), PasoAyuda(R.string.qh_buscar_3, DibujoPaso.TOCAR),
        )
        PantallaAyuda.AJUSTES -> listOf(
            PasoAyuda(R.string.qh_ajustes_1, DibujoPaso.TOCAR), PasoAyuda(R.string.qh_ajustes_2, DibujoPaso.AJUSTAR), PasoAyuda(R.string.qh_ajustes_3, DibujoPaso.GUARDAR),
        )
        PantallaAyuda.AYUDA -> listOf(
            PasoAyuda(R.string.qh_ayuda_1, DibujoPaso.BUSCAR), PasoAyuda(R.string.qh_ayuda_2, DibujoPaso.TOCAR), PasoAyuda(R.string.qh_ayuda_3, DibujoPaso.LEER),
        )
        PantallaAyuda.OTRA -> listOf(
            PasoAyuda(R.string.qh_otra_1, DibujoPaso.LEER), PasoAyuda(R.string.qh_otra_2, DibujoPaso.TOCAR), PasoAyuda(R.string.qh_otra_3, DibujoPaso.BUSCAR),
        )
    }
}
