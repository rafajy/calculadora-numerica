package es.rafael.calcnumerica.core.common

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.deriv.Derivacion
import es.rafael.calcnumerica.core.deriv.ParametrosDerivada
import es.rafael.calcnumerica.core.ode.Integrador
import es.rafael.calcnumerica.core.ode.OpcionesEdo
import es.rafael.calcnumerica.core.ode.ParserSistema
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.quad.Compuestas
import es.rafael.calcnumerica.core.roots.Brent
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.roots.ParametrosRaiz
import es.rafael.calcnumerica.core.testutil.assertCercano
import kotlin.math.E
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LaboratorioYSensibilidadTest {

    private fun ctx() = ContextoLimitado(Limites.Predeterminados)

    /** Estudio de una regla compuesta con n = n0·2^k. */
    private fun integral(metodo: MetodoId, orden: Int, f: (Double) -> Double, a: Double, b: Double, n0: Int, niveles: Int, referencia: Double?) =
        LaboratorioConvergencia.estudiar(
            metodo, orden, niveles,
            paso = { k -> val n = n0.toLong() shl k; (b - a) / n to n },
            aproximar = { _, n -> Trabajo { c -> Compuestas.integrar(metodo, FuncionEscalar { f(it) }, a, b, n!!.toInt(), c) } },
            referencia = referencia, ctx = ctx(),
        )

    private fun estudio(r: Resultado<EstudioConvergencia>): EstudioConvergencia = assertIs<Resultado.Exito<EstudioConvergencia>>(r, r.toString()).valor

    // ---------- laboratorio de convergencia ----------

    @Test
    fun `el trapecio y Simpson dan su orden con y sin valor exacto`() {
        for (ref in listOf(E - 1, null)) {
            val t = estudio(integral(MetodoId.INTEG_TRAPECIO, 2, ::exp, 0.0, 1.0, 2, 8, ref))
            assertCercano(2.0, t.ordenFinal!!, tolRel = 0.02, mensaje = "trapecio, referencia $ref")
            val s = estudio(integral(MetodoId.INTEG_SIMPSON_13, 4, ::exp, 0.0, 1.0, 2, 6, ref))
            assertCercano(4.0, s.ordenFinal!!, tolRel = 0.03, mensaje = "Simpson, referencia $ref")
        }
        val t = estudio(integral(MetodoId.INTEG_TRAPECIO, 2, ::exp, 0.0, 1.0, 2, 8, E - 1))
        // con valor exacto, el error es el real; el último nivel tiene n = 2·2⁷
        assertEquals(256L, t.niveles.last().n)
        assertCercano(abs(t.niveles.last().valor!! - (E - 1)), t.niveles.last().error!!, tolRel = 1e-12)
        assertTrue(t.niveles[0].orden == null)
        val c = assertNotNull((integral(MetodoId.INTEG_TRAPECIO, 2, ::exp, 0.0, 1.0, 2, 8, E - 1) as Resultado.Exito).comprobacion)
        assertTrue(c.superada)
    }

    @Test
    fun `sin valor exacto el error es la estimacion de Richardson y se acerca al real`() {
        val t = estudio(integral(MetodoId.INTEG_TRAPECIO, 2, ::exp, 0.0, 1.0, 4, 7, null))
        val ultimo = t.niveles.last()
        val real = abs(ultimo.valor!! - (E - 1))
        assertTrue(ultimo.error!! in real * 0.8..real * 1.25, "estimado ${ultimo.error} real $real")
    }

    @Test
    fun `un integrando poco suave da menos orden que el teorico y se avisa`() {
        val r = integral(MetodoId.INTEG_SIMPSON_13, 4, ::sqrt, 0.0, 1.0, 2, 10, 2.0 / 3.0) as Resultado.Exito
        assertCercano(1.5, r.valor.ordenFinal!!, tolRel = 0.05)
        assertTrue(r.avisos.any { "menor que el teórico" in it.mensaje }, r.avisos.toString())
        assertTrue(!r.comprobacion!!.superada)
    }

    @Test
    fun `al llegar al redondeo se detecta la meseta y el orden no se estropea`() {
        // diferencia centrada de sin en 1 con h = 0,1/2^k: orden 2 hasta que el redondeo domina (h ≈ 1e-5)
        val r = LaboratorioConvergencia.estudiar(
            MetodoId.DERIV_DIFERENCIAS, 2, 26,
            paso = { k -> 0.1 / (1L shl k) to null },
            aproximar = { h, _ -> Trabajo { c -> Derivacion.derivar(FuncionEscalar(::sin), 1.0, ParametrosDerivada(h = h), c) } },
            referencia = cos(1.0), ctx = ctx(),
        ) as Resultado.Exito
        assertCercano(2.0, r.valor.ordenFinal!!, tolRel = 0.05)
        assertTrue(r.avisos.any { "redondeo" in it.mensaje }, r.avisos.toString())
        assertNull(r.valor.niveles[0].n)
    }

    @Test
    fun `Euler y RK4 en una EDO dan orden 1 y 4`() {
        val sistema = (ParserSistema.analizar("y' = y", Contexto()) as Analizado.Ok).valor
        for ((m, p) in listOf(MetodoId.EDO_EULER to 1, MetodoId.EDO_RK4 to 4)) {
            val r = LaboratorioConvergencia.estudiar(
                m, p, 6,
                paso = { k -> val n = 10L shl k; 1.0 / n to n },
                aproximar = { h, _ -> Trabajo { c -> Integrador.resolver(m, sistema, 0.0, 1.0, doubleArrayOf(1.0), OpcionesEdo(paso = h, comprobar = false), c) } },
                valor = { (it as es.rafael.calcnumerica.core.ode.SolucionEdo).final()[0] },
                referencia = E, ctx = ctx(),
            )
            assertCercano(p.toDouble(), estudio(r).ordenFinal!!, tolRel = 0.05, mensaje = m.name)
        }
    }

    @Test
    fun `la traza es exportable y un nivel que falla no tira el estudio`() {
        val r = LaboratorioConvergencia.estudiar(
            MetodoId.INTEG_SIMPSON_13, 4, 4,
            paso = { k -> val n = 1L shl k; 1.0 / n to n }, // n = 1 no es par: Simpson falla en el primer nivel
            aproximar = { _, n -> Trabajo { c -> Compuestas.integrar(MetodoId.INTEG_SIMPSON_13, FuncionEscalar(::exp), 0.0, 1.0, n!!.toInt(), c) } },
            referencia = null, ctx = ctx(),
        ) as Resultado.Exito
        assertNotNull(r.valor.niveles[0].mensaje)
        assertNull(r.valor.niveles[0].valor)
        val traza = r.valor.traza()
        assertEquals(listOf("k", "n", "h", "valor", "|Δ|", "error estimado", "orden"), traza.columnas)
        assertEquals(4, traza.filas.size)
        assertTrue(r.avisos.any { "1 nivel" in it.mensaje }, r.avisos.toString())
        // los parámetros se validan
        assertIs<Resultado.Fallo>(LaboratorioConvergencia.estudiar(MetodoId.INTEG_TRAPECIO, 2, 1, { 0.1 to null }, { _, _ -> Trabajo { Resultado.fallo(ErrorNumerico.Cancelado) } }, null, ctx = ctx()))
    }

    // ---------- sensibilidad ----------

    @Test
    fun `la raiz de x2 menos lambda tiene condicion un medio`() {
        val r = AnalisisSensibilidad.barrer(
            "λ", 1.0, 9.0, 9, MetodoId.BRENT,
            problema = { l -> Trabajo { c -> Brent.resolver(FuncionEscalar { it * it - l }, 0.0, 10.0, ParametrosRaiz(), c) } },
            ctx = ctx(),
        ) as Resultado.Exito
        val s = r.valor
        assertEquals(9, s.puntos.size)
        for (p in s.puntos) {
            assertCercano(sqrt(p.p), p.valor!!, tolRel = 1e-11)
            assertCercano(1 / (2 * sqrt(p.p)), p.derivada!!, tolRel = 1e-6)
            assertCercano(0.5, p.condicion!!, tolRel = 1e-6)
        }
        assertEquals(listOf("λ", "valor", "d valor/dλ", "condición κ"), s.traza().columnas)
    }

    @Test
    fun `la sensibilidad de una integral con un parametro`() {
        // I(a) = ∫₀¹ e^(a·x) dx = (e^a − 1)/a ; I'(a) = ((a − 1)e^a + 1)/a²
        val r = AnalisisSensibilidad.barrer(
            "a", 0.5, 2.0, 4, MetodoId.INTEG_GK_GLOBAL,
            problema = { a -> Trabajo { c -> es.rafael.calcnumerica.core.quad.GaussKronrodGlobal.integrar(FuncionEscalar { exp(a * it) }, 0.0, 1.0, es.rafael.calcnumerica.core.quad.ParametrosIntegral(), c) } },
            ctx = ctx(),
        ) as Resultado.Exito
        for (p in r.valor.puntos) {
            val a = p.p
            assertCercano((exp(a) - 1) / a, p.valor!!, tolRel = 1e-12)
            assertCercano(((a - 1) * exp(a) + 1) / (a * a), p.derivada!!, tolRel = 1e-6)
        }
    }

    @Test
    fun `los puntos donde el metodo falla se avisan y si fallan todos es un fallo`() {
        val problema = { l: Double -> Trabajo { c -> Brent.resolver(FuncionEscalar { it * it - l }, 0.0, 10.0, ParametrosRaiz(), c) } }
        val r = AnalisisSensibilidad.barrer("λ", -2.0, 4.0, 4, MetodoId.BRENT, problema, ctx = ctx()) as Resultado.Exito
        // λ = −2 y λ = 0 no tienen encierro en [0, 10] (en λ = 0 la raíz está en el borde pero el paso ±h la saca)
        assertTrue(r.valor.puntos.first().valor == null && r.valor.puntos.first().mensaje != null)
        assertTrue(r.avisos.any { "no dio resultado" in it.mensaje }, r.avisos.toString())
        assertIs<Resultado.Fallo>(AnalisisSensibilidad.barrer("λ", -5.0, -1.0, 3, MetodoId.BRENT, problema, ctx = ctx()))
        // un solo punto: sensibilidad local
        val local = AnalisisSensibilidad.barrer("λ", 4.0, 4.0, 1, MetodoId.BRENT, problema, ctx = ctx()) as Resultado.Exito
        assertCercano(0.25, local.valor.puntos.single().derivada!!, tolRel = 1e-6)
        assertIs<Resultado.Fallo>(AnalisisSensibilidad.barrer("λ", 1.0, 2.0, 0, MetodoId.BRENT, problema, ctx = ctx()))
    }

    @Test
    fun `la referencia de una comparacion se puede elegir por error estimado`() {
        val candidatos = listOf(
            Candidato(MetodoId.INTEG_TRAPECIO, Trabajo { c -> Compuestas.integrar(MetodoId.INTEG_TRAPECIO, FuncionEscalar(::exp), 0.0, 1.0, 8, c) }),
            Candidato(MetodoId.INTEG_SIMPSON_13, Trabajo { c -> Compuestas.integrar(MetodoId.INTEG_SIMPSON_13, FuncionEscalar(::exp), 0.0, 1.0, 64, c) }),
        )
        val porError = Comparador.comparar(candidatos, ctx(), criterio = Comparador.POR_ERROR_ESTIMADO) { a, b ->
            abs((a.salidas()[0].valor as Valor.Escalar).valor - (b.salidas()[0].valor as Valor.Escalar).valor)
        }
        assertEquals(MetodoId.INTEG_SIMPSON_13, porError.referencia?.metodo)
    }
}
