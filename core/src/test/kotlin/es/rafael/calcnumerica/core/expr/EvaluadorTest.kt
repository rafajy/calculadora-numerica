package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.testutil.assertEnUlps
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import kotlin.math.E
import kotlin.math.PI
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

internal fun Interprete.valor(texto: String): Valor {
    val r = ejecutar(texto)
    return assertIs<Resultado.Exito<Valor>>(r, "«$texto» debería evaluarse bien pero dio: $r").valor
}

internal fun Interprete.escalar(texto: String): Double = assertIs<Valor.Escalar>(valor(texto), "«$texto»").valor

internal fun Interprete.error(texto: String): ErrorNumerico =
    assertIs<Resultado.Fallo>(ejecutar(texto), "«$texto» debería fallar").error

internal fun vector(vararg x: Double) = Valor.Vector(x)
internal fun matriz(filas: Int, columnas: Int, vararg x: Double) = Valor.Matriz(filas, columnas, x)

/**
 * Valores de expresiones. El tercer dato es la tolerancia en ulps: 0 = bit a bit.
 * Las referencias de funciones elementales están en funciones.csv (mpmath).
 */
@RunWith(Parameterized::class)
class EvaluadorValoresTest(private val texto: String, private val esperado: Double, private val ulps: Int) {
    @Test
    fun `se evalua al valor de referencia`() {
        assertEnUlps(esperado, Interprete().escalar(texto), ulps, mensaje = texto)
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun casos(): List<Array<Any>> = listOf(
            // aritmética y precedencia
            Triple("1+2*3", 7.0, 0), Triple("(1+2)*3", 9.0, 0), Triple("10-4-3", 3.0, 0),
            Triple("2^3^2", 512.0, 0), Triple("-2^2", -4.0, 0), Triple("(-2)^2", 4.0, 0),
            Triple("2^-1", 0.5, 0), Triple("2^-2^2", 0.0625, 0), Triple("-2^-2", -0.25, 0),
            Triple("8/2/2", 2.0, 0), Triple("8/2*4", 16.0, 0), Triple("2*3/4", 1.5, 0),
            Triple("7-+2", 5.0, 0), Triple("2(3+4)", 14.0, 0), Triple("(1+1)(2+2)", 8.0, 0),
            Triple("3*-2", -6.0, 0), Triple("--2", 2.0, 0), Triple("+-+2", -2.0, 0),
            Triple("0.1+0.2", 0.30000000000000004, 0), // IEEE puro: no se "arregla" nada en silencio
            Triple("1/3*3", 1.0, 0), Triple("2^10", 1024.0, 0), Triple("2^0.5", 1.4142135623730951, 1),
            Triple("10^-2", 0.01, 1), Triple("sqrt(2)^2", 2.0000000000000004, 0),
            // factorial y porcentaje
            Triple("5!", 120.0, 0), Triple("0!", 1.0, 0), Triple("10!", 3628800.0, 0),
            Triple("3!!", 720.0, 0), Triple("-3!", -6.0, 0), Triple("2^3!", 64.0, 0),
            Triple("2!^2", 4.0, 0), Triple("4!/3!", 4.0, 0), Triple("20!", 2432902008176640000.0, 0),
            Triple("170!", 7.257415615307999E306, 0),
            Triple("200*10%", 20.0, 0), Triple("50+10%", 50.1, 0), Triple("10%", 0.1, 0),
            Triple("250%", 2.5, 0), Triple("(50+10)%", 0.6, 0), Triple("50%%", 0.005, 1),
            // números
            Triple("1e3", 1000.0, 0), Triple("2e3", 2000.0, 0), Triple("1.5e-3", 0.0015, 0),
            Triple("2E2", 200.0, 0), Triple(".5", 0.5, 0), Triple("5.", 5.0, 0),
            Triple("2e+3", 2000.0, 0), Triple("2e1", 20.0, 0), Triple("1e0", 1.0, 0),
            Triple("4.9e-324", Double.MIN_VALUE, 0), Triple("1.7976931348623157e308", Double.MAX_VALUE, 0),
            // constantes
            Triple("pi", PI, 0), Triple("π", PI, 0), Triple("e", E, 0), Triple("2pi", 2 * PI, 0),
            Triple("2e", 2 * E, 0), Triple("e^2", 7.38905609893065, 2), Triple("pi/2", PI / 2, 0),
            // funciones (el resto, en funciones.csv)
            Triple("abs(-3)", 3.0, 0), Triple("sqrt(16)", 4.0, 0), Triple("hypot(3,4)", 5.0, 0),
            Triple("atan2(1,1)", 0.7853981633974483, 1), Triple("root(27,3)", 3.0, 0),
            Triple("log(8,2)", 3.0, 0), Triple("log(100)", 2.0, 0), Triple("log2(8)", 3.0, 0),
            Triple("ln(e)", 1.0, 0), Triple("exp(0)", 1.0, 0), Triple("exp(1)", E, 1),
            Triple("mod(-7,3)", 2.0, 0), Triple("rem(-7,3)", -1.0, 0),
            Triple("mod(7,-3)", -2.0, 0), Triple("rem(7,-3)", 1.0, 0),
            Triple("round(2.5)", 3.0, 0), Triple("round(-2.5)", -3.0, 0), Triple("round(0.49999999999999994)", 0.0, 0),
            Triple("floor(-2.5)", -3.0, 0), Triple("ceil(-2.5)", -2.0, 0), Triple("trunc(-2.7)", -2.0, 0),
            Triple("sign(-5)", -1.0, 0), Triple("sign(0)", 0.0, 0), Triple("sign(3)", 1.0, 0),
            Triple("deg(pi)", 180.0, 1), Triple("rad(180)", PI, 1),
            Triple("pow(2,10)", 1024.0, 0), Triple("cbrt(27)", 3.0, 0), Triple("cbrt(-8)", -2.0, 0),
            Triple("fact(5)", 120.0, 0), Triple("nPr(10,3)", 720.0, 0), Triple("nCr(5,0)", 1.0, 0),
            Triple("nCr(5,5)", 1.0, 0), Triple("nPr(5,5)", 120.0, 0),
            Triple("nCr(60,30)", 118264581564861424.0, 0), // exacto con BigInteger y un solo redondeo
            Triple("max(1,5,3)", 5.0, 0), Triple("min(4,2,8)", 2.0, 0), Triple("max(-1)", -1.0, 0),
            Triple("max([1,9,3])", 9.0, 0), Triple("min([[5,2],[7,3]])", 2.0, 0),
            // índices
            Triple("[10,20,30][2]", 20.0, 0), Triple("[[1,2],[3,4]][2,1]", 3.0, 0),
            Triple("[[1,2],[3,4]][2,2]*2", 8.0, 0),
        ).map { arrayOf<Any>(it.first, it.second, it.third) }
    }
}

