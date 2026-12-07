package es.rafael.calcnumerica.core.physics

import java.lang.Math
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import es.rafael.calcnumerica.core.testutil.ReferenciasFase26b as ref
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Fase 26K (PF04): óptica geométrica y ondulatoria. Validación del fichero: lente delgada 1/f = 1/s + 1/s′; dos lentes pegadas 1/f = 1/f₁ + 1/f₂;
 * ángulo crítico vidrio–aire 41,81°; mínimos de la rendija en a·sin θ = mλ; la FFT de una rendija coincide con el sinc² cerrado; en el borde de la
 * sombra geométrica, la intensidad de Fresnel es 1/4 de la libre. Más: la lente gruesa (fórmula del constructor), los planos principales, el espejo,
 * la red, Fresnel frente a mpmath, Parseval, la escala y los errores.
 */
class OpticaTest {
    private fun <V : ConSalidas> exito(r: Resultado<V>) = assertIs<Resultado.Exito<V>>(r, r.toString())
    private fun error(r: Resultado<*>): ErrorNumerico = assertIs<Resultado.Fallo>(r, r.toString()).error
    private fun elementos(t: String) = exito(Optica.leer(t)).valor.elementos

    @Test
    fun `lente delgada cumple 1 sobre f igual a 1 sobre s mas 1 sobre s prima`() {
        val r = exito(Optica.paraxial(elementos("lente 10"), 30.0, 1.0))
        assertEquals(MetodoId.FIS_OPTICA_PARAXIAL, r.metodo)
        val s = r.valor
        assertEquals(10.0, s.focal!!, 1e-13)
        assertEquals(15.0, s.imagen!!, 1e-12)
        assertEquals(1.0 / 10, 1.0 / 30 + 1.0 / s.imagen, 1e-15)
        assertEquals(-0.5, s.aumento!!, 1e-13)
        // objeto dentro de la focal: imagen virtual (s′ < 0), derecha y mayor
        val v = exito(Optica.paraxial(elementos("lente 10"), 5.0, 1.0)).valor
        assertEquals(-10.0, v.imagen!!, 1e-12)
        assertEquals(2.0, v.aumento!!, 1e-12)
        assertTrue(r.comprobacion!!.superada)
    }

    @Test
    fun `dos lentes pegadas suman sus potencias y separadas dan Gullstrand`() {
        val p = exito(Optica.paraxial(elementos("lente 20\nlente -30"), 100.0, 1.0)).valor
        assertEquals(1 / (1.0 / 20 - 1.0 / 30), p.focal!!, 1e-12)
        // separadas d: 1/f = 1/f₁ + 1/f₂ − d/(f₁f₂)
        val g = exito(Optica.paraxial(elementos("lente 20\nespacio 5\nlente 30"), 100.0, 1.0)).valor
        assertEquals(1 / (1.0 / 20 + 1.0 / 30 - 5.0 / 600), g.focal!!, 1e-12)
    }

    @Test
    fun `lente gruesa con la formula del constructor y sus planos principales`() {
        val (r1, r2, e, n) = listOf(50.0, -50.0, 10.0, 1.5)
        val s = exito(Optica.paraxial(elementos("lente gruesa $r1 $r2 $e $n"), 200.0, 1.0)).valor
        val inv = (n - 1) * (1 / r1 - 1 / r2 + (n - 1) * e / (n * r1 * r2))
        assertEquals(1 / inv, s.focal!!, 1e-11)
        // planos principales: h₁ = −f(n − 1)e/(nR₂), h₂ = −f(n − 1)e/(nR₁) (medidos desde cada vértice)
        assertEquals(-s.focal * (n - 1) * e / (n * r2), s.principal1!!, 1e-11)
        assertEquals(-s.focal * (n - 1) * e / (n * r1), s.principal2!! - 0.0, 1e-11)
        // un espejo cóncavo de radio R hace de lente de focal R/2
        assertEquals(15.0, exito(Optica.paraxial(elementos("espejo 30"), 60.0, 1.0)).valor.focal!!, 1e-13)
        // un sistema afocal (telescopio de Kepler) no tiene focal
        val t = exito(Optica.paraxial(elementos("lente 100\nespacio 120\nlente 20"), 1000.0, 1.0)).valor
        assertNull(t.focal)
        assertEquals(-5.0, t.matriz[3], 1e-12)
    }

