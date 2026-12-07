package es.rafael.calcnumerica.core.expr

import java.lang.Math
import es.rafael.calcnumerica.core.common.Exacto
import es.rafael.calcnumerica.core.testutil.ReferenciasTablaExacta
import es.rafael.calcnumerica.core.testutil.assertEnUlps
import kotlin.math.PI
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TablaExactaTest {
    @Test
    fun `seno, coseno y tangente de k·pi sobre 12 son el double correctamente redondeado (mpmath, 0 ulp)`() {
        val filas = ReferenciasTablaExacta.cargar()
        assertEquals(73, filas.size, "k de −24 a 48")
        for (f in filas) {
            assertEnUlps(f.sin, TablaExacta.sin(f.k.toLong()).valor, 0, mensaje = "sin(${f.k}π/12)")
            assertEnUlps(f.cos, TablaExacta.cos(f.k.toLong()).valor, 0, mensaje = "cos(${f.k}π/12)")
            val t = TablaExacta.tan(f.k.toLong())
            if (f.tan == null) assertNull(t, "tan(${f.k}π/12) es un polo") else assertEnUlps(f.tan, t!!.valor, 0, mensaje = "tan(${f.k}π/12)")
        }
    }

    @Test
    fun `no es una aproximacion de Math sino algo mejor en los multiplos de pi`() {
        // Math.sin(Math.PI) = 1.2246467991473532E-16 y Math.cos(Math.PI/2) = 6.123233995736766E-17
        assertEquals(0.0, TablaExacta.sin(12).valor)
        assertEquals(0.0, TablaExacta.cos(6).valor)
        assertEquals(0.0, TablaExacta.sin(24).valor)
        assertEquals(1.0, TablaExacta.cos(24).valor)
        assertEquals(-1.0, TablaExacta.cos(12).valor)
        assertEquals(0.5, TablaExacta.sin(2).valor)
        assertEquals(0.5, TablaExacta.cos(4).valor)
    }

    @Test
    fun `los valores racionales llevan su etiqueta y los irracionales no`() {
        val r = { n: Long, d: Long -> Exacto.Racional(n, d) }
        assertEquals(Exacto.CERO, TablaExacta.sin(0).exacto)
        assertEquals(r(1, 2), TablaExacta.sin(2).exacto)
        assertEquals(r(1, 2), TablaExacta.sin(10).exacto)
        assertEquals(r(-1, 2), TablaExacta.sin(14).exacto)
        assertEquals(Exacto.UNO, TablaExacta.sin(6).exacto)
        assertEquals(r(-1, 1), TablaExacta.sin(18).exacto)
        assertEquals(r(1, 2), TablaExacta.cos(4).exacto)
        assertEquals(r(-1, 2), TablaExacta.cos(8).exacto)
        assertEquals(Exacto.CERO, TablaExacta.cos(6).exacto)
        assertEquals(Exacto.UNO, TablaExacta.tan(3)!!.exacto)
        assertEquals(r(-1, 1), TablaExacta.tan(9)!!.exacto)
        assertEquals(Exacto.CERO, TablaExacta.tan(12)!!.exacto)
        for (k in listOf(1L, 3L, 4L, 5L, 7L)) assertNull(TablaExacta.sin(k).exacto, "sin(${k}π/12) es irracional")
        assertNull(TablaExacta.tan(2)!!.exacto, "tan(π/6) = √3/3 es irracional")
        assertNull(TablaExacta.tan(1)!!.exacto)
    }

    @Test
    fun `la tabla es periodica y la tangente tiene periodo pi`() {
        for (k in -30L..30L) {
            assertEquals(TablaExacta.sin(k), TablaExacta.sin(k + 24), "sin $k")
            assertEquals(TablaExacta.cos(k), TablaExacta.cos(k + 24), "cos $k")
            val t = TablaExacta.tan(k)
            if (t != null) assertEquals(t, TablaExacta.tan(k + 12), "tan $k")
        }
    }

    @Test
    fun `identidad pitagorica en todos los multiplos`() {
        for (k in 0L..23L) {
            val s = TablaExacta.sin(k).valor
            val c = TablaExacta.cos(k).valor
            assertTrue(Math.abs(s * s + c * c - 1.0) <= 4e-16, "k=$k: ${s * s + c * c}")
        }
    }

    @Test
    fun `un angulo es multiplo de pi sobre 12 solo si 12·p sobre q es entero`() {
        val casos = listOf(
            Exacto.MultiploDePi(1, 12) to 1L, Exacto.MultiploDePi(1, 6) to 2L, Exacto.MultiploDePi(1, 4) to 3L,
            Exacto.MultiploDePi(5, 12) to 5L, Exacto.MultiploDePi(1, 2) to 6L, Exacto.PI to 12L,
            Exacto.MultiploDePi(3, 2) to 18L, Exacto.MultiploDePi(-1, 4) to -3L, Exacto.MultiploDePi(13, 12) to 13L,
            Exacto.MultiploDePi(100, 1) to 1200L,
        )
        for ((e, k) in casos) assertEquals(k, TablaExacta.doceavos(e), e.aTexto())
        assertEquals(0L, TablaExacta.doceavos(Exacto.CERO), "el ángulo 0")
        for (e in listOf(Exacto.MultiploDePi(1, 5), Exacto.MultiploDePi(1, 24), Exacto.MultiploDePi(1, 7), Exacto.MultiploDePi(5, 24))) {
            assertNull(TablaExacta.doceavos(e), e.aTexto())
        }
        assertNull(TablaExacta.doceavos(Exacto.Racional(1, 2)), "un racional que no es 0 no es un ángulo exacto en radianes")
    }

    @Test
    fun `la tabla coincide con Math salvo por el error de redondeo de pi que Math arrastra`() {
        for (k in -48L..48L) {
            val angulo = k * PI / 12
            // Math.sin recibe el double más cercano a kπ/12, no kπ/12: su error crece con |ángulo| (≈ ε·|ángulo|)
            val cota = 2.3e-16 * (Math.abs(angulo) + 1.0)
            assertTrue(Math.abs(Math.sin(angulo) - TablaExacta.sin(k).valor) <= cota, "sin($k)")
            assertTrue(Math.abs(Math.cos(angulo) - TablaExacta.cos(k).valor) <= cota, "cos($k)")
        }
        assertNotNull(TablaExacta.tan(1))
    }
}
