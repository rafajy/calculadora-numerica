package es.rafael.calcnumerica.core.bio

import java.lang.Math
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import kotlin.math.abs
import kotlin.math.ln
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Fase 26I (PB06): reacción-difusión y patrones de Turing. Validación del fichero: Fisher–KPP, la velocidad del frente tiende a 2√(rD);
 * Schnakenberg, la longitud de onda medida en el patrón (por FFT) cae en la banda que predice el análisis lineal; difusión pura con Neumann
 * conserva la masa a 1e-12; orden 2 en el tiempo de Strang. Más: la relación de dispersión (sin banda con difusiones iguales), Gray–Scott en 2D,
 * el modelo escrito, la escala y los errores.
 */
class ReaccionDifusionTest {
    private fun <V : ConSalidas> exito(r: Resultado<V>) = assertIs<Resultado.Exito<V>>(r, r.toString())
    private fun error(r: Resultado<*>): ErrorNumerico = assertIs<Resultado.Fallo>(r, r.toString()).error

    @Test
    fun `Fisher-KPP la velocidad del frente tiende a 2 raiz de rD`() {
        val p = ProblemaRD(ModeloRD.FISHER_KPP, parametros = mapOf("r" to 1.0), du = 1.0, dimension = 1, celdas = 2000, longitud = 400.0, dt = 0.05, tFinal = 120.0, fotogramas = 61)
        val r = exito(ReaccionDifusion.simular(p, Contexto()))
        assertEquals(MetodoId.BIO_REACCION_DIFUSION, r.metodo)
        val v = assertNotNull(r.valor.velocidadFrente)
        assertEquals(2.0, v, 0.03 * 2, "velocidad $v")
        // con r = 4 y D = 0,25 la teórica es la misma (2√(rD) = 2); con D = 4, 4
        val q = exito(ReaccionDifusion.simular(p.copy(parametros = mapOf("r" to 1.0), du = 4.0, longitud = 800.0, tFinal = 90.0), Contexto())).valor
        assertEquals(4.0, q.velocidadFrente!!, 0.03 * 4)
    }

    @Test
    fun `difusion pura con Neumann conserva la masa a 1e-12 en 1D y 2D`() {
        for (dim in 1..2) {
            val p = ProblemaRD(ModeloRD.ESCRITO, f = "0", g = "0", du = 0.7, dv = 0.2, dimension = dim, celdas = if (dim == 1) 200 else 48, longitud = 10.0, dt = 0.01, tFinal = 2.0, fotogramas = 11, semilla = 3)
            val r = exito(ReaccionDifusion.simular(p, Contexto()))
            assertTrue(r.valor.derivaMasa <= 1e-12, "dimensión $dim: ${r.valor.derivaMasa}")
            assertTrue(r.comprobacion!!.superada)
        }
    }

    @Test
    fun `Strang es de orden 2 en el tiempo`() {
        val base = ProblemaRD(ModeloRD.FISHER_KPP, parametros = mapOf("r" to 1.0), du = 1.0, dimension = 1, celdas = 200, longitud = 40.0, dt = 0.1, tFinal = 2.0, fotogramas = 2, inicial = InicialRD.SUAVE)
        val ref = exito(ReaccionDifusion.simular(base.copy(dt = 0.1 / 64), Contexto())).valor.final()
        val errores = listOf(0.1, 0.05, 0.025).map { dt ->
            val u = exito(ReaccionDifusion.simular(base.copy(dt = dt), Contexto())).valor.final()
            u.indices.maxOf { abs(u[it] - ref[it]) }
        }
        for (k in 1 until errores.size) {
            val orden = ln(errores[k - 1] / errores[k]) / ln(2.0)
            assertEquals(2.0, orden, 0.25, "errores $errores")
        }
    }

    @Test
    fun `relacion de dispersion de Schnakenberg y sin banda con difusiones iguales`() {
        // Schnakenberg con a = 0,1, b = 0,9, γ = 1: u* = a + b, v* = b/(a + b)²
        val s = ReaccionDifusion.dispersion(ProblemaRD(ModeloRD.SCHNAKENBERG, parametros = mapOf("a" to 0.1, "b" to 0.9, "gamma" to 1.0), du = 1.0, dv = 20.0), Contexto())
        val d = exito(s).valor
        assertEquals(1.0, d.estacionario[0], 1e-12)
        assertEquals(0.9, d.estacionario[1], 1e-12)
        val banda = assertNotNull(d.banda)
        assertTrue(banda.first < d.kDominante && d.kDominante < banda.second)
        // en el borde de la banda Re λ = 0
        assertEquals(0.0, ReaccionDifusion.reLambda(d.jacobiano, 1.0, 20.0, banda.first), 1e-10)
        assertEquals(0.0, ReaccionDifusion.reLambda(d.jacobiano, 1.0, 20.0, banda.second), 1e-10)
        // sin difusión diferencial no hay inestabilidad de Turing
        assertNull(exito(ReaccionDifusion.dispersion(ProblemaRD(ModeloRD.SCHNAKENBERG, parametros = mapOf("a" to 0.1, "b" to 0.9, "gamma" to 1.0), du = 1.0, dv = 1.0), Contexto())).valor.banda)
    }

