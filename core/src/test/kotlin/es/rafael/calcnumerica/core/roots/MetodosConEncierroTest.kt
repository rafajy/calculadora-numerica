package es.rafael.calcnumerica.core.roots

import java.lang.Math
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.ejecutarProtegido
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.testutil.assertEnUlps
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.tan
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Los tres métodos con encierro de esta tarea (bisección, Illinois, Brent) frente a las mismas referencias. */
@RunWith(Parameterized::class)
class MetodosConEncierroTest(private val nombre: String, private val resolver: (FuncionEscalar, Double, Double, ParametrosRaiz) -> Resultado<Raiz>) {
    private val p = ParametrosRaiz()

    /** Casi la precisión de un double: dentro de unos pocos ulp de la raíz verdadera. */
    private val precisa = ParametrosRaiz(tolAbs = 1e-300, tolRel = 4e-16, maxIter = 500)

    private fun r(f: FuncionEscalar, a: Double, b: Double, params: ParametrosRaiz = p) = resolver(f, a, b, params)

    @Test
    fun `referencia de Burden y Faires - x cubo menos 2x menos 5 en 2 y 3`() {
        // raíz = 2.0945514815423265 (mpmath, 60 dígitos, redondeada)
        val x = r(f { it * it * it - 2 * it - 5 }, 2.0, 3.0, precisa).raiz()
        assertEnUlps(2.0945514815423265, x, 8, "$nombre: x³−2x−5")
    }

    @Test
    fun `referencia - cos x menos x en 0 y 1 (punto de Dottie)`() {
        val x = r(f { cos(it) - it }, 0.0, 1.0, precisa).raiz()
        assertEnUlps(0.7390851332151607, x, 8, "$nombre: cos x − x")
    }

    @Test
    fun `los extremos se admiten en cualquier orden`() {
        assertEnUlps(2.0945514815423265, r(f { it * it * it - 2 * it - 5 }, 3.0, 2.0, precisa).raiz(), 8)
    }

    @Test
    fun `un extremo que ya es raiz se devuelve exacto sin iterar`() {
        val e = r(f { it * it - 4 }, 2.0, 5.0).exito()
        assertEquals(2.0, e.valor.x)
        assertEquals(CriterioParada.Exacto, e.criterioParada)
        assertEquals(0, e.iteraciones)
        assertEquals(2, e.evaluaciones.toInt() - 1, "dos evaluaciones del encierro y una de la comprobación")
    }

    @Test
    fun `la raiz en cero y las raices grandes y pequenas respetan la tolerancia mixta`() {
        assertTrue(abs(r(f { it * it * it }, -1.0, 2.0, ParametrosRaiz(tolAbs = 1e-12, maxIter = 500)).raiz()) < 1e-3, "un cubo: raíz triple, convergencia lenta pero segura")
        assertEnUlps(1e8, r(f { it - 1e8 }, 0.0, 1e9, precisa).raiz(), 8)
        assertEnUlps(3e-8, r(f { it - 3e-8 }, 0.0, 1.0, precisa).raiz(), 8)
    }

    @Test
    fun `no depende de la escala de f - mismo x con f por 1e-8 y por 1e8`() {
        val x0 = r(f { it * it * it - 2 * it - 5 }, 2.0, 3.0, precisa).raiz()
        for (k in listOf(1e-8, 1e8, 1e-300, 1e150)) {
            val x = r(f { k * (it * it * it - 2 * it - 5) }, 2.0, 3.0, precisa).raiz()
            assertEnUlps(x0, x, 8, "$nombre escalada por $k")
        }
    }

    @Test
    fun `sin cambio de signo es un fallo tipado con la mejor aproximacion`() {
        val fallo = r(f { it * it + 1 }, -1.0, 2.0).fallo()
        val e = assertIs<ErrorNumerico.SinEncierro>(fallo.error)
        assertEquals(-1.0, e.a)
        assertEquals(2.0, e.b)
        assertNotNull(fallo.mejorParcial)
    }

    @Test
    fun `agotar las iteraciones es un fallo y nunca un exito`() {
        val fallo = r(f { it * it * it - 2 * it - 5 }, 2.0, 3.0, ParametrosRaiz(tolAbs = 1e-14, tolRel = 1e-14, maxIter = 3)).fallo()
        val e = assertIs<ErrorNumerico.NoConverge>(fallo.error)
        assertEquals(3, e.maxIteraciones)
        assertNotNull(fallo.mejorParcial, "el mejor valor se ofrece como «no convergido»")
        assertTrue(fallo.traza!!.filas.isNotEmpty())
    }

    @Test
    fun `una discontinuidad con cambio de signo NO es una raiz`() {
        for ((nombreF, g, a, b) in listOf(
            Cuatro("1/x", f { 1.0 / it }, -1.0, 2.0),
            Cuatro("tan x", f { tan(it) }, 1.0, 2.0),
            Cuatro("1/(x-0.3)", f { 1.0 / (it - 0.3) }, 0.0, 1.0),
        )) {
            val res = r(g, a, b)
            val fallo = res.fallo()
            assertTrue(fallo.error is ErrorNumerico.RaizNoVerificada || fallo.error is ErrorNumerico.FuncionNoDefinida, "$nombre en $nombreF: ${fallo.error}")
        }
    }

