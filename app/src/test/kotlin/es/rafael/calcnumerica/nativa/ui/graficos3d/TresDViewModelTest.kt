package es.rafael.calcnumerica.nativa.ui.graficos3d

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.plot.Camara
import es.rafael.calcnumerica.core.plot.Curva3D
import es.rafael.calcnumerica.core.plot.Superficie3D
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
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class TresDViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private suspend fun TresDViewModel.resolver(entrada: EntradaTresD): SalidaTresD {
        cambiar(entrada)
        calcular()
        return withTimeout(60_000) { estado.first { !it.enCurso && it.salida != SalidaTresD.Nada }.salida }
    }

    private fun valor(s: SalidaTresD): ConSalidas {
        val t = assertIs<SalidaTresD.Terminada>(s)
        return assertIs<Resultado.Exito<ConSalidas>>(t.resultado, t.resultado.toString()).valor
    }

    @Test
    fun `los tres casos del plan se muestrean`() = runBlocking<Unit> {
        val vm = TresDViewModel(SesionCalculo())
        vm.ejemplo(EjemploTresD.ONDAS)
        val ondas = assertIs<Superficie3D>(valor(vm.resolver(vm.estado.value.entrada)))
        assertEquals(60, ondas.n)
        assertEquals(1.0, ondas.zMax, 1e-3)
        vm.ejemplo(EjemploTresD.SILLA)
        val silla = assertIs<Superficie3D>(valor(vm.resolver(vm.estado.value.entrada)))
        assertEquals(-4.0, silla.zMin, 1e-12)
        vm.ejemplo(EjemploTresD.HELICE)
        val helice = assertIs<Curva3D>(valor(vm.resolver(vm.estado.value.entrada)))
        assertEquals(400, helice.t.size)
        assertEquals(4 * Math.PI, helice.z.last(), 1e-12)
    }

    @Test
    fun `girar y acercar cambian la camara sin volver a muestrear y la elevacion se limita`() = runBlocking<Unit> {
        val vm = TresDViewModel(SesionCalculo())
        vm.ejemplo(EjemploTresD.ONDAS)
        val s = vm.resolver(vm.estado.value.entrada)
        vm.girar(0.5, 0.1)
        assertEquals(Camara.Inicial.azimut + 0.5, vm.estado.value.camara.azimut, 1e-15)
        assertEquals(Camara.Inicial.elevacion + 0.1, vm.estado.value.camara.elevacion, 1e-15)
        vm.girar(0.0, 10.0)
        assertEquals(Math.PI / 2, vm.estado.value.camara.elevacion, 0.0)
        vm.acercar(2.0)
        assertEquals(2.0, vm.estado.value.camara.zoom, 1e-15)
        vm.acercar(100.0)
        assertEquals(8.0, vm.estado.value.camara.zoom, 0.0)
        assertTrue(vm.estado.value.salida === s) // la misma superficie
        vm.vistaInicial()
        assertEquals(Camara.Inicial.azimut, vm.estado.value.camara.azimut, 0.0)
    }

    @Test
    fun `los errores de entrada apuntan al campo`() = runBlocking<Unit> {
        val vm = TresDViewModel(SesionCalculo())
        vm.ejemplo(EjemploTresD.ONDAS)
        val e = vm.estado.value.entrada
        assertEquals(CampoTresD.FUNCION, assertIs<SalidaTresD.ErrorEntrada>(vm.resolver(e.copy(funcion = "w*x"))).campo)
        assertEquals(CampoTresD.X_MAX, assertIs<SalidaTresD.ErrorEntrada>(vm.resolver(e.copy(xMax = "-5"))).campo)
        assertEquals(CampoTresD.MALLA, assertIs<SalidaTresD.ErrorEntrada>(vm.resolver(e.copy(malla = "1000"))).campo)
        vm.ejemplo(EjemploTresD.HELICE)
        val c = vm.estado.value.entrada
        assertEquals(CampoTresD.FZ, assertIs<SalidaTresD.ErrorEntrada>(vm.resolver(c.copy(fz = ""))).campo)
        assertEquals(CampoTresD.T1, assertIs<SalidaTresD.ErrorEntrada>(vm.resolver(c.copy(t1 = "-1"))).campo)
        // «z = …» delante se acepta
        assertIs<Superficie3D>(valor(vm.resolver(e.copy(funcion = "z = x*y"))))
    }

    @Test
    fun `los tipos de la fase 27G`() = runBlocking<Unit> {
        val vm = TresDViewModel(es.rafael.calcnumerica.nativa.sesion.SesionCalculo())
        for (ej in EjemploTresD.entries.filter { it.tipo != TipoTresD.SUPERFICIE && it.tipo != TipoTresD.CURVA }) {
            vm.ejemplo(ej)
            vm.calcular()
            val t = kotlinx.coroutines.withTimeout(60_000) { vm.estado.first { !it.enCurso && it.salida is SalidaTresD.Terminada }.salida } as SalidaTresD.Terminada
            val r = t.resultado as? es.rafael.calcnumerica.core.common.Resultado.Exito ?: error("${ej.name}: ${t.resultado}")
            kotlin.test.assertEquals(ej.tipo.metodo, t.metodo, ej.name)
            val v = r.valor
            kotlin.test.assertTrue(v is es.rafael.calcnumerica.core.plot.Malla3D || v is es.rafael.calcnumerica.core.plot.Flechas3D, ej.name)
        }
        // el toro de 60 divisiones: área cerca de 4π²·2·0,5
        vm.ejemplo(EjemploTresD.TORO)
        vm.calcular()
        val t = kotlinx.coroutines.withTimeout(60_000) { vm.estado.first { !it.enCurso && it.salida is SalidaTresD.Terminada }.salida } as SalidaTresD.Terminada
        val m = (t.resultado as es.rafael.calcnumerica.core.common.Resultado.Exito).valor as es.rafael.calcnumerica.core.plot.Malla3D
        kotlin.test.assertEquals(4 * Math.PI * Math.PI, m.area(), 0.01 * 4 * Math.PI * Math.PI)
        // errores
        vm.cambiar(vm.estado.value.entrada.copy(tipo = TipoTresD.IMPLICITA, funcion = "x^2 + y^2 + z^2 - 1", malla = "100"))
        vm.calcular()
        kotlin.test.assertEquals(CampoTresD.MALLA, (vm.estado.value.salida as SalidaTresD.ErrorEntrada).campo)
        vm.cambiar(vm.estado.value.entrada.copy(tipo = TipoTresD.PARAMETRICA, u0 = "1", u1 = "0", malla = "20"))
        vm.calcular()
        kotlin.test.assertEquals(CampoTresD.U1, (vm.estado.value.salida as SalidaTresD.ErrorEntrada).campo)
    }
}
