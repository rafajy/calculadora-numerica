package es.rafael.calcnumerica.core.expr

import java.lang.Math
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Exacto
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.testutil.assertEnUlps
import kotlin.math.PI
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** SPEC §3: valores exactos «demostrables en el AST»; PROHIBIDO redondear a 0 «porque es pequeño». */
class ExactosEnLenguajeTest {
    private val i = Interprete()

    private fun esc(texto: String) = assertIs<Valor.Escalar>(i.valor(texto), texto)

    private fun assertExacto(valor: Double, exacto: Exacto?, texto: String) {
        val v = esc(texto)
        assertEnUlps(valor, v.valor, 0, mensaje = texto)
        assertEquals(exacto, v.exacto, "etiqueta de $texto")
    }

    @Test
    fun `los ceros exactos de la trigonometria`() {
        assertExacto(0.0, Exacto.CERO, "sin(pi)")
        assertExacto(0.0, Exacto.CERO, "sin(2pi)")
        assertExacto(0.0, Exacto.CERO, "sin(2*pi)")
        assertExacto(0.0, Exacto.CERO, "cos(pi/2)")
        assertExacto(0.0, Exacto.CERO, "cos(3*pi/2)")
        assertExacto(0.0, Exacto.CERO, "sin(0)")
        assertExacto(-1.0, Exacto.Racional(-1, 1), "cos(pi)")
        assertExacto(1.0, Exacto.UNO, "cos(2pi)")
        assertExacto(1.0, Exacto.UNO, "sin(pi/2)")
        assertExacto(0.0, Exacto.CERO, "tan(pi)")
    }

    @Test
    fun `valores racionales de seno, coseno y tangente`() {
        assertExacto(0.5, Exacto.Racional(1, 2), "sin(pi/6)")
        assertExacto(0.5, Exacto.Racional(1, 2), "cos(pi/3)")
        assertExacto(-0.5, Exacto.Racional(-1, 2), "sin(-pi/6)")
        assertExacto(1.0, Exacto.UNO, "tan(pi/4)")
        assertExacto(-1.0, Exacto.Racional(-1, 1), "tan(3*pi/4)")
        assertExacto(1.0, Exacto.UNO, "sin(pi/6)*2")
        assertExacto(0.5, Exacto.Racional(1, 2), "sin(pi*0.5/3)")
    }

    @Test
    fun `valores irracionales exactos de los multiplos de pi sobre 12 (redondeados una sola vez)`() {
        assertExacto(0.7071067811865476, null, "sin(pi/4)")
        assertExacto(0.8660254037844386, null, "sin(pi/3)")
        assertExacto(0.25881904510252074, null, "sin(pi/12)")
        assertExacto(0.25881904510252074, null, "cos(5*pi/12)")
        assertExacto(0.9659258262890683, null, "cos(pi/12)")
        assertExacto(0.2679491924311227, null, "tan(pi/12)")
        assertExacto(3.732050807568877, null, "tan(5*pi/12)")
    }

    @Test
    fun `tan en un polo es un error`() {
        for (t in listOf("tan(pi/2)", "tan(-pi/2)", "tan(3*pi/2)", "tan(5*pi/2)")) {
            val e = assertIs<ErrorNumerico.EvaluacionFallida>(i.error(t), t)
            assertTrue("polo" in e.mensaje, e.mensaje)
        }
        assertIs<Valor.Escalar>(i.valor("tan(1.5707963267948966)"), "con el double suelto no es un polo: vale 1,6e16")
    }

    @Test
    fun `sin la etiqueta exacta se usa IEEE y nunca se redondea a cero`() {
        assertEnUlps(1e-20, i.escalar("sin(1e-20)"), 0, "sin(1e-20) = 1e-20")
        assertEnUlps(6.123233995736766e-17, i.escalar("cos(1.5707963267948966)"), 0)
        assertEnUlps(1.2246467991473532e-16, i.escalar("sin(3.141592653589793)"), 0)
        i.valor("x=3.141592653589793")
        assertEnUlps(1.2246467991473532e-16, i.escalar("sin(x)"), 0)
        assertEnUlps(1.2246467991473532e-16, i.escalar("sin(pi*pi/pi)"), 0, "π·π/π no es una etiqueta (π² no es un múltiplo racional de π)")
        assertEnUlps(1e-300, i.escalar("sin(1e-300)"), 0)
    }

    @Test
    fun `la exactitud se propaga por variables, funciones, Ans y valores guardados`() {
        i.valor("a=pi/2")
        assertEquals(0.0, i.escalar("cos(a)"))
        i.valor("f(x)=sin(x)")
        assertEquals(0.0, i.escalar("f(pi)"))
        assertEquals(0.5, i.escalar("f(pi/6)"))
        i.valor("pi/2")
        assertEquals(0.0, i.escalar("cos(Ans)"))
        i.valor("pi/3")
        assertNull(i.contexto.definirConstante("p", assertIs<Valor.Escalar>(i.contexto.ans)))
        assertEquals(0.5, i.escalar("cos(p)"), "«Guardar en variable» conserva la etiqueta")
        i.valor("b=2*a") // b = π, viva
        assertEquals(0.0, i.escalar("sin(b)"))
        i.valor("r = Ans*2") // instantánea que depende de Ans
        assertEquals(0.0, i.escalar("sin(Ans)"))
    }

