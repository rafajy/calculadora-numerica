package es.rafael.calcnumerica.nativa.ui.fisica

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.physics.DiagramaBode
import es.rafael.calcnumerica.core.physics.SolucionAlterna
import es.rafael.calcnumerica.core.physics.SolucionContinua
import es.rafael.calcnumerica.core.physics.SolucionTransitoria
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
import kotlin.math.exp
import kotlin.math.sqrt
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Fase 24A: el módulo «Circuitos» con sus cuatro análisis, los ejemplos y los errores de entrada. */
@OptIn(ExperimentalCoroutinesApi::class)
class CircuitosViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private suspend fun CircuitosViewModel.resolver(bloque: EntradaCircuitos.() -> EntradaCircuitos = { this }): SalidaCirc {
        cambiar(estado.value.entrada.bloque())
        calcular()
        return withTimeout(60_000) { estado.first { !it.enCurso && it.salida != SalidaCirc.Nada }.salida }
    }

    private fun valor(s: SalidaCirc): ConSalidas {
        val t = assertIs<SalidaCirc.Terminada>(s)
        return assertIs<Resultado.Exito<ConSalidas>>(t.resultado, t.resultado.toString()).valor
    }

    @Test
    fun `por omision el divisor de tension`() = runBlocking<Unit> {
        val s = valor(CircuitosViewModel(SesionCalculo()).resolver()) as SolucionContinua
        assertEquals(7.5, s.tension("2")!!, 1e-13)
    }

    @Test
    fun `todos los ejemplos se calculan con su analisis`() = runBlocking<Unit> {
        val vm = CircuitosViewModel(SesionCalculo())
        for (ej in EjemploCirc.entries) {
            vm.ejemplo(ej)
            val t = assertIs<SalidaCirc.Terminada>(vm.resolver(), ej.name)
            assertEquals(ej.entrada.operacion, t.metodo, ej.name)
            assertIs<Resultado.Exito<ConSalidas>>(t.resultado, "${ej.name}: ${t.resultado}")
            if (ej.entrada.operacion == MetodoId.CIRC_BODE || ej.entrada.operacion == MetodoId.CIRC_TRANSITORIO) assertTrue(t.presentacion!!.escenas.isNotEmpty(), ej.name)
        }
    }

    @Test
    fun `resonancia, alterna y carga RC con sus valores analiticos`() = runBlocking<Unit> {
        val vm = CircuitosViewModel(SesionCalculo())
        vm.ejemplo(EjemploCirc.RESONANCIA)
        val b = valor(vm.resolver()) as DiagramaBode
        assertEquals(1 / (2 * PI * sqrt(0.01 * 1e-5)), b.pico!!.frecuencia, 1e-6)
        assertEquals(sqrt(1000.0) / 10, b.q!!, 1e-9)
        vm.ejemplo(EjemploCirc.ALTERNA)
        val a = valor(vm.resolver()) as SolucionAlterna
        val w = 2 * PI * 1000
        assertEquals(w * 0.01 - 1 / (w * 1e-5), a.impedanciaEntrada!!.im, 1e-10)
        vm.ejemplo(EjemploCirc.RC)
        val r = valor(vm.resolver()) as SolucionTransitoria
        assertEquals(5 * (1 - exp(-r.t.last() / 1e-3)), r.tension("2", r.t.size - 1)!!, 1e-6)
        // la frecuencia admite expresiones y sufijos
        val f = valor(vm.resolver { copy(operacion = MetodoId.CIRC_ALTERNA, netlist = "V1 1 0 AC 1\nR1 1 2 1k\nC1 2 0 1u", frecuencia = "1000/(2*pi)") }) as SolucionAlterna
        assertEquals(-0.5, f.tension("2")!!.im, 1e-12)
        val g = valor(vm.resolver { copy(frecuencia = "1k") }) as SolucionAlterna
        assertEquals(1000.0, g.frecuencia)
    }

    @Test
    fun `errores de entrada en su campo`() = runBlocking<Unit> {
        val vm = CircuitosViewModel(SesionCalculo())
        fun campo(s: SalidaCirc) = assertIs<SalidaCirc.ErrorEntrada>(s, s.toString()).campo
        assertEquals(CampoCirc.NETLIST, campo(vm.resolver { copy(netlist = "R1 1 2") }))
        assertEquals(CampoCirc.NETLIST, campo(vm.resolver { copy(netlist = "") }))
        val base = EntradaCircuitos()
        assertEquals(CampoCirc.SALIDA, campo(vm.resolver { base.copy(operacion = MetodoId.CIRC_BODE, salida = "") }))
        assertEquals(CampoCirc.F_MAX, campo(vm.resolver { base.copy(operacion = MetodoId.CIRC_BODE, fMin = "10", fMax = "5") }))
        assertEquals(CampoCirc.PUNTOS, campo(vm.resolver { base.copy(operacion = MetodoId.CIRC_BODE, puntos = "x") }))
        assertEquals(CampoCirc.ENTRADA, campo(vm.resolver { base.copy(operacion = MetodoId.CIRC_BODE, entrada = "R1") }))
        assertEquals(CampoCirc.PASO, campo(vm.resolver { base.copy(operacion = MetodoId.CIRC_TRANSITORIO, paso = "1n", tFinal = "1") }))
        assertEquals(CampoCirc.T_FINAL, campo(vm.resolver { base.copy(operacion = MetodoId.CIRC_TRANSITORIO, tFinal = "-1") }))
        assertEquals(CampoCirc.FRECUENCIA, campo(vm.resolver { base.copy(operacion = MetodoId.CIRC_ALTERNA, frecuencia = "abc") }))
        // un error del cálculo (nodo flotante) es un fallo del resultado, no de un campo
        val t = assertIs<SalidaCirc.Terminada>(vm.resolver { base.copy(netlist = "V1 1 0 5\nR1 1 0 1\nR2 2 3 1") })
        assertTrue(assertIs<Resultado.Fallo>(t.resultado).error.mensaje.contains("tierra"))
        assertNotNull(t.entrada)
    }
}
