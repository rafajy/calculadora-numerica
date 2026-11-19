package es.rafael.calcnumerica.nativa.ui.espectral

import es.rafael.calcnumerica.core.bvp.AutovaloresSturmLiouville
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import es.rafael.calcnumerica.nativa.ui.contorno.TipoCondicion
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
import kotlin.math.PI
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Fase 23B: el módulo «Sturm–Liouville» lee el formulario, calcula y prepara la gráfica; los errores señalan su campo. */
@OptIn(ExperimentalCoroutinesApi::class)
class SturmLiouvilleViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private suspend fun SturmLiouvilleViewModel.resolver(bloque: EntradaSturmLiouville.() -> EntradaSturmLiouville = { this }): SalidaSturmLiouville {
        cambiar(estado.value.entrada.bloque())
        calcular()
        return withTimeout(60_000) { estado.first { !it.enCurso && it.salida != SalidaSturmLiouville.Nada }.salida }
    }

    private fun valor(s: SalidaSturmLiouville): AutovaloresSturmLiouville {
        val t = assertIs<SalidaSturmLiouville.Terminada>(s)
        val e = assertIs<Resultado.Exito<ConSalidas>>(t.resultado, t.resultado.toString())
        assertEquals(MetodoId.SL_DIFERENCIAS, e.metodo)
        return e.valor as AutovaloresSturmLiouville
    }

    @Test
    fun `por omision el ejemplo del fichero da n cuadrado pi cuadrado y la grafica de las autofunciones`() = runBlocking<Unit> {
        val vm = SturmLiouvilleViewModel(SesionCalculo())
        val s = vm.resolver()
        val r = valor(s)
        for (n in 1..4) assertEquals(n * n * PI * PI, r.valores[n - 1], 1e-3 * n * n * PI * PI)
        assertNotNull(assertIs<SalidaSturmLiouville.Terminada>(s).presentacion?.escena)
        // cada autofunción se puede guardar como función tabulada
        assertIs<Valor.FuncionTabulada>(r.salidas().first { it.nombre == "y1" }.valor)
    }

    @Test
    fun `los ejemplos rellenan el formulario y todos se calculan`() = runBlocking<Unit> {
        val vm = SturmLiouvilleViewModel(SesionCalculo())
        for (ej in EjemploSturmLiouville.entries) {
            vm.ejemplo(ej)
            val r = valor(vm.resolver())
            assertTrue(r.valores.tamano >= 1, ej.name)
        }
        // Neumann: λ₀ = 0
        vm.ejemplo(EjemploSturmLiouville.NEUMANN)
        assertTrue(Math.abs(valor(vm.resolver()).valores[0]) < 1e-9)
    }

    @Test
    fun `los errores de entrada senalan su campo`() = runBlocking<Unit> {
        val vm = SturmLiouvilleViewModel(SesionCalculo())
        assertEquals(CampoSturmLiouville.P, assertIs<SalidaSturmLiouville.ErrorEntrada>(vm.resolver { copy(p = "") }).campo)
        assertEquals(CampoSturmLiouville.W, assertIs<SalidaSturmLiouville.ErrorEntrada>(vm.resolver { copy(p = "1", w = "1 +") }).campo)
        assertEquals(CampoSturmLiouville.B, assertIs<SalidaSturmLiouville.ErrorEntrada>(vm.resolver { copy(w = "1", b = "-1") }).campo)
        assertEquals(Motivo.NoEsEntero, assertIs<SalidaSturmLiouville.ErrorEntrada>(vm.resolver { copy(b = "1", n = "2.5") }).motivo)
        val robin = assertIs<SalidaSturmLiouville.ErrorEntrada>(vm.resolver { copy(n = "200", derecha = CondicionHomogenea(TipoCondicion.ROBIN, "0", "0")) })
        assertEquals(CampoSturmLiouville.DERECHA, robin.campo)
        // p que se anula en el intervalo: el error tipado del motor
        val s = vm.resolver { copy(derecha = CondicionHomogenea(), p = "x - 0.5") }
        assertIs<Resultado.Fallo>(assertIs<SalidaSturmLiouville.Terminada>(s).resultado)
    }
}