    @Test
    fun `Snell exacto angulo critico y reflexion total`() {
        val c = exito(Optica.snell(doubleArrayOf(1.5, 1.0), 30.0))
        assertEquals(MetodoId.FIS_OPTICA_SNELL, c.metodo)
        assertEquals(ref.ANGULO_CRITICO, c.valor.criticos[0]!!, 1e-12)
        assertEquals(41.81, c.valor.criticos[0]!!, 5e-3)
        assertEquals(Math.toDegrees(asin(1.5 * sin(PI / 6))), c.valor.angulos[1], 1e-12)
        assertNull(c.valor.reflexionTotalEn)
        val t = exito(Optica.snell(doubleArrayOf(1.5, 1.0), 45.0)).valor
        assertEquals(0, t.reflexionTotalEn)
        assertEquals(1.0, t.reflectanciaS, 1e-15)
        // conservación de la energía en la interfaz: R + T = 1 (s y p), y en el ángulo de Brewster Rp = 0
        val b = exito(Optica.snell(doubleArrayOf(1.0, 1.5), Math.toDegrees(kotlin.math.atan(1.5)))).valor
        assertEquals(0.0, b.reflectanciaP, 1e-15)
        for (ang in doubleArrayOf(0.0, 20.0, 60.0, 89.0)) {
            val s = exito(Optica.snell(doubleArrayOf(1.0, 1.5), ang)).valor
            assertEquals(1.0, s.reflectanciaS + s.transmitanciaS, 1e-14)
            assertEquals(1.0, s.reflectanciaP + s.transmitanciaP, 1e-14)
        }
        // normal: R = ((n₁ − n₂)/(n₁ + n₂))² = 0,04
        assertEquals(0.04, exito(Optica.snell(doubleArrayOf(1.0, 1.5), 0.0)).valor.reflectanciaS, 1e-15)
    }

    @Test
    fun `minimos de la rendija en a sen theta igual a m lambda y la red`() {
        val r = exito(Optica.fraunhofer(TipoAbertura.RENDIJA, 5.0, 0.0, 1, 0.5, 30.0))
        assertEquals(MetodoId.FIS_FRAUNHOFER, r.metodo)
        val v = r.valor
        for ((m, ang) in v.minimos.withIndex()) {
            assertEquals((m + 1) * 0.5 / 5.0, sin(Math.toRadians(ang)), 1e-14)
            assertEquals(0.0, Optica.intensidad(TipoAbertura.RENDIJA, 5.0, 0.0, 1, 0.5, ang), 1e-28)
        }
        assertEquals(5, v.minimos.size)
        // red de 6 rendijas: órdenes en d·sin θ = mλ con la intensidad del factor de forma de una rendija
        val g = exito(Optica.fraunhofer(TipoAbertura.RED, 1.0, 4.0, 6, 0.5, 40.0)).valor
        for ((m, ang) in g.ordenes.withIndex()) {
            assertEquals(m * 0.5 / 4.0, sin(Math.toRadians(ang)), 1e-14)
            val beta = PI * 1.0 * m * 0.5 / 4.0 / 0.5
            val sinc = if (m == 0) 1.0 else sin(beta) / beta
            assertEquals(sinc * sinc, Optica.intensidad(TipoAbertura.RED, 1.0, 4.0, 6, 0.5, ang), 1e-12)
        }
    }

