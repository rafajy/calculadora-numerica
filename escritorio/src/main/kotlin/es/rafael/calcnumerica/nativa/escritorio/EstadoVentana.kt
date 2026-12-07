package es.rafael.calcnumerica.nativa.escritorio

import java.awt.Rectangle
import java.io.File
import java.util.Properties

/**
 * El tamaño y el sitio de la ventana, para abrirla la próxima vez como se dejó (en `ventana.properties`, junto a los datos de la app).
 * [x] e [y] nulos: donde la ponga el sistema (centrada). Se guardan en píxeles lógicos (los de AWT y Compose, no los físicos).
 */
data class EstadoVentana(val x: Int?, val y: Int?, val ancho: Int, val alto: Int, val maximizada: Boolean) {
    /** Lo escribe en [archivo]; si no se puede (disco lleno, sin permiso), no pasa nada: la próxima vez abrirá como siempre. */
    fun guardar(archivo: File) {
        runCatching {
            val p = Properties()
            x?.let { p["x"] = it.toString() }
            y?.let { p["y"] = it.toString() }
            p["ancho"] = ancho.toString()
            p["alto"] = alto.toString()
            p["maximizada"] = maximizada.toString()
            archivo.parentFile?.mkdirs()
            archivo.outputStream().use { p.store(it, "Calculadora Numérica: la ventana") }
        }
    }

    companion object {
        /** Como abre la primera vez: del tamaño de un móvil grande, centrada. */
        val POR_OMISION = EstadoVentana(null, null, 480, 900, false)
        const val ANCHO_MINIMO = 360
        const val ALTO_MINIMO = 480

        /**
         * Lee el estado de [archivo] y lo ajusta a las [pantallas] de ahora: si el sitio guardado ya no cae en ninguna (un monitor que se ha
         * quitado) se olvida el sitio, y el tamaño se lleva entre el mínimo y el de la pantalla mayor. Sin archivo o con uno roto: [POR_OMISION].
         */
        fun leer(archivo: File, pantallas: List<Rectangle>): EstadoVentana {
            val p = runCatching { Properties().apply { archivo.inputStream().use { load(it) } } }.getOrNull() ?: return POR_OMISION
            val ancho = p.getProperty("ancho")?.toIntOrNull() ?: return POR_OMISION
            val alto = p.getProperty("alto")?.toIntOrNull() ?: return POR_OMISION
            val maxAncho = pantallas.maxOfOrNull { it.width } ?: Int.MAX_VALUE
            val maxAlto = pantallas.maxOfOrNull { it.height } ?: Int.MAX_VALUE
            val a = ancho.coerceIn(ANCHO_MINIMO, maxOf(ANCHO_MINIMO, maxAncho))
            val h = alto.coerceIn(ALTO_MINIMO, maxOf(ALTO_MINIMO, maxAlto))
            var x = p.getProperty("x")?.toIntOrNull()
            var y = p.getProperty("y")?.toIntOrNull()
            // el sitio vale si la barra de título (la franja de arriba de la ventana) se ve en alguna pantalla: así siempre se puede arrastrar
            if (x == null || y == null || pantallas.none { it.intersects(Rectangle(x!!, y!!, a, 40)) }) {
                x = null
                y = null
            }
            return EstadoVentana(x, y, a, h, p.getProperty("maximizada") == "true")
        }
    }
}
