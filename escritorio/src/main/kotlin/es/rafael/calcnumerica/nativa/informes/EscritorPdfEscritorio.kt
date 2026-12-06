package es.rafael.calcnumerica.nativa.informes

import java.io.OutputStream

/**
 * El informe PDF en ordenador: PENDIENTE. En Android lo escribe `PdfDocument` del sistema; la parte gráfica de Compose en escritorio (Skia) no
 * trae escritor de PDF. Hasta decidir cómo hacerlo, exportar avisa con un mensaje claro (la pantalla lo muestra como error del informe).
 */
object EscritorPdf {
    @Suppress("UNUSED_PARAMETER")
    fun escribir(modelo: ModeloInforme, salida: OutputStream, formato: FormatoPagina = FormatoPagina.A4, comprobar: () -> Unit = {}): Int =
        throw UnsupportedOperationException("el PDF todavía no está disponible en la versión de ordenador")
}
