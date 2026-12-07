package es.rafael.calcnumerica.core.opt

import java.lang.Math
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Sección áurea y Brent: las mismas pruebas sobre los dos motores (referencias analíticas) y su comparación. */
class Minimo1DTest {
    private fun ctx() = ContextoLimitado(Limites.Predeterminados)

    private val motores: List<Pair<String, (FuncionEscalar, Double, Double, ParametrosMinimo, ContextoLimitado) -> Resultado<Minimo>>> = listOf(
        "sección áurea" to { f, a, b, p, c -> SeccionAurea.minimizar(f, a, b, p, c) },
        "Brent" to { f, a, b, p, c -> BrentMin.minimizar(f, a, b, p, c) },
    )

    private fun exito(r: Resultado<Minimo>): Resultado.Exito<Minimo> = assertIs<Resultado.Exito<Minimo>>(r, r.toString())

    @Test
    fun `x menos 2 al cuadrado mas 1 en 0 a 5 tiene el minimo en 2 con valor 1`() {
        for ((nombre, motor) in motores) {
            val m = exito(motor(FuncionEscalar { (it - 2) * (it - 2) + 1 }, 0.0, 5.0, ParametrosMinimo(), ctx())).valor
            assertEquals(2.0, m.x, 1e-7, nombre)
            assertEquals(1.0, m.fx, 1e-13, nombre)
        }
    }

    @Test
    fun `el coseno en 2 a 4 tiene el minimo en pi con valor menos 1`() {
        for ((nombre, motor) in motores) {
            val m = exito(motor(FuncionEscalar { cos(it) }, 2.0, 4.0, ParametrosMinimo(), ctx())).valor
            assertEquals(Math.PI, m.x, 1e-7, nombre)
            assertEquals(-1.0, m.fx, 1e-14, nombre)
        }
    }

    @Test
    fun `x por ln x en 0,1 a 2 tiene el minimo en 1 entre e con valor menos 1 entre e`() {
        val e1 = 1.0 / Math.E // 0,36787944117144233
        for ((nombre, motor) in motores) {
            val m = exito(motor(FuncionEscalar { it * ln(it) }, 0.1, 2.0, ParametrosMinimo(), ctx())).valor
            assertEquals(e1, m.x, 1e-7, nombre)
            assertEquals(-e1, m.fx, 1e-14, nombre)
        }
    }

    @Test
    fun `x a la cuarta tiene un minimo plano y la precision se limita a la raiz cuarta del epsilon`() {
        for ((nombre, motor) in motores) {
            val r = exito(motor(FuncionEscalar { it * it * it * it }, -1.0, 2.0, ParametrosMinimo(), ctx()))
            assertEquals(0.0, r.valor.x, 2e-3, nombre) // f(x) = x⁴ no distingue x de 0 por debajo de ε^(1/4) ≈ 1,2e-4
            assertEquals(0.0, r.valor.fx, 1e-12, nombre)
        }
    }

    @Test
    fun `Brent gasta menos evaluaciones que la seccion aurea en una funcion suave`() {
        val f = FuncionEscalar { cos(it) }
        val c1 = ctx()
        val c2 = ctx()
        exito(SeccionAurea.minimizar(f, 2.0, 4.0, ParametrosMinimo(), c1))
        exito(BrentMin.minimizar(f, 2.0, 4.0, ParametrosMinimo(), c2))
        assertTrue(c2.evaluaciones < c1.evaluaciones, "Brent ${c2.evaluaciones} frente a áurea ${c1.evaluaciones}")
        assertTrue(c1.evaluaciones in 30..80, "áurea: ${c1.evaluaciones}")
    }

    @Test
    fun `un minimo en el borde se avisa y no se presenta como interior`() {
        for ((nombre, motor) in motores) {
            val r = exito(motor(FuncionEscalar { exp(it) }, 0.0, 1.0, ParametrosMinimo(), ctx()))
            assertEquals(0.0, r.valor.x, 1e-6, nombre)
            assertTrue(r.avisos.any { "borde" in it.mensaje }, "$nombre: ${r.avisos}")
        }
    }

