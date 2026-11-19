package es.rafael.calcnumerica.nativa.ui.fem

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.fem.EstudioFem2D
import es.rafael.calcnumerica.core.fem.ModosFem
import es.rafael.calcnumerica.core.fem.SolucionFem1D
import es.rafael.calcnumerica.core.mesh.Malla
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

/** Fases 23G y 23H: el módulo «Elementos finitos» con sus operaciones (resolver 1D y 2D, modos, malla), los ejemplos y los errores de entrada. */
@OptIn(ExperimentalCoroutinesApi::class)
class ElementosFinitosViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private suspend fun ElementosFinitosViewModel.resolver(bloque: EntradaEF.() -> EntradaEF = { this }): SalidaEF {
        cambiar(estado.value.entrada.bloque())
        calcular()
        return withTimeout(120_000) { estado.first { !it.enCurso && it.salida != SalidaEF.Nada }.salida }
    }

    private fun valor(s: SalidaEF): ConSalidas {
        val t = assertIs<SalidaEF.Terminada>(s)
        return assertIs<Resultado.Exito<ConSalidas>>(t.resultado, t.resultado.toString()).valor
    }

    @Test
    fun `por omision Poisson fabricado con dos refinamientos y orden 2 en L2`() = runBlocking<Unit> {
        val vm = ElementosFinitosViewModel(SesionCalculo())
        val s = vm.resolver()
        val e = valor(s) as EstudioFem2D
        assertEquals(3, e.filas.size)
        assertEquals(2.0, e.orden(2) { it.errores?.l2 }!!, 0.3)
        val p = assertNotNull(assertIs<SalidaEF.Terminada>(s).presentacion)
        assertNotNull(p.campo); assertNotNull(p.error); assertNotNull(p.escenaMalla)
    }

    @Test
    fun `todos los ejemplos se calculan con su operacion`() = runBlocking<Unit> {
        val vm = ElementosFinitosViewModel(SesionCalculo())
        for (ej in EjemploEF.entries) {
            vm.ejemplo(ej)
            val v = valor(vm.resolver())
            when (ej.entrada.operacion) {
                MetodoId.FEM_MODAL -> assertEquals(6, (v as ModosFem).valores.size, ej.name)
                MetodoId.MALLA_DELAUNAY -> assertTrue((v as Malla).anguloMinimo() >= 25.0 - 1e-9, ej.name)
                MetodoId.FEM_POISSON_1D -> assertEquals(-0.375, (v as SolucionFem1D).u[5], 1e-12)
                else -> assertIs<EstudioFem2D>(v, ej.name)
            }
        }
        // el anillo frente a la solución radial
        vm.ejemplo(EjemploEF.ANILLO)
        val anillo = valor(vm.resolver()) as EstudioFem2D
        assertTrue(anillo.filas.last().errores!!.l2 < 5e-3, "error L² ${anillo.filas.last().errores!!.l2}")
        // Neumann: u = x es exacta para los elementos lineales
        vm.ejemplo(EjemploEF.NEUMANN)
        val neu = valor(vm.resolver()) as EstudioFem2D
        assertTrue(neu.filas.last().errores!!.l2 < 1e-10)
    }

    @Test
    fun `los errores de entrada senalan su campo`() = runBlocking<Unit> {
        val vm = ElementosFinitosViewModel(SesionCalculo())
        assertEquals(CampoEF.POLIGONO, assertIs<SalidaEF.ErrorEntrada>(vm.resolver { copy(poligono = "0, 0\n1, 0") }).campo)
        assertEquals(CampoEF.NEUMANN, assertIs<SalidaEF.ErrorEntrada>(vm.resolver { copy(poligono = "0, 0\n1, 0\n1, 1\n0, 1", ladosNeumann = "7") }).campo)
        assertEquals(CampoEF.REFINAMIENTOS, assertIs<SalidaEF.ErrorEntrada>(vm.resolver { copy(ladosNeumann = "", refinamientos = "9") }).campo)
        assertEquals(CampoEF.ELEMENTOS, assertIs<SalidaEF.ErrorEntrada>(vm.resolver { copy(dimension = 1, operacion = MetodoId.FEM_POISSON_1D, elementos = "0") }).campo)
        // un polígono que se corta: error tipado del mallador
        val lazo = vm.resolver { copy(dimension = 2, operacion = MetodoId.FEM_POISSON_2D, refinamientos = "0", poligono = "0, 0\n1, 1\n1, 0\n0, 1") }
        assertIs<Resultado.Fallo>(assertIs<SalidaEF.Terminada>(lazo).resultado)
    }
}
