package android.os

/** Capa de compatibilidad (ordenador): no hay versión de Android; se dice el sistema y la versión de Java. */
object Build {
    val MANUFACTURER: String = System.getProperty("os.name") ?: ""
    val MODEL: String = System.getProperty("os.arch") ?: ""

    object VERSION {
        val RELEASE: String? = System.getProperty("os.version")
        const val SDK_INT: Int = 0
    }

    object VERSION_CODES {
        const val S = 31
    }
}