    @Test
    fun `siempre se informa de que es un minimo local candidato`() {
        for ((nombre, motor) in motores) {
            val r = exito(motor(FuncionEscalar { (it - 1) * (it - 1) }, -3.0, 4.0, ParametrosMinimo(), ctx()))
            assertTrue(r.avisos.any { it.codigo == CodigoAviso.MINIMO_LOCAL_CANDIDATO }, nombre)
            assertTrue(r.comprobacion!!.superada, nombre)
        }
    }

    @Test
    fun `el minimo no depende de la escala de f ni de la de x`() {
        for ((nombre, motor) in motores) {
            for (k in listOf(1e-8, 1e8)) {
                val m = exito(motor(FuncionEscalar { k * ((it - 2) * (it - 2) + 1) }, 0.0, 5.0, ParametrosMinimo(), ctx())).valor
                assertEquals(2.0, m.x, 1e-6, "$nombre, f×$k")
                // el mismo problema con x en miles de millones y centésimas
                val s = exito(motor(FuncionEscalar { x -> ((x / k) - 2) * ((x / k) - 2) + 1 }, 0.0, 5.0 * k, ParametrosMinimo(), ctx())).valor
                assertEquals(2.0 * k, s.x, 1e-6 * k, "$nombre, x×$k")
            }
        }
    }

    @Test
    fun `una funcion no definida en un punto del intervalo es un fallo tipado`() {
        for ((nombre, motor) in motores) {
            val r = motor(FuncionEscalar { ln(it) }, -1.0, 1.0, ParametrosMinimo(), ctx())
            assertIs<ErrorNumerico.FuncionNoDefinida>(assertIs<Resultado.Fallo>(r, nombre).error)
        }
    }

    @Test
    fun `el maximo de iteraciones alcanzado es un fallo y no un resultado`() {
        for ((nombre, motor) in motores) {
            val r = motor(FuncionEscalar { cos(it) }, 2.0, 4.0, ParametrosMinimo(maxIter = 3), ctx())
            assertIs<ErrorNumerico.NoConverge>(assertIs<Resultado.Fallo>(r, nombre).error)
        }
    }

    @Test
    fun `los parametros no validos se rechazan`() {
        for ((nombre, motor) in motores) {
            assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(motor(FuncionEscalar { it }, 1.0, 1.0, ParametrosMinimo(), ctx()), nombre).error)
            assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(motor(FuncionEscalar { it }, 0.0, Double.NaN, ParametrosMinimo(), ctx()), nombre).error)
            assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(motor(FuncionEscalar { it }, 0.0, 1.0, ParametrosMinimo(tolAbs = -1.0), ctx()), nombre).error)
            assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(motor(FuncionEscalar { it }, 0.0, 1.0, ParametrosMinimo(tolAbs = 0.0, tolRel = 0.0), ctx()), nombre).error)
        }
    }

    @Test
    fun `un intervalo dado al reves se ordena`() {
        for ((nombre, motor) in motores) {
            val m = exito(motor(FuncionEscalar { (it - 2) * (it - 2) }, 5.0, 0.0, ParametrosMinimo(), ctx())).valor
            assertEquals(2.0, m.x, 1e-6, nombre)
        }
    }

    @Test
    fun `cada resultado lleva su error estimado por el encierro y es menor que la tolerancia pedida mas la precision`() {
        for ((nombre, motor) in motores) {
            val r = exito(motor(FuncionEscalar { cos(it) }, 2.0, 4.0, ParametrosMinimo(), ctx()))
            val e = r.errorEstimado!!.absoluto!!
            assertTrue(e <= 1e-5 && abs(r.valor.x - Math.PI) <= e + 1e-12, "$nombre: error estimado $e, error real ${abs(r.valor.x - Math.PI)}")
        }
    }
}
