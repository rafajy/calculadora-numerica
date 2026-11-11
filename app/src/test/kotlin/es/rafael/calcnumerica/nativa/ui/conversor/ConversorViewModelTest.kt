package es.rafael.calcnumerica.nativa.ui.conversor

import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.units.Magnitud
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ConversorViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private fun ConversorViewModel.valor(): Double {
        val t = assertIs<SalidaConversor.Terminada>(estado.value.salida)
        return (assertIs<Resultado.Exito<*>>(t.resultado).valor as Valor.Escalar).valor
    }

    @Test
    fun `convierte con expresiones y variables de la sesion`() = runBlocking<Unit> {
        val sesion = SesionCalculo()
        sesion.definir("t = 20")
        val vm = ConversorViewModel(sesion)
        vm.magnitud(Magnitud.TEMPERATURA)
        vm.cambiar(vm.estado.value.entrada.copy(valor = "t + 5", de = "C", a = "F"))
        vm.convertir()
        assertEquals(77.0, vm.valor())
        // la tabla de todas las unidades
        val t = vm.estado.value.salida as SalidaConversor.Terminada
        assertEquals(Magnitud.TEMPERATURA.unidades.size, t.todas.size)
        assertEquals(298.15, t.todas.first { it.unidad.id == "K" }.valor)
        // intercambiar
        vm.intercambiar()
        vm.cambiar(vm.estado.value.entrada.copy(valor = "77"))
        vm.convertir()
        assertEquals(25.0, vm.valor())
    }

    @Test
    fun `cambiar de magnitud pone su unidad base y la siguiente`() {
        val vm = ConversorViewModel(SesionCalculo())
        vm.magnitud(Magnitud.INFORMACION)
        assertEquals("B", vm.estado.value.entrada.de)
        assertEquals("bit", vm.estado.value.entrada.a)
        vm.cambiar(vm.estado.value.entrada.copy(valor = "1", de = "KiB", a = "B"))
        vm.convertir()
        assertEquals(1024.0, vm.valor())
    }

    @Test
    fun `errores de entrada y del conversor`() {
        val vm = ConversorViewModel(SesionCalculo())
        vm.cambiar(vm.estado.value.entrada.copy(valor = ""))
        vm.convertir()
        assertEquals(Motivo.Falta, assertIs<SalidaConversor.ErrorEntrada>(vm.estado.value.salida).motivo)
        vm.cambiar(vm.estado.value.entrada.copy(valor = "2 +"))
        vm.convertir()
        assertIs<Motivo.Texto>(assertIs<SalidaConversor.ErrorEntrada>(vm.estado.value.salida).motivo)
        vm.cambiar(vm.estado.value.entrada.copy(valor = "sqrt(-1)"))
        vm.convertir()
        assertEquals(Motivo.NoEsNumero, assertIs<SalidaConversor.ErrorEntrada>(vm.estado.value.salida).motivo)
        vm.magnitud(Magnitud.TEMPERATURA)
        vm.cambiar(vm.estado.value.entrada.copy(valor = "-300", de = "C", a = "K"))
        vm.convertir()
        val t = assertIs<SalidaConversor.Terminada>(vm.estado.value.salida)
        val f = assertIs<Resultado.Fallo>(t.resultado)
        assertTrue("cero absoluto" in assertIs<ErrorNumerico.ParametroInvalido>(f.error).mensaje)
        assertTrue(t.todas.isEmpty())
    }

    @Test
    fun `cada magnitud tiene su nombre`() {
        assertEquals(23, Magnitud.entries.map { it.nombreRes() }.toSet().size)
    }
}
