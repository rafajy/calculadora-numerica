package es.rafael.calcnumerica.nativa.ui.multivariante

import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.stats.Agrupamiento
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

/** Fase 27E: «Multivariante» con los ejemplos, la lectura de los datos y los errores de entrada. */
@OptIn(ExperimentalCoroutinesApi::class)
class MultivarianteViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private suspend fun MultivarianteViewModel.resolver(bloque: EntradaMultivariante.() -> EntradaMultivariante = { this }): SalidaMultivariante {
        cambiar(estado.value.entrada.bloque())
        calcular()
        return withTimeout(30_000) { estado.first { !it.enCurso && it.salida != SalidaMultivariante.Nada }.salida }
    }

    @Test
    fun `los ejemplos`() = runBlocking<Unit> {
        val vm = MultivarianteViewModel(SesionCalculo())
        for (ej in EjemploMultivariante.entries) {
            vm.ejemplo(ej)
            val t = assertIs<SalidaMultivariante.Terminada>(vm.resolver(), ej.name)
            val r = assertIs<Resultado.Exito<*>>(t.resultado, "${ej.name}: ${t.resultado}")
            assertTrue(r.comprobacion!!.superada, ej.name)
            val g = assertNotNull(t.grafica, ej.name)
            if (ej.entrada.operacion.enElPlano) assertNotNull(g.superficie, ej.name) else assertNotNull(g.escena, ej.name)
        }
        vm.ejemplo(EjemploMultivariante.GRUPOS)
        val t = assertIs<SalidaMultivariante.Terminada>(vm.resolver())
        assertEquals(listOf(5, 5, 5), ((t.resultado as Resultado.Exito).valor as Agrupamiento).tamanos.sorted())
    }

    @Test
    fun `lectura de los datos`() {
        val f = InterpreteMultivariante.leerFilas("1, 2; 3\n# comentario\n\n4 5 2*3\n", Contexto())!!
        assertEquals(listOf(listOf(1.0, 2.0, 3.0), listOf(4.0, 5.0, 6.0)), f.map { it.toList() })
        assertEquals(null, InterpreteMultivariante.leerFilas("1 2\n3 x", Contexto()))
    }

    @Test
    fun `errores de entrada`() = runBlocking<Unit> {
        val vm = MultivarianteViewModel(SesionCalculo())
        assertEquals(CampoMultivariante.DATOS, assertIs<SalidaMultivariante.ErrorEntrada>(vm.resolver { copy(datos = " ") }).campo)
        assertEquals(CampoMultivariante.DATOS, assertIs<SalidaMultivariante.ErrorEntrada>(vm.resolver { copy(datos = "1 2\n3") }).campo)
        assertEquals(CampoMultivariante.DATOS, assertIs<SalidaMultivariante.ErrorEntrada>(vm.resolver { copy(operacion = OperacionMultivariante.DELAUNAY, datos = "1 2\n3 4\n5 6") }).campo)
        assertEquals(CampoMultivariante.K, assertIs<SalidaMultivariante.ErrorEntrada>(vm.resolver { copy(operacion = OperacionMultivariante.KMEDIAS, datos = "1 2\n3 4", k = "0") }).campo)
        assertEquals(CampoMultivariante.GRADO, assertIs<SalidaMultivariante.ErrorEntrada>(vm.resolver { copy(operacion = OperacionMultivariante.REGRESION, datos = "0 0 1\n1 0 2\n0 1 3", grado = "9") }).campo)
        // más grupos que datos: fallo del motor
        assertIs<Resultado.Fallo>(assertIs<SalidaMultivariante.Terminada>(vm.resolver { copy(operacion = OperacionMultivariante.KMEDIAS, datos = "1 2\n3 4", k = "3") }).resultado)
    }
}
