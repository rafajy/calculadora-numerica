package es.rafael.calcnumerica.core.expr

import java.lang.System
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.common.ejecutarProtegido
import es.rafael.calcnumerica.core.quad.GaussKronrodGlobal
import es.rafael.calcnumerica.core.quad.ParametrosIntegral
import es.rafael.calcnumerica.core.roots.Biseccion
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.roots.ParametrosRaiz
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Fase 27J (PH10): programas sencillos. Referencias: una bisección escrita por el usuario da lo mismo que la de la 3A; un bucle infinito se corta
 * con el límite (error tipado); la cancelación responde en menos de 500 ms; el programa se usa en la calculadora y en un método compilado.
 */
class ProgramasTest {
    private val ctx get() = ContextoLimitado(Limites.Predeterminados)

    private fun programa(fuente: String): Programa = when (val a = Programas.analizar(fuente)) {
        is Analizado.Ok -> a.valor
        is Analizado.Error -> error(a.error.mensaje)
    }

    private fun ejecutar(p: Programa, vararg args: Double, contexto: Contexto = Contexto(), maxPasos: Long = Programas.MAX_PASOS, traza: Boolean = false) =
        Programas.ejecutar(p, args.map { Valor.Escalar(it) }, contexto, ctx, maxPasos, traza)

    private fun numero(r: Resultado<EjecucionPrograma>) = ((assertIs<Resultado.Exito<EjecucionPrograma>>(r, r.toString())).valor.valor as Valor.Escalar).valor

    private val biseccion = """
        programa bis(a, b, tol)
          # bisección para f(x) = x^3 - 2x - 5
          fa = a^3 - 2*a - 5
          mientras b - a > tol
            m = (a + b)/2
            fm = m^3 - 2*m - 5
            si fm*fa <= 0 entonces
              b = m
            sino
              a = m
              fa = fm
            fin
          fin
          devolver (a + b)/2
        fin
    """.trimIndent()

    @Test
    fun `una biseccion escrita por el usuario da lo mismo que la de la 3A`() {
        val p = programa(biseccion)
        assertEquals("bis(a, b, tol)", p.firma)
        val r = Programas.ejecutar(p, listOf(2.0, 3.0, 1e-12).map { Valor.Escalar(it) }, Contexto(), ctx)
        assertEquals(MetodoId.PROGRAMA, (r as Resultado.Exito).metodo)
        val x = numero(r)
        val ref = (Biseccion.resolver(FuncionEscalar { it * it * it - 2 * it - 5 }, 2.0, 3.0, ParametrosRaiz(tolAbs = 1e-12, tolRel = 0.0), ctx) as Resultado.Exito).valor.x
        assertEquals(2.0945514815423265, x, 1e-11)
        assertEquals(ref, x, 2e-12)
    }

    @Test
    fun `si sino si para con paso recursion y traza`() {
        val signo = programa("programa signo(x)\n si x > 0\n  devolver 1\n sino si x < 0\n  devolver -1\n sino\n  devolver 0\n fin\nfin")
        assertEquals(listOf(1.0, -1.0, 0.0), listOf(5.0, -2.0, 0.0).map { numero(ejecutar(signo, it)) })
        val suma = programa("program suma(n)\n s = 0\n for k = n to 1 step -1\n  s = s + k\n end\n return s\nend")
        assertEquals(55.0, numero(ejecutar(suma, 10.0)))
        // recursión a través del contexto
        val cx = Contexto()
        val fact = programa("programa factorial(n)\n si n <= 1\n  devolver 1\n fin\n devolver n*factorial(n - 1)\nfin")
        assertEquals(null, cx.definirPrograma(fact))
        assertEquals(120.0, numero(ejecutar(fact, 5.0, contexto = cx)))
        // paso a paso: la traza tiene cada instrucción con las variables
        val t = (ejecutar(suma, 3.0, traza = true) as Resultado.Exito).valor
        assertTrue(t.traza.size >= 8)
        assertEquals(6.0, (t.traza.last().variables["s"] as Valor.Escalar).valor)
        assertEquals("return s", t.traza.last().texto)
        // recursión sin final: error de profundidad, no desbordamiento de pila
        val infinita = programa("programa g(n)\n devolver g(n + 1)\nfin")
        cx.definirPrograma(infinita)
        assertIs<Resultado.Fallo>(ejecutar(infinita, 1.0, contexto = cx))
    }

