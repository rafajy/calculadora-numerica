package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.csv.OpcionesCsv
import es.rafael.calcnumerica.core.expr.ModoAngulo
import es.rafael.calcnumerica.nativa.datos.Proyecto
import es.rafael.calcnumerica.nativa.ui.csv.DialogoExportarCsv
import es.rafael.calcnumerica.nativa.ui.csv.DialogoImportarCsv
import es.rafael.calcnumerica.nativa.ui.proyectos.ProyectosContenido
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Los diálogos de CSV (importar tabla o función tabulada, exportar) y el de importar un proyecto, sin pasar por el selector del sistema. */
@RunWith(AndroidJUnit4::class)
class DialogosCsvTest {
    @get:Rule
    val regla = createComposeRule()

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta).fetchSemanticsNodes().isNotEmpty()

    private class Guardado(var nombre: String? = null, var valor: Valor? = null)

    private fun importar(texto: String, guardado: Guardado, errorAlGuardar: ErrorNumerico? = null) {
        regla.setContent {
            CalculadoraTheme {
                DialogoImportarCsv(texto, "datos", { nombre, valor, fin ->
                    guardado.nombre = nombre
                    guardado.valor = valor
                    fin(errorAlGuardar)
                }, {})
            }
        }
    }

    @Test
    fun seDetectanLasOpcionesYSeMuestraLaVistaPrevia() {
        val g = Guardado()
        importar("x;y\n0;0\n1;2\n3;3\n", g)
        regla.onNodeWithTag("csv_resumen").assertTextContains("filas: 3", substring = true)
        regla.onNodeWithTag("csv_vista_previa").assertIsDisplayed()
        regla.onNodeWithTag("csv_guardar").assertIsEnabled().performClick()
        assertEquals("datos", g.nombre)
        val t = g.valor as Valor.Tabla
        assertEquals(listOf("x", "y"), t.columnas)
        assertEquals(3, t.numFilas)
    }

    @Test
    fun cambiarElDecimalOSeparadorCambiaLaLecturaYUnErrorSenalaLaCelda() {
        val g = Guardado()
        importar("x;y\n1,5;2\n3;4,25\n", g)
        regla.onNodeWithTag("csv_dec_punto").performClick() // con decimal «.» las comas no son números
        regla.onNodeWithTag("csv_error").assertTextContains("no es un número", substring = true)
        regla.onNodeWithTag("csv_guardar").assertIsNotEnabled()
        regla.onNodeWithTag("csv_dec_coma").performClick()
        regla.onNodeWithTag("csv_guardar").assertIsEnabled()
        regla.onNodeWithTag("csv_cabecera").performClick() // sin cabecera, «x» e «y» no son números
        regla.onNodeWithTag("csv_error").assertTextContains("fila 1", substring = true)
    }

    @Test
    fun unaFuncionTabuladaSeEvaluaPorInterpolacionYFueraDeDominioNoHayValor() {
        val g = Guardado()
        importar("x;y\n0;0\n1;2\n3;3\n", g)
        regla.onNodeWithTag("csv_como_funcion").performClick()
        regla.onNodeWithTag("csv_nombre").performTextReplacement("t")
        regla.onNodeWithTag("csv_guardar").assertIsEnabled().performClick()
        val f = g.valor as Valor.FuncionTabulada
        assertEquals("t", g.nombre)
        assertEquals(2.5, f.evaluar(2.0)!!, 0.0)
        assertNull(f.evaluar(4.0))
    }

    @Test
    fun abscisasNoCrecientesDanUnErrorClaroYNoSePuedeGuardar() {
        val g = Guardado()
        importar("x;y\n0;0\n2;1\n1;5\n", g)
        regla.onNodeWithTag("csv_como_funcion").performClick()
        regla.onNodeWithTag("csv_error_funcion").assertTextContains("estrictamente crecientes", substring = true)
        regla.onNodeWithTag("csv_guardar").assertIsNotEnabled()
        regla.onNodeWithTag("csv_como_tabla").performClick() // como tabla sí vale
        regla.onNodeWithTag("csv_guardar").assertIsEnabled()
    }

    @Test
    fun unNombreRechazadoDejaElDialogoAbiertoConSuMotivo() {
        val g = Guardado()
        importar("x\n1\n2\n", g, errorAlGuardar = ErrorNumerico.ExpresionInvalida(0, "«pi» está reservado"))
        regla.onNodeWithTag("csv_nombre").performTextReplacement("pi")
        regla.onNodeWithTag("csv_guardar").performClick()
        regla.onNodeWithTag("csv_error_nombre").assertTextContains("reservado", substring = true)
        assertNotNull(g.valor)
    }

    @Test
    fun elDialogoDeExportarEntregaLasOpcionesElegidas() {
        var opciones: OpcionesCsv? = null
        var bom = false
        regla.setContent { CalculadoraTheme { DialogoExportarCsv({ o, b -> opciones = o; bom = b }, {}) } }
        regla.onNodeWithTag("csvx_sep_,").performClick() // coma de separador ⇒ el decimal pasa a punto
        regla.onNodeWithTag("csvx_bom").performClick()
        regla.onNodeWithTag("csvx_cabecera").performClick() // sin cabecera
        regla.onNodeWithTag("csvx_exportar").performClick()
        assertEquals(OpcionesCsv(',', '.', false), opciones)
        assertTrue(bom)
    }

    @Test
    fun importarUnProyectoOfreceNuevoOFusionar() {
        var nuevo = 0
        var fusionar = 0
        regla.setContent {
            CalculadoraTheme {
                ProyectosContenido(
                    proyectos = listOf(Proyecto(1, "Proyecto 1", ModoAngulo.RADIANES)),
                    activo = Proyecto(1, "Proyecto 1", ModoAngulo.RADIANES),
                    copias = emptyList(), aviso = null, hayArchivoPendiente = true,
                    onVolver = {}, onCrear = { _, _ -> }, onAbrir = {}, onRenombrar = { _, _, _ -> }, onDuplicar = {}, onBorrar = {}, onExportar = {},
                    onElegirArchivo = {}, onImportarComoNuevo = { nuevo++ }, onFusionar = { fusionar++ }, onCancelarImportacion = {}, onRestaurar = {}, onAvisoMostrado = {},
                )
            }
        }
        regla.onNodeWithTag("dialogo_importar").assertIsDisplayed()
        regla.onNodeWithTag("importar_fusionar").performClick()
        regla.onNodeWithTag("importar_nuevo").performClick()
        assertEquals(1 to 1, nuevo to fusionar)
        assertTrue(existe("boton_importar_json"))
    }
}
