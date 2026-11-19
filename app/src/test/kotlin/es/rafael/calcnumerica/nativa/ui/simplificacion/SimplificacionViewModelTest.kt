package es.rafael.calcnumerica.nativa.ui.simplificacion

import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.expr.ModoAngulo
import es.rafael.calcnumerica.core.symbolic.Formato
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import es.rafael.calcnumerica.nativa.ui.Formularios
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Módulo «Simplificación» (fase 22B): el formulario, los supuestos, los errores de cada campo, los ejemplos y «Guardar como función». */
@OptIn(ExperimentalCoroutinesApi::class)
class SimplificacionViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private fun calcular(e: EntradaSimplificacion, c: Contexto = Contexto()) =
        InterpreteSimplificacion.calcular(e, c, ContextoLimitado(Limites.Predeterminados))

    @Test
    fun `la fraccion del fichero, los supuestos por variable y los errores en su campo`() {
        val r = ((calcular(EntradaSimplificacion()) as SalidaSimplificacion.Terminada).resultado as Resultado.Exito).valor
        assertEquals("x + 1", r.texto)
        assertEquals(listOf("x ≠ 1"), r.condiciones)
        val p = ((calcular(EntradaSimplificacion("sqrt(x^2)", positivas = "x")) as SalidaSimplificacion.Terminada).resultado as Resultado.Exito).valor
        assertEquals("x", p.texto)
        val f = ((calcular(EntradaSimplificacion("x^4 - 1", formato = Formato.FACTORIZADO)) as SalidaSimplificacion.Terminada).resultado as Resultado.Exito).valor
        assertEquals("(x - 1)*(x + 1)*(x^2 + 1)", f.texto)
        // grados: el modo de la sesión
        val g = Contexto().also { it.modoAngulo = ModoAngulo.GRADOS }
        assertEquals("1/2", (((calcular(EntradaSimplificacion("sin(30)"), g) as SalidaSimplificacion.Terminada).resultado as Resultado.Exito).valor).texto)
        // errores
        assertEquals(CampoSimplificacion.EXPRESION, (calcular(EntradaSimplificacion("")) as SalidaSimplificacion.ErrorEntrada).campo)
        assertEquals(CampoSimplificacion.EXPRESION, (calcular(EntradaSimplificacion("[1, 2]")) as SalidaSimplificacion.ErrorEntrada).campo)
        assertEquals(CampoSimplificacion.POSITIVAS, (calcular(EntradaSimplificacion("x", positivas = "2x")) as SalidaSimplificacion.ErrorEntrada).campo)
        assertEquals(CampoSimplificacion.NO_NULAS, (calcular(EntradaSimplificacion("x", noNulas = "x+")) as SalidaSimplificacion.ErrorEntrada).campo)
    }

    @Test
    fun `cada ejemplo se simplifica y comprueba, y el resultado se guarda como funcion de sus variables`() = runBlocking {
        val sesion = SesionCalculo()
        val vm = SimplificacionViewModel(sesion)
        repeat(SimplificacionViewModel.EJEMPLOS.size) {
            vm.ejemplo()
            vm.calcular()
            val s = withTimeout(30_000) { vm.estado.first { !it.enCurso && it.salida is SalidaSimplificacion.Terminada }.salida } as SalidaSimplificacion.Terminada
            val r = (s.resultado as Resultado.Exito).valor
            assertTrue("${s.entrada.expresion}: ${r.comprobacion.equivalentes}", r.comprobacion.equivalentes)
        }
        // el último ejemplo: 1/x + 1/(x + 1) factorizado
        var error: es.rafael.calcnumerica.core.common.ErrorNumerico? = es.rafael.calcnumerica.core.common.ErrorNumerico.Cancelado
        vm.guardarComoFuncion("g") { error = it }
        withTimeout(10_000) { while (error == es.rafael.calcnumerica.core.common.ErrorNumerico.Cancelado) kotlinx.coroutines.delay(10) }
        assertNull(error)
        val v = sesion.interprete.ejecutar("g(1)")
        assertEquals(1.5, ((v as Resultado.Exito).valor as es.rafael.calcnumerica.core.common.Valor.Escalar).valor, 1e-15)
        val e = EntradaSimplificacion("a", "b", "c", Formato.FACTORIZADO)
        assertEquals(e, Formularios.SIMPLIFICACION.restaurar(Formularios.SIMPLIFICACION.guardar(e)))
    }
}
