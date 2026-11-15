package es.rafael.calcnumerica.nativa.ui.teclado

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/** El texto de un campo con su selección ([inicio] y [fin] pueden ir en cualquier orden; iguales = el cursor). */
data class TextoConSeleccion(val texto: String, val inicio: Int, val fin: Int) {
    /** La selección dentro del texto, de menor a mayor (un cursor fuera de rango queda al final). */
    internal val desde: Int get() = minOf(inicio, fin).coerceIn(0, texto.length)
    internal val hasta: Int get() = maxOf(inicio, fin).coerceIn(0, texto.length)
}

/** Fase 18B: lo que hace cada tecla del teclado de la app en un campo de texto de un módulo (como en el editor de la calculadora, pero con selección). */
object EdicionCampo {
    private fun cursor(texto: String, en: Int) = TextoConSeleccion(texto, en, en)

    fun aplicar(t: TextoConSeleccion, accion: AccionTecla): TextoConSeleccion {
        val texto = t.texto
        val a = t.desde
        val b = t.hasta
        return when (accion) {
            is AccionTecla.Insertar -> cursor(texto.substring(0, a) + accion.texto + texto.substring(b), a + accion.texto.length)
            AccionTecla.Borrar -> when {
                a < b -> cursor(texto.removeRange(a, b), a)
                a == 0 -> cursor(texto, 0)
                else -> cursor(texto.removeRange(a - 1, a), a - 1)
            }
            AccionTecla.Limpiar -> cursor("", 0)
            AccionTecla.Izquierda -> if (a < b) cursor(texto, a) else cursor(texto, (a - 1).coerceAtLeast(0))
            AccionTecla.Derecha -> if (a < b) cursor(texto, b) else cursor(texto, (b + 1).coerceAtMost(texto.length))
            AccionTecla.Inicio -> cursor(texto, 0)
            AccionTecla.Fin -> cursor(texto, texto.length)
            AccionTecla.Mayusculas, AccionTecla.Alternativa -> t
        }
    }
}

/**
 * Un campo que se escribe con el teclado de la app. [leer] da su valor ACTUAL (no el de la última recomposición: dos pulsaciones seguidas no deben
 * perder la primera) y [escribir] lo cambia; [variasLineas] habilita la tecla ↵ y [prima] la tecla ′ (fase 18C: los campos donde se escribe una
 * derivada, como y'' = -y).
 */
class DestinoTeclado(
    val variasLineas: Boolean,
    var leer: () -> TextoConSeleccion,
    var escribir: (TextoConSeleccion) -> Unit,
    val prima: Boolean = false,
) {
    /** Dónde está el campo en la pantalla (coordenadas de la raíz): un toque fuera de él oculta el teclado. */
    var limites: androidx.compose.ui.geometry.Rect? = null
}

/**
 * Fase 18B: el teclado de la app en los formularios de los módulos. El campo que recibe el foco se registra ([enfocado]) y el teclado escribe en
 * él; con [usarAndroid] ese campo pasa a escribirse con el teclado de Android (solo él: al cambiar de campo vuelve el de la app). La familia, las
 * mayúsculas y la ⇧ (una pulsación, como en la calculadora) son del teclado, no del campo.
 */
@Stable
class ControlTecladoApp {
    var destino: DestinoTeclado? by mutableStateOf(null)
        private set

    /** El campo con el foco se escribe con el teclado de Android (botón «⌨ Android»). */
    var android: Boolean by mutableStateOf(false)
        private set

    /** La familia elegida (`null` = la inicial del perfil). */
    var familia: FamiliaTeclas? by mutableStateOf(null)
        private set
    var mayusculas: Boolean by mutableStateOf(false)
        private set
    var alternativa: Boolean by mutableStateOf(false)
        private set

    /** Oculta el teclado (lo da el contenedor: «Ocultar», tocar fuera y, desde la fase 19B, la flecha Atrás del sistema). */
    var ocultar: () -> Unit = {}

    /** El ajuste «Teclado alternativo (⇧)»: sin él la ⇧ no se enciende. */
    var tecladoAlternativo: Boolean by mutableStateOf(true)

    /** Hay un campo con el foco que se escribe con el teclado de la app. */
    val tecladoVisible: Boolean get() = destino != null && !android

    val admiteSaltoDeLinea: Boolean get() = destino?.variasLineas == true

    /** La barra ofrece la tecla ′ (campo con derivadas y escrito con el teclado de la app). */
    val admitePrima: Boolean get() = destino?.prima == true && !android

    fun enfocado(d: DestinoTeclado) {
        if (destino !== d) {
            destino = d
            android = false
        }
    }

    fun desenfocado(d: DestinoTeclado) {
        if (destino === d) {
            destino = null
            android = false
        }
    }

    fun usarAndroid() {
        if (destino != null) android = true
    }

    /** Vuelve al teclado de la app en el campo con el foco (botón «⌨ App»). */
    fun usarApp() {
        android = false
    }

    fun cambiarFamilia(f: FamiliaTeclas) {
        familia = f
        alternativa = false
    }

    fun pulsar(accion: AccionTecla) {
        when (accion) {
            AccionTecla.Mayusculas -> {
                mayusculas = !mayusculas
                alternativa = false
                return
            }
            AccionTecla.Alternativa -> {
                alternativa = !alternativa && tecladoAlternativo
                return
            }
            else -> alternativa = false
        }
        val d = destino ?: return
        d.escribir(EdicionCampo.aplicar(d.leer(), accion))
    }

    /** La tecla ↵ de la barra (solo en los campos de varias líneas). */
    fun saltoDeLinea() {
        val d = destino ?: return
        if (d.variasLineas) d.escribir(EdicionCampo.aplicar(d.leer(), AccionTecla.Insertar("\n")))
    }

    /** La tecla ′ de la barra: escribe `'` (el lector de EDO acepta `'` y `′`; dos seguidas, y″). Solo en los campos que la admiten. */
    fun prima() {
        val d = destino ?: return
        if (d.prima) d.escribir(EdicionCampo.aplicar(d.leer(), AccionTecla.Insertar(PRIMA)))
    }

    companion object {
        /** Lo que escribe la tecla ′: el apóstrofo ASCII, el de los ejemplos y la ayuda (y'' = -y). */
        const val PRIMA = "'"
    }
}

/** El teclado de la app de la pantalla (o del diálogo) en que está un campo; `null` = los campos usan el teclado de Android. */
val LocalTecladoApp = staticCompositionLocalOf<ControlTecladoApp?> { null }