    @Test
    fun `la etiqueta no altera ni la aritmetica ni su redondeo`() {
        val v = esc("0.1+0.2")
        assertEquals(0.30000000000000004, v.valor)
        assertEquals(Exacto.Racional(3, 10), v.exacto, "la etiqueta es exacta aunque el double no lo sea")
        assertEquals(1.0, esc("1/3*3").valor)
        assertEquals(PI / 3, esc("pi/3").valor, "el valor de π/3 sigue siendo el IEEE de Math.PI/3")
        assertEquals(Exacto.MultiploDePi(1, 3), esc("pi/3").exacto)
        assertEquals(Exacto.MultiploDePi(2, 1), esc("2pi").exacto)
        assertEquals(Exacto.MultiploDePi(1, 2), esc("pi*0.5").exacto)
        assertEquals(Exacto.Racional(-7, 2), esc("-3.5").exacto)
        assertEquals(Exacto.Racional(1, 100), esc("1%").exacto)
        assertNull(esc("pi*pi").exacto)
        assertNull(esc("pi+1").exacto)
        assertNull(esc("sqrt(2)").exacto)
    }

    @Test
    fun `funciones inversas con valores exactos`() {
        assertExacto(0.7853981633974483, Exacto.MultiploDePi(1, 4), "atan(1)")
        assertExacto(-0.7853981633974483, Exacto.MultiploDePi(-1, 4), "atan(-1)")
        assertExacto(0.0, Exacto.CERO, "atan(0)")
        assertExacto(0.5235987755982989, Exacto.MultiploDePi(1, 6), "asin(0.5)")
        assertExacto(1.5707963267948966, Exacto.MultiploDePi(1, 2), "asin(1)")
        assertExacto(-0.5235987755982989, Exacto.MultiploDePi(-1, 6), "asin(-0.5)")
        assertExacto(1.0471975511965979, Exacto.MultiploDePi(1, 3), "acos(0.5)")
        assertExacto(2.0943951023931957, Exacto.MultiploDePi(2, 3), "acos(-0.5)")
        assertExacto(3.141592653589793, Exacto.PI, "acos(-1)")
        assertExacto(1.5707963267948966, Exacto.MultiploDePi(1, 2), "acos(0)")
        assertExacto(0.0, Exacto.CERO, "acos(1)")
        assertExacto(3.141592653589793, Exacto.PI, "4*atan(1)")
        assertExacto(0.7853981633974483, Exacto.MultiploDePi(1, 4), "atan2(1,1)")
        assertExacto(2.356194490192345, Exacto.MultiploDePi(3, 4), "atan2(1,-1)")
        assertExacto(-1.5707963267948966, Exacto.MultiploDePi(-1, 2), "atan2(-3,0)")
        assertExacto(3.141592653589793, Exacto.PI, "atan2(0,-2)")
        assertExacto(0.0, Exacto.CERO, "atan2(0,2)")
        assertEnUlps(0.4636476090008061, i.escalar("atan(0.5)"), 1)
    }

    @Test
    fun `conversion entre radianes y grados con valores exactos`() {
        assertExacto(180.0, Exacto.Racional(180, 1), "deg(pi)")
        assertExacto(30.0, Exacto.Racional(30, 1), "deg(pi/6)")
        assertExacto(90.0, Exacto.Racional(90, 1), "deg(pi/2)")
        assertExacto(3.141592653589793, Exacto.PI, "rad(180)")
        assertExacto(0.5235987755982989, Exacto.MultiploDePi(1, 6), "rad(30)")
        assertEnUlps(57.29577951308232, i.escalar("deg(1)"), 1)
        assertEnUlps(0.017453292519943295, i.escalar("rad(1)"), 1)
    }

    @Test
    fun `abs, floor, ceil, trunc, round y max min conservan lo exacto cuando pueden`() {
        assertExacto(1.5707963267948966, Exacto.MultiploDePi(1, 2), "abs(-pi/2)")
        assertExacto(5.0, Exacto.Racional(5, 1), "floor(5.7)")
        assertExacto(-6.0, Exacto.Racional(-6, 1), "floor(-5.1)")
        assertExacto(6.0, Exacto.Racional(6, 1), "ceil(5.1)")
        assertExacto(-5.0, Exacto.Racional(-5, 1), "trunc(-5.9)")
        assertExacto(3.0, Exacto.Racional(3, 1), "round(2.5)")
        assertExacto(-3.0, Exacto.Racional(-3, 1), "round(-2.5)")
        assertExacto(0.0, Exacto.CERO, "round(0.49999999999999994)")
        assertExacto(PI / 6, Exacto.MultiploDePi(1, 6), "max(pi/6, 0.25)") // el valor es el IEEE de Math.PI/6: la etiqueta no lo cambia
        assertExacto(0.25, Exacto.Racional(1, 4), "min(pi/6, 0.25)")
        assertExacto(0.0, Exacto.CERO, "sin(floor(7.9)*pi/7)")
    }

    @Test
    fun `raiz cuadrada de racionales que son cuadrados perfectos es exacta`() {
        assertExacto(2.0, Exacto.Racional(2, 1), "sqrt(4)")
        assertExacto(0.5, Exacto.Racional(1, 2), "sqrt(0.25)")
        assertExacto(1.5, Exacto.Racional(3, 2), "sqrt(2.25)")
        assertNull(esc("sqrt(2)").exacto)
        assertNull(esc("sqrt(0.5)").exacto)
        assertExacto(0.0, Exacto.CERO, "sin(sqrt(4)*pi/2)*sqrt(9)".replace("sqrt(4)*pi/2", "sqrt(4)*pi"))
    }

    @Test
    fun `los desbordamientos de Long pierden la etiqueta pero no el valor`() {
        val v = esc("1e18*10")
        assertEquals(1e19, v.valor)
        assertNull(v.exacto)
        assertEquals(9223372036854775807.0, esc("9223372036854775807").valor)
        assertEquals(Exacto.Racional(Long.MAX_VALUE, 1), esc("9223372036854775807").exacto)
        assertNull(esc("9223372036854775807+1").exacto)
    }
}
