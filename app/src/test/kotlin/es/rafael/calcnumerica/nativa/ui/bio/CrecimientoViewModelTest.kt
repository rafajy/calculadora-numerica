package es.rafael.calcnumerica.nativa.ui.bio

import es.rafael.calcnumerica.core.bio.ComparacionCrecimiento
import es.rafael.calcnumerica.core.bio.ModeloCrecimiento
import es.rafael.calcnumerica.core.bio.SimulacionCrecimiento
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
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

/** Fase 24C: el módulo «Crecimiento poblacional»: los ejemplos, la levadura de Pearl, los datos de una variable y los errores de entrada. */
@OptIn(ExperimentalCoroutinesApi::class)
class CrecimientoViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private suspend fun CrecimientoViewModel.resolver(bloque: EntradaCrecimiento.() -> EntradaCrecimiento = { this }): SalidaCrec {
        cambiar(estado.value.entrada.bloque())
        calcular()
        return withTimeout(60_000) { estado.first { !it.enCurso && it.salida != SalidaCrec.Nada }.salida }
    }

    private fun valor(s: SalidaCrec): ConSalidas {
        val t = assertIs<SalidaCrec.Terminada>(s)
        return assertIs<Resultado.Exito<ConSalidas>>(t.resultado, t.resultado.toString()).valor
    }

    @Test
    fun `todos los ejemplos se calculan`() = runBlocking<Unit> {
        val vm = CrecimientoViewModel(SesionCalculo())
        for (ej in EjemploCrec.entries) {
            vm.ejemplo(ej)
            val s = vm.resolver()
            valor(s)
            assertNotNull(assertIs<SalidaCrec.Terminada>(s).presentacion, ej.name)
        }
    }

    @Test
    fun `la simulacion por omision converge a K y la levadura de Pearl da K cerca de 665 y r cerca de 0,54`() = runBlocking<Unit> {
        val vm = CrecimientoViewModel(SesionCalculo())
        val s = valor(vm.resolver { copy(tFinal = "10") }) as SimulacionCrecimiento
        assertEquals(10.0, s.curvas.getValue(ModeloCrecimiento.LOGISTICO).n.last(), 1e-6)
        vm.ejemplo(EjemploCrec.LEVADURA)
        val c = valor(vm.resolver()) as ComparacionCrecimiento
        val log = c.ajustes.first { it.modelo == ModeloCrecimiento.LOGISTICO }.parametros!!
        // Pearl (1927): K = 665, r = 0,5355 (con su método; los mínimos cuadrados dan algo muy próximo)
        assertEquals(665.0, log.k!!, 665 * 0.02)
        assertEquals(0.5355, log.r, 0.5355 * 0.05)
        assertTrue(c.mejor != ModeloCrecimiento.EXPONENCIAL)
        // la fase inicial sola: el exponencial ya no queda descartado
        vm.ejemplo(EjemploCrec.FASE_INICIAL)
        val f = valor(vm.resolver()) as ComparacionCrecimiento
        assertTrue(f.ajustes.first { it.modelo == ModeloCrecimiento.EXPONENCIAL }.peso!! > 0.01)
    }

    @Test
    fun `los datos de una variable de la sesion`() = runBlocking<Unit> {
        val sesion = SesionCalculo()
        val vm = CrecimientoViewModel(sesion)
        val tabla = Valor.Tabla(listOf("t", "N"), DATOS_LEVADURA.lines().map { l -> l.split(',').map { it.trim().toDouble() }.toDoubleArray() })
        var error: Any? = "sin terminar"
        vm.guardarDatosImportados("levadura", tabla) { error = it }
        withTimeout(10_000) { while (error == "sin terminar") kotlinx.coroutines.delay(10) }
        assertEquals(null, error)
        assertEquals("levadura", vm.estado.value.entrada.variable)
        val c = valor(vm.resolver { copy(operacion = MetodoId.BIO_CRECIMIENTO_AJUSTE, datos = "") }) as ComparacionCrecimiento
        assertEquals(19, c.t.size)
    }

    @Test
    fun `errores de entrada en su campo`() = runBlocking<Unit> {
        val vm = CrecimientoViewModel(SesionCalculo())
        fun campo(s: SalidaCrec) = assertIs<SalidaCrec.ErrorEntrada>(s, s.toString()).campo
        assertEquals(CampoCrec.MODELOS, campo(vm.resolver { copy(exponencial = false, logistico = false, gompertz = false, richards = false) }))
        val base = EntradaCrecimiento()
        assertEquals(CampoCrec.N0, campo(vm.resolver { base.copy(n0 = "0") }))
        assertEquals(CampoCrec.K, campo(vm.resolver { base.copy(k = "-3") }))
        assertEquals(CampoCrec.NU, campo(vm.resolver { base.copy(richards = true, nu = "0") }))
        assertEquals(CampoCrec.PUNTOS, campo(vm.resolver { base.copy(puntos = "1") }))
        val aj = base.copy(operacion = MetodoId.BIO_CRECIMIENTO_AJUSTE)
        assertEquals(CampoCrec.DATOS, campo(vm.resolver { aj.copy(datos = "0, 1\n1, 2, 3") }))
        assertEquals(CampoCrec.DATOS, campo(vm.resolver { aj.copy(datos = "0, 1\n1, 2") }))
        assertEquals(CampoCrec.VARIABLE, campo(vm.resolver { aj.copy(variable = "noexiste") }))
        assertEquals(CampoCrec.NIVEL, campo(vm.resolver { aj.copy(nivel = "120") }))
        // tiempos que no crecen: fallo del cálculo
        val t = assertIs<SalidaCrec.Terminada>(vm.resolver { aj.copy(datos = "0, 1\n2, 2\n1, 3") })
        assertTrue(assertIs<Resultado.Fallo>(t.resultado).error.mensaje.contains("crecientes"))
    }

    @Test
    fun `Leslie por fecundidades y supervivencias o por una matriz escrita o de la sesion`() = runBlocking<Unit> {
        val sesion = SesionCalculo()
        val vm = CrecimientoViewModel(sesion)
        vm.ejemplo(EjemploCrec.LESLIE_AUREA)
        val m = valor(vm.resolver()) as es.rafael.calcnumerica.core.bio.ModeloLeslie
        assertEquals((1 + kotlin.math.sqrt(5.0)) / 2, m.lambda, 1e-15)
        assertEquals(31, m.proyeccion.filas)
        // la misma escrita como matriz (manda sobre las fecundidades) y como variable
        val escrita = valor(vm.resolver { copy(matrizLeslie = "1, 2\n0.5, 0", fecundidades = "") }) as es.rafael.calcnumerica.core.bio.ModeloLeslie
        assertEquals(m.lambda, escrita.lambda, 0.0)
        var error: Any? = "sin terminar"
        vm.guardarComoVariable("L", Valor.Matriz(2, 2, doubleArrayOf(1.0, 2.0, 0.5, 0.0))) { error = it }
        withTimeout(10_000) { while (error == "sin terminar") kotlinx.coroutines.delay(10) }
        val deVariable = valor(vm.resolver { copy(matrizLeslie = "L") }) as es.rafael.calcnumerica.core.bio.ModeloLeslie
        assertEquals(m.lambda, deVariable.lambda, 0.0)
        // errores en su campo
        fun campo(s: SalidaCrec) = assertIs<SalidaCrec.ErrorEntrada>(s, s.toString()).campo
        val base = EntradaCrecimiento(operacion = MetodoId.BIO_LESLIE)
        assertEquals(CampoCrec.SUPERVIVENCIAS, campo(vm.resolver { base.copy(supervivencias = "0.6, 0.8") }))
        assertEquals(CampoCrec.SUPERVIVENCIAS, campo(vm.resolver { base.copy(supervivencias = "0.6, 1.8, 0.5") }))
        assertEquals(CampoCrec.FECUNDIDADES, campo(vm.resolver { base.copy(fecundidades = "0, x, 2, 1") }))
        assertEquals(CampoCrec.POBLACION, campo(vm.resolver { base.copy(poblacion = "1, 2") }))
        assertEquals(CampoCrec.GENERACIONES, campo(vm.resolver { base.copy(generaciones = "0") }))
        assertEquals(CampoCrec.MATRIZ_L, campo(vm.resolver { base.copy(matrizLeslie = "1, 2\n0.5") }))
        assertEquals(CampoCrec.MATRIZ_L, campo(vm.resolver { base.copy(matrizLeslie = "noexiste") }))
    }
}
