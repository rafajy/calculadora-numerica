package es.rafael.calcnumerica.nativa.ui.conversor

import androidx.annotation.StringRes
import es.rafael.calcnumerica.core.units.Magnitud
import es.rafael.calcnumerica.nativa.R

/**
 * Los ejemplos del Conversor en la línea «Ejemplos para probar» del armazón común (propuesta aceptada tras los lotes 5 y 6: no tenía ninguno).
 * Cada uno pone su [magnitud], el [valor] y las unidades [de] y [a] (por su id); [etiqueta] es la de las pruebas.
 */
enum class EjemploConversor(@StringRes val nombre: Int, @StringRes val queMuestra: Int, val magnitud: Magnitud, val valor: String, val de: String, val a: String) {
    HERVIR(R.string.cv_ej_hervir, R.string.cv_ej_hervir_que, Magnitud.TEMPERATURA, "100", "C", "F"),
    AUTOPISTA(R.string.cv_ej_autopista, R.string.cv_ej_autopista_que, Magnitud.VELOCIDAD, "120", "km/h", "m/s"),
    ATMOSFERA(R.string.cv_ej_atmosfera, R.string.cv_ej_atmosfera_que, Magnitud.PRESION, "1", "atm", "kPa"),
    DIETA(R.string.cv_ej_dieta, R.string.cv_ej_dieta_que, Magnitud.ENERGIA, "2000", "kcal", "kJ"),
    DISCO(R.string.cv_ej_disco, R.string.cv_ej_disco_que, Magnitud.INFORMACION, "1", "TB", "GiB"),
    MILLA(R.string.cv_ej_milla, R.string.cv_ej_milla_que, Magnitud.LONGITUD, "1", "mi", "km"),
    ;

    /** La etiqueta de prueba del ejemplo (`cv_ej_<nombre>`). */
    val etiqueta: String get() = "cv_ej_${name.lowercase()}"

    /** El formulario con este ejemplo. */
    fun entrada(): EntradaConversor = EntradaConversor(magnitud = magnitud, valor = valor, de = de, a = a)
}
