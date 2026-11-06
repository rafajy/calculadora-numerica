package es.rafael.calcnumerica.nativa.ui.integrales

import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.quad.Integral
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class IntegralesViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private val base = EntradaInteg(funcion = "exp(-x^2)", a = "0", b = "1")

    private fun planear(e: EntradaInteg, c: Contexto = Contexto()) = InterpreteInteg.planear(e, c)
    private fun fallo(e: EntradaInteg) = planear(e).second!!

    private suspend fun IntegralesViewModel.calcularYEsperar(): SalidaInteg {
        calcular()
        return withTimeout(60_000) { estado.first { !it.enCurso && it.salida != SalidaInteg.Nada }.salida }
    }

    private fun valor(s: SalidaInteg): Double {
        val t = assertIs<SalidaInteg.Terminada>(s)
        return (assertIs<Resultado.Exito<*>>(t.resultado, t.resultado.toString()).valor as Integral).valor
    }

    @Test
    fun `cada metodo se interpreta con su formulario`() {
        for (m in METODOS_INTEGRACION) {
            val n = if (m == MetodoId.INTEG_SIMPSON_38) "9" else "8"
            assertNull(planear(base.copy(metodo = m, n = n)).second, m.name)
        }
    }

    @Test
    fun `los campos mal escritos se senalan por su nombre`() {
        assertEquals(CampoInteg.FUNCION, fallo(base.copy(funcion = "")).campo)
        assertEquals(CampoInteg.FUNCION, fallo(base.copy(funcion = "x^")).campo)
        assertEquals(CampoInteg.A, fallo(base.copy(a = "")).campo)
        assertEquals(CampoInteg.B, fallo(base.copy(b = "basura!")).campo)
        assertEquals(CampoInteg.N, fallo(base.copy(metodo = MetodoId.INTEG_TRAPECIO, n = "0")).campo)
        assertEquals(CampoInteg.N, fallo(base.copy(metodo = MetodoId.INTEG_TRAPECIO, n = "x")).campo)
        assertEquals(CampoInteg.N, fallo(base.copy(metodo = MetodoId.INTEG_SIMPSON_13, n = "3")).campo)
        assertEquals(CampoInteg.N, fallo(base.copy(metodo = MetodoId.INTEG_SIMPSON_38, n = "4")).campo)
        assertEquals(CampoInteg.N, fallo(base.copy(metodo = MetodoId.INTEG_TRAPECIO, n = "99999999")).campo)
        assertEquals(CampoInteg.TOL_REL, fallo(base.copy(tolRel = "2")).campo)
        assertEquals(CampoInteg.TOL_ABS, fallo(base.copy(tolAbs = "-1")).campo)
        assertEquals(CampoInteg.MAX_SUB, fallo(base.copy(maxSubdivisiones = "0")).campo)
        assertEquals(CampoInteg.NIVELES, fallo(base.copy(metodo = MetodoId.INTEG_ROMBERG, niveles = "1")).campo)
    }

    @Test
    fun `solo se leen los campos que el metodo usa`() {
        // una regla con n fijo no usa tolerancias, subdivisiones ni niveles; un adaptativo no usa n
        assertNull(planear(base.copy(metodo = MetodoId.INTEG_TRAPECIO, n = "8", tolAbs = "?", tolRel = "?", maxSubdivisiones = "?", niveles = "?")).second)
        assertNull(planear(base.copy(metodo = MetodoId.INTEG_GK_GLOBAL, n = "basura", niveles = "basura")).second)
        assertNull(planear(base.copy(metodo = MetodoId.INTEG_ROMBERG, n = "x", maxSubdivisiones = "x")).second)
    }

    @Test
    fun `los limites admiten expresiones`() {
        val (plan, _) = planear(base.copy(a = "0", b = "pi", funcion = "sin(x)"))
        assertEquals(Math.PI, plan!!.b, 0.0)
    }

    @Test
    fun `cada metodo calcula su ejemplo con el valor correcto y sus graficas`() = runBlocking<Unit> {
        for (m in METODOS_INTEGRACION) {
            val vm = IntegralesViewModel(SesionCalculo())
            vm.cambiar(EntradaInteg(metodo = m))
            vm.ejemplo()
            val s = assertIs<SalidaInteg.Terminada>(vm.calcularYEsperar(), m.name)
            val tolerancia = when (m) {
                MetodoId.INTEG_RECT_IZQUIERDO, MetodoId.INTEG_RECT_DERECHO -> 0.05
                MetodoId.INTEG_PUNTO_MEDIO, MetodoId.INTEG_TRAPECIO -> 1e-3
                MetodoId.INTEG_SIMPSON_13, MetodoId.INTEG_SIMPSON_38 -> 1e-5
                else -> 1e-9
            }
            assertEquals(0.7468241328124270, valor(s), tolerancia, m.name)
            assertTrue(s.graficos.any { it.etiqueta == "ig_grafica_funcion" }, "$m: dibuja la función")
        }
    }

    @Test
    fun `las reglas dan tabla de convergencia y curva y los adaptativos la particion`() = runBlocking<Unit> {
        val vm = IntegralesViewModel(SesionCalculo())
        vm.cambiar(base.copy(metodo = MetodoId.INTEG_SIMPSON_13, n = "8"))
        val regla = assertIs<SalidaInteg.Terminada>(vm.calcularYEsperar())
        assertEquals(listOf("ig_grafica_convergencia", "ig_grafica_funcion"), regla.graficos.map { it.etiqueta })
        assertEquals(listOf("n", "I(n)", "diferencia", "orden"), regla.resultado.traza!!.columnas)
        vm.cambiar(base.copy(metodo = MetodoId.INTEG_GK_ADAPTATIVO))
        val gk = assertIs<SalidaInteg.Terminada>(vm.calcularYEsperar())
        assertEquals(listOf("ig_grafica_funcion"), gk.graficos.map { it.etiqueta })
        vm.cambiar(base.copy(metodo = MetodoId.INTEG_ROMBERG))
        assertEquals(listOf("ig_grafica_convergencia", "ig_grafica_funcion"), assertIs<SalidaInteg.Terminada>(vm.calcularYEsperar()).graficos.map { it.etiqueta })
    }

    @Test
    fun `una integral que no converge se muestra como fallo con su motivo`() = runBlocking<Unit> {
        val vm = IntegralesViewModel(SesionCalculo())
        vm.cambiar(base.copy(metodo = MetodoId.INTEG_GK_GLOBAL, funcion = "cos(1/(x+1e-9))", maxSubdivisiones = "10"))
        val s = assertIs<SalidaInteg.Terminada>(vm.calcularYEsperar())
        assertIs<ErrorNumerico.NoConverge>(assertIs<Resultado.Fallo>(s.resultado).error)
    }

    @Test
    fun `un error de entrada no calcula`() = runBlocking<Unit> {
        val vm = IntegralesViewModel(SesionCalculo())
        vm.cambiar(base.copy(funcion = ""))
        assertEquals(CampoInteg.FUNCION, assertIs<SalidaInteg.ErrorEntrada>(vm.calcularYEsperar()).campo)
        assertTrue(!vm.estado.value.enCurso)
    }

    @Test
    fun `guardar la integral en una variable y usarla`() = runBlocking<Unit> {
        val sesion = SesionCalculo()
        val vm = IntegralesViewModel(sesion)
        vm.cambiar(base)
        val s = assertIs<SalidaInteg.Terminada>(vm.calcularYEsperar())
        val v = Valor.Escalar(((s.resultado as Resultado.Exito<*>).valor as Integral).valor)
        var error: ErrorNumerico? = ErrorNumerico.Cancelado
        vm.guardarComoVariable("I1", v) { error = it }
        assertNull(error)
        assertEquals(v.valor, (sesion.interprete.valorDe("I1") as Valor.Escalar).valor, 0.0)
        assertNotNull(vm.nombreSugerido())
    }

    @Test
    fun `el menu ofrece los once metodos de integracion`() {
        assertEquals(11, METODOS_INTEGRACION.size)
        assertEquals(MetodoId.INTEG_GK_ADAPTATIVO, METODOS_INTEGRACION[0])
        assertTrue(METODOS_INTEGRACION.all { it.area == es.rafael.calcnumerica.core.common.Area.QUAD })
    }
}
