package es.rafael.calcnumerica.nativa.ui

import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.edo.CampoEdo
import es.rafael.calcnumerica.nativa.ui.edo.EntradaEdo
import es.rafael.calcnumerica.nativa.ui.matrices.EntradaMatrices
import es.rafael.calcnumerica.nativa.ui.raices.CampoRaices
import es.rafael.calcnumerica.nativa.ui.raices.EntradaRaices
import es.rafael.calcnumerica.nativa.ui.raices.RaicesViewModel
import es.rafael.calcnumerica.nativa.ui.raices.SalidaRaices
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Los «Datos del problema» del informe: solo los campos que usa el método, y los del CÁLCULO (no lo que se escriba después). */
@OptIn(ExperimentalCoroutinesApi::class)
class EntradasInformeTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private val t: (Int) -> String = { "#$it" }
    private val raices = EntradaRaices(funcion = "x^3-2*x-5", metodo = MetodoId.BRENT, a = "2", b = "3", x0 = "2", x1 = "3", derivada = "3*x^2-2")

    @Test
    fun brentLlevaElIntervaloYNoLosPuntosIniciales() {
        val campos = raices.paraInforme(t).map { it.first }
        assertTrue(CampoRaices.A.nombre in campos && CampoRaices.B.nombre in campos && CampoRaices.FUNCION.nombre in campos)
        assertFalse(CampoRaices.X0.nombre in campos || CampoRaices.X1.nombre in campos || CampoRaices.DERIVADA.nombre in campos)
    }

    @Test
    fun newtonLlevaElPuntoInicialYLaDerivadaYNoElIntervalo() {
        val campos = raices.copy(metodo = MetodoId.NEWTON).paraInforme(t).toMap()
        assertEquals("2", campos[CampoRaices.X0.nombre])
        assertEquals("3*x^2-2", campos[CampoRaices.DERIVADA.nombre])
        assertFalse(CampoRaices.A.nombre in campos)
    }

    @Test
    fun unaEdoDePasoFijoLlevaHYNoTolerancias() {
        val e = EntradaEdo(metodo = MetodoId.EDO_RK4, ecuaciones = "y' = y", iniciales = "1", t1 = "1", paso = "0.01")
        val campos = e.paraInforme(t).map { it.first }
        assertTrue(CampoEdo.PASO.nombre in campos)
        assertFalse(CampoEdo.RTOL.nombre in campos)
        val rk45 = e.copy(metodo = MetodoId.EDO_RK45).paraInforme(t).map { it.first }
        assertTrue(CampoEdo.RTOL.nombre in rk45 && CampoEdo.PUNTOS.nombre in rk45)
        assertFalse(CampoEdo.PASO.nombre in rk45)
    }

    @Test
    fun laMatrizSeEscribeComoSeTecleoYBSoloSiSeUsa() {
        val det = EntradaMatrices(operacion = MetodoId.MATRICES_DET).paraInforme(t).toMap()
        assertEquals("[[1, 2], [3, 4]]", det[R.string.mt_matriz_a])
        assertFalse(R.string.mt_matriz_b in det)
        val suma = EntradaMatrices(operacion = MetodoId.MATRICES_SUMA).paraInforme(t).toMap()
        assertEquals("[[5, 6], [7, 8]]", suma[R.string.mt_matriz_b])
    }

    @Test
    fun elResultadoGuardaLaEntradaDelCalculoAunqueElFormularioCambie() = runBlocking {
        val vm = RaicesViewModel()
        vm.cambiar(raices)
        vm.calcular()
        val s = withTimeout(10_000) { vm.estado.first { !it.enCurso && it.salida is SalidaRaices.Terminada } }.salida as SalidaRaices.Terminada
        vm.cambiar(raices.copy(funcion = "cos(x) - x", a = "0", b = "1"))
        assertEquals(raices, (vm.estado.value.salida as SalidaRaices.Terminada).entrada)
        assertEquals(raices, s.entrada)
    }
}
