package es.rafael.calcnumerica.core.roots

import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.ejecutarProtegido
import es.rafael.calcnumerica.core.testutil.assertEnUlps
import org.junit.Test
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.tan
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class AutomaticoTest {
    private val cubica = f { it * it * it - 2 * it - 5 }
    private val precisa = ParametrosRaiz(tolAbs = 1e-300, tolRel = 4e-16, maxIter = 300)

    private fun avisos(r: Resultado<Raiz>) = r.avisos.map { it.mensaje }

    @Test
    fun `con encierro usa TOMS 748 y lo dice`() {
        val e = Automatico.resolver(cubica, 2.0, 3.0, null, precisa, contexto()).exito()
        assertEnUlps(2.0945514815423265, e.valor.x, 16)
        assertEquals(MetodoId.RAICES_AUTOMATICO, e.metodo)
        assertTrue(avisos(e).any { "TOMS 748" in it && "cambio de signo" in it }, "${avisos(e)}")
        assertTrue(e.avisos.all { it.codigo == CodigoAviso.GENERAL })
    }

    @Test
    fun `sin intervalo busca un encierro alrededor de x0 y despues usa TOMS 748`() {
        val e = Automatico.resolver(cubica, null, null, 0.0, precisa, contexto()).exito()
        assertEnUlps(2.0945514815423265, e.valor.x, 16)
        assertTrue(avisos(e).any { "se buscó" in it && "TOMS 748" in it }, "${avisos(e)}")
        assertTrue(e.evaluaciones > e.iteraciones, "las evaluaciones de la búsqueda también se cuentan")
    }

    @Test
    fun `un intervalo sin cambio de signo se usa como punto de partida`() {
        val e = Automatico.resolver(f { it - 5 }, 0.0, 1.0, null, precisa, contexto()).exito()
        assertEquals(5.0, e.valor.x, 1e-12)
    }

    @Test
    fun `una raiz tangencial sin encierro se resuelve con Newton amortiguado y se verifica`() {
        val e = Automatico.resolver(f { it * it }, null, null, 1.0, ParametrosRaiz(), contexto()).exito()
        assertTrue(abs(e.valor.x) < 1e-5, "x=${e.valor.x}")
        assertTrue(avisos(e).any { "AMORTIGUADOS" in it })
        assertTrue(e.comprobacion!!.superada)
    }

    @Test
    fun `una funcion sin raices da un fallo tipado, nunca un numero`() {
        for ((nombre, g) in listOf("x²+1" to f { it * it + 1 }, "eˣ" to f { exp(it) })) {
            val fallo = Automatico.resolver(g, null, null, 0.5, ParametrosRaiz(), contexto()).fallo()
            assertTrue(fallo.error is ErrorNumerico.NoConverge || fallo.error is ErrorNumerico.RupturaMetodo, "$nombre: ${fallo.error}")
        }
    }

    @Test
    fun `un cambio de signo en un polo no se presenta como raiz`() {
        val fallo = Automatico.resolver(f { tan(it) }, 1.0, 2.0, null, ParametrosRaiz(), contexto()).fallo()
        assertIs<ErrorNumerico.RaizNoVerificada>(fallo.error)
    }

    @Test
    fun `no depende de la escala de f`() {
        val x0 = Automatico.resolver(cubica, 2.0, 3.0, null, precisa, contexto()).raiz()
        for (k in listOf(1e-8, 1e8)) {
            assertEnUlps(x0, Automatico.resolver(f { k * cubica.evaluar(it) }, 2.0, 3.0, null, precisa, contexto()).raiz(), 16)
            assertEnUlps(x0, Automatico.resolver(f { k * cubica.evaluar(it) }, null, null, 0.0, precisa, contexto()).raiz(), 64, "sin encierro, escala $k")
        }
    }

    @Test
    fun `hace falta un intervalo o un punto y los parametros se validan`() {
        assertIs<ErrorNumerico.ParametroInvalido>(Automatico.resolver(cubica, null, null, null, ParametrosRaiz(), contexto()).fallo().error)
        assertIs<ErrorNumerico.ParametroInvalido>(Automatico.resolver(cubica, 2.0, 3.0, null, ParametrosRaiz(maxIter = 0), contexto()).fallo().error)
    }

    @Test
    fun `se puede cancelar`() {
        val ctx = ContextoLimitado(Limites.Predeterminados, cancelado = { true })
        val fallo = ejecutarProtegido(Trabajo { c -> Automatico.resolver(cubica, 2.0, 3.0, null, precisa, c) }, ctx)
        assertEquals(ErrorNumerico.Cancelado, assertIs<Resultado.Fallo>(fallo).error)
    }
}