    private data class Cuatro(val nombre: String, val f: FuncionEscalar, val a: Double, val b: Double)

    @Test
    fun `una funcion no definida en un punto es un fallo tipado con ese punto`() {
        val fallo = r(f { Math.sqrt(it) - 1.0 }, -1.0, 4.0).fallo()
        val e = assertIs<ErrorNumerico.FuncionNoDefinida>(fallo.error)
        assertEquals(-1.0, e.x)
    }

    @Test
    fun `parametros invalidos y extremos invalidos`() {
        val g = f { it - 1 }
        for (mal in listOf(ParametrosRaiz(tolAbs = -1.0), ParametrosRaiz(tolAbs = 0.0, tolRel = 0.0), ParametrosRaiz(maxIter = 0), ParametrosRaiz(tolAbs = Double.NaN), ParametrosRaiz(tolAbs = 0.0, tolRel = 1e-20))) {
            assertIs<ErrorNumerico.ParametroInvalido>(r(g, 0.0, 3.0, mal).fallo().error, mal.toString())
        }
        assertIs<ErrorNumerico.ParametroInvalido>(r(g, 1.0, 1.0).fallo().error)
        assertIs<ErrorNumerico.ParametroInvalido>(r(g, Double.NaN, 1.0).fallo().error)
        assertIs<ErrorNumerico.ParametroInvalido>(r(g, 0.0, Double.POSITIVE_INFINITY).fallo().error)
    }

    @Test
    fun `el resultado trae error estimado, residuo, comprobacion, traza y evaluaciones contadas`() {
        val g = Contada { it * it * it - 2 * it - 5 }
        val e = r(g, 2.0, 3.0).exito()
        assertNotNull(e.errorEstimado)
        assertTrue(e.errorEstimado.absoluto!! <= 1e-11)
        assertTrue(e.residuo!!.norma < 1e-9)
        assertTrue(e.residuo.relativo!! < 1e-6)
        assertTrue(e.comprobacion!!.superada)
        assertEquals(g.llamadas.toLong(), e.evaluaciones, "cada evaluación de f se cuenta (incluida la de la comprobación)")
        assertEquals(listOf("k", "x", "f(x)"), e.traza!!.columnas.take(3))
        assertTrue(e.traza.filas.size == e.iteraciones + 1)
        assertEquals(1, e.valor.salidas().count { it.nombre == "Raíz" })
        assertEquals(metodoEsperado, e.metodo)
    }

    private val metodoEsperado get() = when (nombre) {
        "bisección" -> MetodoId.BISECCION
        "Illinois" -> MetodoId.ILLINOIS
        else -> MetodoId.BRENT
    }

    @Test
    fun `se puede cancelar`() {
        val ctx = ContextoLimitado(Limites.Predeterminados, cancelado = { true })
        val fallo = ejecutarProtegido(Trabajo { c -> resolverCon(c) }, ctx)
        assertEquals(ErrorNumerico.Cancelado, assertIs<Resultado.Fallo>(fallo).error)
    }

    private fun resolverCon(c: es.rafael.calcnumerica.core.common.ContextoCalculo): Resultado<Raiz> = when (nombre) {
        "bisección" -> Biseccion.resolver(f { it - 1.2345 }, 0.0, 10.0, p, c)
        "Illinois" -> Illinois.resolver(f { it - 1.2345 }, 0.0, 10.0, p, c)
        else -> Brent.resolver(f { it - 1.2345 }, 0.0, 10.0, p, c)
    }

    @Test
    fun `funciones de dificultad variada`() {
        val casos = listOf(
            Caso("exp(x) − 2", f { exp(it) - 2 }, 0.0, 1.0, Math.log(2.0)),
            Caso("x − e^(−x)", f { it - exp(-it) }, 0.0, 1.0, 0.5671432904097838),
            Caso("sin x − x/2", f { Math.sin(it) - it / 2 }, Math.PI / 2, Math.PI, 1.8954942670339809),
        )
        for (c in casos) {
            val x = r(c.f, c.a, c.b, ParametrosRaiz(tolAbs = 1e-13, tolRel = 1e-13, maxIter = 300)).raiz()
            assertTrue(abs(x - c.raiz) <= 1e-9 * maxOf(1.0, abs(c.raiz)), "$nombre en ${c.nombre}: $x vs ${c.raiz}")
        }
    }

    private data class Caso(val nombre: String, val f: FuncionEscalar, val a: Double, val b: Double, val raiz: Double)

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun metodos(): List<Array<Any>> = listOf(
            arrayOf("bisección", { f: FuncionEscalar, a: Double, b: Double, p: ParametrosRaiz -> Biseccion.resolver(f, a, b, p, contexto()) }),
            arrayOf("Illinois", { f: FuncionEscalar, a: Double, b: Double, p: ParametrosRaiz -> Illinois.resolver(f, a, b, p, contexto()) }),
            arrayOf("Brent", { f: FuncionEscalar, a: Double, b: Double, p: ParametrosRaiz -> Brent.resolver(f, a, b, p, contexto()) }),
        )
    }
}