    @Test
    fun `Schnakenberg la longitud de onda medida cae en la banda predicha`() {
        val p = ProblemaRD(
            ModeloRD.SCHNAKENBERG, parametros = mapOf("a" to 0.1, "b" to 0.9, "gamma" to 1.0), du = 1.0, dv = 20.0, dimension = 1, celdas = 256, longitud = 100.0,
            borde = BordeRD.PERIODICO, dt = 0.05, tFinal = 200.0, fotogramas = 11, semilla = 7,
        )
        val r = exito(ReaccionDifusion.simular(p, Contexto())).valor
        val d = exito(ReaccionDifusion.dispersion(p, Contexto())).valor
        val lambda = assertNotNull(r.longitudOnda)
        val (k1, k2) = d.banda!!
        val k = 2 * Math.PI / lambda
        assertTrue(k in k1..k2, "k medido $k fuera de la banda [$k1, $k2]")
    }

    @Test
    fun `Gray-Scott en 2D y un modelo escrito`() {
        val g = exito(ReaccionDifusion.simular(ProblemaRD(ModeloRD.GRAY_SCOTT, parametros = mapOf("F" to 0.037, "k" to 0.06), du = 2e-5, dv = 1e-5, dimension = 2, celdas = 64, longitud = 0.25, dt = 1.0, tFinal = 400.0, fotogramas = 5, semilla = 1), Contexto())).valor
        assertEquals(5, g.fotogramas.size)
        assertEquals(64 * 64, g.fotogramas[0].size)
        assertTrue(g.fotogramas.last().all { it.isFinite() })
        // un modelo escrito igual a Fisher (v desacoplada) da el mismo resultado que el predefinido
        val f = ProblemaRD(ModeloRD.FISHER_KPP, parametros = mapOf("r" to 1.0), du = 1.0, dimension = 1, celdas = 200, longitud = 40.0, dt = 0.05, tFinal = 2.0, fotogramas = 2, inicial = InicialRD.SUAVE)
        val e = f.copy(modelo = ModeloRD.ESCRITO, f = "r*u*(1 - u)", g = "0", dv = 1.0)
        val a = exito(ReaccionDifusion.simular(f, Contexto())).valor.final()
        val b = exito(ReaccionDifusion.simular(e, Contexto())).valor.final()
        for (i in a.indices) assertEquals(a[i], b[i], 1e-13)
    }

    @Test
    fun `escala de la longitud y el tiempo`() {
        // u_t = D u_xx + r u(1 − u): con x → s·x y D → s²·D el frente va s veces más deprisa
        CasosDeEscala.paraCadaEscala(doubleArrayOf(1e-2, 1.0, 1e2)) { s ->
            val p = ProblemaRD(ModeloRD.FISHER_KPP, parametros = mapOf("r" to 1.0), du = s * s, dimension = 1, celdas = 1000, longitud = 300.0 * s, dt = 0.05, tFinal = 80.0, fotogramas = 41)
            val v = exito(ReaccionDifusion.simular(p, Contexto())).valor.velocidadFrente!!
            assertEquals(2.0 * s, v, 0.04 * 2 * s)
        }
    }

    @Test
    fun `errores tipados`() {
        assertIs<ErrorNumerico.ParametroInvalido>(error(ReaccionDifusion.simular(ProblemaRD(ModeloRD.FISHER_KPP, parametros = mapOf("r" to 1.0), du = -1.0), Contexto())))
        assertIs<ErrorNumerico.ParametroInvalido>(error(ReaccionDifusion.simular(ProblemaRD(ModeloRD.FISHER_KPP, parametros = mapOf("r" to 1.0), du = 1.0, dimension = 2, celdas = 500), Contexto())))
        assertIs<ErrorNumerico.ParametroInvalido>(error(ReaccionDifusion.simular(ProblemaRD(ModeloRD.ESCRITO, f = "u*w", g = "0", du = 1.0, dv = 1.0), Contexto())))
        assertIs<ErrorNumerico.ParametroInvalido>(error(ReaccionDifusion.simular(ProblemaRD(ModeloRD.FISHER_KPP, parametros = mapOf("r" to 1.0), du = 1.0, dt = 0.0), Contexto())))
    }
}
