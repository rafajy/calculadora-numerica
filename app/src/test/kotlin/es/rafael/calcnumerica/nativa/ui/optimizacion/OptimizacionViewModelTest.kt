package es.rafael.calcnumerica.nativa.ui.optimizacion

import es.rafael.calcnumerica.core.common.Area
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.opt.ComparacionOptimizacion
import es.rafael.calcnumerica.core.opt.Minimo
import es.rafael.calcnumerica.core.opt.ResultadoOptimizacion
import es.rafael.calcnumerica.core.opt.TipoPunto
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
class OptimizacionViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private suspend fun OptimizacionViewModel.resolver(entrada: EntradaOptimizacion): SalidaOptimizacion {
        cambiar(entrada)
        calcular()
        return withTimeout(60_000) { estado.first { !it.enCurso && it.salida != SalidaOptimizacion.Nada }.salida }
    }

    private fun exito(s: SalidaOptimizacion): Resultado.Exito<ConSalidas> {
        val t = assertIs<SalidaOptimizacion.Terminada>(s)
        return assertIs<Resultado.Exito<ConSalidas>>(t.resultado, t.resultado.toString())
    }

    private fun fallo(s: SalidaOptimizacion) = assertIs<Resultado.Fallo>(assertIs<SalidaOptimizacion.Terminada>(s).resultado).error

    @Test
    fun `Rosenbrock por omision con BFGS y con cada metodo de varias variables llega a 1, 1 como minimo local candidato`() = runBlocking<Unit> {
        val vm = OptimizacionViewModel(SesionCalculo())
        for (m in listOf(MetodoId.OPT_GRADIENTE, MetodoId.OPT_NEWTON, MetodoId.OPT_BFGS, MetodoId.OPT_NELDER_MEAD, MetodoId.OPT_COORDENADAS)) {
            val e = exito(vm.resolver(EntradaOptimizacion(operacion = m, maxIteraciones = "5000")))
            val r = e.valor as ResultadoOptimizacion
            assertEquals(1.0, r.x[0], 2e-4, "$m"); assertEquals(1.0, r.x[1], 4e-4, "$m")
            assertEquals(TipoPunto.MINIMO_LOCAL, r.clasificacion)
            assertTrue(e.avisos.any { it.codigo == CodigoAviso.MINIMO_LOCAL_CANDIDATO })
        }
    }

    @Test
    fun `los ejemplos dan lo esperado la silla se avisa y la no acotada es un fallo`() = runBlocking<Unit> {
        val vm = OptimizacionViewModel(SesionCalculo())
        vm.cargarEjemplo(EjemploOptimizacion.SILLA)
        val silla = exito(vm.resolver(vm.estado.value.entrada)).valor as ResultadoOptimizacion
        assertEquals(TipoPunto.SILLA, silla.clasificacion)
        vm.cargarEjemplo(EjemploOptimizacion.NO_ACOTADA)
        val e = fallo(vm.resolver(vm.estado.value.entrada))
        assertIs<ErrorNumerico.NoConverge>(e)
        assertTrue("acotada" in e.mensaje)
        vm.cargarEjemplo(EjemploOptimizacion.DOS_POZOS)
        val pozo = exito(vm.resolver(vm.estado.value.entrada)).valor as ResultadoOptimizacion
        assertTrue(pozo.x[0] in 0.8..1.0, "se queda en el pozo de la derecha")
    }

    @Test
    fun `las dos variantes de una variable minimizan en el intervalo y dan el minimo de la parabola`() = runBlocking<Unit> {
        val vm = OptimizacionViewModel(SesionCalculo())
        for (m in listOf(MetodoId.OPT_SECCION_AUREA, MetodoId.OPT_BRENT_1D)) {
            vm.cargarEjemplo(EjemploOptimizacion.UNA_VARIABLE)
            val e = exito(vm.resolver(vm.estado.value.entrada.copy(operacion = m)))
            val minimo = e.valor as Minimo
            assertEquals(2.0, minimo.x, 1e-6, "$m")
            assertEquals(1.0, minimo.fx, 1e-10)
        }
    }

    @Test
    fun `comparar da las cinco filas`() = runBlocking<Unit> {
        val vm = OptimizacionViewModel(SesionCalculo())
        val c = exito(vm.resolver(EntradaOptimizacion(operacion = MetodoId.OPT_COMPARAR, maxIteraciones = "5000"))).valor
        assertEquals(5, assertIs<ComparacionOptimizacion>(c).comparacion.filas.size)
    }

    @Test
    fun `los campos mal escritos se senalan por su nombre`() = runBlocking<Unit> {
        val vm = OptimizacionViewModel(SesionCalculo())
        val base = EntradaOptimizacion()
        for ((entrada, campo) in listOf(
            base.copy(funcion = " ") to CampoOptimizacion.FUNCION,
            base.copy(funcion = "x^2 +") to CampoOptimizacion.FUNCION,
            base.copy(funcion = "x^2 + z") to CampoOptimizacion.FUNCION,
            base.copy(variables = "") to CampoOptimizacion.VARIABLES,
            base.copy(variables = "x, x") to CampoOptimizacion.VARIABLES,
            base.copy(variables = "x, 2y") to CampoOptimizacion.VARIABLES,
            base.copy(punto = "1") to CampoOptimizacion.PUNTO,
            base.copy(punto = "1, uno") to CampoOptimizacion.PUNTO,
            base.copy(tolerancia = "x") to CampoOptimizacion.TOLERANCIA,
            base.copy(maxIteraciones = "1.5") to CampoOptimizacion.MAX_ITER,
            base.copy(operacion = MetodoId.OPT_BRENT_1D, funcion = "(x-2)^2", a = "") to CampoOptimizacion.A,
            base.copy(operacion = MetodoId.OPT_BRENT_1D, funcion = "(x-2)^2", b = "fin") to CampoOptimizacion.B,
        )) {
            assertEquals(campo, assertIs<SalidaOptimizacion.ErrorEntrada>(vm.resolver(entrada)).error.campo, entrada.toString())
        }
        assertIs<ErrorNumerico.ParametroInvalido>(fallo(vm.resolver(base.copy(tolerancia = "0"))))
        assertIs<ErrorNumerico.ParametroInvalido>(fallo(vm.resolver(base.copy(operacion = MetodoId.OPT_BRENT_1D, funcion = "(x-2)^2", a = "3", b = "3"))))
    }

    @Test
    fun `el menu tiene 8 operaciones del area de optimizacion y las de una variable no piden punto inicial`() {
        assertEquals(8, METODOS_OPTIMIZACION_PUBLICOS.size)
        assertTrue(METODOS_OPTIMIZACION_PUBLICOS.all { it.area == Area.OPT })
        assertTrue(esUnaVariable(MetodoId.OPT_BRENT_1D) && !esUnaVariable(MetodoId.OPT_BFGS))
        assertTrue(es.rafael.calcnumerica.core.common.ParametroId.FUNCION_OBJETIVO in MetodoId.OPT_BFGS.parametros)
    }
}
