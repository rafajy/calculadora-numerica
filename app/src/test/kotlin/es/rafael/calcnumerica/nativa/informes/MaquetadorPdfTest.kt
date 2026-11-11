package es.rafael.calcnumerica.nativa.informes

import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.plot.Polilinea
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * La maquetación del informe es geometría pura (con un medidor de texto falso, de ancho proporcional al número de caracteres): se prueba aquí
 * que nada se sale de la página A4, que las tablas largas se reparten en páginas repitiendo la cabecera, que las anchas se parten por
 * columnas, que los párrafos se ajustan al ancho y que el texto (con ñ y acentos) llega intacto a la página.
 */
class MaquetadorPdfTest {
    /** Ancho falso: medio cuerpo por carácter (algo más en negrita y en monoespaciada). */
    private val medidor = Medidor { texto, tamano, fuente ->
        texto.length * tamano * when (fuente) { Fuente.NORMAL -> 0.5f; Fuente.NEGRITA -> 0.55f; Fuente.MONO -> 0.6f }
    }

    private fun textos(p: PaginaMaquetada) = p.operaciones.filterIsInstance<OpTexto>()

    private fun modelo(vararg bloques: BloqueInforme) = ModeloInforme("Informe de prueba", "Método", "Calculadora Numérica · hoy", bloques.toList())

    /** Todo lo que se dibuja cae dentro de la página, y lo que no es el pie, dentro de los márgenes. */
    private fun dentroDeLaPagina(paginas: List<PaginaMaquetada>) {
        val f = FormatoPagina.A4
        for (p in paginas) for (op in p.operaciones) {
            when (op) {
                is OpTexto -> {
                    val ancho = medidor.ancho(op.texto, op.tamano, op.fuente)
                    assertTrue(op.x >= f.margenIzquierdo - 0.01f && op.x + ancho <= f.ancho - f.margenDerecho + 0.01f, "texto fuera de los márgenes: «${op.texto}» en x = ${op.x}")
                    assertTrue(op.y > 0f && op.y < f.alto, "texto fuera de la página: «${op.texto}» en y = ${op.y}")
                    if (!op.pie) assertTrue(op.y - op.tamano >= f.margenSuperior - 0.01f && op.y <= f.alto - f.margenInferior + 0.01f, "texto fuera de la zona útil: «${op.texto}» en y = ${op.y}")
                }
                is OpGrafico -> {
                    assertTrue(op.izquierda >= f.margenIzquierdo - 0.01f && op.izquierda + op.ancho <= f.ancho - f.margenDerecho + 0.01f)
                    assertTrue(op.arriba >= f.margenSuperior - 0.01f && op.arriba + op.alto <= f.alto - f.margenInferior + 0.01f)
                }
                is OpRect -> assertTrue(op.izquierda >= f.margenIzquierdo - 0.01f && op.derecha <= f.ancho - f.margenDerecho + 0.01f && op.abajo <= f.alto - f.margenInferior + 0.01f)
                is OpLinea -> assertTrue(op.x1 >= f.margenIzquierdo - 0.01f && op.x2 <= f.ancho - f.margenDerecho + 0.01f)
            }
        }
    }

    @Test
    fun formatoA4EnPuntos() {
        assertEquals(595, FormatoPagina.A4.ancho.toInt())
        assertEquals(842, FormatoPagina.A4.alto.toInt())
    }

