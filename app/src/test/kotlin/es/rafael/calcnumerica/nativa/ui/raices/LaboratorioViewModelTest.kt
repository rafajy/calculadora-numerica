package es.rafael.calcnumerica.nativa.ui.raices

import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.roots.ComparacionRaices
import es.rafael.calcnumerica.core.roots.RegionesAtraccion
import es.rafael.calcnumerica.core.roots.SensibilidadRaiz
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
class LaboratorioViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private fun planear(e: EntradaLab, c: Contexto = Contexto()) = InterpreteLab.planear(e, c)

    private fun fallo(e: EntradaLab, c: Contexto = Contexto()) = planear(e, c).second!!

    private suspend fun LaboratorioViewModel.calcularYEsperar(): SalidaLab {
        calcular()
        return withTimeout(30_000) { estado.first { !it.enCurso && it.salida != SalidaLab.Nada }.salida }
    }

    private val comparar = EntradaLab(modo = ModoLab.COMPARAR, funcion = "x^3-2*x-5", a = "2", b = "3")
    private val regiones = EntradaLab(modo = ModoLab.REGIONES, funcion = "x^3-x", a = "-2", b = "2", puntos = "201")
    private val sensibilidad = EntradaLab(modo = ModoLab.SENSIBILIDAD, funcion = "x^2-a", parametro = "a", desde = "1", hasta = "4", pasos = "6", x0 = "1")

    // ---------- interpretación ----------

    @Test
    fun `cada modo se interpreta y los numeros pueden ser expresiones`() {
        assertIs<PlanLab.Comparar>(planear(comparar.copy(a = "pi/2", b = "2*pi")).first)
        assertIs<PlanLab.Regiones>(planear(regiones).first)
        assertIs<PlanLab.Sensibilidad>(planear(sensibilidad).first)
    }

    @Test
    fun `los campos que faltan o estan mal se senalan por su nombre`() {
        assertEquals(CampoLab.FUNCION, fallo(comparar.copy(funcion = "")).campo)
        assertEquals(CampoLab.FUNCION, fallo(comparar.copy(funcion = "x^2-")).campo)
        assertEquals(CampoLab.A, fallo(comparar.copy(a = "")).campo)
        assertEquals(CampoLab.B, fallo(comparar.copy(b = "2")).campo, "a = b")
        assertEquals(CampoLab.X0, fallo(comparar.copy(x0 = "basura!")).campo)
        assertEquals(CampoLab.TOL_ABS, fallo(comparar.copy(tolAbs = "-1")).campo)
        assertEquals(CampoLab.MAX_ITER, fallo(comparar.copy(maxIter = "cien")).campo)
        assertEquals(CampoLab.PUNTOS, fallo(regiones.copy(puntos = "1")).campo)
        assertEquals(CampoLab.PUNTOS, fallo(regiones.copy(puntos = "")).campo)
        assertEquals(CampoLab.PARAMETRO, fallo(sensibilidad.copy(parametro = "")).campo)
        assertEquals(CampoLab.PARAMETRO, fallo(sensibilidad.copy(parametro = "x")).campo)
        assertEquals(CampoLab.PARAMETRO, fallo(sensibilidad.copy(parametro = "pi")).campo, "pi está reservado")
        assertEquals(CampoLab.DESDE, fallo(sensibilidad.copy(desde = "")).campo)
        assertEquals(CampoLab.HASTA, fallo(sensibilidad.copy(hasta = "1")).campo)
        assertEquals(CampoLab.PASOS, fallo(sensibilidad.copy(pasos = "0")).campo)
        assertEquals(CampoLab.X0, fallo(sensibilidad.copy(x0 = "")).campo)
    }

    @Test
    fun `solo se lee la derivada si el metodo es Newton`() {
        assertNull(planear(regiones.copy(metodo = MetodoId.HALLEY, derivada = "2+*")).second)
        assertEquals(CampoLab.DERIVADA, fallo(regiones.copy(metodo = MetodoId.NEWTON, derivada = "2+*")).campo)
        assertNull(planear(regiones.copy(metodo = MetodoId.NEWTON, derivada = "3*x^2-1")).second)
    }

    @Test
    fun `el parametro usa el valor del parametro y no el de una variable de la sesion con el mismo nombre`() = runBlocking<Unit> {
        val sesion = SesionCalculo()
        sesion.definir("a=100")
        val vm = LaboratorioViewModel(sesion)
        vm.cambiar(sensibilidad)
        val s = assertIs<SalidaLab.Terminada>(vm.calcularYEsperar())
        val sens = assertIs<SensibilidadRaiz>(assertIs<Resultado.Exito<*>>(s.resultado).valor)
        for (j in sens.lambdas.indices) assertEquals(Math.sqrt(sens.lambdas[j]), sens.raices[j], 1e-9, "λ=${sens.lambdas[j]}: usa el parámetro, no a = 100")
    }

    // ---------- ejecución ----------

    @Test
    fun `comparar da la tabla y la grafica de convergencia`() = runBlocking<Unit> {
        val vm = LaboratorioViewModel(SesionCalculo())
        vm.cambiar(comparar)
        val s = assertIs<SalidaLab.Terminada>(vm.calcularYEsperar())
        val c = assertIs<ComparacionRaices>(assertIs<Resultado.Exito<*>>(s.resultado).valor)
        assertEquals(9, c.comparacion.filas.size)
        assertEquals(2.0945514815423265, c.raizReferencia, 1e-14)
        assertEquals(listOf("lab_grafica_convergencia"), s.graficos.map { it.etiqueta })
    }

    @Test
    fun `regiones de atraccion de Newton para x^3 - x`() = runBlocking<Unit> {
        val vm = LaboratorioViewModel(SesionCalculo())
        vm.cambiar(regiones)
        val s = assertIs<SalidaLab.Terminada>(vm.calcularYEsperar())
        val r = assertIs<RegionesAtraccion>(assertIs<Resultado.Exito<*>>(s.resultado).valor)
        assertEquals(3, r.raices.size)
        assertEquals(listOf("lab_grafica_regiones"), s.graficos.map { it.etiqueta })
    }

    @Test
    fun `los metodos de regiones parten de un punto y todos funcionan`() = runBlocking<Unit> {
        for (m in METODOS_REGIONES) {
            val vm = LaboratorioViewModel(SesionCalculo())
            vm.cambiar(regiones.copy(metodo = m, derivada = if (m == MetodoId.NEWTON) "3*x^2-1" else "", puntos = "41"))
            val s = assertIs<SalidaLab.Terminada>(vm.calcularYEsperar(), m.name)
            val r = assertIs<RegionesAtraccion>(assertIs<Resultado.Exito<*>>(s.resultado, m.name).valor)
            assertTrue(r.raices.isNotEmpty(), m.name)
        }
    }

    @Test
    fun `sensibilidad da la tabla y las dos graficas`() = runBlocking<Unit> {
        val vm = LaboratorioViewModel(SesionCalculo())
        vm.cambiar(sensibilidad)
        val s = assertIs<SalidaLab.Terminada>(vm.calcularYEsperar())
        assertIs<SensibilidadRaiz>(assertIs<Resultado.Exito<*>>(s.resultado).valor)
        assertEquals(listOf("lab_grafica_raiz", "lab_grafica_condicion"), s.graficos.map { it.etiqueta })
        assertEquals(7, s.resultado.traza!!.filas.size)
    }

    @Test
    fun `un fallo del calculo se conserva y no hay graficas`() = runBlocking<Unit> {
        val vm = LaboratorioViewModel(SesionCalculo())
        vm.cambiar(comparar.copy(funcion = "x^2+1"))
        val s = assertIs<SalidaLab.Terminada>(vm.calcularYEsperar())
        assertIs<ErrorNumerico.ProblemaIncompatible>(assertIs<Resultado.Fallo>(s.resultado).error)
        assertTrue(s.graficos.isEmpty())
    }

    @Test
    fun `un error de entrada no calcula`() = runBlocking<Unit> {
        val vm = LaboratorioViewModel(SesionCalculo())
        vm.cambiar(comparar.copy(funcion = ""))
        val s = assertIs<SalidaLab.ErrorEntrada>(vm.calcularYEsperar())
        assertEquals(CampoLab.FUNCION, s.campo)
        assertTrue(!vm.estado.value.enCurso)
    }

    @Test
    fun `el ejemplo de cada modo se calcula con exito`() = runBlocking<Unit> {
        for (modo in ModoLab.entries) {
            val vm = LaboratorioViewModel(SesionCalculo())
            vm.cambiar(EntradaLab(modo = modo))
            vm.ejemplo()
            val s = assertIs<SalidaLab.Terminada>(vm.calcularYEsperar(), modo.name)
            assertIs<Resultado.Exito<*>>(s.resultado, modo.name)
        }
    }

    @Test
    fun `guardar el resultado en una variable`() = runBlocking<Unit> {
        val sesion = SesionCalculo()
        val vm = LaboratorioViewModel(sesion)
        vm.cambiar(comparar)
        val s = assertIs<SalidaLab.Terminada>(vm.calcularYEsperar())
        val v = assertIs<Resultado.Exito<*>>(s.resultado).valor as ComparacionRaices
        var error: ErrorNumerico? = ErrorNumerico.Cancelado
        vm.guardarComoVariable("raiz", Valor.Escalar(v.raizReferencia)) { error = it }
        assertNull(error)
        assertNotNull(sesion.interprete.valorDe("raiz"))
        assertEquals("lab", vm.nombreSugerido().substringBefore('_'))
    }
}