/** Errores al evaluar una expresión bien escrita: dominio, desbordamiento, tipos y tamaños. */
@RunWith(Parameterized::class)
class EvaluadorErroresTest(private val texto: String, private val posicion: Int, private val fragmento: String) {
    @Test
    fun `falla con un error tipado en espanol y con posicion`() {
        val e = assertIs<ErrorNumerico.EvaluacionFallida>(Interprete().error(texto), "«$texto»")
        assertEquals(posicion, e.posicion, "posición en «$texto»: ${e.mensaje}")
        assertTrue(fragmento in e.mensaje, "el mensaje «${e.mensaje}» debería contener «$fragmento»")
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun casos(): List<Array<Any>> = listOf(
            // división por cero
            Triple("1/0", 1, "división por cero"), Triple("0/0", 1, "división por cero"),
            Triple("1/(2-2)", 1, "división por cero"), Triple("0^-1", 1, "división por cero"),
            Triple("mod(5,0)", 0, "división por cero"), Triple("rem(5,0)", 0, "división por cero"),
            // fuera del dominio real
            Triple("ln(0)", 0, "ln"), Triple("ln(-1)", 0, "ln"), Triple("log(0)", 0, "log"), Triple("log(-5)", 0, "log"),
            Triple("log(8,1)", 0, "base"), Triple("log(8,-2)", 0, "base"), Triple("log(8,0)", 0, "base"),
            Triple("log2(0)", 0, "log2"), Triple("log2(-1)", 0, "log2"),
            Triple("sqrt(-1)", 0, "real"), Triple("sqrt(-4)", 0, "real"),
            Triple("asin(2)", 0, "asin"), Triple("acos(-1.5)", 0, "acos"), Triple("acosh(0.5)", 0, "acosh"),
            Triple("atanh(1)", 0, "atanh"), Triple("atanh(-1)", 0, "atanh"), Triple("atanh(2)", 0, "atanh"),
            Triple("root(4,0)", 0, "índice"), Triple("root(-4,2)", 0, "real"), Triple("root(-8,0.5)", 0, "real"),
            Triple("(-8)^(1/3)", 4, "real"),
            // factorial y combinatoria
            Triple("fact(-1)", 0, "factorial"), Triple("fact(2.5)", 0, "entero"), Triple("fact(171)", 0, "rango"),
            Triple("(-1)!", 4, "factorial"), Triple("2.5!", 3, "entero"), Triple("171!", 3, "rango"),
            Triple("nCr(5,6)", 0, "nCr"), Triple("nCr(5,-1)", 0, "nCr"), Triple("nCr(2.5,1)", 0, "entero"),
            Triple("nPr(3,5)", 0, "nPr"), Triple("nCr(1e6,5e5)", 0, "rango"),
            // desbordamiento: nunca un infinito en silencio
            Triple("10^400", 2, "rango"), Triple("exp(1000)", 0, "rango"), Triple("1e308*10", 5, "rango"),
            Triple("sinh(1000)", 0, "rango"), Triple("cosh(1000)", 0, "rango"),
            // aún sin soporte (las fases 1B y 6 los resuelven)
            Triple("i", 0, "complej"),
            Triple("det([[1,2],[3,4]])", 0, "aún no disponible"), Triple("rank([[1,2],[3,4]])", 0, "aún no disponible"),
            Triple("cond([[1,2],[3,4]])", 0, "aún no disponible"), Triple("matnorm([[1,2],[3,4]])", 0, "aún no disponible"),
            Triple("trace([[1,2],[3,4]])", 0, "aún no disponible"),
            // número de argumentos
            Triple("sin(1,2)", 0, "argumento"), Triple("atan2(1)", 0, "argumento"), Triple("max()", 0, "argumento"),
            Triple("log()", 0, "argumento"), Triple("round(1,2)", 0, "argumento"), Triple("cbrt()", 0, "argumento"),
            Triple("log(1,2,3)", 0, "argumento"),
            // función sin paréntesis
            Triple("sin", 0, "función"), Triple("sin x", 0, "función"),
            // tipos y tamaños
            Triple("[1,2]+1", 5, "vector"), Triple("1+[1,2]", 1, "vector"), Triple("[1,2]+[1,2,3]", 5, "tamaño"),
            Triple("[1,2]*[3,4]", 5, "vector"), Triple("1/[1,2]", 1, "vector"), Triple("[1,2]/[1,2]", 5, "vector"),
            Triple("sin([1,2])", 0, "número"), Triple("[1,2]^2", 5, "potencia"), Triple("2^[1,2]", 1, "potencia"),
            Triple("[1,2]!", 5, "factorial"), Triple("[1,2]%", 5, "porcentaje"),
            Triple("[[1,2],[3,4]]*[[1,2,3]]", 13, "tamaño"), Triple("[[1,2],[3,4]]^-1", 13, "inversa"),
            Triple("[[1,2],[3,4]]^0.5", 13, "entero"), Triple("[[1,2,3],[4,5,6]]^2", 17, "cuadrada"),
            // índices
            Triple("[1,2,3][0]", 7, "índice"), Triple("[1,2,3][4]", 7, "índice"), Triple("[1,2,3][1.5]", 7, "entero"),
            Triple("[1,2,3][1,1]", 7, "índice"), Triple("[[1,2],[3,4]][1]", 13, "dos índices"),
            Triple("[[1,2],[3,4]][3,1]", 13, "fuera"),
            // literales
            Triple("[[1,2],[3]]", 0, "filas"), Triple("[1,[2,3]]", 0, "todos"), Triple("[[1,2],3]", 0, "todos"),
            Triple("[[[1]]]", 0, "anid"),
        ).map { arrayOf<Any>(it.first, it.second, it.third) }
    }
}

