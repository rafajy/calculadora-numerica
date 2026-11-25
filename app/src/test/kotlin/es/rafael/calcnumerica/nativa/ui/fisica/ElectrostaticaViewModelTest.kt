package es.rafael.calcnumerica.nativa.ui.fisica

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.physics.CampoPlano
import es.rafael.calcnumerica.core.physics.Electrostatica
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

/** Fase 26E: el módulo «Electrostática»: los ejemplos, Gauss y Ampère por la interfaz, el condensador y los errores de entrada en su campo. */
@OptIn(ExperimentalCoroutinesApi::class)
class ElectrostaticaViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private suspend fun ElectrostaticaViewModel.resolver(bloque: EntradaElectrostatica.() -> EntradaElectrostatica = { this }): SalidaElec {
        cambiar(estado.value.entrada.bloque())
        calcular()
        return withTimeout(120_000) { estado.first { !it.enCurso && it.salida != SalidaElec.Nada }.salida }
    }

    private fun valor(s: SalidaElec): ConSalidas {
        val t = assertIs<SalidaElec.Terminada>(s)
        return assertIs<Resultado.Exito<ConSalidas>>(t.resultado, t.resultado.toString()).valor
    }

    @Test
    fun `todos los ejemplos se calculan con su mapa`() = runBlocking<Unit> {
        val vm = ElectrostaticaViewModel(SesionCalculo())
        for (ej in EjemploElec.entries) {
            vm.ejemplo(ej)
            val s = vm.resolver()
            valor(s)
            assertNotNull(assertIs<SalidaElec.Terminada>(s).mapa, ej.name)
        }
    }

    @Test
    fun `Gauss Ampere y el condensador por la interfaz`() = runBlocking<Unit> {
        val vm = ElectrostaticaViewModel(SesionCalculo())
        vm.ejemplo(EjemploElec.GAUSS)
        val g = valor(vm.resolver()) as CampoPlano
        assertEquals(1e-9 / Electrostatica.EPSILON0, g.flujo!!, 1e-6)
        vm.ejemplo(EjemploElec.CORRIENTES)
        val a = valor(vm.resolver()) as CampoPlano
        assertEquals(Electrostatica.MU0 * 10, a.flujo!!, 1e-15)
        vm.ejemplo(EjemploElec.CONDENSADOR)
        val c = valor(vm.resolver()) as CampoPlano
        // placas de 2 m separadas 0,5 m: ε₀w/d = 4ε₀ más los bordes y la caja
        assertTrue(c.capacidad!! > 4 * Electrostatica.EPSILON0 && c.capacidad!! < 8 * Electrostatica.EPSILON0, "${c.capacidad}")
        assertEquals(MetodoId.FIS_CONDUCTORES, (vm.estado.value.salida as SalidaElec.Terminada).metodo)
    }

    @Test
    fun `errores de entrada en su campo`() = runBlocking<Unit> {
        val vm = ElectrostaticaViewModel(SesionCalculo())
        fun campo(s: SalidaElec) = assertIs<SalidaElec.ErrorEntrada>(s, s.toString()).campo
        val base = EntradaElectrostatica()
        assertEquals(CampoElec.CARGAS, campo(vm.resolver { base.copy(cargas = "0, 0") }))
        assertEquals(CampoElec.CARGAS, campo(vm.resolver { base.copy(cargas = "", hilos = "") }))
        assertEquals(CampoElec.VISTA, campo(vm.resolver { base.copy(vista = "2, -2, -2, 2") }))
        assertEquals(CampoElec.CIRCULO, campo(vm.resolver { base.copy(circulo = "0, 0, -1") }))
        assertEquals(CampoElec.CELDAS, campo(vm.resolver { base.copy(celdas = "5") }))
        assertEquals(CampoElec.CORRIENTES, campo(vm.resolver { base.copy(operacion = MetodoId.FIS_MAGNETOSTATICA, corrientes = "0 0 x") }))
        assertEquals(CampoElec.CONDUCTORES, campo(vm.resolver { base.copy(operacion = MetodoId.FIS_CONDUCTORES, conductores = "circulo 0 0 1 1") }))
        assertEquals(CampoElec.CONDUCTORES, campo(vm.resolver { base.copy(operacion = MetodoId.FIS_CONDUCTORES, conductores = "disco 0 0 1") }))
        // dos fuentes en el mismo sitio: fallo del cálculo, no de un campo
        val t = assertIs<SalidaElec.Terminada>(vm.resolver { base.copy(cargas = "0, 0, 1e-9\n0, 0, 2e-9") })
        assertIs<Resultado.Fallo>(t.resultado)
    }
}
