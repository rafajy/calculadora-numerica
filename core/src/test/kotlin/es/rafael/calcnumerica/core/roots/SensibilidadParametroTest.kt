package es.rafael.calcnumerica.core.roots

import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.common.ejecutarProtegido
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Laboratorio de raíces (SPEC §4): sensibilidad de la raíz a un parámetro de f. */
class SensibilidadParametroTest {
    private val p = ParametrosRaiz()

    private fun barrido(g: FuncionConParametro, desde: Double, hasta: Double, pasos: Int, x0: Double, ctx: ContextoCalculo = contexto()) =
        SensibilidadParametro.barrido(g, desde, hasta, pasos, x0, p, ctx)

    private fun Resultado<SensibilidadRaiz>.sens(): SensibilidadRaiz = assertIs<Resultado.Exito<SensibilidadRaiz>>(this, toString()).valor

    @Test
    fun `x^2 - lambda sigue la raiz sqrt(lambda) con derivada y condicion exactas`() {
        val s = barrido({ x, l -> x * x - l }, 1.0, 4.0, 6, 1.0).sens()
        assertEquals(7, s.lambdas.size)
        for (j in s.lambdas.indices) {
            val l = s.lambdas[j]
            assertEquals(sqrt(l), s.raices[j], 1e-10, "λ=$l")
            assertEquals(1.0 / (2.0 * sqrt(l)), s.derivadas[j], 1e-7, "dx/dλ en λ=$l")
            assertEquals(0.5, s.condiciones[j], 1e-6, "κ en λ=$l (raíz cuadrada: la mitad del error relativo)")
        }
    }

    @Test
    fun `una raiz que es el propio parametro tiene derivada 1 y condicion 1`() {
        val s = barrido({ x, l -> x - l }, 1.0, 5.0, 4, 0.0).sens()
        for (j in s.lambdas.indices) {
            assertEquals(s.lambdas[j], s.raices[j], 1e-11)
            assertEquals(1.0, s.derivadas[j], 1e-7)
            assertEquals(1.0, s.condiciones[j], 1e-7)
        }
    }

    @Test
    fun `cerca de una raiz doble la condicion crece sin limite`() {
        // x² − 2x + λ = 0: raíces 1 ± √(1−λ); la rama baja es x = 1 − √(1−λ), doble en λ = 1
        val s = barrido({ x, l -> x * x - 2 * x + l }, 0.5, 0.9999, 20, 0.2).sens()
        for (j in s.lambdas.indices) {
            val l = s.lambdas[j]
            assertEquals(1.0 - sqrt(1.0 - l), s.raices[j], 1e-6, "λ=$l")
            assertEquals(1.0 / (2.0 * sqrt(1.0 - l)), s.derivadas[j], 1e-3 / sqrt(1.0 - l), "λ=$l")
        }
        for (j in 1 until s.condiciones.size) assertTrue(s.condiciones[j] > s.condiciones[j - 1], "κ crece al acercarse a la raíz doble: ${s.condiciones.toList()}")
        assertTrue(s.condiciones.last() > 20.0, "κ final = ${s.condiciones.last()}")
    }

    @Test
    fun `cuando la raiz desaparece el barrido sigue y lo dice`() {
        val r = barrido({ x, l -> x * x - l }, 1.0, -1.0, 8, 1.0)
        val s = r.sens()
        val conRaiz = s.lambdas.indices.filter { !s.raices[it].isNaN() }
        assertTrue(conRaiz.size in 3..6, "las λ ≥ 0 tienen raíz y las negativas no: $conRaiz")
        assertTrue(s.lambdas.indices.filter { s.lambdas[it] < -0.01 }.all { s.raices[it].isNaN() })
        assertTrue(r.avisos.any { "no se halló" in it.mensaje }, "${r.avisos.map { it.mensaje }}")
    }

    @Test
    fun `si en ningun valor del parametro hay raiz es un fallo tipado`() {
        val e = assertIs<Resultado.Fallo>(barrido({ x, l -> x * x + 1 + l * l }, 0.0, 1.0, 5, 0.0))
        assertIs<ErrorNumerico.SinRaices>(e.error)
    }

    @Test
    fun `da lo mismo con f multiplicada por 1e-8 y por 1e8`() {
        val base = barrido({ x, l -> x * x - l }, 1.0, 4.0, 3, 1.0).sens()
        for (k in listOf(1e-8, 1e8)) {
            val s = barrido({ x, l -> k * (x * x - l) }, 1.0, 4.0, 3, 1.0).sens()
            for (j in base.raices.indices) {
                assertEquals(base.raices[j], s.raices[j], 1e-9, "k=$k")
                assertEquals(base.derivadas[j], s.derivadas[j], 1e-6, "k=$k")
            }
        }
    }

    @Test
    fun `cumple el contrato comun`() {
        val e = assertIs<Resultado.Exito<SensibilidadRaiz>>(barrido({ x, l -> x * x - l }, 1.0, 4.0, 6, 1.0))
        assertEquals(MetodoId.SENSIBILIDAD_RAIZ, e.metodo)
        assertTrue(e.evaluaciones > 7)
        assertEquals(listOf("λ", "x*", "f(x*)", "dx*/dλ", "κ"), e.traza!!.columnas)
        assertEquals(7, e.traza.filas.size)
        val salidas = e.valor.salidas()
        assertEquals("Raíz x*(λ)", salidas[0].nombre)
        assertEquals(7, (salidas[0].valor as Valor.Vector).tamano)
        assertEquals("λ", salidas[1].nombre)
        assertTrue(e.avisos.none { it.codigo == CodigoAviso.PRECISION_LIMITADA })
    }

    @Test
    fun `avisa de las raices mal condicionadas`() {
        val r = barrido({ x, l -> x * x - 2 * x + l }, 0.5, 1.0 - 1e-9, 5, 0.2)
        assertTrue(r.avisos.any { it.codigo == CodigoAviso.PRECISION_LIMITADA }, "${r.avisos.map { it.mensaje }}")
    }

    @Test
    fun `valida los parametros`() {
        val g = FuncionConParametro { x, l -> x - l }
        for (r in listOf(barrido(g, 1.0, 1.0, 5, 0.0), barrido(g, 0.0, Double.NaN, 5, 0.0), barrido(g, 0.0, 1.0, 0, 0.0), barrido(g, 0.0, 1.0, 10_000_000, 0.0), barrido(g, 0.0, 1.0, 5, Double.NaN))) {
            assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(r).error)
        }
    }

    @Test
    fun `respeta el limite de evaluaciones`() {
        val ctx = ContextoLimitado(Limites(100L, 30_000L, 1_000_000L))
        val r = ejecutarProtegido(Trabajo { c -> SensibilidadParametro.barrido({ x, l -> x * x - l }, 1.0, 4.0, 1000, 1.0, p, c) }, ctx)
        assertIs<ErrorNumerico.LimiteEvaluaciones>(assertIs<Resultado.Fallo>(r).error)
    }

    @Test
    fun `los valores del barrido son equiespaciados y acaban exactamente en hasta`() {
        val s = barrido({ x, l -> x - l }, 0.1, 0.7, 3, 0.0).sens()
        assertEquals(0.1, s.lambdas.first())
        assertEquals(0.7, s.lambdas.last())
        assertTrue(abs(s.lambdas[1] - 0.3) < 1e-15)
    }
}
