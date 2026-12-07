package es.rafael.calcnumerica.nativa.web

/**
 * Las letras de la app en la web. En el navegador no hay letras del sistema: las da la página (carpeta «fuentes/»). Se descargan todas al
 * arrancar ([cargar]), antes de mostrar nada: Inter (la de la app, `R.font`) y DejaVu (la monoespaciada y la de los símbolos que Inter no tiene).
 */
object Fuentes {
    private val porArchivo = HashMap<String, ByteArray>()

    val DEJAVU = listOf("DejaVuSans.ttf", "DejaVuSans-Bold.ttf", "DejaVuSansMono.ttf")

    suspend fun cargar() {
        for (archivo in FUENTES.toList() + DEJAVU) {
            porArchivo[archivo] = Navegador.bytes("fuentes/$archivo") ?: error("no se pudo descargar la letra $archivo")
        }
    }

    fun bytes(archivo: String): ByteArray = porArchivo[archivo] ?: error("letra sin cargar: $archivo")

    fun bytesDe(resId: Int): ByteArray = bytes(Textos.archivoFuente(resId))
}
