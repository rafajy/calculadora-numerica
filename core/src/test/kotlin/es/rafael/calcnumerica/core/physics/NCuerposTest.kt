package es.rafael.calcnumerica.core.physics

import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.max
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Fase 23F (F08): N cuerpos. Validación del fichero: dos cuerpos en órbita circular con el periodo de Kepler; energía y momento angular constantes.
 * Más: la órbita elíptica (excentricidad, periastro en t = kT), la colisión frontal en el instante analítico de la caída radial, la figura de
 * ocho de Chenciner–Montgomery y la escala.
 */
class NCuerposTest {
    private fun exito(r: Resultado<OrbitasNCuerpos>) = assertIs<Resultado.Exito<OrbitasNCuerpos>>(r, r.toString())

    /** Dos cuerpos de masas [m1], [m2] con el centro de masas en el origen, separados [r] en x y con velocidad relativa [v] en y (2D). */
    private fun dos(m1: Double, m2: Double, r: Double, v: Double, radio: Double = 0.0): List<Cuerpo> {
        val mt = m1 + m2
        return listOf(
            Cuerpo(m1, doubleArrayOf(-m2 / mt * r, 0.0), doubleArrayOf(0.0, -m2 / mt * v), radio),
            Cuerpo(m2, doubleArrayOf(m1 / mt * r, 0.0), doubleArrayOf(0.0, m1 / mt * v), radio),
        )
    }

    @Test
    fun `dos cuerpos en orbita circular - el periodo de Kepler y vuelta al punto de partida`() {
        val g = 2.0
        val m1 = 3.0; val m2 = 1.0
        val a = 1.5
        val mu = g * (m1 + m2)
        val cuerpos = dos(m1, m2, a, sqrt(mu / a))
        val periodo = 2 * PI * sqrt(a * a * a / mu)
        val e = assertNotNull(NCuerpos.elementos(cuerpos, g))
        assertEquals(a, e.semieje, 1e-13)
        assertEquals(0.0, e.excentricidad, 1e-7)
        assertEquals(periodo, e.periodo!!, 1e-12)
        for (m in listOf(MetodoId.EDO_VERLET, MetodoId.EDO_YOSHIDA4, MetodoId.EDO_RK45)) {
            val r = exito(NCuerpos.integrar(ProblemaNCuerpos(cuerpos, 2, g), m, periodo, paso = periodo / 4000, rtol = 1e-11))
            assertEquals(MetodoId.FIS_N_CUERPOS, r.metodo)
            val fin = r.valor.posiciones.last()
            val tol = if (m == MetodoId.EDO_VERLET) 1e-5 else 1e-8
            for (i in 0 until 4) assertEquals(listOf(cuerpos[0].posicion[0], 0.0, cuerpos[1].posicion[0], 0.0)[i], fin[i], tol, "$m, coordenada $i")
        }
    }

    @Test
    fun `energia y momento angular constantes`() {
        val cuerpos = dos(1.0, 1.0, 1.0, 1.1) // elíptica
        val p = ProblemaNCuerpos(cuerpos, 2, 1.0)
        val v = exito(NCuerpos.integrar(p, MetodoId.EDO_VERLET, 200.0, paso = 0.002)).valor
        val e0 = v.energia[0]
        val l0 = v.momentoAngular[0]
        var de1 = 0.0; var de2 = 0.0; var dl = 0.0
        for (k in v.t.indices) {
            val d = abs(v.energia[k] - e0)
            if (k < v.t.size / 2) de1 = max(de1, d) else de2 = max(de2, d)
            dl = max(dl, abs(v.momentoAngular[k] - l0))
        }
        // Verlet: el error de energía es O(h²) y OSCILA acotado (no crece de la primera a la segunda mitad)
        assertTrue(max(de1, de2) < 1e-4 * abs(e0) && de2 < 1.5 * de1, "Verlet: energía ($de1, $de2)")
        assertTrue(dl < 1e-12 * abs(l0), "Verlet conserva el momento angular exactamente (salvo redondeo): $dl")
        val rk = exito(NCuerpos.integrar(p, MetodoId.EDO_RK45, 200.0, rtol = 1e-11)).valor
        assertTrue(abs(rk.energia.last() - e0) < 1e-7 * abs(e0))
        assertTrue(abs(rk.momentoAngular.last() - l0) < 1e-7 * abs(l0))
        // el momento lineal total (centro de masas quieto) sigue en 0
        assertTrue(v.momentoLineal.all { abs(it) < 1e-12 })
    }

    @Test
    fun `orbita eliptica - excentricidad y periastros en t igual a k veces T`() {
        val m1 = 1.0; val m2 = 1e-3; val a = 2.0; val ex = 0.5
        val mu = m1 + m2
        val rp = a * (1 - ex)
        val vp = sqrt(mu * (1 + ex) / rp)
        val cuerpos = dos(m1, m2, rp, vp)
        val el = NCuerpos.elementos(cuerpos, 1.0)!!
        assertEquals(ex, el.excentricidad, 1e-12)
        assertEquals(a, el.semieje, 1e-12)
        val periodo = 2 * PI * sqrt(a * a * a / mu)
        val r = exito(NCuerpos.integrar(ProblemaNCuerpos(cuerpos, 2, 1.0), MetodoId.EDO_RK45, 3.2 * periodo, rtol = 1e-12)).valor
        val peri = r.eventos.filter { it.tipo == TipoEventoOrbital.PERIASTRO }
        assertEquals(3, peri.size, r.eventos.toString())
        for ((k, ev) in peri.withIndex()) assertEquals((k + 1) * periodo, ev.t, 1e-6 * periodo)
        val apo = r.eventos.filter { it.tipo == TipoEventoOrbital.APOASTRO }
        assertEquals(0.5 * periodo, apo[0].t, 1e-6 * periodo)
        assertEquals(a * (1 + ex), apo[0].distancia, 1e-8)
    }

