package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.common.ErrorNumerico
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Forma del árbol sintáctico: precedencia, asociatividad y multiplicación implícita (SPEC §3). */
@RunWith(Parameterized::class)
class ParserArbolTest(private val texto: String, private val esperado: String) {
    @Test
    fun `el arbol tiene la forma esperada`() {
        val parseo = Parser.parsear(texto)
        val ok = assertIs<Parseo.Ok>(parseo, "no se pudo analizar «$texto»: $parseo")
        assertEquals(esperado, ok.sentencias.joinToString(" ; ") { it.sexpr() })
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun casos(): List<Array<Any>> = listOf(
            // precedencia y asociatividad de los operadores binarios
            "1+2*3" to "(+ 1 (* 2 3))",
            "(1+2)*3" to "(* (+ 1 2) 3)",
            "1-2-3" to "(- (- 1 2) 3)",
            "8/2/2" to "(/ (/ 8 2) 2)",
            "a/b*c" to "(* (/ a b) c)",
            "a*b/c" to "(/ (* a b) c)",
            "2^3^2" to "(^ 2 (^ 3 2))",
            "2^(1/2)" to "(^ 2 (/ 1 2))",
            "1/(2x)" to "(/ 1 (* 2 x))",
            // signos
            "-2^2" to "(neg (^ 2 2))",
            "(-2)^2" to "(^ (neg 2) 2)",
            "2^-2" to "(^ 2 (neg 2))",
            "2^-2^2" to "(^ 2 (neg (^ 2 2)))",
            "-2^-2" to "(neg (^ 2 (neg 2)))",
            "1+-2" to "(+ 1 (neg 2))",
            "2*-3" to "(* 2 (neg 3))",
            "- -2" to "(neg (neg 2))",
            "+2" to "(pos 2)",
            "7-+2" to "(- 7 (pos 2))",
            // factorial y porcentaje: postfijos, más fuertes que ^
            "5!" to "(! 5)",
            "-3!" to "(neg (! 3))",
            "2^3!" to "(^ 2 (! 3))",
            "2!^2" to "(^ (! 2) 2)",
            "3!!" to "(! (! 3))",
            "200*10%" to "(* 200 (% 10))",
            "50+10%" to "(+ 50 (% 10))",
            "(50+10)%" to "(% (+ 50 10))",
            // multiplicación implícita: misma precedencia que * y /
            "1/2x" to "(* (/ 1 2) x)",
            "2x" to "(* 2 x)",
            "2 x" to "(* 2 x)",
            "x y" to "(* x y)",
            "2x^2" to "(* 2 (^ x 2))",
            "2^3x" to "(* (^ 2 3) x)",
            "3sin(x)" to "(* 3 sin(x))",
            "2pi" to "(* 2 pi)",
            "2e" to "(* 2 e)",
            "2(3+4)" to "(* 2 (+ 3 4))",
            "2 (3)" to "(* 2 3)",
            "(a)(b)" to "(* a b)",
            "(a)b" to "(* a b)",
            "5!(2)" to "(* (! 5) 2)",
            "x(2)" to "x(2)", // ¿llamada o producto? lo decide la evaluación según el nombre
            "2 -3" to "(- 2 3)",
            "sin x" to "(* sin x)",
            // números
            "1e3" to "1e3",
            "2e+3" to "2e+3",
            "1.5E-3" to "1.5E-3",
            ".5" to ".5",
            "5." to "5.",
            "2e1x" to "(* 2e1 x)",
            "2 e1" to "(* 2 e1)",
            // llamadas
            "sin(2x)" to "sin((* 2 x))",
            "max(1,2,3)" to "max(1, 2, 3)",
            "max( 1 , 2 )" to "max(1, 2)",
            "f()" to "f()",
            "atan2(1,-1)" to "atan2(1, (neg 1))",
            "sin(cos(x))" to "sin(cos(x))",
            // símbolos del teclado
            "π" to "pi",
            "2×3" to "(* 2 3)",
            "6÷3" to "(/ 6 3)",
            "5−2" to "(- 5 2)",
            "2·3" to "(* 2 3)",
            // matrices, vectores e índices
            "[1,2,3]" to "[1, 2, 3]",
            "[1,2;3,4]" to "[1, 2; 3, 4]",
            "[[1,2],[3,4]]" to "[[1, 2], [3, 4]]",
            "[ [1, 2] , [3, 4] ]" to "[[1, 2], [3, 4]]",
            "[1;2;3]" to "[1; 2; 3]",
            "A[1,2]" to "A[1, 2]",
            "v[2]+1" to "(+ v[2] 1)",
            "2*v[2]" to "(* 2 v[2])",
            "f(x)[1]" to "f(x)[1]",
            "[10,20,30][2]" to "[10, 20, 30][2]",
            "A[i+1,j]" to "A[(+ i 1), j]",
            // nombres
            "Ans*2" to "(* Ans 2)",
            "e1+e2" to "(+ e1 e2)",
            // sentencias
            "a = 3" to "a = 3",
            "a=3; b=a^2+1" to "a = 3 ; b = (+ (^ a 2) 1)",
            "a=3;" to "a = 3",
            "f(x) = x^2+1" to "f(x) = (+ (^ x 2) 1)",
            "g(x,y,a)=a*x*y" to "g(x, y, a) = (* (* a x) y)",
            "f(x)=x^2+1; f(3)" to "f(x) = (+ (^ x 2) 1) ; f(3)",
        ).map { arrayOf<Any>(it.first, it.second) }
    }
}

