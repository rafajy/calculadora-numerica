package es.rafael.calcnumerica.nativa.informes

import java.io.OutputStream

/** El informe PDF en la web: pendiente (fase W4). Hasta entonces, exportar avisa con un mensaje claro. */
object EscritorPdf {
    @Suppress("UNUSED_PARAMETER")
    fun escribir(modelo: ModeloInforme, salida: OutputStream, formato: FormatoPagina = FormatoPagina.A4, comprobar: () -> Unit = {}): Int =
        throw UnsupportedOperationException("el PDF todavía no está disponible en la versión web")
}
