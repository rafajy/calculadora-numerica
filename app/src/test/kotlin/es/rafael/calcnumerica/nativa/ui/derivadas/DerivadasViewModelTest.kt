package es.rafael.calcnumerica.nativa.ui.derivadas

import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.deriv.Esquema
import es.rafael.calcnumerica.core.deriv.InformeEsquina
import es.rafael.calcnumerica.core.deriv.TipoPunto
import es.rafael.calcnumerica.core.expr.Contexto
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
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class DerivadasViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private val diferencias = EntradaDeriv(metodo = MetodoId.DERIV_DIFERENCIAS, funcion = "sin(x)", punto = "1")

    private fun planear(e: EntradaDeriv, c: Contexto = Contexto(), valorDe: (String) -> Valor? = { null }) = InterpreteDeriv.planear(e, c, valorDe)
    private fun fallo(e: EntradaDeriv, c: Contexto = Contexto(), valorDe: (String) -> Valor? = { null }) = planear(e, c, valorDe).second!!

    private suspend fun DerivadasViewModel.calcularYEsperar(): SalidaDeriv {
        calcular()
        return withTimeout(30_000) { estado.first { !it.enCurso && it.salida != SalidaDeriv.Nada }.salida }
    }

    private fun valor(s: SalidaDeriv): Double {
        val t = assertIs<SalidaDeriv.Terminada>(s)
        return (assertIs<Resultado.Exito<*>>(t.resultado, t.resultado.toString()).valor as Valor.Escalar).valor
    }

    // ---------- interpretación ----------

    @Test
    fun `cada metodo se interpreta con su formulario`() {
        for (m in listOf(MetodoId.DERIV_DIFERENCIAS, MetodoId.DERIV_RICHARDSON, MetodoId.DERIV_PASO_COMPLEJO, MetodoId.DERIV_BARRIDO_H, MetodoId.DERIV_ESQUINAS)) {
            val (plan, f) = planear(diferencias.copy(metodo = m))
            assertNull(f, m.name)
            assertNotNull(plan)
        }
        assertNull(planear(EntradaDeriv(metodo = MetodoId.DERIV_JACOBIANO, funcion = "x^2*y; x+y", variables = "x, y", punto = "1, 2")).second)
        assertNull(planear(EntradaDeriv(metodo = MetodoId.DERIV_HESSIANA, funcion = "x^2*y", variables = "x,y", punto = "1,2")).second)
    }

    @Test
    fun `los campos mal escritos se senalan por su nombre`() {
        assertEquals(CampoDeriv.FUNCION, fallo(diferencias.copy(funcion = "")).campo)
        assertEquals(CampoDeriv.FUNCION, fallo(diferencias.copy(funcion = "x^")).campo)
        assertEquals(CampoDeriv.FUNCION, fallo(diferencias.copy(funcion = "zeta*x")).campo)
        assertEquals(CampoDeriv.VARIABLES, fallo(diferencias.copy(variables = "")).campo)
        assertEquals(CampoDeriv.VARIABLES, fallo(diferencias.copy(variables = "x, x")).campo)
        assertEquals(CampoDeriv.VARIABLES, fallo(diferencias.copy(variables = "pi")).campo, "pi está reservado")
        assertEquals(CampoDeriv.PUNTO, fallo(diferencias.copy(punto = "")).campo)
        assertEquals(CampoDeriv.PUNTO, fallo(diferencias.copy(punto = "1, 2")).campo, "dos valores para una variable")
        assertEquals(CampoDeriv.PUNTO, fallo(diferencias.copy(punto = "basura!")).campo)
        assertEquals(CampoDeriv.RESPECTO, fallo(diferencias.copy(respecto = "z")).campo)
        assertEquals(CampoDeriv.ORDEN, fallo(diferencias.copy(orden = "5")).campo)
        assertEquals(CampoDeriv.ORDEN, fallo(diferencias.copy(orden = "uno")).campo)
        assertEquals(CampoDeriv.PRECISION, fallo(diferencias.copy(precision = "3")).campo, "centrada de precisión impar")
        assertEquals(CampoDeriv.PRECISION, fallo(diferencias.copy(precision = "9")).campo)
        assertEquals(CampoDeriv.H, fallo(diferencias.copy(h = "-1")).campo)
        assertEquals(CampoDeriv.H, fallo(diferencias.copy(h = "x")).campo)
        assertEquals(CampoDeriv.NIVELES, fallo(diferencias.copy(metodo = MetodoId.DERIV_RICHARDSON, niveles = "1")).campo)
    }

    @Test
    fun `solo se leen los campos que el metodo usa`() {
        // el paso complejo no usa orden, esquema, precisión, h ni niveles
        val (plan, f) = planear(diferencias.copy(metodo = MetodoId.DERIV_PASO_COMPLEJO, orden = "basura", precision = "x", h = "??", niveles = "0"))
        assertNull(f)
        assertNotNull(plan)
        // una precisión impar vale con un esquema progresivo
        assertNull(planear(diferencias.copy(precision = "3", esquema = Esquema.PROGRESIVA)).second)
    }

    @Test
    fun `el punto y las variables admiten expresiones y se elige la variable de derivacion`() {
        val (plan, _) = planear(EntradaDeriv(metodo = MetodoId.DERIV_DIFERENCIAS, funcion = "x^2*y", variables = "x, y", punto = "pi/2, 1e1", respecto = "y"))
        assertEquals(Math.PI / 2, plan!!.punto[0], 0.0)
        assertEquals(10.0, plan.punto[1], 0.0)
        assertEquals(1, plan.indice)
    }

    @Test
    fun `los datos vienen de una variable de la sesion`() {
        val matriz = Valor.Matriz(3, 2, doubleArrayOf(0.0, 0.0, 1.0, 1.0, 2.0, 4.0))
        val e = EntradaDeriv(metodo = MetodoId.DERIV_DATOS, tabla = "t", grado = "2", ventana = "3")
        assertEquals(CampoDeriv.TABLA, fallo(e.copy(tabla = "")).campo)
        assertEquals(CampoDeriv.TABLA, fallo(e) { null }.campo)
        assertEquals(CampoDeriv.TABLA, fallo(e) { Valor.Escalar(3.0) }.campo)
        assertEquals(CampoDeriv.TABLA, fallo(e) { Valor.Matriz(2, 1, doubleArrayOf(1.0, 2.0)) }.campo)
        assertNull(planear(e) { matriz }.second)
        assertNull(planear(e) { Valor.Tabla(listOf("x", "y"), listOf(doubleArrayOf(0.0, 0.0), doubleArrayOf(1.0, 1.0), doubleArrayOf(2.0, 4.0))) }.second)
        assertNull(planear(e) { Valor.FuncionTabulada(doubleArrayOf(0.0, 1.0, 2.0), doubleArrayOf(0.0, 1.0, 4.0)) }.second)
        assertEquals(CampoDeriv.GRADO, fallo(e.copy(grado = "0")) { matriz }.campo)
        assertEquals(CampoDeriv.ORDEN, fallo(e.copy(orden = "9")) { matriz }.campo)
    }

    // ---------- ejecución ----------

    @Test
    fun `cada metodo calcula con exito su ejemplo`() = runBlocking<Unit> {
        for (m in METODOS_DERIVACION) {
            val vm = DerivadasViewModel(SesionCalculo())
            vm.cambiar(EntradaDeriv(metodo = m))
            vm.ejemplo()
            withTimeout(10_000) { vm.estado.first { m != MetodoId.DERIV_DATOS || it.entrada.tabla == DATOS_EJEMPLO } }
            val s = assertIs<SalidaDeriv.Terminada>(vm.calcularYEsperar(), m.name)
            assertIs<Resultado.Exito<*>>(s.resultado, "$m: ${s.resultado}")
        }
    }

    @Test
    fun `las derivadas de los ejemplos tienen su valor y sus graficas`() = runBlocking<Unit> {
        val vm = DerivadasViewModel(SesionCalculo())
        vm.cambiar(diferencias)
        val s = assertIs<SalidaDeriv.Terminada>(vm.calcularYEsperar())
        assertEquals(cos(1.0), valor(s), 1e-8)
        assertEquals(listOf("dv_grafica_tangente"), s.graficos.map { it.etiqueta })

        vm.cambiar(diferencias.copy(metodo = MetodoId.DERIV_PASO_COMPLEJO))
        assertEquals(cos(1.0), valor(vm.calcularYEsperar()), 1e-15)

        vm.cambiar(diferencias.copy(metodo = MetodoId.DERIV_RICHARDSON))
        assertEquals(cos(1.0), valor(vm.calcularYEsperar()), 1e-9)

        vm.cambiar(diferencias.copy(metodo = MetodoId.DERIV_BARRIDO_H))
        val b = assertIs<SalidaDeriv.Terminada>(vm.calcularYEsperar())
        assertEquals(listOf("dv_grafica_barrido"), b.graficos.map { it.etiqueta })
        assertEquals(40, b.resultado.traza!!.filas.size)

        vm.cambiar(diferencias.copy(metodo = MetodoId.DERIV_ESQUINAS, funcion = "abs(x)", punto = "0"))
        val c = assertIs<SalidaDeriv.Terminada>(vm.calcularYEsperar())
        assertEquals(TipoPunto.ESQUINA, assertIs<InformeEsquina>(assertIs<Resultado.Exito<*>>(c.resultado).valor).tipo)
        assertEquals(listOf("dv_grafica_esquina"), c.graficos.map { it.etiqueta })
    }

    @Test
    fun `la derivada parcial respecto a la variable elegida y el orden 2`() = runBlocking<Unit> {
        val vm = DerivadasViewModel(SesionCalculo())
        vm.cambiar(EntradaDeriv(metodo = MetodoId.DERIV_DIFERENCIAS, funcion = "x^2*y+sin(y)", variables = "x, y", punto = "2, 1", respecto = "y"))
        assertEquals(4.0 + cos(1.0), valor(vm.calcularYEsperar()), 1e-6)
        vm.cambiar(vm.estado.value.entrada.copy(orden = "2", precision = "4"))
        assertEquals(-sin(1.0), valor(vm.calcularYEsperar()), 1e-5)
        // la derivada segunda no dibuja tangente
        assertTrue((vm.estado.value.salida as SalidaDeriv.Terminada).graficos.isEmpty())
    }

    @Test
    fun `el paso complejo rechaza una expresion no analitica y lo explica`() = runBlocking<Unit> {
        val vm = DerivadasViewModel(SesionCalculo())
        vm.cambiar(diferencias.copy(metodo = MetodoId.DERIV_PASO_COMPLEJO, funcion = "abs(x)", punto = "0.5"))
        val s = assertIs<SalidaDeriv.Terminada>(vm.calcularYEsperar())
        val e = assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(s.resultado).error)
        assertTrue("abs" in e.motivo, e.motivo)
    }

    @Test
    fun `jacobiano y hessiana devuelven matrices y la derivada de datos una tabla`() = runBlocking<Unit> {
        val sesion = SesionCalculo()
        val vm = DerivadasViewModel(sesion)
        vm.cambiar(EntradaDeriv(metodo = MetodoId.DERIV_JACOBIANO, funcion = "x^2*y; 5*x+sin(y)", variables = "x, y", punto = "1, 2"))
        val j = assertIs<Valor.Matriz>(assertIs<Resultado.Exito<*>>(assertIs<SalidaDeriv.Terminada>(vm.calcularYEsperar()).resultado).valor)
        assertEquals(2, j.filas)
        assertEquals(4.0, j[0, 0], 1e-7)
        assertEquals(cos(2.0), j[1, 1], 1e-7)
        vm.cambiar(EntradaDeriv(metodo = MetodoId.DERIV_HESSIANA, funcion = "x^2+3*x*y+2*y^2", variables = "x, y", punto = "1, 1"))
        val h = assertIs<Valor.Matriz>(assertIs<Resultado.Exito<*>>(assertIs<SalidaDeriv.Terminada>(vm.calcularYEsperar()).resultado).valor)
        assertEquals(3.0, h[0, 1], 1e-5)
        assertEquals(listOf("x", "y"), assertIs<SalidaDeriv.Terminada>(vm.estado.value.salida).variables)

        sesion.definir("datos = [[0, 0], [1, 1], [2, 4], [3, 9], [4, 16], [5, 25]]")
        vm.cambiar(EntradaDeriv(metodo = MetodoId.DERIV_DATOS, tabla = "datos", orden = "1", grado = "2", ventana = "5"))
        val d = assertIs<SalidaDeriv.Terminada>(vm.calcularYEsperar())
        val t = assertIs<Valor.Tabla>(assertIs<Resultado.Exito<*>>(d.resultado).valor)
        for (i in 0..5) assertEquals(2.0 * i, t[i, 1], 1e-9)
        assertEquals(listOf("dv_grafica_datos", "dv_grafica_derivada"), d.graficos.map { it.etiqueta })
    }

    @Test
    fun `un error de entrada no calcula`() = runBlocking<Unit> {
        val vm = DerivadasViewModel(SesionCalculo())
        vm.cambiar(diferencias.copy(funcion = ""))
        val s = assertIs<SalidaDeriv.ErrorEntrada>(vm.calcularYEsperar())
        assertEquals(CampoDeriv.FUNCION, s.campo)
        assertTrue(!vm.estado.value.enCurso)
    }

    @Test
    fun `guardar el resultado en una variable y usarlo`() = runBlocking<Unit> {
        val sesion = SesionCalculo()
        val vm = DerivadasViewModel(sesion)
        vm.cambiar(diferencias)
        val s = assertIs<SalidaDeriv.Terminada>(vm.calcularYEsperar())
        val v = assertIs<Resultado.Exito<*>>(s.resultado).valor as Valor.Escalar
        var error: ErrorNumerico? = ErrorNumerico.Cancelado
        vm.guardarComoVariable("d1", v) { error = it }
        assertNull(error)
        assertEquals(v.valor, (sesion.interprete.valorDe("d1") as Valor.Escalar).valor, 0.0)
        assertEquals("deriv", vm.nombreSugerido().substringBefore('_'))
    }

    @Test
    fun `el menu ofrece los nueve metodos de derivacion`() {
        // fase 22C: el noveno, la derivada simbólica
        assertEquals(9, METODOS_DERIVACION.size)
        assertTrue(METODOS_DERIVACION.all { it.area == es.rafael.calcnumerica.core.common.Area.DERIV })
    }

    @Test
    fun `fase 22C - la derivada simbolica se evalua, se comprueba con el paso complejo, se dibuja y se guarda como funcion`() = kotlinx.coroutines.runBlocking {
        val sesion = es.rafael.calcnumerica.nativa.sesion.SesionCalculo()
        val vm = DerivadasViewModel(sesion)
        vm.cambiar(EntradaDeriv(metodo = es.rafael.calcnumerica.core.common.MetodoId.DERIV_SIMBOLICA))
        vm.ejemplo()
        vm.calcular()
        val s = kotlinx.coroutines.withTimeout(30_000) { vm.estado.first { !it.enCurso && it.salida is SalidaDeriv.Terminada }.salida } as SalidaDeriv.Terminada
        val r = s.resultado as es.rafael.calcnumerica.core.common.Resultado.Exito
        val d = r.valor as es.rafael.calcnumerica.core.symbolic.DerivadaSimbolica
        assertEquals("2*x*cos(x^2)", d.texto)
        assertEquals(2 * Math.cos(1.0), d.valor!!, 1e-15)
        assertTrue(r.comprobacion!!.superada)
        assertEquals(listOf("dv_grafica_simbolica"), s.graficos.map { it.etiqueta })
        var error: es.rafael.calcnumerica.core.common.ErrorNumerico? = es.rafael.calcnumerica.core.common.ErrorNumerico.Cancelado
        vm.guardarComoFuncion("df") { error = it }
        kotlinx.coroutines.withTimeout(10_000) { while (error == es.rafael.calcnumerica.core.common.ErrorNumerico.Cancelado) kotlinx.coroutines.delay(10) }
        assertEquals(null, error)
        val v = sesion.interprete.ejecutar("df(1)") as es.rafael.calcnumerica.core.common.Resultado.Exito
        assertEquals(2 * Math.cos(1.0), (v.valor as es.rafael.calcnumerica.core.common.Valor.Escalar).valor, 1e-15)
        // una parcial de orden 2 respecto a y (comprobada con diferencias)
        vm.cambiar(EntradaDeriv(metodo = es.rafael.calcnumerica.core.common.MetodoId.DERIV_SIMBOLICA, funcion = "x^2*y^3", variables = "x, y", punto = "2, 1", respecto = "y", orden = "2"))
        vm.calcular()
        val s2 = kotlinx.coroutines.withTimeout(30_000) { vm.estado.first { !it.enCurso && (it.salida as? SalidaDeriv.Terminada)?.entrada?.respecto == "y" }.salida } as SalidaDeriv.Terminada
        val d2 = (s2.resultado as es.rafael.calcnumerica.core.common.Resultado.Exito).valor as es.rafael.calcnumerica.core.symbolic.DerivadaSimbolica
        assertEquals("6*x^2*y", d2.texto)
        assertEquals(24.0, d2.valor!!, 1e-14)
        // lo que no se deriva, con su mensaje
        vm.cambiar(EntradaDeriv(metodo = es.rafael.calcnumerica.core.common.MetodoId.DERIV_SIMBOLICA, funcion = "zeta(x)", variables = "x", punto = "2", orden = "1"))
        vm.calcular()
        val s3 = kotlinx.coroutines.withTimeout(30_000) { vm.estado.first { !it.enCurso && (it.salida as? SalidaDeriv.Terminada)?.entrada?.funcion == "zeta(x)" }.salida } as SalidaDeriv.Terminada
        assertTrue((s3.resultado as es.rafael.calcnumerica.core.common.Resultado.Fallo).error.mensaje.contains("derivada simbólica"))
    }
}