    @Test
    fun `la FFT de una rendija coincide con el sinc cuadrado cerrado`() {
        val r = exito(Optica.fraunhoferAbertura(listOf(-2.5 to 2.5), 0.5, 30.0, 1 shl 15))
        val v = r.valor
        var peor = 0.0
        for ((k, ang) in v.angulos.withIndex()) peor = maxOf(peor, abs(v.intensidad[k] - Optica.intensidad(TipoAbertura.RENDIJA, 5.0, 0.0, 1, 0.5, ang)))
        assertTrue(peor < 1e-3, "diferencia $peor")
        assertTrue(r.comprobacion!!.superada, r.comprobacion.toString())
        // y una doble rendija por FFT frente a su fórmula
        val d = exito(Optica.fraunhoferAbertura(listOf(-3.0 to -2.0, 2.0 to 3.0), 0.5, 20.0, 1 shl 15)).valor
        var peorD = 0.0
        for ((k, ang) in d.angulos.withIndex()) peorD = maxOf(peorD, abs(d.intensidad[k] - Optica.intensidad(TipoAbertura.DOBLE, 1.0, 5.0, 2, 0.5, ang)))
        assertTrue(peorD < 2e-3, "doble $peorD")
    }

    @Test
    fun `borde de Fresnel un cuarto en la sombra geometrica y el primer maximo`() {
        val r = exito(Optica.bordeFresnel(0.5, 1000.0, -60.0, 120.0, 2001))
        assertEquals(MetodoId.FIS_FRESNEL_BORDE, r.metodo)
        assertEquals(0.25, Optica.intensidadBorde(0.0), 1e-15)
        assertEquals(ref.BORDE_FRESNEL[2], Optica.intensidadBorde(-1.0), 1e-13)
        assertEquals(ref.BORDE_FRESNEL[4], Optica.intensidadBorde(1.0), 1e-13)
        assertEquals(ref.BORDE_FRESNEL[5], Optica.intensidadBorde(2.0), 1e-13)
        val v = r.valor
        assertEquals(ref.BORDE_FRESNEL[0], v.vMaximo, 1e-9)
        assertEquals(ref.BORDE_FRESNEL[1], v.iMaximo, 1e-12)
        // en el plano: x = v·√(λz/2)
        assertEquals(ref.BORDE_FRESNEL[0] * sqrt(0.5 * 1000 / 2), v.xMaximo, 1e-7)
    }

    @Test
    fun `escala de las longitudes`() {
        CasosDeEscala.paraCadaEscala { e ->
            val s = exito(Optica.paraxial(elementos("lente ${10 * e}\nespacio ${3 * e}\nlente ${-25 * e}"), 40 * e, e)).valor
            val b = exito(Optica.paraxial(elementos("lente 10\nespacio 3\nlente -25"), 40.0, 1.0)).valor
            assertEquals(1.0, s.focal!! / (b.focal!! * e), 1e-12)
            assertEquals(1.0, s.imagen!! / (b.imagen!! * e), 1e-12)
            assertEquals(b.aumento!!, s.aumento!!, 1e-12)
            val f = exito(Optica.fraunhofer(TipoAbertura.RENDIJA, 5 * e, 0.0, 1, 0.5 * e, 30.0)).valor
            assertEquals(5, f.minimos.size)
        }
    }

    @Test
    fun `lectura y errores`() {
        val l = elementos("# un doblete\nLente 20\nespacio 2.5\ndioptrio 30 1.5 1\n")
        assertEquals(3, l.size)
        assertIs<ErrorNumerico.ParametroInvalido>(error(Optica.leer("prisma 3")))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Optica.leer("lente 0")))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Optica.leer("espacio -1")))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Optica.snell(doubleArrayOf(1.0), 10.0)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Optica.snell(doubleArrayOf(1.0, 1.5), 95.0)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Optica.fraunhofer(TipoAbertura.RENDIJA, 0.0, 0.0, 1, 0.5, 30.0)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Optica.fraunhoferAbertura(listOf(1.0 to 0.0), 0.5, 30.0, 1024)))
    }
}