class EvaluadorMatricesTest {
    private val i = Interprete()

    @Test
    fun `los literales construyen vectores y matrices`() {
        assertEquals(vector(1.0, 2.0, 3.0), i.valor("[1,2,3]"))
        assertEquals(matriz(2, 2, 1.0, 2.0, 3.0, 4.0), i.valor("[[1,2],[3,4]]"))
        assertEquals(matriz(2, 2, 1.0, 2.0, 3.0, 4.0), i.valor("[1,2;3,4]"))
        assertEquals(matriz(3, 1, 1.0, 2.0, 3.0), i.valor("[1;2;3]"), "una columna")
        assertEquals(matriz(1, 3, 1.0, 2.0, 3.0), i.valor("[[1,2,3]]"), "una fila")
        assertEquals(matriz(2, 2, 1.0, 2.0, 3.0, 4.0), i.valor("[ [1, 2] , [3, 4] ]"))
    }

    @Test
    fun `los elementos de un literal son expresiones`() {
        assertEquals(vector(2.0, 6.0, 0.5), i.valor("[1+1, 2*3, 1/2]"))
        assertEquals(matriz(1, 2, 4.0, 9.0), i.valor("[[2^2, 3^2]]"))
    }

    @Test
    fun `suma resta y producto por escalar`() {
        assertEquals(vector(4.0, 6.0), i.valor("[1,2]+[3,4]"))
        assertEquals(vector(-2.0, -3.0), i.valor("[1,2]-[3,5]"))
        assertEquals(vector(2.0, 4.0), i.valor("2*[1,2]"))
        assertEquals(vector(2.0, 4.0), i.valor("[1,2]*2"))
        assertEquals(vector(1.0, 2.0), i.valor("[2,4]/2"))
        assertEquals(vector(-1.0, -2.0), i.valor("-[1,2]"))
        assertEquals(matriz(2, 2, 2.0, 3.0, 4.0, 5.0), i.valor("[[1,2],[3,4]]+[[1,1],[1,1]]"))
    }

