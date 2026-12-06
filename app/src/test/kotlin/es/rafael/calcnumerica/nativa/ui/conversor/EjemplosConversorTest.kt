package es.rafael.calcnumerica.nativa.ui.conversor

import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

/** El Conversor con el armazón común (propuesta aceptada tras los lotes 5 y 6): sus ejemplos, cada uno con su valor de referencia. */
@OptIn(ExperimentalCoroutinesApi::class)
class EjemplosConversorTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    /** Valores de referencia exactos por definición de las unidades (NIST SP 811, 2008, apéndice B). */
    private val esperado = mapOf(
        EjemploConversor.HERVIR to 212.0, // 100 °C = 212 °F
        EjemploConversor.AUTOPISTA to 120.0 / 3.6, // 120 km/h = 33,3… m/s
        EjemploConversor.ATMOSFERA to 101.325, // 1 atm = 101,325 kPa
        EjemploConversor.DIETA to 2000 * 4.184, // 2000 kcal (termoquímicas) = 8368 kJ
        EjemploConversor.DISCO to 1e12 / 1024.0 / 1024.0 / 1024.0, // 1 TB = 931,32… GiB
        EjemploConversor.MILLA to 1.609344, // 1 mi = 1,609344 km
    )

    @Test
    fun `cada ejemplo pone su magnitud y sus unidades y da su valor de referencia`() {
        assertEquals(EjemploConversor.entries.toSet(), esperado.keys)
        for (ej in EjemploConversor.entries) {
            val vm = ConversorViewModel(SesionCalculo())
            vm.ejemplo(ej)
            val e = vm.estado.value.entrada
            assertEquals(ej.magnitud, e.magnitud, "$ej")
            assertEquals(ej.de, e.unidadDe.id, "$ej: la unidad de partida existe")
            assertEquals(ej.a, e.unidadA.id, "$ej: la unidad de llegada existe")
            assertIs<SalidaConversor.Nada>(vm.estado.value.salida, "$ej: el ejemplo solo rellena")
            vm.convertir()
            val t = assertIs<SalidaConversor.Terminada>(vm.estado.value.salida)
            val v = (assertIs<Resultado.Exito<*>>(t.resultado).valor as Valor.Escalar).valor
            val ref = esperado.getValue(ej)
            assertEquals(ref, v, 1e-12 * ref, "$ej")
        }
    }

    @Test
    fun `al menos tres ejemplos y de magnitudes distintas`() {
        assertTrue(EjemploConversor.entries.size >= 3)
        assertEquals(EjemploConversor.entries.size, EjemploConversor.entries.map { it.magnitud }.toSet().size)
        assertEquals(EjemploConversor.entries.size, EjemploConversor.entries.map { it.etiqueta }.toSet().size)
    }
}
