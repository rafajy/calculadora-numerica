package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.common.Exacto
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.testutil.ReferenciasTablaExacta
import es.rafael.calcnumerica.core.testutil.assertEnUlps
import kotlin.math.PI
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** SPEC §3: «Radianes o grados». En grados los múltiplos de 15° también son exactos. */
class ModoAnguloTest {
    private val i = Interprete().also { it.contexto.modoAngulo = ModoAngulo.GRADOS }

    private fun esc(texto: String) = assertIs<Valor.Escalar>(i.valor(texto), texto)

    @Test
    fun `el modo por defecto es radianes y se puede cambiar`() {
        val nuevo = Interprete()
        assertEquals(ModoAngulo.RADIANES, nuevo.contexto.modoAngulo)
        assertEnUlps(-0.9880316240928618, nuevo.escalar("sin(30)"), 0)
        nuevo.contexto.modoAngulo = ModoAngulo.GRADOS
        assertEquals(0.5, nuevo.escalar("sin(30)"))
        nuevo.contexto.modoAngulo = ModoAngulo.RADIANES
        assertEnUlps(-0.9880316240928618, nuevo.escalar("sin(30)"), 0)
    }

    @Test
    fun `trigonometria exacta en grados`() {
        assertEquals(Valor.Escalar(0.5, Exacto.Racional(1, 2)), i.valor("sin(30)"))
        assertEquals(Valor.Escalar(0.5, Exacto.Racional(1, 2)), i.valor("cos(60)"))
        assertEquals(Valor.Escalar(1.0, Exacto.UNO), i.valor("sin(90)"))
        assertEquals(Valor.Escalar(0.0, Exacto.CERO), i.valor("cos(90)"))
        assertEquals(Valor.Escalar(0.0, Exacto.CERO), i.valor("sin(180)"), "en IEEE sería 1,2e-16")
        assertEquals(Valor.Escalar(0.0, Exacto.CERO), i.valor("sin(360)"))
        assertEquals(Valor.Escalar(-1.0, Exacto.Racional(-1, 1)), i.valor("cos(180)"))
        assertEquals(Valor.Escalar(1.0, Exacto.UNO), i.valor("tan(45)"))
        assertEnUlps(0.25881904510252074, i.escalar("sin(15)"), 0)
        assertEnUlps(0.7071067811865476, i.escalar("sin(45)"), 0)
        assertEnUlps(0.8660254037844386, i.escalar("cos(30)"), 0)
        assertEnUlps(3.732050807568877, i.escalar("tan(75)"), 0)
        assertEquals(0.5, i.escalar("sin(30+360)"))
        assertEquals(0.5, i.escalar("sin(-210)"), "sin(−210°) = sin(150°) = 1/2")
    }

    @Test
    fun `tan(90) es un polo tambien en grados`() {
        val e = assertIs<es.rafael.calcnumerica.core.common.ErrorNumerico.EvaluacionFallida>(i.error("tan(90)"))
        assertTrue("polo" in e.mensaje, e.mensaje)
        assertIs<Valor.Escalar>(i.valor("tan(89.9999)"))
    }

    @Test
    fun `angulos que no son multiplos de 15 grados usan IEEE con la conversion a radianes`() {
        assertEnUlps(0.008726535498373935, i.escalar("sin(0.5)"), 4)
        assertEnUlps(0.17364817766693036, i.escalar("sin(10)"), 4)
        assertEnUlps(0.9998476951563913, i.escalar("cos(1)"), 4)
        assertEnUlps(0.17632698070846498, i.escalar("tan(10)"), 4)
    }

