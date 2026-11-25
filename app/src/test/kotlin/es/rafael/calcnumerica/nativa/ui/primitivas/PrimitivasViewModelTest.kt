package es.rafael.calcnumerica.nativa.ui.primitivas

import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.symbolic.PrimitivaSimbolica
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import kotlin.math.PI
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Fase 27B: «Primitivas» con los ejemplos, guardar como función y los errores de entrada. */
@OptIn(ExperimentalCoroutinesApi::class)
class PrimitivasViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private suspend fun PrimitivasViewModel.resolver(bloque: EntradaPrimitiva.() -> EntradaPrimitiva = { this }): SalidaPrimitiva {
        cambiar(estado.value.entrada.bloque())
        calcular()
        return withTimeout(30_000) { estado.first { !it.enCurso && it.salida != SalidaPrimitiva.Nada }.salida }
    }

    @Test
    fun `los ejemplos`() = runBlocking<Unit> {
        val vm = PrimitivasViewModel(SesionCalculo())
        for (ej in EjemploPrimitiva.entries) {
            vm.ejemplo(ej)
            val t = assertIs<SalidaPrimitiva.Terminada>(vm.resolver(), ej.name)
            if (ej == EjemploPrimitiva.NO_ELEMENTAL) {
                assertTrue("no encontrada" in assertIs<Resultado.Fallo>(t.resultado).error.mensaje)
                continue
            }
            val r = assertIs<Resultado.Exito<*>>(t.resultado, "${ej.name}: ${t.resultado}")
            assertTrue(r.comprobacion!!.superada, ej.name)
            assertNotNull(t.grafica, ej.name)
        }
        vm.ejemplo(EjemploPrimitiva.SENO2)
        val t = assertIs<SalidaPrimitiva.Terminada>(vm.resolver())
        assertEquals(PI / 2, ((t.resultado as Resultado.Exito).valor as PrimitivaSimbolica).valor!!, 1e-12)
    }

    @Test
    fun `guardar la primitiva como funcion`() = runBlocking<Unit> {
        val sesion = SesionCalculo()
        val vm = PrimitivasViewModel(sesion)
        vm.ejemplo(EjemploPrimitiva.ATAN)
        vm.resolver()
        var error: Any? = "sin llamar"
        vm.guardarComoFuncion("F") { error = it }
        withTimeout(10_000) { while (error == "sin llamar") kotlinx.coroutines.delay(10) }
        assertEquals(null, error)
        val v = (sesion.interprete.ejecutar("F(1)") as Resultado.Exito).valor as es.rafael.calcnumerica.core.common.Valor.Escalar
        assertEquals(PI / 4, v.valor, 1e-15)
    }

    @Test
    fun `errores de entrada`() = runBlocking<Unit> {
        val vm = PrimitivasViewModel(SesionCalculo())
        assertEquals(CampoPrimitiva.FUNCION, assertIs<SalidaPrimitiva.ErrorEntrada>(vm.resolver { copy(funcion = "") }).campo)
        assertEquals(CampoPrimitiva.VARIABLE, assertIs<SalidaPrimitiva.ErrorEntrada>(vm.resolver { copy(funcion = "x", variable = "2x") }).campo)
        assertEquals(CampoPrimitiva.B, assertIs<SalidaPrimitiva.ErrorEntrada>(vm.resolver { copy(variable = "x", a = "0", b = "") }).campo)
    }
}
