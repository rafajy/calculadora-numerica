package es.rafael.calcnumerica.nativa.ui.bio

import es.rafael.calcnumerica.core.bio.SimulacionEcologica
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Sensibilidad
import es.rafael.calcnumerica.core.ode.TipoEquilibrio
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
import kotlin.math.sqrt
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Fase 24E: el módulo «Ecología»: los ejemplos, el cambio de modelo, el barrido y los errores de entrada. */
@OptIn(ExperimentalCoroutinesApi::class)
class EcologiaViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private suspend fun EcologiaViewModel.resolver(bloque: EntradaEcologia.() -> EntradaEcologia = { this }): SalidaEco {
        cambiar(estado.value.entrada.bloque())
        calcular()
        return withTimeout(120_000) { estado.first { !it.enCurso && it.salida != SalidaEco.Nada }.salida }
    }

    private fun valor(s: SalidaEco): ConSalidas {
        val t = assertIs<SalidaEco.Terminada>(s)
        return assertIs<Resultado.Exito<ConSalidas>>(t.resultado, t.resultado.toString()).valor
    }

    @Test
    fun `todos los ejemplos se calculan`() = runBlocking<Unit> {
        val vm = EcologiaViewModel(SesionCalculo())
        for (ej in EjemploEco.entries) {
            vm.ejemplo(ej)
            val s = vm.resolver()
            valor(s)
            assertNotNull(assertIs<SalidaEco.Terminada>(s).presentacion, ej.name)
        }
    }

    @Test
    fun `Lotka-Volterra por omision, el cambio de modelo y el barrido del periodo`() = runBlocking<Unit> {
        val vm = EcologiaViewModel(SesionCalculo())
        val s = valor(vm.resolver()) as SimulacionEcologica
        val e = s.plano!!.equilibrios.first { it.x > 0.1 && it.y > 0.1 }
        assertEquals(3.0, e.x, 1e-8)
        assertEquals(TipoEquilibrio.CENTRO, e.tipo)
        assertTrue(s.derivaInvariante!! < 1e-8)
        vm.modelo(TipoModeloEco.COMPETENCIA)
        assertEquals(TipoModeloEco.COMPETENCIA.parametros, vm.estado.value.entrada.parametros)
        assertEquals("r1", vm.estado.value.entrada.parametroBarrido)
        vm.ejemplo(EjemploEco.BARRIDO)
        val b = valor(vm.resolver { copy(puntos = "3") }) as Sensibilidad
        for (q in b.puntos) assertEquals(2 * PI / sqrt(q.p), q.valor!!, 1e-3)
        // escrito a mano
        val esc = valor(vm.resolver { EntradaEcologia(tipo = TipoModeloEco.ESCRITO, x0 = "3.003, 2", t1 = "60") }) as SimulacionEcologica
        assertEquals(2 * PI / sqrt(0.75), esc.periodo!!, 1e-3)
    }

    @Test
    fun `errores de entrada en su campo`() = runBlocking<Unit> {
        val vm = EcologiaViewModel(SesionCalculo())
        fun campo(s: SalidaEco) = assertIs<SalidaEco.ErrorEntrada>(s, s.toString()).campo
        assertEquals(CampoEco.PARAMETROS, campo(vm.resolver { copy(parametros = "alfa = 1, beta = 0.5") }))
        assertEquals(CampoEco.PARAMETROS, campo(vm.resolver { EntradaEcologia(parametros = "alfa 1") }))
        assertEquals(CampoEco.X0, campo(vm.resolver { EntradaEcologia(x0 = "1") }))
        assertEquals(CampoEco.X0, campo(vm.resolver { EntradaEcologia(x0 = "1, -2") }))
        assertEquals(CampoEco.T1, campo(vm.resolver { EntradaEcologia(t1 = "0") }))
        assertEquals(CampoEco.ECUACIONES, campo(vm.resolver { EntradaEcologia(tipo = TipoModeloEco.ESCRITO, ecuaciones = "x' = x +") }))
        assertEquals(CampoEco.PARAMETRO_BARRIDO, campo(vm.resolver { EntradaEcologia(operacion = MetodoId.BIO_ECOLOGIA_BARRIDO, parametroBarrido = "zeta") }))
        assertEquals(CampoEco.HASTA, campo(vm.resolver { EntradaEcologia(operacion = MetodoId.BIO_ECOLOGIA_BARRIDO, desde = "1", hasta = "1") }))
        assertEquals(CampoEco.X0, campo(vm.resolver { EntradaEcologia(operacion = MetodoId.BIO_ECOLOGIA_BARRIDO, tipo = TipoModeloEco.COMPETENCIA, parametros = TipoModeloEco.COMPETENCIA.parametros, parametroBarrido = "r1", x0 = "") }))
    }
}
