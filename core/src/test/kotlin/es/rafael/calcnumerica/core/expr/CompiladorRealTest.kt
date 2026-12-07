package es.rafael.calcnumerica.core.expr

import java.lang.Math
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.testutil.assertEnUlps
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class CompiladorRealTest {
    private fun compilar(texto: String, vararg variables: String, contexto: Contexto = Contexto(), modo: ModoAngulo = contexto.modoAngulo): FuncionReal =
        when (val r = CompiladorReal.compilar(texto, variables.toList(), contexto, modo)) {
            is Analizado.Ok -> r.valor
            is Analizado.Error -> throw AssertionError("«$texto» no compila: ${r.error.mensaje}")
        }

    private fun error(texto: String, vararg variables: String, contexto: Contexto = Contexto()): ErrorNumerico =
        assertIs<Analizado.Error>(CompiladorReal.compilar(texto, variables.toList(), contexto), "«$texto» debería no compilar").error

    @Test
    fun `evalua expresiones de una y varias variables en el orden pedido`() {
        assertEquals(10.0, compilar("x^2+1", "x").evaluar(3.0))
        assertEquals(7.0, compilar("x+2*y", "x", "y").evaluar(doubleArrayOf(1.0, 3.0)))
        assertEquals(5.0, compilar("x+2*y", "y", "x").evaluar(doubleArrayOf(1.0, 3.0)), "el orden de las variables es el pedido")
        assertEquals(2, compilar("x*y", "x", "y").aridad)
        assertEquals(0.0, compilar("0", "x").evaluar(5.0))
        assertEquals(1.0, compilar("2x/2", "x").evaluar(1.0))
        assertEquals(6.0, compilar("x(3)", "x").evaluar(2.0), "x(3) con x variable es el producto")
    }

    @Test
    fun `contrato de dominio - NaN y nunca infinito ni excepcion`() {
        val casos = listOf(
            "1/x" to 0.0, "sqrt(x)" to -1.0, "ln(x)" to 0.0, "ln(x)" to -2.0, "log(x)" to -1.0, "log2(x)" to 0.0,
            "exp(x)" to 1000.0, "e^x" to 1000.0, "asin(x)" to 2.0, "acos(x)" to -1.5, "acosh(x)" to 0.5, "atanh(x)" to 1.0,
            "x^0.5" to -4.0, "(-8)^(1/3)" to 0.0, "0^x" to -1.0, "x^1000" to 10.0, "sinh(x)" to 1000.0, "mod(5,x)" to 0.0,
            "rem(5,x)" to 0.0, "fact(x)" to -1.0, "fact(x)" to 171.0, "nCr(x,2)" to 1.0, "log(8,x)" to 1.0, "log(8,x)" to -2.0,
            "root(x,2)" to -4.0, "root(4,x)" to 0.0, "1/(1/x)" to 0.0, "x!" to 2.5, "x*1e308*10" to 1.0,
        )
        for ((texto, x) in casos) {
            val r = compilar(texto, "x").evaluar(x)
            assertTrue(r.isNaN(), "«$texto» en x=$x debería ser NaN y es $r")
        }
        assertTrue(compilar("x", "x").evaluar(Double.POSITIVE_INFINITY).isNaN(), "un infinito de entrada sale como NaN")
    }

    @Test
    fun `un NaN nunca se recupera (IEEE dice pow(1,NaN)=1 y pow(NaN,0)=1)`() {
        for (t in listOf("1^ln(x)", "ln(x)^0", "sign(ln(x))", "max(1, ln(x))", "min(ln(x), 1)", "arg(ln(x))", "pow(ln(x), 0)", "hypot(ln(x), 1)", "atan2(ln(x), 1)")) {
            assertTrue(compilar(t, "x").evaluar(-1.0).isNaN(), t)
        }
    }

    @Test
    fun `es IEEE puro, sin etiquetas exactas, y respeta el modo de angulo`() {
        assertEnUlps(1.2246467991473532e-16, compilar("sin(pi)").evaluar(DoubleArray(0)), 0, "sin(π) en IEEE")
        assertEnUlps(6.123233995736766e-17, compilar("cos(pi/2)").evaluar(DoubleArray(0)), 0)
        assertEnUlps(0.5, compilar("sin(x)", "x", modo = ModoAngulo.GRADOS).evaluar(30.0), 2)
        assertEnUlps(30.0, compilar("asin(x)", "x", modo = ModoAngulo.GRADOS).evaluar(0.5), 2)
        assertEnUlps(180.0, compilar("arg(x)", "x", modo = ModoAngulo.GRADOS).evaluar(-2.0), 0)
        assertEnUlps(Math.PI, compilar("arg(x)", "x").evaluar(-2.0), 0)
        val contexto = Contexto().also { it.modoAngulo = ModoAngulo.GRADOS }
        assertEnUlps(0.5, compilar("sin(x)", "x", contexto = contexto).evaluar(30.0), 2, "toma el modo del contexto")
    }

    @Test
    fun `e elevado a x es exp(x) y e es la constante`() {
        assertEquals(Math.exp(1.0), compilar("e^x", "x").evaluar(1.0))
        assertEquals(Math.exp(2.5) * 3.0, compilar("e^x*3", "x").evaluar(2.5))
        assertEquals(Math.E, compilar("e").evaluar(DoubleArray(0)))
        assertEquals(Math.E * 2.0, compilar("2e").evaluar(DoubleArray(0)))
    }

    @Test
    fun `variables, funciones de usuario, Ans y resultados de sesion se resuelven en el contexto`() {
        val i = Interprete()
        i.valor("a=3; b=a+1; f(t)=t^2+a; g(u,v)=f(u)*v")
        val c = i.contexto
        assertEquals(11.0, compilar("f(x)+b", "x", contexto = c).evaluar(2.0))
        assertEquals(35.0, compilar("g(x,y)", "x", "y", contexto = c).evaluar(doubleArrayOf(2.0, 5.0)))
        i.valor("a=10") // la variable se sustituye por su valor ACTUAL al compilar
        assertEquals(14.0, compilar("a+x", "x", contexto = c).evaluar(4.0))
        i.valor("20")
        assertEquals(21.0, compilar("Ans+x", "x", contexto = c).evaluar(1.0))
        assertEquals(10.0 + 2.0, compilar("e3+x", "x", contexto = c).evaluar(2.0), "e3 es el resultado de «a=10»")
    }

    @Test
    fun `compilarFuncion usa los parametros de la funcion de usuario`() {
        val i = Interprete()
        i.valor("k=2; f(x,y)=k*x+y^2")
        val f = (CompiladorReal.compilarFuncion("f", i.contexto) as Analizado.Ok).valor
        assertEquals(listOf("x", "y"), f.variables)
        assertEquals(10.0, f.evaluar(doubleArrayOf(3.0, 2.0)))
        assertIs<Analizado.Error>(CompiladorReal.compilarFuncion("noexiste", i.contexto))
    }

    @Test
    fun `llamadas encadenadas a funciones de usuario`() {
        val i = Interprete()
        i.valor("f1(x)=x+1; f2(x)=f1(f1(x))*2; f3(x)=f2(x)+f1(x)")
        assertEquals(2.0 * 7.0 + 6.0, compilar("f3(x)", "x", contexto = i.contexto).evaluar(5.0))
    }

    @Test
    fun `lo que no es una funcion real no compila y dice por que`() {
        assertTrue("real" in error("i+x", "x").mensaje, error("i+x", "x").mensaje)
        assertTrue("vectores" in error("[1,2][1]+x", "x").mensaje)
        assertTrue("vectores" in error("[1,2]", "x").mensaje)
        assertIs<ErrorNumerico.NombreNoDefinido>(error("zz+x", "x"))
        assertIs<ErrorNumerico.ExpresionInvalida>(error("a=3", "x"))
        assertIs<ErrorNumerico.ExpresionInvalida>(error("1+", "x"))
        assertIs<ErrorNumerico.EvaluacionFallida>(error("sin(1,2)", "x"))
        assertIs<ErrorNumerico.EvaluacionFallida>(error("sin", "x"))
        assertIs<ErrorNumerico.EvaluacionFallida>(error("det(x)", "x"))
        val i = Interprete()
        i.valor("z=1+i; v=[1,2]; f(t)=t+1")
        assertIs<ErrorNumerico.EvaluacionFallida>(error("z+x", "x", contexto = i.contexto))
        assertIs<ErrorNumerico.EvaluacionFallida>(error("v+x", "x", contexto = i.contexto))
        assertIs<ErrorNumerico.EvaluacionFallida>(error("f(1,2)", "x", contexto = i.contexto))
        assertIs<ErrorNumerico.EvaluacionFallida>(error("f+x", "x", contexto = i.contexto))
    }

    @Test
    fun `las 46 funciones de SPEC 3 compilan o dicen que necesitan matrices`() {
        val matrices = Analiticidad.DE_MATRICES
        for (nombre in Funciones.nombres()) {
            val f = Funciones.buscar(nombre)!!
            val argumentos = (1..maxOf(f.minArgs, 1)).joinToString(",") { "0.5" }
            val r = CompiladorReal.compilar("$nombre($argumentos)", emptyList())
            if (nombre in matrices || nombre == "sum" || nombre == "prod" || nombre in FuncionesMetodos.NOMBRES) { // sum, prod y los métodos piden un nombre de variable: se prueban en SumasEnLenguajeTest y MetodosEnExpresionTest
                assertIs<Analizado.Error>(r, nombre)
            } else {
                val fr = (assertIs<Analizado.Ok<FuncionReal>>(r, nombre)).valor
                assertNotNull(fr.evaluar(DoubleArray(0)).takeIf { true }, nombre)
            }
        }
    }

    @Test
    fun `4000 sumandos y 4000 productos compilan y se evaluan en un hilo de pila pequena`() {
        val suma = (1..4000).joinToString("+") { "x" }
        val producto = (1..4000).joinToString("*") { "1" } + "*x"
        var fallo: Throwable? = null
        val hilo = Thread(null, {
            try {
                assertEquals(4000.0, compilar(suma, "x").evaluar(1.0))
                assertEquals(3.0, compilar(producto, "x").evaluar(3.0))
            } catch (e: Throwable) {
                fallo = e
            }
        }, "pila-pequena", 256 * 1024)
        hilo.start()
        hilo.join()
        fallo?.let { throw it }
    }

    @Test
    fun `una funcion compilada se puede llamar desde varios hilos a la vez`() {
        val f = compilar("sin(x)^2+cos(x)^2+exp(y)", "x", "y")
        val fallos = java.util.concurrent.atomic.AtomicInteger()
        val hilos = (1..4).map { h ->
            Thread {
                repeat(20_000) { k ->
                    val x = h * 0.1 + k * 1e-4
                    if (Math.abs(f.evaluar(doubleArrayOf(x, 0.0)) - 2.0) > 1e-12) fallos.incrementAndGet()
                }
            }.also { it.start() }
        }
        hilos.forEach { it.join() }
        assertEquals(0, fallos.get())
    }

    @Test
    fun `una variable viva se evalua una sola vez al compilar`() {
        val i = Interprete()
        i.valor("a=2; b=a*a")
        val f = compilar("b+x", "x", contexto = i.contexto)
        i.valor("a=100")
        assertEquals(5.0, f.evaluar(1.0), "la función ya compilada no cambia")
        assertEquals(10001.0, compilar("b+x", "x", contexto = i.contexto).evaluar(1.0))
        assertTrue(i.valor("b") is Valor.Escalar)
    }
}
