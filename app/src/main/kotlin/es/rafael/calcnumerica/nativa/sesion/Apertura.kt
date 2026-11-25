package es.rafael.calcnumerica.nativa.sesion

import androidx.annotation.StringRes
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.dominio.RUTA_FOURIER
import es.rafael.calcnumerica.nativa.dominio.RUTA_GRAFICOS
import es.rafael.calcnumerica.nativa.dominio.RUTA_INTEGRALES
import es.rafael.calcnumerica.nativa.dominio.RUTA_RAICES

/**
 * Fase 28G: lo que un módulo lleva a otro con «Abrir en…», sin pasar por una variable. El destino lo recoge (una sola vez) al abrirse.
 */
sealed interface Apertura {
    /**
     * Una función de x escrita en el lenguaje (a precisión completa) y el intervalo en el que tiene sentido, como texto (números o expresiones,
     * igual que los escribe el usuario; `null` = el que tenga el destino).
     */
    data class Funcion(val expresion: String, val a: String? = null, val b: String? = null) : Apertura

    /**
     * Una señal muestreada uniformemente: sus valores, la frecuencia de muestreo y de dónde viene. Viaja aparte (no como texto: el campo de datos
     * es una expresión de 10 000 caracteres como mucho) y el campo del destino muestra su [etiqueta]; si se borra o cambia, deja de usarse.
     */
    class Senal(val valores: DoubleArray, val fs: Double, val origen: String) : Apertura {
        val etiqueta: String get() = "«$origen de la EDO: ${valores.size} muestras»"
    }
}

/** Los módulos que saben recibir algo, con su ruta de navegación y su nombre en el menú «Abrir en…». */
enum class DestinoApertura(val ruta: String, @StringRes val nombre: Int, val recibeFunciones: Boolean) {
    INTEGRALES(RUTA_INTEGRALES, R.string.mod_integrales, true),
    RAICES(RUTA_RAICES, R.string.mod_raices, true),
    GRAFICOS(RUTA_GRAFICOS, R.string.mod_graficos, true),
    FOURIER(RUTA_FOURIER, R.string.mod_fourier, false),
}

/** Un número escrito para el lenguaje con todas sus cifras («1.0E-5» → «1.0e-5»). */
internal fun numeroApertura(x: Double): String = x.toString().replace("E", "e")

/**
 * La componente [componente] de una solución de EDO como señal uniforme para Fourier: tal cual si los instantes ya están equiespaciados (pasos
 * fijos) y caben; si no, remuestreada en [maximo] puntos con la función tabulada de la solución (spline cúbico con las derivadas f(t, y), 10B).
 * `null` si hay menos de 8 instantes o el tiempo no avanza.
 */
fun senalDeSolucion(sol: es.rafael.calcnumerica.core.ode.SolucionEdo, componente: Int = 0, maximo: Int = 4096): Apertura.Senal? {
    val t = sol.t
    val n = t.size
    if (n < 8 || componente !in sol.nombres.indices) return null
    val t0 = t.first()
    val t1 = t.last()
    val largo = kotlin.math.abs(t1 - t0)
    if (!(largo > 0) || !largo.isFinite()) return null
    val paso = largo / (n - 1)
    val uniforme = (1 until n).all { kotlin.math.abs(kotlin.math.abs(t[it] - t[it - 1]) - paso) <= 1e-9 * paso }
    val nombre = sol.nombres[componente]
    if (uniforme && n <= maximo) {
        val y = sol.y
        return Apertura.Senal(DoubleArray(n) { y[it][componente] }, 1 / paso, nombre)
    }
    val f = sol.comoTabulada(componente) ?: return null
    val m = minOf(n, maximo)
    val h = largo / (m - 1)
    val desde = minOf(t0, t1)
    val v = DoubleArray(m)
    for (k in 0 until m) v[k] = f.evaluar(desde + k * h) ?: return null
    return Apertura.Senal(v, 1 / h, nombre)
}