    @Test
    fun tablaDe500FilasSeRepartePorPaginasRepitiendoLaCabecera() {
        val filas = List(500) { i -> listOf("$i", "fila-$i", "${i * 0.5}", "1e-$i") }
        val paginas = MaquetadorPdf.maquetar(modelo(BloqueInforme.Tabla(listOf("k", "xₖ", "f(xₖ)", "|Δ|"), filas, "Iteraciones")), medidor)
        assertTrue(paginas.size >= 5, "500 filas no caben en ${paginas.size} páginas")
        // cada fila aparece exactamente una vez, y en orden
        val apariciones = paginas.flatMap { p -> textos(p).filter { it.texto.startsWith("fila-") }.map { it.texto } }
        assertEquals(List(500) { "fila-$it" }, apariciones)
        // la cabecera se repite en toda página que lleva filas
        for (p in paginas) {
            if (textos(p).any { it.texto.startsWith("fila-") }) assertTrue(textos(p).any { it.texto == "x_k" && it.fuente == Fuente.NEGRITA }, "página ${p.numero} sin cabecera")
        }
        // en las páginas de continuación, el título dice que continúa
        assertTrue(textos(paginas[1]).any { it.texto.contains("continúa") })
        // pie con «página i de n» en todas
        for (p in paginas) assertTrue(textos(p).any { it.pie && it.texto == "Página ${p.numero} de ${paginas.size}" }, "página ${p.numero} sin número")
        dentroDeLaPagina(paginas)
    }

    @Test
    fun lasFilasDeUnaPaginaNoSePisan() {
        val filas = List(120) { i -> listOf("$i", "fila-$i") }
        val paginas = MaquetadorPdf.maquetar(modelo(BloqueInforme.Tabla(listOf("k", "x"), filas)), medidor)
        for (p in paginas) {
            val ys = textos(p).filter { it.texto.startsWith("fila-") }.map { it.y }
            for (i in 1 until ys.size) assertTrue(ys[i] - ys[i - 1] >= 8f, "filas a ${ys[i] - ys[i - 1]} pt en la página ${p.numero}")
        }
    }

    @Test
    fun unaTablaSinTituloRepiteElDeSuSeccionAlContinuar() {
        val filas = List(200) { i -> listOf("$i", "fila-$i") }
        val paginas = MaquetadorPdf.maquetar(modelo(BloqueInforme.Seccion("Tabla de iteraciones"), BloqueInforme.Tabla(listOf("k", "x"), filas)), medidor)
        assertTrue(paginas.size >= 2)
        assertTrue(textos(paginas[1]).any { it.texto == "Tabla de iteraciones (continúa)" })
    }

    @Test
    fun tablaAnchaSeParteEnGruposDeColumnasConLaPrimeraRepetida() {
        val columnas = List(20) { "columna$it" }
        val filas = List(10) { i -> List(20) { j -> if (j == 0) "k$i" else "1,234567890123e-1$j" } }
        val paginas = MaquetadorPdf.maquetar(modelo(BloqueInforme.Tabla(columnas, filas)), medidor)
        val todos = paginas.flatMap { textos(it) }
        for (c in columnas) assertTrue(todos.any { it.texto == c }, "falta la columna $c")
        // la primera columna (la de k) acompaña a cada grupo
        val grupos = todos.count { it.texto == "columna0" }
        assertTrue(grupos >= 2, "una tabla de 20 columnas anchas no cabe en un solo grupo")
        assertEquals(grupos * 1, todos.count { it.texto == "k3" })
        assertTrue(todos.any { it.texto.contains("columnas") }, "los grupos dicen qué columnas llevan")
        dentroDeLaPagina(paginas)
    }

    @Test
    fun parrafoLargoSeAjustaAlAnchoYConservaElTexto() {
        val texto = "La señal de año cambia: ñandú, cigüeña, acción, ¿qué? ¡sí! " .repeat(30).trim()
        val paginas = MaquetadorPdf.maquetar(modelo(BloqueInforme.Parrafo(texto)), medidor)
        val lineas = paginas.flatMap { textos(it) }.filter { !it.pie && it.tamano < 12f }.map { it.texto }
        assertTrue(lineas.size > 3)
        assertEquals(texto, lineas.joinToString(" "))
        assertTrue(lineas.any { "ñ" in it } && lineas.any { "ü" in it } && lineas.any { "¿" in it })
        dentroDeLaPagina(paginas)
    }

    @Test
    fun palabraMasLargaQueLaLineaSeCorta() {
        val larga = "x".repeat(400)
        val paginas = MaquetadorPdf.maquetar(modelo(BloqueInforme.Parrafo(larga, EstiloTexto.NUMERICO)), medidor)
        assertEquals(larga, paginas.flatMap { textos(it) }.filter { it.fuente == Fuente.MONO }.joinToString("") { it.texto })
        dentroDeLaPagina(paginas)
    }