    @Test
    fun `colision frontal en el instante analitico de la caida radial`() {
        // dos cuerpos en reposo a distancia d con radio R: caen el uno hacia el otro (μ = G(m₁ + m₂)) y chocan en r = 2R
        val d = 10.0; val rad = 0.5; val mu = 2.0
        val cuerpos = listOf(Cuerpo(1.0, doubleArrayOf(-d / 2, 0.0), doubleArrayOf(0.0, 0.0), rad), Cuerpo(1.0, doubleArrayOf(d / 2, 0.0), doubleArrayOf(0.0, 0.0), rad))
        // t(r) = √(r₀³/(2μ))·(√(x(1 − x)) + arccos √x), x = r/r₀
        val x = 2 * rad / d
        val tc = sqrt(d * d * d / (2 * mu)) * (sqrt(x * (1 - x)) + acos(sqrt(x)))
        val r = exito(NCuerpos.integrar(ProblemaNCuerpos(cuerpos, 2, 1.0), MetodoId.EDO_RK45, 2 * tc, rtol = 1e-11)).valor
        val col = r.eventos.single { it.tipo == TipoEventoOrbital.COLISION }
        assertEquals(tc, col.t, 1e-7 * tc)
        assertEquals(2 * rad, col.distancia, 1e-8)
        assertEquals(col.t, r.t.last(), 0.0) // se detiene en la colisión
    }

    @Test
    fun `la figura de ocho vuelve a su estado inicial tras un periodo`() {
        // Chenciner y Montgomery (2000); condiciones de Simó: x₁ = −x₂ = (0,97000436; −0,24308753), x₃ = 0, v₃ = (−0,93240737; −0,86473146), v₁ = v₂ = −v₃/2
        val v3 = doubleArrayOf(-0.93240737, -0.86473146)
        val cuerpos = listOf(
            Cuerpo(1.0, doubleArrayOf(0.97000436, -0.24308753), doubleArrayOf(-v3[0] / 2, -v3[1] / 2)),
            Cuerpo(1.0, doubleArrayOf(-0.97000436, 0.24308753), doubleArrayOf(-v3[0] / 2, -v3[1] / 2)),
            Cuerpo(1.0, doubleArrayOf(0.0, 0.0), v3),
        )
        val periodo = 6.32591398
        val r = exito(NCuerpos.integrar(ProblemaNCuerpos(cuerpos, 2, 1.0), MetodoId.EDO_YOSHIDA4, periodo, paso = periodo / 20000)).valor
        val ini = r.posiciones.first()
        val fin = r.posiciones.last()
        for (i in ini.indices) assertEquals(ini[i], fin[i], 1e-5, "coordenada $i")
    }

    @Test
    fun `3D, escala y errores tipados`() {
        // la circular inclinada en 3D: el periodo no cambia
        val c2 = dos(1.0, 1.0, 1.0, sqrt(2.0))
        val c3 = c2.map { Cuerpo(it.masa, doubleArrayOf(it.posicion[0], 0.0, 0.0), doubleArrayOf(0.0, it.velocidad[1] * 0.6, it.velocidad[1] * 0.8)) }
        val periodo = 2 * PI * sqrt(1.0 / 2.0)
        val r = exito(NCuerpos.integrar(ProblemaNCuerpos(c3, 3, 1.0), MetodoId.EDO_RK45, periodo, rtol = 1e-11)).valor
        assertEquals(c3[1].posicion[0], r.posiciones.last()[3], 1e-8)
        // masas·s y G/s: la misma trayectoria
        CasosDeEscala.paraCadaEscala { s ->
            val cs = c2.map { Cuerpo(it.masa * s, it.posicion, it.velocidad) }
            val rs = exito(NCuerpos.integrar(ProblemaNCuerpos(cs, 2, 1.0 / s), MetodoId.EDO_VERLET, 1.0, paso = 0.001)).valor
            val rb = exito(NCuerpos.integrar(ProblemaNCuerpos(c2, 2, 1.0), MetodoId.EDO_VERLET, 1.0, paso = 0.001)).valor
            for (i in 0 until 4) assertEquals(rb.posiciones.last()[i], rs.posiciones.last()[i], 1e-12)
        }
        fun error(rr: Resultado<OrbitasNCuerpos>) = (rr as Resultado.Fallo).error
        assertIs<ErrorNumerico.ParametroInvalido>(error(NCuerpos.integrar(ProblemaNCuerpos(listOf(c2[0]), 2, 1.0), MetodoId.EDO_RK45, 1.0)), "un solo cuerpo")
        assertIs<ErrorNumerico.ParametroInvalido>(error(NCuerpos.integrar(ProblemaNCuerpos(listOf(Cuerpo(-1.0, doubleArrayOf(0.0, 0.0), doubleArrayOf(0.0, 0.0)), c2[1]), 2, 1.0), MetodoId.EDO_RK45, 1.0)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(NCuerpos.integrar(ProblemaNCuerpos(listOf(Cuerpo(1.0, doubleArrayOf(1.0, 0.0), doubleArrayOf(0.0, 0.0)), Cuerpo(1.0, doubleArrayOf(1.0, 0.0), doubleArrayOf(0.0, 0.0))), 2, 1.0), MetodoId.EDO_RK45, 1.0)), "dos cuerpos en el mismo sitio")
    }
}
