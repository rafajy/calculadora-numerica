package es.rafael.calcnumerica.nativa.ui.contorno

import es.rafael.calcnumerica.core.bvp.SolucionContorno
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import es.rafael.calcnumerica.nativa.ui.edo.EdoViewModel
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
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ContornoViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private suspend fun ContornoViewModel.resolver(entrada: EntradaContorno): SalidaContorno {
        cambiar(entrada)
        calcular()
        return withTimeout(60_000) { estado.first { !it.enCurso && it.salida != SalidaContorno.Nada }.salida }
    }

    private fun solucion(s: SalidaContorno): SolucionContorno {
        val t = assertIs<SalidaContorno.Terminada>(s)
        return assertIs<Resultado.Exito<ConSalidas>>(t.resultado, t.resultado.toString()).valor as SolucionContorno
    }

    @Test
    fun `los tres ejemplos con solucion dan las referencias del plan con los dos metodos`() = runBlocking<Unit> {
        val vm = ContornoViewModel(SesionCalculo())
        for ((ej, esperado) in listOf(EjemploContorno.SENO to 0.7071067812, EjemploContorno.PARABOLA to 0.25, EjemploContorno.ROBIN to 0.5)) {
            for (m in METODOS_CONTORNO) {
                vm.ejemplo(ej)
                val s = vm.resolver(vm.estado.value.entrada.copy(metodo = m, n = "1000"))
                assertEquals(esperado, solucion(s).valores[0], 1e-6, "$ej con $m")
                assertNotNull(assertIs<SalidaContorno.Terminada>(s).presentacion?.escena)
            }
        }
    }

    /**
     * Auditoría 2026-11-29, CAMBIO-03 (DUDA-04): el ejemplo del seno usa el disparo y da 0,7071067812 a 1e-8; otro ejemplo con diferencias
     * finitas enseña el error de malla (≈ 5,8e-6 con N = 100), dentro de su error estimado.
     */
    @Test
    fun `el ejemplo del seno usa el disparo y el de diferencias ensena el error de malla`() = runBlocking<Unit> {
        val vm = ContornoViewModel(SesionCalculo())
        vm.ejemplo(EjemploContorno.SENO)
        assertEquals(MetodoId.BVP_DISPARO, vm.estado.value.entrada.metodo)
        val s = vm.resolver(vm.estado.value.entrada)
        assertEquals(Math.sqrt(0.5), solucion(s).valores[0], 1e-8)
        vm.ejemplo(EjemploContorno.SENO_DIFERENCIAS)
        assertEquals(MetodoId.BVP_DIFERENCIAS, vm.estado.value.entrada.metodo)
        val d = assertIs<SalidaContorno.Terminada>(vm.resolver(vm.estado.value.entrada))
        val exito = assertIs<Resultado.Exito<ConSalidas>>(d.resultado)
        val error = Math.abs((exito.valor as SolucionContorno).valores[0] - Math.sqrt(0.5))
        assertTrue(error in 1e-7..1e-4, "error de malla $error")
        val estimado = assertNotNull(exito.errorEstimado?.absoluto)
        assertTrue(error <= 3 * estimado, "real $error, estimado $estimado")
    }

    @Test
    fun `Neumann incompatible y sin unicidad son fallos tipados y el no lineal ajusta y'(0) = -8`() = runBlocking<Unit> {
        val vm = ContornoViewModel(SesionCalculo())
        for (m in METODOS_CONTORNO) {
            vm.ejemplo(EjemploContorno.INCOMPATIBLE)
            assertIs<ErrorNumerico.ProblemaIncompatible>(assertIs<Resultado.Fallo>(assertIs<SalidaContorno.Terminada>(vm.resolver(vm.estado.value.entrada.copy(metodo = m))).resultado).error)
            vm.ejemplo(EjemploContorno.SIN_UNICIDAD)
            assertIs<ErrorNumerico.SinUnicidad>(assertIs<Resultado.Fallo>(assertIs<SalidaContorno.Terminada>(vm.resolver(vm.estado.value.entrada.copy(metodo = m))).resultado).error)
        }
        vm.ejemplo(EjemploContorno.NO_LINEAL)
        assertEquals(MetodoId.BVP_DISPARO, vm.estado.value.entrada.metodo)
        val s = solucion(vm.resolver(vm.estado.value.entrada))
        assertEquals(-8.0, s.parametroAjustado!!, 1e-6)
        assertEquals(4 / 2.25, s.valores[0], 1e-7)
    }

    @Test
    fun `los errores de entrada apuntan a su campo`() = runBlocking<Unit> {
        val vm = ContornoViewModel(SesionCalculo())
        vm.ejemplo(EjemploContorno.SENO_DIFERENCIAS) // CAMBIO-03: el del seno usa ahora el disparo (sin p, q, r)
        val e = vm.estado.value.entrada
        assertEquals(CampoContorno.B, assertIs<SalidaContorno.ErrorEntrada>(vm.resolver(e.copy(b = "-1"))).campo)
        assertEquals(CampoContorno.IZQUIERDA, assertIs<SalidaContorno.ErrorEntrada>(vm.resolver(e.copy(izquierda = EntradaCondicion(valor = "")))).campo)
        assertEquals(CampoContorno.DERECHA, assertIs<SalidaContorno.ErrorEntrada>(vm.resolver(e.copy(derecha = EntradaCondicion(TipoCondicion.ROBIN, cy = "0", cd = "0", gamma = "1")))).campo)
        assertEquals(CampoContorno.N, assertIs<SalidaContorno.ErrorEntrada>(vm.resolver(e.copy(n = "1"))).campo)
        assertEquals(CampoContorno.Q, assertIs<SalidaContorno.ErrorEntrada>(vm.resolver(e.copy(q = "y"))).campo)
        assertEquals(CampoContorno.G, assertIs<SalidaContorno.ErrorEntrada>(vm.resolver(e.copy(metodo = MetodoId.BVP_DISPARO, g = "y''"))).campo)
        assertEquals(CampoContorno.EVALUAR, assertIs<SalidaContorno.ErrorEntrada>(vm.resolver(e.copy(evaluar = "3"))).campo)
    }

    @Test
    fun `sus parametros son propios y no se comparten con los de las EDO`() = runBlocking<Unit> {
        val sesion = SesionCalculo()
        val contorno = ContornoViewModel(sesion)
        val edo = EdoViewModel(sesion)
        contorno.cambiar(contorno.estado.value.entrada.copy(a = "3", b = "7", n = "123"))
        edo.cambiar(edo.estado.value.entrada.copy(t0 = "-5", t1 = "11", paso = "0.5"))
        assertEquals("3", contorno.estado.value.entrada.a)
        assertEquals("123", contorno.estado.value.entrada.n)
        assertNotEquals(contorno.estado.value.entrada.a, edo.estado.value.entrada.t0)
        assertTrue(edo.estado.value.entrada.paso == "0.5")
    }
}
