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
    fun `el menu tiene 24 operaciones del area de optimizacion y las de una variable no piden punto inicial`() {
        assertEquals(24, METODOS_OPTIMIZACION_PUBLICOS.size) // 21 + los tres globales de la fase 27F
        assertTrue(conRestricciones(MetodoId.OPT_SQP) && !conRestricciones(MetodoId.OPT_LBFGSB) && conCotas(MetodoId.OPT_LBFGSB) && !conCotas(MetodoId.OPT_BFGS))
        assertTrue(METODOS_OPTIMIZACION_PUBLICOS.all { it.area == Area.OPT })
        assertTrue(esUnaVariable(MetodoId.OPT_BRENT_1D) && !esUnaVariable(MetodoId.OPT_BFGS))
        assertTrue(es.rafael.calcnumerica.core.common.ParametroId.FUNCION_OBJETIVO in MetodoId.OPT_BFGS.parametros)
    }

    // ---------- con restricciones (fase 8B) ----------

    @Test
    fun `los ejemplos con restricciones dan las referencias del plan y el infactible es un error tipado`() = runBlocking<Unit> {
        val vm = OptimizacionViewModel(SesionCalculo())
        for ((ej, esperado) in listOf(EjemploOptimizacion.IGUALDAD to (0.5 to 0.5), EjemploOptimizacion.CAJA to (2.0 to 0.0), EjemploOptimizacion.DESIGUALDAD to (0.5 to 1.5))) {
            vm.cargarEjemplo(ej)
            val e = exito(vm.resolver(vm.estado.value.entrada))
            val r = e.valor as es.rafael.calcnumerica.core.opt.ResultadoRestringido
            assertEquals(esperado.first, r.x[0], 1e-5, "$ej"); assertEquals(esperado.second, r.x[1], 1e-5, "$ej")
            assertTrue(r.kkt.cumple && e.comprobacion!!.superada, "$ej")
        }
        vm.cargarEjemplo(EjemploOptimizacion.INFACTIBLE)
        val e = fallo(vm.resolver(vm.estado.value.entrada))
        assertIs<ErrorNumerico.ProblemaIncompatible>(e)
        assertTrue("infactible" in e.mensaje)
    }

    @Test
    fun `cada metodo con restricciones resuelve el ejemplo de la desigualdad y comparar da cinco filas`() = runBlocking<Unit> {
        val vm = OptimizacionViewModel(SesionCalculo())
        vm.cargarEjemplo(EjemploOptimizacion.DESIGUALDAD)
        val base = vm.estado.value.entrada
        for (m in listOf(MetodoId.OPT_PENALIZACION, MetodoId.OPT_LAGRANGIANO, MetodoId.OPT_SQP)) {
            val r = exito(vm.resolver(base.copy(operacion = m))).valor as es.rafael.calcnumerica.core.opt.ResultadoRestringido
            assertEquals(0.5, r.x[0], 1e-5, "$m")
        }
        // L-BFGS-B no mira las restricciones generales (el campo no se muestra): resuelve solo con las cotas
        val cotas = exito(vm.resolver(base.copy(operacion = MetodoId.OPT_LBFGSB))).valor as es.rafael.calcnumerica.core.opt.ResultadoRestringido
        assertEquals(1.0, cotas.x[0], 1e-5); assertEquals(2.0, cotas.x[1], 1e-5)
        val c = exito(vm.resolver(base.copy(operacion = MetodoId.OPT_COMPARAR_RESTRINGIDO))).valor
        assertEquals(5, assertIs<es.rafael.calcnumerica.core.opt.ComparacionRestringida>(c).comparacion.filas.size)
    }

    @Test
    fun `las restricciones se leen con igual, menor o igual y mayor o igual y las mal escritas se senalan`() = runBlocking<Unit> {
        val (eq, ineq) = InterpreteOptimizacion.restricciones("x + y = 1; x^2 <= y\nx >= 0", listOf("x", "y"), es.rafael.calcnumerica.core.expr.Contexto())
        assertEquals(1, eq.size); assertEquals(2, ineq.size)
        assertEquals(0.0, eq[0].evaluar(doubleArrayOf(0.5, 0.5)), 0.0)
        assertEquals(-1.0, ineq[0].evaluar(doubleArrayOf(0.0, 1.0)), 0.0, "x² − y")
        assertEquals(-1.0, ineq[1].evaluar(doubleArrayOf(1.0, 0.0)), 0.0, "x ≥ 0 se guarda como −x ≤ 0")
        val vm = OptimizacionViewModel(SesionCalculo())
        vm.cargarEjemplo(EjemploOptimizacion.DESIGUALDAD)
        val base = vm.estado.value.entrada
        for ((entrada, campo) in listOf(
            base.copy(restricciones = "x + y") to CampoOptimizacion.RESTRICCIONES,
            base.copy(restricciones = "x + y <=") to CampoOptimizacion.RESTRICCIONES,
            base.copy(restricciones = "x + z <= 2") to CampoOptimizacion.RESTRICCIONES,
            base.copy(inferiores = "0") to CampoOptimizacion.INFERIORES,
            base.copy(superiores = "2, dos") to CampoOptimizacion.SUPERIORES,
        )) {
            assertEquals(campo, assertIs<SalidaOptimizacion.ErrorEntrada>(vm.resolver(entrada)).error.campo, entrada.toString())
        }
        // cotas cruzadas: el núcleo dice que es infactible
        val cruzadas = fallo(vm.resolver(base.copy(inferiores = "3, 0", superiores = "1, 1")))
        assertTrue("infactible" in cruzadas.mensaje)
    }

    // ---------- multinicio, Pareto, clasificación y sensibilidad (fase 8C) ----------

    @Test
    fun `los ejemplos de la 8C dan sus referencias y una grafica`() = runBlocking<Unit> {
        val vm = OptimizacionViewModel(SesionCalculo())
        vm.cargarEjemplo(EjemploOptimizacion.HIMMELBLAU)
        val h = vm.resolver(vm.estado.value.entrada)
        assertEquals(4, (exito(h).valor as es.rafael.calcnumerica.core.opt.ResultadoMultinicio).minimos.size)
        assertTrue(assertIs<SalidaOptimizacion.Terminada>(h).escena != null, "curvas de nivel con los mínimos")
        vm.cargarEjemplo(EjemploOptimizacion.PARETO)
        val p = vm.resolver(vm.estado.value.entrada)
        val frente = exito(p).valor as es.rafael.calcnumerica.core.opt.FrenteDePareto
        assertTrue(frente.puntos.size >= 10 && frente.puntos.all { kotlin.math.abs(it.x[1]) < 1e-4 })
        assertTrue(assertIs<SalidaOptimizacion.Terminada>(p).escena != null)
        vm.cargarEjemplo(EjemploOptimizacion.CLASIFICAR)
        assertEquals(TipoPunto.SILLA, (exito(vm.resolver(vm.estado.value.entrada)).valor as es.rafael.calcnumerica.core.opt.ResultadoClasificacion).tipo)
        // la misma silla sobre la recta y = 0 es un mínimo
        val recta = exito(vm.resolver(vm.estado.value.entrada.copy(restricciones = "y = 0"))).valor as es.rafael.calcnumerica.core.opt.ResultadoClasificacion
        assertEquals(TipoPunto.MINIMO_LOCAL, recta.tipo)
        vm.cargarEjemplo(EjemploOptimizacion.SENSIBILIDAD)
        val sens = vm.resolver(vm.estado.value.entrada)
        val r = exito(sens).valor as es.rafael.calcnumerica.core.opt.ResultadoSensibilidad
        assertEquals(21, r.puntos.size)
        assertEquals(2.0 * r.puntos.last().p, r.puntos.last().derivada, 1e-5)
        assertTrue(assertIs<SalidaOptimizacion.Terminada>(sens).escena != null)
    }

    @Test
    fun `un metodo de dos variables trae las curvas de nivel con la trayectoria y uno de tres no`() = runBlocking<Unit> {
        val vm = OptimizacionViewModel(SesionCalculo())
        val dos = assertIs<SalidaOptimizacion.Terminada>(vm.resolver(EntradaOptimizacion()))
        assertTrue(dos.escena != null)
        val tres = assertIs<SalidaOptimizacion.Terminada>(vm.resolver(EntradaOptimizacion(funcion = "x^2 + y^2 + z^2", variables = "x, y, z", punto = "1, 1, 1")))
        assertTrue(tres.escena == null)
        vm.cargarEjemplo(EjemploOptimizacion.IGUALDAD)
        assertTrue(assertIs<SalidaOptimizacion.Terminada>(vm.resolver(vm.estado.value.entrada)).escena != null, "también con restricciones (se dibuja su curva)")
    }

    @Test
    fun `los campos nuevos mal escritos se senalan por su nombre`() = runBlocking<Unit> {
        val vm = OptimizacionViewModel(SesionCalculo())
        val pareto = EjemploOptimizacion.PARETO.entrada
        val multi = EjemploOptimizacion.HIMMELBLAU.entrada
        val sens = EjemploOptimizacion.SENSIBILIDAD.entrada
        for ((entrada, campo) in listOf(
            pareto.copy(segundaFuncion = "") to CampoOptimizacion.FUNCION2,
            pareto.copy(segundaFuncion = "x +") to CampoOptimizacion.FUNCION2,
            pareto.copy(puntos = "diez") to CampoOptimizacion.PUNTOS,
            multi.copy(arranques = "1.5") to CampoOptimizacion.ARRANQUES,
            multi.copy(semilla = "") to CampoOptimizacion.SEMILLA,
            multi.copy(inferiores = "") to CampoOptimizacion.INFERIORES,
            sens.copy(parametro = "") to CampoOptimizacion.PARAMETRO,
            sens.copy(parametro = "x") to CampoOptimizacion.PARAMETRO,
            sens.copy(p0 = "") to CampoOptimizacion.P0,
            sens.copy(p1 = "fin") to CampoOptimizacion.P1,
        )) {
            assertEquals(campo, assertIs<SalidaOptimizacion.ErrorEntrada>(vm.resolver(entrada)).error.campo, entrada.toString())
        }
        // el multinicio ignora el punto inicial (no lo pide)
        assertIs<SalidaOptimizacion.Terminada>(vm.resolver(multi.copy(punto = "no es un punto", arranques = "6")))
    }

    // ---------- programación lineal y entera (fase 19J) ----------

    @Test
    fun `los ejemplos lineales dan sus referencias con precios sombra y grafica`() = runBlocking<Unit> {
        val vm = OptimizacionViewModel(SesionCalculo())
        vm.cargarEjemplo(EjemploOptimizacion.WYNDOR)
        val w = vm.resolver(vm.estado.value.entrada)
        val lw = exito(w).valor as es.rafael.calcnumerica.core.opt.ResultadoLineal
        assertEquals(listOf(2.0, 6.0), lw.x.map { kotlin.math.round(it * 1e9) / 1e9 })
        assertEquals(36.0, lw.z, 1e-12)
        assertEquals(listOf(0.0, 1.5, 1.0), lw.preciosSombra.map { kotlin.math.round(it * 1e9) / 1e9 })
        assertTrue(assertIs<SalidaOptimizacion.Terminada>(w).escena != null, "región factible")
        vm.cargarEjemplo(EjemploOptimizacion.DIETA)
        val d = exito(vm.resolver(vm.estado.value.entrada)).valor as es.rafael.calcnumerica.core.opt.ResultadoLineal
        assertEquals(9.5, d.z, 1e-12)
        vm.cargarEjemplo(EjemploOptimizacion.ENTERA)
        val e = exito(vm.resolver(vm.estado.value.entrada)).valor as es.rafael.calcnumerica.core.opt.ResultadoEntero
        assertEquals(40.0, e.z, 1e-12)
        assertEquals(41.25, e.relajacion, 1e-12)
        vm.cargarEjemplo(EjemploOptimizacion.MOCHILA)
        val m = vm.resolver(vm.estado.value.entrada)
        assertEquals(21.0, (exito(m).valor as es.rafael.calcnumerica.core.opt.ResultadoEntero).z, 1e-12)
        assertTrue(assertIs<SalidaOptimizacion.Terminada>(m).escena == null, "cuatro variables: sin gráfica")
    }

    @Test
    fun `la programacion lineal lee libres enteras y senala lo no lineal`() = runBlocking<Unit> {
        val vm = OptimizacionViewModel(SesionCalculo())
        val base = EntradaOptimizacion(operacion = MetodoId.OPT_PROGRAMACION_LINEAL, funcion = "x + y", variables = "x, y", restricciones = "x >= -5", maximizar = false)
        assertEquals(0.0, (exito(vm.resolver(base)).valor as es.rafael.calcnumerica.core.opt.ResultadoLineal).z, 0.0)
        assertEquals(-5.0, (exito(vm.resolver(base.copy(libres = "x"))).valor as es.rafael.calcnumerica.core.opt.ResultadoLineal).z, 1e-12)
        // «a = b» con los dos lados y constantes en cualquier lado; una expresión de la sesión como coeficiente.
        val r = exito(vm.resolver(base.copy(funcion = "2*(x + 1) + 3y - 2", restricciones = "4 - x <= y; x - y == 1"))).valor as es.rafael.calcnumerica.core.opt.ResultadoLineal
        assertEquals(9.5, r.z, 1e-12)
        suspend fun error(e: EntradaOptimizacion) = assertIs<SalidaOptimizacion.ErrorEntrada>(vm.resolver(e)).error
        assertEquals(CampoOptimizacion.FUNCION, error(base.copy(funcion = "x*y")).campo)
        assertEquals(CampoOptimizacion.RESTRICCIONES, error(base.copy(restricciones = "x^2 <= 4")).campo)
        assertEquals(CampoOptimizacion.RESTRICCIONES, error(base.copy(restricciones = "x + y")).campo)
        assertEquals(CampoOptimizacion.RESTRICCIONES, error(base.copy(restricciones = "3 <= 4")).campo)
        assertEquals(CampoOptimizacion.LIBRES, error(base.copy(libres = "z")).campo)
        val ent = base.copy(operacion = MetodoId.OPT_PROGRAMACION_ENTERA, restricciones = "2x = 1")
        assertEquals(CampoOptimizacion.ENTERAS, error(ent.copy(enteras = "w")).campo)
        assertEquals(CampoOptimizacion.MAX_NODOS, error(ent.copy(maxNodos = "0")).campo)
        assertIs<ErrorNumerico.ProblemaIncompatible>(fallo(vm.resolver(ent)))
        // Con solo y entera, x = 1/2 vale.
        assertEquals(0.5, (exito(vm.resolver(ent.copy(enteras = "y"))).valor as es.rafael.calcnumerica.core.opt.ResultadoEntero).z, 1e-12)
        assertIs<ErrorNumerico.NoAcotado>(fallo(vm.resolver(base.copy(maximizar = true, restricciones = "x - y <= 1"))))
    }
}