    @Test
    fun `producto de matrices y de matriz por vector`() {
        assertEquals(matriz(2, 2, 2.0, 1.0, 4.0, 3.0), i.valor("[[1,2],[3,4]]*[[0,1],[1,0]]"))
        assertEquals(matriz(2, 1, 5.0, 11.0), i.valor("[[1,2],[3,4]]*[[1],[2]]"))
        assertEquals(vector(17.0, 39.0), i.valor("[[1,2],[3,4]]*[5,6]"), "matriz por vector columna")
        assertEquals(matriz(2, 3, 1.0, 2.0, 3.0, 4.0, 5.0, 6.0), i.valor("[[1,2,3],[4,5,6]]*[[1,0,0],[0,1,0],[0,0,1]]"))
    }

    @Test
    fun `potencia entera de una matriz cuadrada`() {
        assertEquals(matriz(2, 2, 7.0, 10.0, 15.0, 22.0), i.valor("[[1,2],[3,4]]^2"))
        assertEquals(matriz(2, 2, 1.0, 0.0, 0.0, 1.0), i.valor("[[1,2],[3,4]]^0"), "A^0 es la identidad")
        assertEquals(matriz(2, 2, 1.0, 2.0, 3.0, 4.0), i.valor("[[1,2],[3,4]]^1"))
        assertEquals(matriz(2, 2, 37.0, 54.0, 81.0, 118.0), i.valor("[[1,2],[3,4]]^3"))
    }

    @Test
    fun `los vectores y matrices se pueden guardar en variables e indexar`() {
        i.valor("A = [[1,2],[3,4]]")
        i.valor("v = [10,20,30]")
        assertEquals(2.0, i.escalar("A[1,2]"))
        assertEquals(30.0, i.escalar("v[3]"))
        assertEquals(24.0, i.escalar("A[2,1]*A[2,2]*2"))
        assertEquals(matriz(2, 2, 2.0, 4.0, 6.0, 8.0), i.valor("2A"), "2A es 2*A")
        assertEquals(20.0, i.escalar("v[1+1]"))
    }

    @Test
    fun `indexar algo que no es vector ni matriz es un error`() {
        i.valor("a = 5")
        val e = assertIs<ErrorNumerico.EvaluacionFallida>(i.error("a[1]"))
        assertTrue("indexar" in e.mensaje, e.mensaje)
    }

    @Test
    fun `los resultados de vectores y matrices son finitos y se pueden reutilizar con Ans`() {
        i.valor("[1,2,3]")
        assertEquals(vector(2.0, 4.0, 6.0), i.valor("2*Ans"))
    }
}

class EvaluadorLimitesTest {
    @Test
    fun `una suma plana de 4000 terminos se evalua sin desbordar la pila`() {
        val r = Interprete().escalar("1+".repeat(4000) + "1")
        assertEquals(4001.0, r)
    }

    @Test
    fun `un producto plano largo tambien`() {
        assertEquals(1.0, Interprete().escalar("1*".repeat(4000) + "1"))
    }
}
