package es.rafael.calcnumerica.nativa.datos

/** En la web no hay base de datos Room (no existe para el navegador): solo sus constantes, que usa la sesión. */
abstract class AppDatabase {
    companion object {
        const val NOMBRE = "calculadora.db"
        const val NOMBRE_PROYECTO_INICIAL = "Proyecto 1"
    }
}