/** Errores de sintaxis: el mensaje está en español y la posición (desde 0) señala el carácter responsable. */
@RunWith(Parameterized::class)
class ParserErroresTest(private val texto: String, private val posicion: Int, private val fragmento: String) {
    @Test
    fun `el error de sintaxis apunta al caracter responsable`() {
        val parseo = Parser.parsear(texto)
        val error = assertIs<Parseo.Error>(parseo, "«$texto» debería ser un error de sintaxis").error
        assertEquals(posicion, error.posicion, "posición del error en «$texto»: ${error.mensaje}")
        assertTrue(fragmento in error.mensaje, "el mensaje «${error.mensaje}» debería contener «$fragmento»")
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun casos(): List<Array<Any>> = listOf(
            Triple("", 0, "vacía"),
            Triple("   ", 3, "vacía"),
            Triple("2+", 2, "operando"),
            Triple("2 +  ", 5, "operando"),
            Triple("2 ^", 3, "operando"),
            Triple("x=", 2, "operando"),
            Triple("a = ", 4, "operando"),
            Triple("f(x)=", 5, "operando"),
            Triple("1e+", 3, "operando"),
            Triple("(", 1, "operando"),
            Triple("sin(", 4, "operando"),
            Triple("sin(2,", 6, "operando"),
            Triple("2+*3", 2, "«*»"),
            Triple("*3", 0, "«*»"),
            Triple("^2", 0, "«^»"),
            Triple("!5", 0, "«!»"),
            Triple("%", 0, "«%»"),
            Triple("= 3", 0, "«=»"),
            Triple("a = b = 3", 6, "«=»"),
            Triple(")", 0, "«)»"),
            Triple("()", 1, "«)»"),
            Triple("2+3)", 3, "«)»"),
            Triple("f(x,)", 4, "«)»"),
            Triple("f(,1)", 2, "«,»"),
            Triple("1 + (2 * (3 - ))", 14, "«)»"),
            Triple("(2+3", 0, "no se cierra"),
            Triple("f(x", 1, "no se cierra"),
            Triple("[1,2", 0, "corchete"),
            Triple("a[1", 1, "corchete"),
            Triple("[]", 1, "«]»"),
            Triple("a[]", 2, "«]»"),
            Triple("[1,;2]", 3, "«;»"),
            Triple("[1,2;3]", 5, "filas"),
            Triple(";a", 0, "«;»"),
            Triple("a;;b", 2, "«;»"),
            Triple("a=3;;", 4, "«;»"),
            Triple("(1;2)", 2, "«;»"),
            Triple("2 3", 2, "falta un operador"),
            Triple("2 3 4", 2, "falta un operador"),
            Triple("2(3)4", 4, "falta un operador"),
            Triple("(2)3", 3, "falta un operador"),
            Triple("max(1 2)", 6, "falta un operador"),
            Triple("2[1]", 1, "falta un operador"),
            Triple("x [1]", 2, "falta un operador"),
            Triple("2@3", 1, "no reconocido"),
            Triple("2 + $", 4, "no reconocido"),
            Triple("2 ¿ 3", 2, "no reconocido"),
            Triple("'x'", 0, "no reconocido"),
            Triple("x := 3", 2, "no reconocido"),
            Triple("1..2", 0, "número"),
            Triple("1.2.3", 0, "número"),
            Triple("1e999", 0, "rango"),
            Triple("2 = 3", 2, "asignar"),
            Triple("3a = 2", 3, "asignar"),
            Triple("a b = 3", 4, "asignar"),
            Triple("f(2) = 3", 2, "parámetro"),
            Triple("f(x,x)=x", 4, "repetido"),
        ).map { arrayOf<Any>(it.first, it.second, it.third) }
    }
}

class ParserLimitesTest {
    private fun error(texto: String) = assertIs<Parseo.Error>(Parser.parsear(texto)).error

    @Test
    fun `150 parentesis anidados se aceptan`() {
        assertIs<Parseo.Ok>(Parser.parsear("(".repeat(150) + "1" + ")".repeat(150)))
    }

    @Test
    fun `300 parentesis anidados se rechazan en el 201 (limite de profundidad)`() {
        val e = error("(".repeat(300) + "1" + ")".repeat(300))
        assertEquals(200, e.posicion)
        assertTrue("anidada" in e.mensaje, e.mensaje)
    }

    @Test
    fun `una cadena de signos menos tambien tiene limite de profundidad`() {
        val e = error("-".repeat(300) + "1")
        assertEquals(200, e.posicion)
        assertTrue("anidada" in e.mensaje, e.mensaje)
    }

    @Test
    fun `una cadena de potencias tambien tiene limite de profundidad`() {
        val e = error("2" + "^2".repeat(300))
        assertTrue("anidada" in e.mensaje, e.mensaje)
    }

    @Test
    fun `llamadas anidadas y corchetes anidados cuentan para la profundidad`() {
        assertTrue("anidada" in error("sin(".repeat(300) + "1" + ")".repeat(300)).mensaje)
        assertTrue("anidada" in error("[".repeat(300) + "1" + "]".repeat(300)).mensaje)
    }

    @Test
    fun `un texto de mas de 10000 caracteres se rechaza`() {
        val e = error("1".repeat(10_001))
        assertEquals(10_000, e.posicion)
        assertTrue("larga" in e.mensaje, e.mensaje)
        assertIs<Parseo.Ok>(Parser.parsear("1" + " ".repeat(9_999)), "10000 caracteres exactos sí caben")
    }

    @Test
    fun `una suma plana de 4000 terminos se acepta (el arbol es profundo pero no hay recursion)`() {
        assertIs<Parseo.Ok>(Parser.parsear("1+".repeat(4000) + "1"))
    }

    @Test
    fun `el analizador devuelve siempre ExpresionInvalida`() {
        assertIs<ErrorNumerico.ExpresionInvalida>(error("2+"))
    }
}
