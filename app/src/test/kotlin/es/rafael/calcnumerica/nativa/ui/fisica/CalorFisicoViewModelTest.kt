package es.rafael.calcnumerica.nativa.ui.fisica

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.physics.CalorFisico
import es.rafael.calcnumerica.core.physics.SolucionCalorFisico
import es.rafael.calcnumerica.core.physics.TipoFronteraTermica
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
import kotlin.math.exp
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Fase 24B: el módulo «Calor físico» con sus ejemplos, los materiales y los errores de entrada. */
@OptIn(ExperimentalCoroutinesApi::class)
class CalorFisicoViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private suspend fun CalorFisicoViewModel.resolver(bloque: EntradaCalor.() -> EntradaCalor = { this }): SalidaCalor {
        cambiar(estado.value.entrada.bloque())
        calcular()
        return withTimeout(60_000) { estado.first { !it.enCurso && it.salida != SalidaCalor.Nada }.salida }
    }

    private fun valor(s: SalidaCalor): SolucionCalorFisico {
        val t = assertIs<SalidaCalor.Terminada>(s)
        return assertIs<Resultado.Exito<ConSalidas>>(t.resultado, t.resultado.toString()).valor as SolucionCalorFisico
    }

    @Test
    fun `todos los ejemplos se calculan y cierran el balance`() = runBlocking<Unit> {
        val vm = CalorFisicoViewModel(SesionCalculo())
        for (ej in EjemploCalor.entries) {
            vm.ejemplo(ej)
            val s = vm.resolver()
            val v = valor(s)
            assertTrue(v.residuoBalance < 1e-9, "${ej.name}: ${v.residuoBalance}")
            assertNotNull(assertIs<SalidaCalor.Terminada>(s).presentacion, ej.name)
        }
    }

    @Test
    fun `enfriamiento newtoniano, barra aislada y radiacion con sus valores`() = runBlocking<Unit> {
        val vm = CalorFisicoViewModel(SesionCalculo())
        vm.ejemplo(EjemploCalor.ENFRIAMIENTO)
        val e = valor(vm.resolver())
        val tau = 8933.0 * 385 * 0.01 / 20
        assertEquals(20 + 80 * exp(-3600 / tau), e.medias.last(), 0.05)
        vm.ejemplo(EjemploCalor.AISLADA)
        val a = valor(vm.resolver())
        assertEquals(0.0, a.energia.last(), 1e-9 * a.escalaEnergia)
        assertEquals(a.medias.first(), a.medias.last(), 1e-9) // se conserva la media inicial (49,7 en la malla: el nodo x = 0,1 ya vale 20)
        vm.ejemplo(EjemploCalor.RADIACION)
        val r = valor(vm.resolver())
        val t = r.final.last() + 273.15
        // estacionario: k(T0 − TL)/L = εσ(TL⁴ − T∞⁴)
        assertEquals(14.9 * (500 - r.final.last()) / 0.1, 0.8 * CalorFisico.SIGMA * (t * t * t * t - 293.15 * 293.15 * 293.15 * 293.15), 1e-3)
    }

    @Test
    fun `los materiales rellenan k, rho y c`() = runBlocking<Unit> {
        val vm = CalorFisicoViewModel(SesionCalculo())
        vm.material("cobre")
        assertEquals("401.0", vm.estado.value.entrada.k)
        assertEquals("8933.0", vm.estado.value.entrada.rho)
        assertEquals("385.0", vm.estado.value.entrada.c)
    }

    @Test
    fun `errores de entrada en su campo`() = runBlocking<Unit> {
        val vm = CalorFisicoViewModel(SesionCalculo())
        fun campo(s: SalidaCalor) = assertIs<SalidaCalor.ErrorEntrada>(s, s.toString()).campo
        assertEquals(CampoCalor.K, campo(vm.resolver { copy(k = "0") }))
        assertEquals(CampoCalor.INICIAL, campo(vm.resolver { EntradaCalor(inicial = "") }))
        assertEquals(CampoCalor.INICIAL, campo(vm.resolver { EntradaCalor(inicial = "x +") }))
        assertEquals(CampoCalor.FUENTE, campo(vm.resolver { EntradaCalor(fuente = "q(") }))
        assertEquals(CampoCalor.DER_EPS, campo(vm.resolver { EntradaCalor(derTipo = TipoFronteraTermica.RADIACION, derEps = "2") }))
        assertEquals(CampoCalor.IZQ_H, campo(vm.resolver { EntradaCalor(izqTipo = TipoFronteraTermica.CONVECCION, izqH = "-1") }))
        assertEquals(CampoCalor.NX, campo(vm.resolver { EntradaCalor(nx = "1") }))
        assertEquals(CampoCalor.NT, campo(vm.resolver { EntradaCalor(nt = "x") }))
        // por debajo del cero absoluto: fallo del cálculo
        val t = assertIs<SalidaCalor.Terminada>(vm.resolver { EntradaCalor(inicial = "-300") })
        assertTrue(assertIs<Resultado.Fallo>(t.resultado).error.mensaje.contains("cero absoluto"))
    }
}