    @Test
    fun `inversas devuelven el angulo en grados, exactos cuando se puede`() {
        assertEquals(Valor.Escalar(30.0, Exacto.Racional(30, 1)), i.valor("asin(0.5)"))
        assertEquals(Valor.Escalar(60.0, Exacto.Racional(60, 1)), i.valor("acos(0.5)"))
        assertEquals(Valor.Escalar(45.0, Exacto.Racional(45, 1)), i.valor("atan(1)"))
        assertEquals(Valor.Escalar(90.0, Exacto.Racional(90, 1)), i.valor("asin(1)"))
        assertEquals(Valor.Escalar(180.0, Exacto.Racional(180, 1)), i.valor("acos(-1)"))
        assertEquals(Valor.Escalar(120.0, Exacto.Racional(120, 1)), i.valor("acos(-0.5)"))
        assertEquals(Valor.Escalar(45.0, Exacto.Racional(45, 1)), i.valor("atan2(1,1)"))
        assertEquals(Valor.Escalar(90.0, Exacto.Racional(90, 1)), i.valor("atan2(1,0)"))
        assertEquals(Valor.Escalar(-135.0, Exacto.Racional(-135, 1)), i.valor("atan2(-1,-1)"))
        assertEquals(Valor.Escalar(180.0, Exacto.Racional(180, 1)), i.valor("arg(-1)"))
        assertEquals(Valor.Escalar(90.0, Exacto.Racional(90, 1)), i.valor("arg(i)"))
        assertEquals(Valor.Escalar(45.0, Exacto.Racional(45, 1)), i.valor("arg(1+i)"))
        assertEnUlps(26.56505117707799, i.escalar("atan(0.5)"), 4)
    }

    @Test
    fun `lo que no es un angulo no cambia con el modo`() {
        assertEnUlps(1.1752011936438014, i.escalar("sinh(1)"), 1)
        assertEnUlps(1.5430806348152437, i.escalar("cosh(1)"), 1)
        assertEquals(180.0, i.escalar("deg(pi)"))
        assertEnUlps(PI, i.escalar("rad(180)"), 0)
        assertEnUlps(0.8813735870195429, i.escalar("asinh(1)"), 1)
        assertEquals(0.0 to PI, i.valor("ln(-1)").partes(), "la parte imaginaria de ln(−1) es π radianes, no un ángulo en grados")
    }

    @Test
    fun `el modo lo lee quien evalua en ese momento, las funciones y las variables vivas`() {
        val nuevo = Interprete()
        nuevo.valor("f(x)=sin(x); a=sin(30)")
        assertEnUlps(-0.9880316240928618, nuevo.escalar("f(30)"), 0)
        assertEnUlps(-0.9880316240928618, nuevo.escalar("a"), 0)
        nuevo.contexto.modoAngulo = ModoAngulo.GRADOS
        assertEquals(0.5, nuevo.escalar("f(30)"))
        assertEquals(0.5, nuevo.escalar("a"), "una variable viva se recalcula con el modo actual")
    }

    @Test
    fun `complejos en grados escalan las dos partes y la ida y vuelta se conserva`() {
        val (re, im) = i.valor("asin(2)").partes()
        assertEnUlps(90.0, re, 4, "asin(2) = 90° + …i")
        assertEnUlps(1.3169578969248166 * (180.0 / PI), im, 4)
        val (r2, i2) = i.valor("sin(asin(2+i))").partes()
        assertEnUlps(2.0, r2, 16)
        assertEnUlps(1.0, i2, 16)
    }

    @Test
    fun `barrido de la tabla exacta en grados (mpmath), 15 grados por paso`() {
        for (f in ReferenciasTablaExacta.cargar()) {
            val grados = "(${f.k * 15})"
            assertEnUlps(f.sin, i.escalar("sin$grados"), 0, mensaje = "sin(${f.k * 15}°)")
            assertEnUlps(f.cos, i.escalar("cos$grados"), 0, mensaje = "cos(${f.k * 15}°)")
            if (f.tan != null) assertEnUlps(f.tan, i.escalar("tan$grados"), 0, mensaje = "tan(${f.k * 15}°)")
        }
    }

    @Test
    fun `barrido de la tabla exacta en radianes (mpmath), k pi sobre 12`() {
        val rad = Interprete()
        for (f in ReferenciasTablaExacta.cargar()) {
            val angulo = "(${f.k})*pi/12"
            assertEnUlps(f.sin, rad.escalar("sin($angulo)"), 0, mensaje = "sin(${f.k}π/12)")
            assertEnUlps(f.cos, rad.escalar("cos($angulo)"), 0, mensaje = "cos(${f.k}π/12)")
            if (f.tan != null) assertEnUlps(f.tan, rad.escalar("tan($angulo)"), 0, mensaje = "tan(${f.k}π/12)")
        }
    }
}
