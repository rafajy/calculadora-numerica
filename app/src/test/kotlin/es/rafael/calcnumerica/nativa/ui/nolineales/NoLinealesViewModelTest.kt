package es.rafael.calcnumerica.nativa.ui.nolineales

import es.rafael.calcnumerica.core.common.Area
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.nonlinear.ComparacionNoLineales
import es.rafael.calcnumerica.core.nonlinear.RamaContinuacion
import es.rafael.calcnumerica.core.nonlinear.SolucionNoLineal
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
import kotlin.math.sqrt
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class NoLinealesViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private suspend fun NoLinealesViewModel.resolver(entrada: EntradaNoLineal): SalidaNoLineal {
        cambiar(entrada)
        calcular()
        return withTimeout(60_000) { estado.first { !it.enCurso && it.salida != SalidaNoLineal.Nada }.salida }
    }

    private fun exito(s: SalidaNoLineal): Resultado.Exito<ConSalidas> {
        val t = assertIs<SalidaNoLineal.Terminada>(s)
        return assertIs<Resultado.Exito<ConSalidas>>(t.resultado, t.resultado.toString())
    }

    private fun fallo(s: SalidaNoLineal) = assertIs<Resultado.Fallo>(assertIs<SalidaNoLineal.Terminada>(s).resultado).error

    private fun errorDe(s: SalidaNoLineal) = assertIs<SalidaNoLineal.ErrorEntrada>(s).error

    @Test
    fun `una ecuacion con igual se pasa a residual y una sin igual ya lo es`() {
        assertEquals("(x^2 + y^2)-(4)", InterpreteNoLineales.comoResidual("x^2 + y^2 = 4"))
        assertEquals("x - y", InterpreteNoLineales.comoResidual("x - y"))
        assertEquals("a==b", InterpreteNoLineales.comoResidual("a==b"), "un doble igual no se toca")
    }

    @Test
    fun `el ejemplo por omision del circulo y la recta da raiz de 2 con cada uno de los cuatro metodos`() = runBlocking<Unit> {
        val vm = NoLinealesViewModel(SesionCalculo())
        for (m in listOf(MetodoId.NOLINEAL_NEWTON, MetodoId.NOLINEAL_BROYDEN, MetodoId.NOLINEAL_LM, MetodoId.NOLINEAL_DOGLEG)) {
            val e = exito(vm.resolver(EntradaNoLineal(operacion = m)))
            val x = (e.valor as SolucionNoLineal).x
            assertEquals(sqrt(2.0), x[0], 1e-8, "$m"); assertEquals(sqrt(2.0), x[1], 1e-8, "$m")
            assertEquals(m, e.metodo)
        }
    }

    @Test
    fun `los ejemplos cargados dan lo esperado, la raiz doble con aviso y la que no tiene raiz como fallo`() = runBlocking<Unit> {
        val vm = NoLinealesViewModel(SesionCalculo())
        vm.cargarEjemplo(EjemploNoLineal.ROSENBROCK)
        val ros = exito(vm.resolver(vm.estado.value.entrada)).valor as SolucionNoLineal
        assertEquals(1.0, ros.x[0], 1e-6); assertEquals(1.0, ros.x[1], 1e-6)
        vm.cargarEjemplo(EjemploNoLineal.DOBLE)
        val doble = exito(vm.resolver(vm.estado.value.entrada))
        assertTrue(doble.avisos.any { it.codigo == CodigoAviso.JACOBIANO_SINGULAR })
        assertTrue(!doble.comprobacion!!.superada)
        vm.cargarEjemplo(EjemploNoLineal.SIN_RAIZ)
        assertIs<ErrorNumerico.NoConverge>(fallo(vm.resolver(vm.estado.value.entrada)))
    }

    @Test
    fun `la continuacion de x2 igual lambda llega a 2 y entrega la rama`() = runBlocking<Unit> {
        val vm = NoLinealesViewModel(SesionCalculo())
        vm.cargarEjemplo(EjemploNoLineal.CONTINUACION)
        val e = exito(vm.resolver(vm.estado.value.entrada))
        val rama = e.valor as RamaContinuacion
        assertEquals(2.0, rama.x[0], 1e-8)
        assertTrue(rama.rama.size >= 5)
        assertTrue(e.valor.salidas().any { it.valor is Valor.Tabla })
        // más allá del punto de retorno
        val retorno = vm.resolver(vm.estado.value.entrada.copy(lambda1 = "-1"))
        assertTrue("retorno" in fallo(retorno).mensaje)
    }

    @Test
    fun `comparar da las cuatro filas y un sistema sobredeterminado solo lo admite Levenberg-Marquardt`() = runBlocking<Unit> {
        val vm = NoLinealesViewModel(SesionCalculo())
        val c = exito(vm.resolver(EntradaNoLineal(operacion = MetodoId.NOLINEAL_COMPARAR))).valor
        assertEquals(4, assertIs<ComparacionNoLineales>(c).comparacion.filas.size)
        val sobre = EntradaNoLineal(ecuaciones = "x + y - 2; x - y; 2*x - 2", punto = "0, 0")
        assertIs<ErrorNumerico.ProblemaIncompatible>(fallo(vm.resolver(sobre.copy(operacion = MetodoId.NOLINEAL_NEWTON))))
        val lm = exito(vm.resolver(sobre.copy(operacion = MetodoId.NOLINEAL_LM))).valor as SolucionNoLineal
        assertEquals(1.0, lm.x[0], 1e-8)
    }

    @Test
    fun `los campos mal escritos se senalan por su nombre`() = runBlocking<Unit> {
        val vm = NoLinealesViewModel(SesionCalculo())
        val base = EntradaNoLineal()
        for ((entrada, campo) in listOf(
            base.copy(ecuaciones = "  ") to CampoNoLineal.ECUACIONES,
            base.copy(ecuaciones = "x^2 +") to CampoNoLineal.ECUACIONES,
            base.copy(ecuaciones = "x + z") to CampoNoLineal.ECUACIONES,
            base.copy(variables = "") to CampoNoLineal.VARIABLES,
            base.copy(variables = "x, x") to CampoNoLineal.VARIABLES,
            base.copy(variables = "x, 2y") to CampoNoLineal.VARIABLES,
            base.copy(punto = "1") to CampoNoLineal.PUNTO,
            base.copy(punto = "1, uno") to CampoNoLineal.PUNTO,
            base.copy(tolerancia = "x") to CampoNoLineal.TOLERANCIA,
            base.copy(maxIteraciones = "1.5") to CampoNoLineal.MAX_ITER,
            base.copy(operacion = MetodoId.NOLINEAL_CONTINUACION, parametro = "") to CampoNoLineal.PARAMETRO,
            base.copy(operacion = MetodoId.NOLINEAL_CONTINUACION, parametro = "x") to CampoNoLineal.PARAMETRO,
            base.copy(operacion = MetodoId.NOLINEAL_CONTINUACION, lambda0 = "") to CampoNoLineal.LAMBDA0,
            base.copy(operacion = MetodoId.NOLINEAL_CONTINUACION, lambda1 = "fin") to CampoNoLineal.LAMBDA1,
            base.copy(operacion = MetodoId.NOLINEAL_CONTINUACION, pasos = "2,5") to CampoNoLineal.PASOS,
        )) {
            assertEquals(campo, errorDe(vm.resolver(entrada)).campo, entrada.toString())
        }
        // un valor fuera de rango lo rechaza el núcleo con su motivo
        assertIs<ErrorNumerico.ParametroInvalido>(fallo(vm.resolver(base.copy(tolerancia = "0"))))
        assertIs<ErrorNumerico.ParametroInvalido>(fallo(vm.resolver(base.copy(operacion = MetodoId.NOLINEAL_CONTINUACION, ecuaciones = "x^2 - l", variables = "x", punto = "1", lambda1 = "1"))))
    }

    @Test
    fun `el menu tiene 6 operaciones del area de no lineales y la continuacion pide su parametro`() {
        assertEquals(6, METODOS_NO_LINEALES_PUBLICOS.size)
        assertTrue(METODOS_NO_LINEALES_PUBLICOS.all { it.area == Area.NONLINEAR })
        assertTrue(es.rafael.calcnumerica.core.common.ParametroId.PARAMETRO_CONTINUACION in MetodoId.NOLINEAL_CONTINUACION.parametros)
        assertTrue(es.rafael.calcnumerica.core.common.ParametroId.PARAMETRO_CONTINUACION !in MetodoId.NOLINEAL_NEWTON.parametros)
    }
}
