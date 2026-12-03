package es.rafael.calcnumerica.nativa.dominio

import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.ParametroId
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.plot.LineaVertical
import es.rafael.calcnumerica.core.plot.Puntos
import es.rafael.calcnumerica.nativa.ui.Formularios
import es.rafael.calcnumerica.nativa.ui.raices.BuscarRaiz
import es.rafael.calcnumerica.nativa.ui.raices.CampoRaices
import es.rafael.calcnumerica.nativa.ui.raices.EntradaRaices
import es.rafael.calcnumerica.nativa.ui.raices.InterpreteRaices
import es.rafael.calcnumerica.nativa.ui.raices.buscarEfectivo
import es.rafael.calcnumerica.nativa.ui.raices.camposOpcionalesRaices
import es.rafael.calcnumerica.nativa.ui.raices.usa
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

/**
 * Fase 30D (usabilidad, formularios de todos los módulos): etiquetas cortas con su explicación debajo, la fórmula en notación matemática bajo
 * los campos que la merecen, la alternativa explícita de Raíces («entre dos valores» o «cerca de un valor») y la minigráfica de f(x) de
 * Integrales, Derivadas y Optimización.
 */
class Fase30DTest {
    private val xml = File("src/main/res/values/strings.xml").readText()

    private fun cadena(nombre: String): String? = Regex("<string name=\"$nombre\">(.*?)</string>").find(xml)?.groupValues?.get(1)

    @Test
    fun `una etiqueta larga se queda en lo corto y su explicacion va debajo`() {
        assertEquals("a" to "extremo izquierdo", EtiquetaCorta.partir("a (extremo izquierdo)"))
        assertEquals("Tolerancia relativa" to "por ejemplo 1e-8", EtiquetaCorta.partir("Tolerancia relativa (por ejemplo 1e-8)"))
        // la explicación puede llevar paréntesis dentro
        assertEquals("Función g" to "x = g(x)", EtiquetaCorta.partir("Función g (x = g(x))"))
        // corta, sin paréntesis final o sin nada antes: igual
        assertEquals("a (izquierda)" to null, EtiquetaCorta.partir("a (izquierda)"))
        assertEquals("Función f(x) de la variable x" to null, EtiquetaCorta.partir("Función f(x) de la variable x"))
        assertEquals("(solo un paréntesis muy largo)" to null, EtiquetaCorta.partir("(solo un paréntesis muy largo)"))
        assertEquals("Puntos (x, y) separados por líneas" to null, EtiquetaCorta.partir("Puntos (x, y) separados por líneas"))
        // un paréntesis sin cerrar bien: igual
        assertEquals("Pesos de la regla (ver g(x)" to null, EtiquetaCorta.partir("Pesos de la regla (ver g(x)"))
    }

    @Test
    fun `la formula sale solo si aporta algo`() {
        // fracciones, potencias, raíces, griegas, subíndices, valor absoluto: sí
        for (t in listOf("1/(1+x^2)", "x^2 - 2", "sqrt(x)", "sin(pi*x)", "x_1 + 2", "abs(x - 1)", "exp(-x)/x")) {
            assertNotNull(FormulaCampo.caja(t), t)
        }
        // un número, un nombre, una lista, un texto mal escrito o vacío: no
        for (t in listOf("1e-10", "0", "x", "x, y", "-1.2, 1", "sin(x", "", "   ", "sin(x) + cos(x)", "2*x + 1")) {
            assertNull(FormulaCampo.caja(t), t)
        }
        // ni un texto desmesurado (una tabla pegada)
        assertNull(FormulaCampo.caja((1..200).joinToString("+") { "x^$it" }))
    }

    @Test
    fun `raices dice si busca entre dos valores o cerca de uno`() {
        val auto = EntradaRaices(metodo = MetodoId.RAICES_AUTOMATICO)
        // sin elegir: lo deduce de los datos (solo x₀ escrito: cerca; si no, entre dos valores)
        assertEquals(BuscarRaiz.ENTRE, auto.buscarEfectivo())
        assertEquals(BuscarRaiz.CERCA, auto.copy(x0 = "1").buscarEfectivo())
        assertEquals(BuscarRaiz.ENTRE, auto.copy(x0 = "1", a = "0", b = "2").buscarEfectivo())
        assertEquals(BuscarRaiz.CERCA, auto.copy(a = "0", b = "2", buscar = BuscarRaiz.CERCA).buscarEfectivo())
        // el automático usa solo lo de la alternativa elegida; a la vista, solo esos datos
        assertTrue(ParametroId.PUNTO_INICIAL !in auto.usa() && ParametroId.INTERVALO in auto.usa())
        val cerca = auto.copy(buscar = BuscarRaiz.CERCA)
        assertTrue(ParametroId.INTERVALO !in cerca.usa() && ParametroId.PUNTO_INICIAL in cerca.usa())
        assertEquals(setOf(CampoRaices.A, CampoRaices.B), camposOpcionalesRaices(auto).first)
        assertEquals(setOf(CampoRaices.X0), camposOpcionalesRaices(cerca).first)
        // los otros métodos, como siempre
        val newton = EntradaRaices(metodo = MetodoId.NEWTON, buscar = BuscarRaiz.ENTRE)
        assertEquals(MetodoId.NEWTON.parametros, newton.usa())
        // al calcular: «cerca» sin x₀ señala x₀ (no a); «entre» sin a señala a
        val ctx = Contexto()
        assertEquals(CampoRaices.X0, InterpreteRaices.planear(cerca.copy(funcion = "x^2-2", a = "0", b = "2"), ctx).second?.campo)
        assertEquals(CampoRaices.A, InterpreteRaices.planear(auto.copy(funcion = "x^2-2", x0 = "1", buscar = BuscarRaiz.ENTRE), ctx).second?.campo)
        assertNotNull(InterpreteRaices.planear(cerca.copy(funcion = "x^2-2", x0 = "1"), ctx).first)
        // la elección se guarda con el formulario
        val vuelta = assertNotNull(Formularios.RAICES.restaurar(Formularios.RAICES.guardar(cerca)))
        assertEquals(BuscarRaiz.CERCA, vuelta.buscar)
        // y sus textos
        for (c in listOf("rz_buscar_titulo", "rz_buscar_entre", "rz_buscar_cerca")) assertTrue(cadena(c) != null, c)
    }

    @Test
    fun `la minigrafica de una funcion marca su intervalo o su punto`() {
        val ctx = Contexto()
        assertNull(VistaPreviaFuncion.preparar("", "x", null, null, null, ctx))
        assertNull(VistaPreviaFuncion.preparar("sin(", "x", null, null, null, ctx))
        // Integrales: [a, b] marcado con dos líneas
        val conIntervalo = assertNotNull(VistaPreviaFuncion.preparar("x^2", "x", "0", "2", null, ctx))()
        assertEquals(2, conIntervalo.primitivas.count { it is LineaVertical })
        assertEquals(-0.4, conIntervalo.ejeX.min!!, 1e-12)
        // Derivadas: el punto marcado
        val conPunto = assertNotNull(VistaPreviaFuncion.preparar("t^3", "t", null, null, "1", ctx))()
        assertEquals(1, conPunto.primitivas.count { it is Puntos })
        // un extremo que no es un número no se marca, pero la curva sale
        val sinMarca = assertNotNull(VistaPreviaFuncion.preparar("x^2", "x", "0", "b?", null, ctx))()
        assertEquals(0, sinMarca.primitivas.count { it is LineaVertical })
    }
}
