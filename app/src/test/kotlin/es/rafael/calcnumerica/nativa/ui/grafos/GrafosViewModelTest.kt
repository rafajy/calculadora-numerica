package es.rafael.calcnumerica.nativa.ui.grafos

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.graph.AbsorcionMarkov
import es.rafael.calcnumerica.core.graph.ArbolMinimo
import es.rafael.calcnumerica.core.graph.CaminosMinimos
import es.rafael.calcnumerica.core.graph.Estacionaria
import es.rafael.calcnumerica.core.graph.FlujoMaximo
import es.rafael.calcnumerica.core.graph.PageRank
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
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Fase 25E: «Grafos y Markov» con los ejemplos del plan y los errores de entrada. */
@OptIn(ExperimentalCoroutinesApi::class)
class GrafosViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private suspend fun GrafosViewModel.resolver(bloque: EntradaGrafo.() -> EntradaGrafo = { this }): SalidaGrafo {
        cambiar(estado.value.entrada.bloque())
        calcular()
        return withTimeout(30_000) { estado.first { !it.enCurso && it.salida != SalidaGrafo.Nada }.salida }
    }

    @Test
    fun `los ejemplos del plan`() = runBlocking<Unit> {
        val vm = GrafosViewModel(SesionCalculo())
        for (ej in EjemploGrafo.entries) {
            vm.ejemplo(ej)
            val t = assertIs<SalidaGrafo.Terminada>(vm.resolver(), ej.name)
            if (ej == EjemploGrafo.CICLO_NEGATIVO) {
                val f = assertIs<Resultado.Fallo>(t.resultado)
                assertTrue("ciclo negativo" in assertIs<ErrorNumerico.ProblemaIncompatible>(f.error).mensaje)
                continue
            }
            val v: ConSalidas = assertIs<Resultado.Exito<ConSalidas>>(t.resultado, "${ej.name}: ${t.resultado}").valor
            assertNotNull(t.dibujo, ej.name)
            when (ej) {
                EjemploGrafo.DIJKSTRA -> { v as CaminosMinimos; assertEquals(9.0, v.distancias[t.nombres.indexOf("x")]); assertEquals(listOf("s", "y", "t", "x"), v.camino(t.nombres.indexOf("x"))!!.map { t.nombres[it] }) }
                EjemploGrafo.ARBOL -> assertEquals(37.0, (v as ArbolMinimo).peso)
                EjemploGrafo.FLUJO -> assertEquals(23.0, (v as FlujoMaximo).valor)
                EjemploGrafo.PAGERANK -> assertEquals(1.0, (v as PageRank).rangos.sum(), 1e-12)
                EjemploGrafo.DOS_ESTADOS -> { v as Estacionaria; assertEquals(0.25, v.pi[0], 1e-14); assertEquals(0.75, v.pi[1], 1e-14) }
                EjemploGrafo.RUINA -> { v as AbsorcionMarkov; assertEquals(0.4, v.probabilidades[1][1], 1e-14) }
                EjemploGrafo.CICLO_NEGATIVO -> Unit
            }
        }
    }

    @Test
    fun `errores de entrada`() = runBlocking<Unit> {
        val vm = GrafosViewModel(SesionCalculo())
        assertEquals(CampoGrafo.ARISTAS, assertIs<SalidaGrafo.ErrorEntrada>(vm.resolver { copy(aristas = "") }).campo)
        assertEquals(CampoGrafo.ARISTAS, assertIs<SalidaGrafo.ErrorEntrada>(vm.resolver { copy(aristas = "a b c d") }).campo)
        assertEquals(CampoGrafo.ORIGEN, assertIs<SalidaGrafo.ErrorEntrada>(vm.resolver { copy(aristas = "a b 1", origen = "q") }).campo)
        assertEquals(CampoGrafo.MATRIZ, assertIs<SalidaGrafo.ErrorEntrada>(vm.resolver { copy(operacion = OperacionGrafo.MARKOV_ESTACIONARIA, matriz = "0.5 x") }).campo)
        // una matriz no estocástica: fallo tipado del núcleo
        val t = assertIs<SalidaGrafo.Terminada>(vm.resolver { copy(matriz = "0.5 0.6\n0.5 0.5") })
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(t.resultado).error)
    }
}
