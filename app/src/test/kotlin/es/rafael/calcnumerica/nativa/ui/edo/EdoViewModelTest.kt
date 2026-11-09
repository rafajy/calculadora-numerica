package es.rafael.calcnumerica.nativa.ui.edo

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.ode.SolucionEdo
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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class EdoViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private suspend fun EdoViewModel.resolver(entrada: EntradaEdo): SalidaEdo {
        cambiar(entrada)
        calcular()
        return withTimeout(60_000) { estado.first { !it.enCurso && it.salida != SalidaEdo.Nada }.salida }
    }

    private fun solucion(s: SalidaEdo): SolucionEdo {
        val t = assertIs<SalidaEdo.Terminada>(s)
        return assertIs<Resultado.Exito<ConSalidas>>(t.resultado, t.resultado.toString()).valor as SolucionEdo
    }

    @Test
    fun `los cuatro ejemplos se resuelven con RK45 y el oscilador llega a -1 en pi`() = runBlocking<Unit> {
        val vm = EdoViewModel(SesionCalculo())
        for (ej in EjemploEdo.entries) {
            vm.ejemplo(ej)
            val s = vm.resolver(vm.estado.value.entrada)
            val r = solucion(s)
            val p = assertNotNull(assertIs<SalidaEdo.Terminada>(s).presentacion)
            assertNotNull(p.escena)
            assertEquals(201, p.tabla.numFilas)
            if (ej == EjemploEdo.OSCILADOR) assertEquals(-1.0, r.final()[0], 1e-8)
            if (ej == EjemploEdo.EXPONENCIAL) assertEquals(Math.E, r.final()[0], 1e-8)
        }
    }

    @Test
    fun `los estados se muestran al escribir las ecuaciones y los de paso fijo usan h`() = runBlocking<Unit> {
        val vm = EdoViewModel(SesionCalculo())
        vm.cambiar(EntradaEdo(ecuaciones = "x'' = -x\ny' = x - y"))
        assertEquals(listOf("x", "x′", "y"), vm.estado.value.estados)
        vm.cambiar(vm.estado.value.entrada.copy(ecuaciones = "x'' = "))
        assertNull(vm.estado.value.estados)
        for (m in METODOS_EDO.filter { it.esPasoFijo() }) {
            val r = solucion(vm.resolver(EntradaEdo(metodo = m, ecuaciones = "y' = y", iniciales = "1", t0 = "0", t1 = "1", paso = "0.001")))
            assertEquals(Math.E, r.final()[0], if (m == MetodoId.EDO_EULER) 2e-3 else 1e-5, "$m")
        }
    }

    @Test
    fun `los errores de entrada apuntan al campo`() = runBlocking<Unit> {
        val vm = EdoViewModel(SesionCalculo())
        val base = EntradaEdo(ecuaciones = "y'' = -y", iniciales = "1, 0", t0 = "0", t1 = "pi")
        assertEquals(CampoEdo.ECUACIONES, assertIs<SalidaEdo.ErrorEntrada>(vm.resolver(base.copy(ecuaciones = ""))).campo)
        val e = assertIs<SalidaEdo.ErrorEntrada>(vm.resolver(base.copy(ecuaciones = "y = 2")))
        assertTrue((e.motivo as Motivo.Texto).mensaje.startsWith("línea 1"))
        val ini = assertIs<SalidaEdo.ErrorEntrada>(vm.resolver(base.copy(iniciales = "1")))
        assertEquals(CampoEdo.INICIALES, ini.campo)
        assertTrue((ini.motivo as Motivo.Texto).mensaje.contains("y, y′"))
        assertEquals(CampoEdo.T1, assertIs<SalidaEdo.ErrorEntrada>(vm.resolver(base.copy(t1 = "0"))).campo)
        assertEquals(CampoEdo.PASO, assertIs<SalidaEdo.ErrorEntrada>(vm.resolver(base.copy(metodo = MetodoId.EDO_RK4, paso = "-1"))).campo)
        assertEquals(CampoEdo.RTOL, assertIs<SalidaEdo.ErrorEntrada>(vm.resolver(base.copy(rtol = "2"))).campo)
        assertEquals(CampoEdo.PUNTOS, assertIs<SalidaEdo.ErrorEntrada>(vm.resolver(base.copy(puntos = "1"))).campo)
        // un fallo del método (la solución explota) es un resultado de fallo, no un error de entrada
        val f = assertIs<SalidaEdo.Terminada>(vm.resolver(EntradaEdo(ecuaciones = "y' = y^2", iniciales = "1", t0 = "0", t1 = "2")))
        assertIs<ErrorNumerico.ResultadoNoFinito>(assertIs<Resultado.Fallo>(f.resultado).error)
        assertNull(f.presentacion)
    }
}
