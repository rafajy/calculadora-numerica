package es.rafael.calcnumerica.nativa.ui.vectorial

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.multi.CampoConservativo
import es.rafael.calcnumerica.core.multi.Coordenadas
import es.rafael.calcnumerica.core.multi.IntegralVectorial
import es.rafael.calcnumerica.core.multi.TeoremaVectorial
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
import kotlin.math.PI
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Fase 25B: el módulo «Cálculo vectorial» con sus ejemplos, los valores del plan y los errores de entrada. */
@OptIn(ExperimentalCoroutinesApi::class)
class VectorialViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private suspend fun VectorialViewModel.resolver(bloque: EntradaVectorial.() -> EntradaVectorial = { this }): SalidaVectorial {
        cambiar(estado.value.entrada.bloque())
        calcular()
        return withTimeout(60_000) { estado.first { !it.enCurso && it.salida != SalidaVectorial.Nada }.salida }
    }

    private fun valor(s: SalidaVectorial): ConSalidas {
        val t = assertIs<SalidaVectorial.Terminada>(s, s.toString())
        return assertIs<Resultado.Exito<ConSalidas>>(t.resultado, t.resultado.toString()).valor
    }

    @Test
    fun `todos los ejemplos se calculan, con dibujo y comprobacion`() = runBlocking<Unit> {
        val vm = VectorialViewModel(SesionCalculo())
        for (ej in EjemploVectorial.entries) {
            vm.ejemplo(ej)
            val s = vm.resolver()
            valor(s)
            val t = assertIs<SalidaVectorial.Terminada>(s)
            assertNotNull(t.dibujo, ej.name)
            (t.resultado as Resultado.Exito).comprobacion?.let { assertTrue(it.superada, "${ej.name}: $it") }
        }
    }

    @Test
    fun `los valores del plan`() = runBlocking<Unit> {
        val vm = VectorialViewModel(SesionCalculo())
        vm.ejemplo(EjemploVectorial.LONGITUD)
        assertEquals(2 * PI, (valor(vm.resolver()) as IntegralVectorial).valor, 1e-9)
        vm.ejemplo(EjemploVectorial.TRABAJO)
        assertEquals(2 * PI, (valor(vm.resolver()) as IntegralVectorial).valor, 1e-9)
        vm.ejemplo(EjemploVectorial.GREEN)
        val g = valor(vm.resolver()) as TeoremaVectorial
        assertEquals(2 * PI, g.frontera, 1e-9); assertEquals(2 * PI, g.interior, 1e-8)
        vm.ejemplo(EjemploVectorial.AREA_ESFERA)
        assertEquals(4 * PI, (valor(vm.resolver()) as IntegralVectorial).valor, 1e-9)
        vm.ejemplo(EjemploVectorial.GAUSS)
        val ga = valor(vm.resolver()) as TeoremaVectorial
        assertEquals(4 * PI, ga.frontera, 1e-9); assertEquals(4 * PI, ga.interior, 1e-8)
        vm.ejemplo(EjemploVectorial.CONSERVATIVO)
        assertTrue((valor(vm.resolver()) as CampoConservativo).conservativo)
        // el mismo trabajo por dos caminos en el campo gradiente
        val recto = valor(vm.resolver { copy(operacion = OperacionVectorial.TRABAJO, campo = "2*x*y; x^2; 1", curva = "t; t; t", tA = "0", tB = "1") }) as IntegralVectorial
        val curvo = valor(vm.resolver { copy(curva = "t^2; t^3; sin(pi*t/2)") }) as IntegralVectorial
        assertEquals(2.0, recto.valor, 1e-10); assertEquals(2.0, curvo.valor, 1e-10)
        // (−y, x, 0) no es conservativo
        assertFalse((valor(vm.resolver { copy(operacion = OperacionVectorial.CONSERVATIVO, campo = "-y; x; 0") }) as CampoConservativo).conservativo)
        // operadores: ∇(x²y + z) en (1, 2, 3)
        vm.ejemplo(EjemploVectorial.OPERADORES)
        val op = valor(vm.resolver())
        val grad = op.salidas().first { it.nombre == "gradiente" }.valor as Valor.Vector
        assertEquals(4.0, grad[0], 1e-9); assertEquals(1.0, grad[1], 1e-9); assertEquals(1.0, grad[2], 1e-9)
    }

    @Test
    fun `cambiar a Gauss pone coordenadas del espacio`() {
        val vm = VectorialViewModel(SesionCalculo())
        assertEquals(Coordenadas.POLARES, vm.estado.value.entrada.coordenadas)
        vm.operacion(OperacionVectorial.GAUSS)
        assertEquals(Coordenadas.CARTESIANAS, vm.estado.value.entrada.coordenadas)
        vm.operacion(OperacionVectorial.GREEN)
        assertEquals(Coordenadas.CARTESIANAS, vm.estado.value.entrada.coordenadas)
    }

    @Test
    fun `errores de entrada senalan el campo`() = runBlocking<Unit> {
        val vm = VectorialViewModel(SesionCalculo())
        val e1 = assertIs<SalidaVectorial.ErrorEntrada>(vm.resolver { copy(campo = "-y; x; 0") }) // trabajo en el plano con un campo de 3
        assertEquals(CampoVect.CAMPO, e1.campo)
        val e2 = assertIs<SalidaVectorial.ErrorEntrada>(vm.resolver { copy(campo = "-y; x", curva = "") })
        assertEquals(CampoVect.CURVA, e2.campo); assertEquals(Motivo.Falta, e2.motivo)
        val e3 = assertIs<SalidaVectorial.ErrorEntrada>(vm.resolver { copy(curva = "cos(t); sin(t)", tB = "abc") })
        assertEquals(CampoVect.T_B, e3.campo)
        val e4 = assertIs<SalidaVectorial.ErrorEntrada>(vm.resolver { copy(operacion = OperacionVectorial.AREA, tB = "1", superficie = "u; v") })
        assertEquals(CampoVect.SUPERFICIE, e4.campo)
        val e5 = assertIs<SalidaVectorial.ErrorEntrada>(vm.resolver { copy(operacion = OperacionVectorial.GREEN, superficie = "u; v; 0", limites = listOf("0" to "2*pi", "" to "1", "" to "")) })
        assertEquals(CampoVect.LIM2_A, e5.campo)
        // la curva no definida: un fallo tipado, no un número
        val s = vm.resolver { copy(operacion = OperacionVectorial.LONGITUD, curva = "ln(t); 0", tA = "-1", tB = "1") }
        assertIs<Resultado.Fallo>(assertIs<SalidaVectorial.Terminada>(s).resultado)
    }
}
