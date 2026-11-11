package es.rafael.calcnumerica.nativa.informes

import es.rafael.calcnumerica.core.plot.PlotScene

/** Cómo se ve un párrafo: texto normal, número o expresión (monoespaciada), nota pequeña o aviso. */
enum class EstiloTexto { NORMAL, NUMERICO, PEQUENO, AVISO }

/**
 * El contenido de un informe, sin geometría: lo arma [ConstructorInforme] a partir de un resultado y lo reparte en páginas [MaquetadorPdf].
 * Todo el texto llega ya en español (de `strings.xml` o de los mensajes de `:core`).
 */
sealed interface BloqueInforme {
    /** Un título de sección. */
    class Seccion(val titulo: String) : BloqueInforme

    /** Un párrafo que se ajusta al ancho; un salto de línea empieza otra línea. */
    class Parrafo(val texto: String, val estilo: EstiloTexto = EstiloTexto.NORMAL) : BloqueInforme

    /** Pares «nombre: valor» (los datos del problema, un resultado escalar), con el valor en letra monoespaciada. */
    class Datos(val filas: List<Pair<String, String>>) : BloqueInforme

    /** Una tabla: si no cabe a lo ancho se parte en grupos de columnas (repitiendo la primera) y si no cabe a lo alto, en páginas. */
    class Tabla(val columnas: List<String>, val filas: List<List<String>>, val titulo: String? = null) : BloqueInforme

    /** Una gráfica, que se dibuja VECTORIAL con el mismo renderizador que la pantalla. */
    class Grafico(val escena: PlotScene, val titulo: String?) : BloqueInforme
}

/**
 * Un informe: [titulo] y [subtitulo] en la primera página, [pie] en todas (con «página i de n»), y los [bloques] en orden.
 * Los textos de la maquetación ([paginaDe], [continua], [columnasDe]) vienen de `strings.xml` en la app; los valores por omisión son
 * los mismos textos, para las pruebas.
 */
class ModeloInforme(
    val titulo: String,
    val subtitulo: String?,
    val pie: String,
    val bloques: List<BloqueInforme>,
    val paginaDe: (Int, Int) -> String = { i, n -> "Página $i de $n" },
    val continua: (String) -> String = { if (it.isEmpty()) "(continúa)" else "$it (continúa)" },
    val columnasDe: (Int, Int, Int) -> String = { a, b, n -> "columnas $a a $b de $n" },
)
