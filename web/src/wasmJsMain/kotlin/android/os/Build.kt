package android.os

import es.rafael.calcnumerica.nativa.web.Navegador

/** Capa de compatibilidad (web): no hay versión de Android; se dice el navegador y su sistema. */
object Build {
    val MANUFACTURER: String get() = Navegador.nombre()
    val MODEL: String get() = ""
    object VERSION {
        val RELEASE: String? get() = Navegador.sistema()
        const val SDK_INT: Int = 0
    }
    object VERSION_CODES {
        const val S = 31
    }
}
