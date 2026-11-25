package es.rafael.calcnumerica.nativa.ui.bio

import es.rafael.calcnumerica.core.bio.ContrasteHardyWeinberg
import es.rafael.calcnumerica.core.bio.SeleccionGenetica
import es.rafael.calcnumerica.core.bio.WrightFisher
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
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

/** Fase 26G: el módulo «Genética de poblaciones»: los ejemplos, la validación del fichero por la interfaz y los errores en su campo. */
@OptIn(ExperimentalCoroutinesApi::class)
class GeneticaViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private suspend fun GeneticaViewModel.resolver(bloque: EntradaGenetica.() -> EntradaGenetica = { this }): SalidaGen {
        cambiar(estado.value.entrada.bloque())
        calcular()
        return withTimeout(120_000) { estado.first { !it.enCurso && it.salida != SalidaGen.Nada }.salida }
    }

    private fun valor(s: SalidaGen): ConSalidas {
        val t = assertIs<SalidaGen.Terminada>(s)
        return assertIs<Resultado.Exito<ConSalidas>>(t.resultado, t.resultado.toString()).valor
    }

    @Test
    fun `todos los ejemplos se calculan con sus graficas`() = runBlocking<Unit> {
        val vm = GeneticaViewModel(SesionCalculo())
        for (ej in EjemploGen.entries) {
            vm.ejemplo(ej)
            val s = vm.resolver()
            valor(s)
            assertNotNull(assertIs<SalidaGen.Terminada>(s).presentacion?.primera, ej.name)
        }
    }

    @Test
    fun `la validacion del fichero por la interfaz`() = runBlocking<Unit> {
        val vm = GeneticaViewModel(SesionCalculo())
        val hw = valor(vm.resolver()) as ContrasteHardyWeinberg
        assertTrue(hw.pValorExacto > 0.05)
        vm.ejemplo(EjemploGen.SOBREDOMINANCIA)
        val s = valor(vm.resolver { copy(generaciones = "500") }) as SeleccionGenetica
        assertEquals(0.3 / 0.5, s.p.last(), 1e-10)
        vm.ejemplo(EjemploGen.DERIVA)
        val w = valor(vm.resolver()) as WrightFisher
        assertTrue(0.25 in w.intervalo.first..w.intervalo.second, "${w.intervalo}")
    }

    @Test
    fun `errores de entrada en su campo`() = runBlocking<Unit> {
        val vm = GeneticaViewModel(SesionCalculo())
        fun campo(s: SalidaGen) = assertIs<SalidaGen.ErrorEntrada>(s, s.toString()).campo
        val base = EntradaGenetica()
        assertEquals(CampoGen.N_AA, campo(vm.resolver { base.copy(nAA = "-1") }))
        assertEquals(CampoGen.N_AA_HET, campo(vm.resolver { base.copy(nAa = "2.5") }))
        assertEquals(CampoGen.N_AA, campo(vm.resolver { base.copy(nAA = "0", nAa = "0", naa = "0") }))
        val sel = base.copy(operacion = MetodoId.BIO_SELECCION)
        assertEquals(CampoGen.P0, campo(vm.resolver { sel.copy(p0 = "2") }))
        assertEquals(CampoGen.EFICACIAS, campo(vm.resolver { sel.copy(eficacias = "1, 1") }))
        assertEquals(CampoGen.MU, campo(vm.resolver { sel.copy(mu = "-0.1") }))
        val wf = base.copy(operacion = MetodoId.BIO_WRIGHT_FISHER)
        assertEquals(CampoGen.N, campo(vm.resolver { wf.copy(n = "0") }))
        assertEquals(CampoGen.REPLICAS, campo(vm.resolver { wf.copy(generaciones = "100000", replicas = "1000") }))
        assertEquals(CampoGen.SEMILLA, campo(vm.resolver { wf.copy(semilla = "x") }))
    }
}