    @Test
    fun `un bucle infinito se corta con el limite y la cancelacion responde pronto`() {
        val bucle = programa("programa eterno(x)\n mientras 1\n  x = x + 1\n fin\n devolver x\nfin")
        val r = assertIs<Resultado.Fallo>(ejecutar(bucle, 0.0, maxPasos = 10_000))
        assertIs<ErrorNumerico.LimiteEvaluaciones>(r.error)
        // cancelación desde otro hilo: responde en menos de 500 ms
        val cancelado = java.util.concurrent.atomic.AtomicBoolean(false)
        val c = ContextoLimitado(Limites.Predeterminados.copy(maxTiempoMs = 600_000, maxEvaluaciones = Long.MAX_VALUE), cancelado = { cancelado.get() })
        val hilo = Thread { Thread.sleep(200); cancelado.set(true) }
        hilo.start()
        val t0 = System.nanoTime()
        val r2 = ejecutarProtegido(Trabajo { cc -> Programas.ejecutar(bucle, listOf(Valor.Escalar(0.0)), Contexto(), cc, maxPasos = Long.MAX_VALUE) }, c)
        val tCancelado = (System.nanoTime() - t0) / 1_000_000
        hilo.join()
        assertIs<Resultado.Fallo>(r2)
        assertTrue(tCancelado < 200 + 500, "tardó $tCancelado ms")
    }

    @Test
    fun `errores de analisis con su linea`() {
        fun mensaje(f: String) = (Programas.analizar(f) as Analizado.Error).error.mensaje
        assertTrue("línea 1" in mensaje("x = 1"))
        assertTrue("fin" in mensaje("programa p(x)\n devolver x"))
        assertTrue("línea 3" in mensaje("programa p(x)\n si x > 0\n  y = = 2\n fin\n devolver x\nfin"))
        assertTrue("devolver" in mensaje("programa p(x)\n y = x\nfin"))
        assertTrue("línea 2" in mensaje("programa p(x)\n repetir x\n devolver x\nfin"))
        // en ejecución: un nombre que no existe, con su línea
        val p = programa("programa p(x)\n y = z + 1\n devolver y\nfin")
        assertTrue("línea 2" in assertIs<Resultado.Fallo>(ejecutar(p, 1.0)).error.mensaje)
    }

    @Test
    fun `el programa se usa en la calculadora y en un metodo compilado`() {
        val i = Interprete()
        i.definir("k = 3")
        assertEquals(null, i.contexto.definirPrograma(programa("programa cubo(x)\n devolver x^k\nfin")))
        assertEquals(8.0, ((i.ejecutar("cubo(2)") as Resultado.Exito).valor as Valor.Escalar).valor, 0.0)
        assertEquals(17.0, ((i.ejecutar("cubo(2) + 3^2") as Resultado.Exito).valor as Valor.Escalar).valor, 0.0)
        // compilado (1B): ∫₀¹ cubo(x) dx = 1/4 con Gauss-Kronrod
        val f = (CompiladorReal.compilar("cubo(x)", listOf("x"), i.contexto) as Analizado.Ok).valor
        val r = GaussKronrodGlobal.integrar(FuncionEscalar { f.evaluar(doubleArrayOf(it)) }, 0.0, 1.0, ParametrosIntegral(), ctx) as Resultado.Exito
        assertEquals(0.25, r.valor.valor, 1e-14)
        // un nombre ocupado no se puede usar
        assertIs<Analizado.Error>(Programas.analizar("programa sin(x)\n devolver x\nfin")) // reservado: ni se analiza
        assertIs<ErrorNumerico>(i.contexto.definirPrograma(programa("programa k(x)\n devolver x\nfin")))
        // aridad
        assertIs<Resultado.Fallo>(i.ejecutar("cubo(1, 2)"))
    }
}
