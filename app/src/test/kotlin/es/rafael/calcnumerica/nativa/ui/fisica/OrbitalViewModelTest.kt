package es.rafael.calcnumerica.nativa.ui.fisica

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.physics.OrbitasNCuerpos
import es.rafael.calcnumerica.core.physics.TipoEventoOrbital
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

/** Fase 23F: el módulo «Mecánica orbital»: los ejemplos (2D y 3D), los eventos y los errores de entrada. */
@OptIn(ExperimentalCoroutinesApi::class)
class OrbitalViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private suspend fun OrbitalViewModel.resolver(bloque: EntradaOrbital.() -> EntradaOrbital = { this }): SalidaOrbital {
        cambiar(estado.value.entrada.bloque())
        calcular()
        return withTimeout(120_000) { estado.first { !it.enCurso && it.salida != SalidaOrbital.Nada }.salida }
    }

    private fun orbitas(s: SalidaOrbital): OrbitasNCuerpos {
        val t = assertIs<SalidaOrbital.Terminada>(s)
        val e = assertIs<Resultado.Exito<ConSalidas>>(t.resultado, t.resultado.toString())
        assertEquals(MetodoId.FIS_N_CUERPOS, e.metodo)
        return e.valor as OrbitasNCuerpos
    }

    @Test
    fun `por omision Kepler circular con el periodo 2 pi y la grafica`() = runBlocking<Unit> {
        val vm = OrbitalViewModel(SesionCalculo())
        val s = vm.resolver()
        val o = orbitas(s)
        val el = assertNotNull(o.elementos)
        // el planeta (1e-6) apenas perturba: T ≈ 2π y e ≈ 0 (los elementos exactos se validan en el motor)
        assertEquals(2 * Math.PI, el.periodo!!, 1e-4)
        assertEquals(0.0, el.excentricidad, 1e-5)
        assertEquals(1.0, o.posiciones.last()[2], 1e-7)
        assertNotNull(assertIs<SalidaOrbital.Terminada>(s).presentacion?.orbitas)
    }

    @Test
    fun `todos los ejemplos se integran, la colision se detecta y el 3D tiene su lienzo`() = runBlocking<Unit> {
        val vm = OrbitalViewModel(SesionCalculo())
        for (ej in EjemploOrbital.entries) {
            vm.ejemplo(ej)
            val s = vm.resolver()
            val o = orbitas(s)
            when (ej) {
                EjemploOrbital.COLISION -> assertTrue(o.eventos.any { it.tipo == TipoEventoOrbital.COLISION })
                EjemploOrbital.INCLINADA -> assertNotNull(assertIs<SalidaOrbital.Terminada>(s).presentacion?.tresD)
                EjemploOrbital.ELIPTICA -> assertTrue(o.eventos.count { it.tipo == TipoEventoOrbital.PERIASTRO } >= 2)
                else -> Unit
            }
        }
    }

    @Test
    fun `los errores de entrada senalan su campo`() = runBlocking<Unit> {
        val vm = OrbitalViewModel(SesionCalculo())
        assertEquals(CampoOrbital.CUERPOS, assertIs<SalidaOrbital.ErrorEntrada>(vm.resolver { copy(cuerpos = "1, 0, 0") }).campo)
        assertEquals(CampoOrbital.CUERPOS, assertIs<SalidaOrbital.ErrorEntrada>(vm.resolver { copy(cuerpos = "1, 0, 0, 0, 0") }).campo)
        assertEquals(CampoOrbital.G, assertIs<SalidaOrbital.ErrorEntrada>(vm.resolver { copy(cuerpos = "1, 0, 0, 0, 0\n1, 1, 0, 0, 1", g = "0") }).campo)
        assertEquals(CampoOrbital.PASO, assertIs<SalidaOrbital.ErrorEntrada>(vm.resolver { copy(g = "1", metodo = MetodoId.EDO_VERLET, paso = "-1") }).campo)
        // una masa negativa es un error del motor (tipado)
        assertIs<Resultado.Fallo>(assertIs<SalidaOrbital.Terminada>(vm.resolver { copy(paso = "0.01", cuerpos = "-1, 0, 0, 0, 0\n1, 1, 0, 0, 1") }).resultado)
    }
}
