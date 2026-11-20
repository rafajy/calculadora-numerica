package es.rafael.calcnumerica.nativa.ui.fourier

import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Interprete
import es.rafael.calcnumerica.core.signal.Espectro
import es.rafael.calcnumerica.core.signal.SenalFiltrada
import es.rafael.calcnumerica.core.signal.TipoFiltro
import es.rafael.calcnumerica.core.signal.Ventana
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
import kotlin.math.sin
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Módulo Fourier y señales (fase 17F). */
@OptIn(ExperimentalCoroutinesApi::class)
class FourierViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private fun fallo(e: EntradaFourier, i: Interprete = Interprete()) = InterpreteFourier.planear(e, i).second!!

    @Test
    fun `cada campo con error se senala`() {
        assertEquals(CampoFourier.FUNCION, fallo(EntradaFourier(funcion = "")).campo)
        assertEquals(CampoFourier.FUNCION, fallo(EntradaFourier(funcion = "sin(")).campo)
        assertEquals(CampoFourier.FS, fallo(EntradaFourier(fs = "-3")).campo)
        assertEquals(CampoFourier.N, fallo(EntradaFourier(n = "1")).campo)
        assertEquals(CampoFourier.N, fallo(EntradaFourier(n = "2.5")).campo)
        assertEquals(CampoFourier.DATOS, fallo(EntradaFourier(fuente = FuenteSenal.DATOS, datos = "")).campo)
        // con una lista, la frecuencia de muestreo hace falta
        assertEquals(CampoFourier.FS_DATOS, fallo(EntradaFourier(fuente = FuenteSenal.DATOS, datos = "1, 2, 3", fsDatos = "")).campo)
        assertEquals(CampoFourier.F1, fallo(EntradaFourier(operacion = OperacionFourier.FILTRO, f1 = "")).campo)
        assertEquals(CampoFourier.F2, fallo(EntradaFourier(operacion = OperacionFourier.FILTRO, tipoFiltro = TipoFiltro.PASO_BANDA, f1 = "3", f2 = "")).campo)
        // lo que la operación no usa no se lee
        assertNull(InterpreteFourier.planear(EntradaFourier(operacion = OperacionFourier.ESPECTRO, f1 = "basura"), Interprete()).second)
    }

    @Test
    fun `una tabla t, y da la frecuencia de muestreo y una no equiespaciada es un error`() {
        val i = Interprete()
        i.ejecutar("tab = [0, 1; 0.5, 2; 1, 3; 1.5, 4]")
        val plan = InterpreteFourier.planear(EntradaFourier(fuente = FuenteSenal.DATOS, datos = "tab", fsDatos = ""), i).first!!
        assertEquals(2.0, plan.fs, 1e-12)
        assertEquals(listOf(1.0, 2.0, 3.0, 4.0), plan.y!!.toList())
        i.ejecutar("mal = [0, 1; 0.5, 2; 1.2, 3]")
        val f = fallo(EntradaFourier(fuente = FuenteSenal.DATOS, datos = "mal", fsDatos = ""), i)
        assertEquals(CampoFourier.DATOS, f.campo)
    }

    @Test
    fun `los ejemplos se calculan`() = runBlocking {
        val vm = FourierViewModel(SesionCalculo())
        for (op in OperacionFourier.entries) {
            vm.cambiar(EntradaFourier(operacion = op))
            vm.ejemplo()
            vm.calcular()
            val s = withTimeout(30_000) { vm.estado.first { !it.enCurso && it.salida != SalidaFourier.Nada }.salida }
            val t = assertIs<SalidaFourier.Terminada>(s, "$op")
            assertIs<Resultado.Exito<*>>(t.resultado, "$op: ${t.resultado}")
            assertTrue(t.graficos.isNotEmpty(), "$op")
            when (op) {
                OperacionFourier.ESPECTRO -> assertEquals(5.0, (t.resultado.valor as Espectro).frecuenciaDominante, 1e-6)
                OperacionFourier.FILTRO -> {
                    val f = t.resultado.valor as SenalFiltrada
                    assertEquals(sin(2 * PI * 5 * 0.13), f.filtrada[13], 1e-9)
                }
                OperacionFourier.DFT -> assertEquals(OperacionFourier.DFT, t.operacion)
                // fase 25H
                OperacionFourier.FIR, OperacionFourier.IIR -> {
                    val f = t.resultado.valor as es.rafael.calcnumerica.core.signal.FiltroDigital
                    assertTrue(f.estable)
                    assertEquals(4, t.graficos.size) // Bode (2), polos y ceros, señal filtrada
                    if (op == OperacionFourier.IIR) assertEquals(-3.0103, 20 * kotlin.math.log10(f.respuesta(15.0, 200.0).let { kotlin.math.hypot(it[0], it[1]) }), 1e-3)
                }
                OperacionFourier.CONVOLUCION -> kotlin.test.assertContentEquals(doubleArrayOf(0.0, 1.0, 2.5, 4.0, 1.5), (t.resultado.valor as es.rafael.calcnumerica.core.signal.ResultadoConvolucion).valores.map { Math.round(it * 1e12) / 1e12 }.toDoubleArray())
                OperacionFourier.ESPECTROGRAMA -> assertTrue((t.resultado.valor as es.rafael.calcnumerica.core.signal.ResultadoEspectrograma).tiempos.size > 10)
                OperacionFourier.ONDICULAS -> assertEquals(512, (t.resultado.valor as es.rafael.calcnumerica.core.signal.TransformadaOndiculas).reconstruida.size)
            }
        }
    }

    @Test
    fun `los datos de una variable`() = runBlocking {
        val sesion = SesionCalculo()
        sesion.guardarComoVariable("s", Valor.Vector(DoubleArray(64) { sin(2 * PI * 4 * it / 32.0) }))
        val vm = FourierViewModel(sesion)
        vm.cambiar(EntradaFourier(fuente = FuenteSenal.DATOS, datos = "s", fsDatos = "32", ventana = Ventana.RECTANGULAR))
        vm.calcular()
        val t = assertIs<SalidaFourier.Terminada>(withTimeout(30_000) { vm.estado.first { !it.enCurso && it.salida != SalidaFourier.Nada }.salida })
        val e = (t.resultado as Resultado.Exito).valor as Espectro
        assertEquals(4.0, e.frecuenciaDominante, 1e-9)
        assertEquals(1.0, e.amplitudDominante, 1e-12)
    }
}
