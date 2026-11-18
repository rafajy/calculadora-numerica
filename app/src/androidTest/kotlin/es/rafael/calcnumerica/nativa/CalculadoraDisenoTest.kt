package es.rafael.calcnumerica.nativa

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.nativa.ui.calculadora.AccionesCalculadora
import es.rafael.calcnumerica.nativa.ui.calculadora.CalculadoraContenido
import es.rafael.calcnumerica.nativa.ui.calculadora.EntradaHistorial
import es.rafael.calcnumerica.nativa.ui.calculadora.EstadoCalculadora
import es.rafael.calcnumerica.nativa.ui.calculadora.Estimacion
import es.rafael.calcnumerica.nativa.ui.calculadora.ModoCalculadora
import es.rafael.calcnumerica.nativa.ui.calculadora.TextoEditable
import es.rafael.calcnumerica.nativa.ui.diagnostico.SalidaExpresion
import es.rafael.calcnumerica.nativa.ui.teclado.DisposicionTeclado
import es.rafael.calcnumerica.nativa.ui.teclado.FamiliaTeclas
import es.rafael.calcnumerica.nativa.ui.teclado.PerfilTeclado
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño de la calculadora: 42 teclas (7 filas × 6) y las 10 familias más «Todas f(x)» visibles a la vez, sin recortes ni solapes, en tres tamaños de móvil. */
@RunWith(AndroidJUnit4::class)
class CalculadoraDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    private fun tecla(fila: Int, columna: Int) = regla.onNodeWithTag("tecla_${fila}_$columna")

    private val estados = listOf(
        EstadoCalculadora(),
        EstadoCalculadora(editor = TextoEditable("1+".repeat(60) + "1", 121)),
        EstadoCalculadora(
            editor = TextoEditable("sin(30)", 7),
            salidaSimple = Valor.Escalar(0.5),
            favoritas = setOf("sin", "cos", "atan2", "hypot"),
        ),
        EstadoCalculadora(
            modo = ModoCalculadora.HISTORIAL,
            historial = List(12) { EntradaHistorial("1+".repeat(it + 1) + "1", Valor.Escalar(it * 1.5 + 2), it + 1) } + EntradaHistorial(null, Valor.Escalar(7.0), 13),
        ),
        EstadoCalculadora(
            editor = TextoEditable("2+*3", 4),
            error = SalidaExpresion("2+*3", Resultado.fallo(ErrorNumerico.ExpresionInvalida(2, "no se esperaba «*»"))),
        ),
        EstadoCalculadora(salidaSimple = Valor.Matriz(2, 2, doubleArrayOf(1.0, 2.0, 3.0, 4.0)), funcionesUsuario = listOf("f", "g", "area")),
        // fase 19A: un resultado de integral con su error estimado y su método debajo
        EstadoCalculadora(
            salidaSimple = Valor.Escalar(0.7468241328124271),
            estimacionSimple = Estimacion(1.1e-16, es.rafael.calcnumerica.core.common.MetodoId.INTEG_GK_ADAPTATIVO),
        ),
        // fase 21A: una condición con su «falso» y el aviso de la coma flotante debajo
        EstadoCalculadora(
            salidaSimple = Valor.Escalar(0.0),
            notaSimple = es.rafael.calcnumerica.nativa.ui.calculadora.NotaResultado(
                false,
                listOf(
                    "0,30000000000000004 y 0,3 no son iguales en coma flotante (difieren en 5,551115123125783E-17): los decimales como 0,1 no se " +
                        "guardan exactos en binario. Para comparar con tolerancia usa isclose(a, b)",
                ),
            ),
        ),
    )

    private fun cruza(a: DpRect, b: DpRect): Boolean {
        val tolerancia = 0.5.dp
        return a.left < b.right - tolerancia && b.left < a.right - tolerancia && a.top < b.bottom - tolerancia && b.top < a.bottom - tolerancia
    }

    /** El texto de [etiqueta] (sin fusionar con la tecla) cabe sin recortarse. */
    private fun sinRecorte(etiqueta: String): Boolean = recorte(etiqueta) == null

    /**
     * `null` si el texto de [etiqueta] cabe en su nodo; si no, sus medidas (para el mensaje de la prueba). Se mide la LÍNEA dibujada, no
     * `hasVisualOverflow`: con `softWrap = false` el párrafo toma el ancho máximo permitido y ese indicador sale verdadero aunque el texto quepa.
     */
    private fun recorte(etiqueta: String): String? {
        val nodo = regla.onNodeWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNode()
        val resultados = ArrayList<androidx.compose.ui.text.TextLayoutResult>()
        nodo.config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action?.invoke(resultados)
        val r = resultados.firstOrNull() ?: return "sin medidas"
        val anchoLinea = r.getLineRight(0) - r.getLineLeft(0)
        val cabe = r.lineCount == 1 && anchoLinea <= nodo.size.width + 1f && r.getLineBottom(0) <= nodo.size.height + 1f
        return if (cabe) null else "nodo ${nodo.size}, línea de $anchoLinea × ${r.getLineBottom(0)}, ${r.lineCount} líneas, letra ${r.layoutInput.style.fontSize}"
    }

    /**
     * Fase 18A: en cada tecla con alternativa, la etiqueta pequeña (arriba a la derecha) y la grande caben dentro de la tecla, sin recortarse y sin
     * tocarse, con la ⇧ suelta y pulsada, en todas las familias y en los tres tamaños (en 320×640 las teclas miden unos 30 dp de alto).
     */
    @Test
    fun lasAlternativasNoTapanLaEtiquetaEnTresTamanos() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoCalculadora())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        CalculadoraContenido(estado, AccionesCalculadora.Vacias)
                    }
                }
            }
        }
        var comprobadas = 0
        // fase 18B: también en los tres tamaños de la alternativa (Ajustes → Teclado)
        for (tamano in es.rafael.calcnumerica.nativa.datos.TamanoAlternativas.entries)
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) for (activa in listOf(false, true)) for (familia in FamiliaTeclas.entries) {
            ancho = w
            alto = h
            val perfil = PerfilTeclado.entries.first { familia in it.orden }
            estado = EstadoCalculadora(familia = familia, perfil = perfil, alternativa = activa, funcionesUsuario = listOf("f"), variablesUsuario = listOf("a"), tamanoAlternativas = tamano)
            regla.waitForIdle()
            val filas = DisposicionTeclado.filas(familia, listOf("f"), listOf("a"), alternativaActiva = activa)
            for ((i, fila) in filas.withIndex()) for ((j, t) in fila.withIndex()) {
                val donde = "tecla $i,$j («${t.etiqueta}») en ${w}x$h, familia $familia, ⇧ ${if (activa) "pulsada" else "suelta"}, alternativa $tamano"
                val base = "tecla_${i}_$j"
                recorte("${base}_texto")?.let { throw AssertionError("la etiqueta se recorta: $donde: $it") }
                if (t.alternativa == null) continue
                val caja = regla.onNodeWithTag(base).getUnclippedBoundsInRoot()
                val grande = regla.onNodeWithTag("${base}_texto", useUnmergedTree = true).getUnclippedBoundsInRoot()
                val pequena = regla.onNodeWithTag("${base}_alt", useUnmergedTree = true).getUnclippedBoundsInRoot()
                for ((nombre, b) in listOf("grande" to grande, "pequeña" to pequena)) {
                    assertTrue("la etiqueta $nombre se sale de la $donde: $b en $caja", b.left >= caja.left - 0.5.dp && b.right <= caja.right + 0.5.dp && b.top >= caja.top - 0.5.dp && b.bottom <= caja.bottom + 0.5.dp)
                }
                assertFalse("las etiquetas se tocan en la $donde: $grande y $pequena", cruza(grande, pequena))
                assertTrue("la pequeña no está arriba a la derecha en la $donde", pequena.top <= grande.top && pequena.right >= grande.right - 0.5.dp)
                assertTrue("la etiqueta pequeña se recorta: $donde", sinRecorte("${base}_alt"))
                comprobadas++
            }
        }
        assertTrue("pocas teclas con alternativa comprobadas: $comprobadas", comprobadas > 1500)
    }

    /** Fase 18B: el ajuste cambia de verdad el tamaño de la alternativa (Pequeño < Mediano < Grande) donde hay sitio. */
    @Test
    fun elTamanoDeLasAlternativasCambiaConElAjuste() {
        var estado by mutableStateOf(EstadoCalculadora())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / 360f, ventana.height / 780f)
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(360.dp, 780.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        CalculadoraContenido(estado, AccionesCalculadora.Vacias)
                    }
                }
            }
        }
        val altos = es.rafael.calcnumerica.nativa.datos.TamanoAlternativas.entries.map { tamano ->
            estado = EstadoCalculadora(familia = FamiliaTeclas.TRIG, tamanoAlternativas = tamano)
            regla.waitForIdle()
            // la ⇧ de las teclas fijas («(» con «[») y una científica («sin» con «asin»)
            listOf("tecla_2_3_alt", "tecla_0_0_alt").map { regla.onNodeWithTag(it, useUnmergedTree = true).getUnclippedBoundsInRoot().let { b -> b.bottom - b.top } }
        }
        for (k in 0..1) {
            assertTrue("la alternativa no crece con el ajuste: ${altos.map { it[k] }}", altos[0][k] < altos[1][k] && altos[1][k] < altos[2][k])
        }
    }

    @Test
    fun cuarentaYDosTeclasEnSieteFilasSeVenEnTresTamanos() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoCalculadora())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        CalculadoraContenido(estado, AccionesCalculadora.Vacias)
                    }
                }
            }
        }
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            // fase 17H: Física solo está en el perfil «Ciencias»; cada familia se prueba con un perfil que la tiene
            for (base in estados) for (familia in FamiliaTeclas.entries) {
                ancho = w
                alto = h
                val perfil = PerfilTeclado.entries.first { familia in it.orden }
                estado = base.copy(familia = familia, perfil = perfil)
                regla.waitForIdle()
                val donde = "${w}x$h, familia $familia, ${base.editor.texto.take(12)}"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                val teclas = ArrayList<DpRect>()
                // fase 18D: ABC tiene 7 filas de 10 (con la barra espaciadora de 5), y sus teclas son más estrechas, como en el teclado de un móvil
                val filas = DisposicionTeclado.filas(familia, base.funcionesUsuario, base.variablesUsuario)
                val anchoMinimo = if (familia == FamiliaTeclas.ABC) 25.dp else 40.dp
                for ((i, fila) in filas.withIndex()) for (j in fila.indices) {
                    val nodo = tecla(i, j)
                    try {
                        nodo.assertIsDisplayed()
                    } catch (e: AssertionError) {
                        throw AssertionError("tecla $i,$j no se ve en $donde: ${e.message}", e)
                    }
                    val b = nodo.getUnclippedBoundsInRoot()
                    assertTrue("tecla $i,$j se sale del marco en $donde: $b", b.left >= dentro.left - 0.5.dp && b.right <= dentro.right + 0.5.dp && b.top >= dentro.top - 0.5.dp && b.bottom <= dentro.bottom + 0.5.dp)
                    assertTrue("tecla $i,$j demasiado pequeña en $donde: ${b.right - b.left} × ${b.bottom - b.top}", (b.right - b.left) >= anchoMinimo * fila[j].ancho && (b.bottom - b.top) >= 30.dp)
                    teclas.add(b)
                }
                assertEquals(if (familia == FamiliaTeclas.ABC) 68 else 42, teclas.size) // ABC: 66 + < y > (pedido al probar la 21A)
                assertEquals(DisposicionTeclado.FILAS, filas.size)
                for (a in teclas.indices) for (b in a + 1 until teclas.size) {
                    assertFalse("las teclas $a y $b se solapan en $donde", cruza(teclas[a], teclas[b]))
                }
                for (etiqueta in listOf("boton_calcular_arriba", "boton_calcular_abajo", "editor_propio", "boton_modulos", "boton_angulo", "boton_deshacer", "boton_rehacer", "boton_teclado_sistema", "boton_modo")) {
                    regla.onNodeWithTag(etiqueta).assertIsDisplayed()
                    val b = regla.onNodeWithTag(etiqueta).getUnclippedBoundsInRoot()
                    assertTrue("$etiqueta se sale del ancho en $donde: $b", b.left >= dentro.left - 0.5.dp && b.right <= dentro.right + 0.5.dp)
                    for (t in teclas) assertFalse("$etiqueta se solapa con una tecla en $donde", cruza(b, t))
                }
                // las 11 familias del perfil y «Todas f(x)»
                val pestanas = (perfil.orden.map { it.clave } + "todas").map { clave ->
                    regla.onNodeWithTag("familia_$clave").assertIsDisplayed()
                    regla.onNodeWithTag("familia_$clave").getUnclippedBoundsInRoot().also {
                        assertTrue("pestaña $clave se sale del ancho en $donde: $it", it.left >= dentro.left - 0.5.dp && it.right <= dentro.right + 0.5.dp)
                        assertTrue("pestaña $clave demasiado estrecha en $donde: $it", it.right - it.left >= 40.dp)
                        // el texto, con margen dentro de la pestaña (pedido al probar la 21C: el paréntesis de «Todas f(x)» tocaba el borde)
                        val texto = regla.onNodeWithTag("familia_${clave}_texto", useUnmergedTree = true).getUnclippedBoundsInRoot()
                        assertTrue("el texto de la pestaña $clave toca el borde en $donde: $texto en $it", texto.left >= it.left + 2.dp && texto.right <= it.right - 2.dp && texto.top >= it.top - 0.5.dp && texto.bottom <= it.bottom + 0.5.dp)
                    }
                }
                for (a in pestanas.indices) {
                    for (t in teclas) assertFalse("la pestaña $a se solapa con una tecla en $donde", cruza(pestanas[a], t))
                    for (b in a + 1 until pestanas.size) assertFalse("las pestañas $a y $b se solapan en $donde", cruza(pestanas[a], pestanas[b]))
                }
                assertTrue("las pestañas van sobre las teclas en $donde", pestanas.maxOf { it.bottom } <= teclas.minOf { it.top })
                if (h > w) { // en vertical, «= Calcular» está arriba Y debajo del teclado
                    val arriba = regla.onNodeWithTag("boton_calcular_arriba").getUnclippedBoundsInRoot()
                    val abajo = regla.onNodeWithTag("boton_calcular_abajo").getUnclippedBoundsInRoot()
                    assertTrue("«= Calcular» de arriba debe estar sobre el teclado en $donde", arriba.bottom <= teclas.minOf { it.top })
                    assertTrue("«= Calcular» de abajo debe estar bajo el teclado en $donde", abajo.top >= teclas.maxOf { it.bottom })
                }
            }
        }
    }
}
