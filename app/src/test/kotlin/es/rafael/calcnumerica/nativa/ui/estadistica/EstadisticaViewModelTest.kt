package es.rafael.calcnumerica.nativa.ui.estadistica

import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Interprete
import es.rafael.calcnumerica.core.stats.TipoDistribucion
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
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
import kotlin.test.assertNull

/** Módulo Estadística (fase 17C): lectura del formulario y cálculo. */
@OptIn(ExperimentalCoroutinesApi::class)
class EstadisticaViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private val interprete = Interprete()
    private fun fallo(e: EntradaEstad) = InterpreteEstad.planear(e, interprete).second!!

    @Test
    fun `cada operacion solo lee sus campos y senala el que falla`() {
        assertEquals(CampoEstad.DATOS, fallo(EntradaEstad(datos = "")).campo)
        assertEquals(Motivo.Falta, fallo(EntradaEstad(datos = "")).motivo)
        assertEquals(CampoEstad.NIVEL, fallo(EntradaEstad(OperacionEstad.INTERVALO_MEDIA, datos = "1, 2, 3", nivel = "95")).campo)
        assertEquals(CampoEstad.EXITOS, fallo(EntradaEstad(OperacionEstad.INTERVALO_PROPORCION, exitos = "60", n = "50")).campo)
        assertEquals(CampoEstad.N, fallo(EntradaEstad(OperacionEstad.INTERVALO_PROPORCION, exitos = "1", n = "2.5")).campo)
        assertEquals(CampoEstad.B, fallo(EntradaEstad(OperacionEstad.DISTRIBUCION, a = "0", b = "-1", x = "1")).campo)
        assertEquals(CampoEstad.X, fallo(EntradaEstad(OperacionEstad.DISTRIBUCION, a = "0", b = "1")).campo)
        assertEquals(CampoEstad.P, fallo(EntradaEstad(OperacionEstad.DISTRIBUCION, a = "0", b = "1", p = "2")).campo)
        assertEquals(CampoEstad.ESPERADOS, fallo(EntradaEstad(OperacionEstad.CHI2, datos = "1, 2, 3", esperados = "1, 1")).campo)
        // la descriptiva no lee el nivel aunque esté mal; y una tabla de una variable vale como datos
        assertNull(InterpreteEstad.planear(EntradaEstad(datos = "1, 2", nivel = "basura"), interprete).second)
        interprete.ejecutar("w = [4, 8, 15]")
        assertNull(InterpreteEstad.planear(EntradaEstad(datos = "w"), interprete).second)
        assertEquals(setOf(CampoEstad.A, CampoEstad.X, CampoEstad.P), OperacionEstad.DISTRIBUCION.campos(TipoDistribucion.POISSON))
    }

    @Test
    fun `los ejemplos de cada operacion se calculan`() = runBlocking {
        val vm = EstadisticaViewModel(SesionCalculo())
        for (op in OperacionEstad.entries) {
            vm.cambiar(EntradaEstad(operacion = op))
            vm.ejemplo()
            vm.calcular()
            val s = withTimeout(30_000) { vm.estado.first { !it.enCurso && it.salida != SalidaEstad.Nada }.salida }
            val t = assertIs<SalidaEstad.Terminada>(s, "$op")
            assertIs<Resultado.Exito<*>>(t.resultado, "$op: ${t.resultado}")
        }
        // la descriptiva del ejemplo da la media 3,6 y su histograma
        vm.cambiar(EntradaEstad(OperacionEstad.DESCRIPTIVA))
        vm.ejemplo()
        vm.calcular()
        val t = withTimeout(30_000) { vm.estado.first { !it.enCurso && it.salida is SalidaEstad.Terminada }.salida } as SalidaEstad.Terminada
        assertEquals(3.6, ((t.resultado as Resultado.Exito).valor.salidas()[0].valor as Valor.Escalar).valor, 1e-14)
        assertEquals(1, t.graficos.size)
        // cambiar de distribución pone sus parámetros típicos
        vm.distribucion(TipoDistribucion.BINOMIAL)
        assertEquals("10" to "0.5", vm.estado.value.entrada.a to vm.estado.value.entrada.b)
    }
}