    @Test
    fun graficoQueNoCabeSePasaALaPaginaSiguiente() {
        val relleno = List(45) { BloqueInforme.Parrafo("línea de relleno número $it") }
        val escena = PlotScene(listOf(Polilinea(doubleArrayOf(0.0, 1.0), doubleArrayOf(0.0, 1.0), 0xFF000000.toInt())))
        val paginas = MaquetadorPdf.maquetar(modelo(*(relleno + BloqueInforme.Grafico(escena, "Gráfica")).toTypedArray()), medidor)
        val conGrafico = paginas.filter { p -> p.operaciones.any { it is OpGrafico } }
        assertEquals(1, conGrafico.size)
        assertTrue(conGrafico[0].numero > 1)
        val g = conGrafico[0].operaciones.filterIsInstance<OpGrafico>().single()
        assertTrue(g.ancho > 300f && g.alto > 180f, "gráfica de ${g.ancho}×${g.alto} pt")
        // el título de la gráfica va en la misma página que la gráfica
        assertTrue(textos(conGrafico[0]).any { it.texto == "Gráfica" })
        dentroDeLaPagina(paginas)
    }

    @Test
    fun datosClaveValorConValoresLargos() {
        val datos = BloqueInforme.Datos(listOf("f(x)" to "x^3 - 2*x - 5 + " + "sin(x)*cos(x) + ".repeat(20) + "1", "a" to "2", "Señal" to "ñ"))
        val paginas = MaquetadorPdf.maquetar(modelo(BloqueInforme.Seccion("Datos del problema"), datos), medidor)
        val t = paginas.flatMap { textos(it) }
        assertTrue(t.any { it.texto == "f(x)" && it.fuente == Fuente.NEGRITA })
        assertTrue(t.count { it.fuente == Fuente.MONO } > 2, "el valor largo se parte en varias líneas")
        assertTrue(t.any { it.texto == "Señal" } && t.any { it.texto == "ñ" })
        dentroDeLaPagina(paginas)
    }

    @Test
    fun losIndicesQueNoEstanEnTodasLasFuentesSeEscribenConGuionBajoYCircunflejo() {
        val paginas = MaquetadorPdf.maquetar(modelo(BloqueInforme.Parrafo("xᵢ⁽ᵏ⁺¹⁾ y x²"), BloqueInforme.Tabla(listOf("k", "Aᵀ"), listOf(listOf("x₀", "2")))), medidor)
        val t = paginas.flatMap { textos(it) }.map { it.texto }
        assertTrue(t.contains("x_i^(k+1) y x²"))
        assertTrue(t.contains("A^T"))
        assertTrue(t.contains("x_0"), "en las celdas (monoespaciadas) también las cifras")
        assertTrue(t.none { s -> s.any { it == 'ᵢ' || it == 'ᵀ' || it == 'ᵏ' } })
    }

    @Test
    fun modeloSinBloquesDaUnaPaginaConElTitulo() {
        val paginas = MaquetadorPdf.maquetar(modelo(), medidor)
        assertEquals(1, paginas.size)
        assertTrue(textos(paginas[0]).any { it.texto == "Informe de prueba" })
        assertTrue(textos(paginas[0]).any { it.texto == "Página 1 de 1" })
    }

    @Test
    fun seccionNoQuedaHuerfanaAlFinalDeLaPagina() {
        val relleno = List(52) { BloqueInforme.Parrafo("relleno $it") }
        val bloques = relleno + BloqueInforme.Seccion("Sección final") + BloqueInforme.Parrafo("contenido de la sección")
        val paginas = MaquetadorPdf.maquetar(modelo(*bloques.toTypedArray()), medidor)
        val pagSeccion = paginas.first { p -> textos(p).any { it.texto == "Sección final" } }
        assertTrue(textos(pagSeccion).any { it.texto == "contenido de la sección" }, "el título de la sección quedó solo al pie de la página")
    }
}
