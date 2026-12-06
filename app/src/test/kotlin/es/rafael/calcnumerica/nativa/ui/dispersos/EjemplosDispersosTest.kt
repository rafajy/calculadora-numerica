package es.rafael.calcnumerica.nativa.ui.dispersos

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.Nivel
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.nativa.dominio.Modulo
import es.rafael.calcnumerica.nativa.dominio.Niveles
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
import kotlin.math.abs
import kotlin.math.cos
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Los ejemplos de Álgebra dispersa (pedido tras la prueba de uniformidad: al menos cinco). Cada uno se calcula y se compara con lo que se sabe. */
@OptIn(ExperimentalCoroutinesApi::class)
class EjemplosDispersosTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private fun calcular(ej: EjemploDisperso): SalidaDispersa.Terminada = runBlocking {
        val vm = DispersosViewModel(SesionCalculo())
        vm.ejemplo(ej)
        assertEquals(ej.entrada().operacion, vm.estado.value.entrada.operacion, "$ej")
        assertIs<SalidaDispersa.Nada>(vm.estado.value.salida, "$ej: por omisión el ejemplo solo rellena")
        vm.calcular()
        val t = assertIs<SalidaDispersa.Terminada>(withTimeout(60_000) { vm.estado.first { !it.enCurso && it.salida != SalidaDispersa.Nada }.salida }, "$ej")
        assertIs<Resultado.Exito<ConSalidas>>(t.resultado, "$ej: ${t.resultado}")
        t
    }

    private fun salidas(t: SalidaDispersa.Terminada) = (t.resultado as Resultado.Exito<ConSalidas>).valor.salidas()

    @Test
    fun `al menos cinco ejemplos, de operaciones del modulo y en todos los niveles en que se ve`() {
        for (ej in EjemploDisperso.entries) assertTrue(ej.entrada().operacion in METODOS_DISPERSOS_PUBLICOS, "$ej")
        for (nivel in Nivel.entries.filter { Niveles.ve(it, Modulo.ALGEBRA_DISPERSA) }) {
            assertTrue(EjemploDisperso.entries.count { Niveles.ve(nivel, it.entrada().operacion) } >= 5, "$nivel")
        }
        assertEquals(EjemploDisperso.entries.size, EjemploDisperso.entries.map { it.etiqueta }.toSet().size)
    }

    @Test
    fun `los sistemas con b = A por unos dan x = 1 y los demas su valor conocido`() {
        for (ej in listOf(EjemploDisperso.POISSON_2D, EjemploDisperso.CONVECCION, EjemploDisperso.INDEFINIDA)) {
            assertTrue(assertNotNull(calcular(ej).errorConocido, "$ej") < 1e-6, "$ej")
        }
        // [[4,−1,0],[−1,4,−1],[0,−1,4]]·x = (2, 4, 10): x = (1, 2, 3)
        val x = salidas(calcular(EjemploDisperso.COO_PEQUENA)).firstNotNullOf { it.valor as? Valor.Vector }
        for ((k, v) in listOf(1.0, 2.0, 3.0).withIndex()) assertEquals(v, x[k], 1e-8)
        calcular(EjemploDisperso.COMPARAR)
        calcular(EjemploDisperso.PRECONDICIONADORES)
        // la tridiagonal (−1, 2, −1) de orden 100: λₖ = 2 − 2·cos(kπ/101) (Strang, Computational Science and Engineering, §1.5)
        val lambdas = salidas(calcular(EjemploDisperso.AUTOVALORES)).firstNotNullOf { it.valor as? Valor.Vector }.let { v -> DoubleArray(v.tamano) { v[it] }.sorted() }
        for (k in 1..4) assertTrue(abs(lambdas[k - 1] - (2 - 2 * cos(k * PI / 101))) < 1e-9, "λ$k = ${lambdas[k - 1]}")
    }
}
