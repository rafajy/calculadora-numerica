package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.common.ErrorNumerico
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class AnaliticidadTest {
    private fun informe(texto: String, vararg variables: String, contexto: Contexto = Contexto()): InformeAnaliticidad =
        (Analiticidad.analizar(texto, variables.toList(), contexto) as Analizado.Ok).valor

    /** La lista literal de SPEC §3. */
    private val funcionesDeSpec = ("abs acos acosh arg asin asinh atan atan2 atanh cbrt ceil cond conj cos cosh det " +
        "deg exp fact floor hypot im ln log log2 matnorm max min mod nCr nPr pow rad rank re rem root " +
        "round sign sin sinh sqrt tan tanh trace trunc").split(" ")

    @Test
    fun `la lista de SPEC tiene 46 funciones y estan todas en el lenguaje`() {
        assertEquals(46, funcionesDeSpec.size)
        assertEquals(funcionesDeSpec.toSet(), Funciones.nombres() - Funciones.AMPLIACIONES, "sobran o faltan funciones respecto a SPEC §3")
    }

    @Test
    fun `cada funcion esta clasificada exactamente una vez`() {
        val clases = listOf(Analiticidad.ANALITICAS, Analiticidad.NO_ANALITICAS, Analiticidad.DE_MATRICES)
        for (nombre in funcionesDeSpec + Funciones.AMPLIACIONES) {
            assertEquals(1, clases.count { nombre in it }, "«$nombre» debe estar en una sola clase de analiticidad")
        }
        assertEquals(Funciones.nombres(), clases.flatten().toSet(), "alguna clase contiene un nombre que no es una función")
        assertTrue(Analiticidad.CON_CORTES.all { it in Analiticidad.ANALITICAS })
    }

    @Test
    fun `las expresiones analiticas se aceptan`() {
        for (t in listOf("x^2+3x-1", "sin(x)*exp(x)/(1+x^2)", "atan(x)+cosh(x)", "x^3", "x^-2", "deg(x)+rad(x)", "2x%", "e^x", "tanh(asinh(x))")) {
            val r = informe(t, "x")
            assertTrue(r.analitica, "«$t» debería ser analítica: ${r.noAnaliticas}")
        }
    }

    @Test
    fun `las funciones no holomorfas se rechazan con su nombre`() {
        for ((t, culpable) in listOf(
            "abs(x)" to "abs", "x+sign(x)" to "sign", "floor(x)" to "floor", "ceil(x)" to "ceil", "round(x)" to "round", "trunc(x)" to "trunc",
            "mod(x,2)" to "mod", "rem(x,2)" to "rem", "max(x,1)" to "max", "min(x,1)" to "min", "hypot(x,1)" to "hypot",
            "atan2(x,1)" to "atan2", "re(x)" to "re", "im(x)" to "im", "conj(x)" to "conj", "arg(x)" to "arg", "fact(x)" to "fact",
            "nCr(x,2)" to "nCr", "nPr(x,2)" to "nPr", "x!" to "!", "det(x)" to "det",
        )) {
            val r = informe(t, "x")
            assertTrue(!r.analitica && culpable in r.noAnaliticas, "«$t» debería rechazarse por «$culpable»: ${r.noAnaliticas}")
        }
    }

    @Test
    fun `lo no analitico enterrado en funciones de usuario y en anidamientos tambien se detecta`() {
        val i = Interprete()
        i.valor("g(t)=abs(t)+1; h(t)=g(t)*2; k(t)=sin(t)")
        assertEquals(listOf("abs"), informe("h(x)+1", "x", contexto = i.contexto).noAnaliticas)
        assertTrue(informe("k(x)*k(x)", "x", contexto = i.contexto).analitica)
        assertEquals(listOf("floor"), informe("sin(cos(exp(floor(x))))", "x").noAnaliticas)
        assertEquals(listOf("abs", "max"), informe("max(abs(x), 3)", "x").noAnaliticas.sorted().let { listOf(it[0], it[1]) })
        assertTrue(Analiticidad.analizarFuncion("h", i.contexto).let { (it as Analizado.Ok).valor.noAnaliticas == listOf("abs") })
    }

    @Test
    fun `los cortes de rama se senalan pero no impiden la analiticidad`() {
        val r = informe("sqrt(x)+ln(x)+x^0.5+asin(x)", "x")
        assertTrue(r.analitica)
        assertEquals(setOf("sqrt", "ln", "^", "asin"), r.conCortes.toSet())
        assertTrue(informe("x^2+x^3", "x").conCortes.isEmpty(), "los exponentes enteros no tienen corte")
        assertEquals(listOf("^"), informe("x^y", "x", "y").conCortes)
    }

    @Test
    fun `los errores de analisis son tipados`() {
        assertIs<ErrorNumerico.ExpresionInvalida>((Analiticidad.analizar("1+", listOf("x")) as Analizado.Error).error)
        assertIs<ErrorNumerico.ExpresionInvalida>((Analiticidad.analizar("a=1", listOf("x")) as Analizado.Error).error)
        assertIs<ErrorNumerico.NombreNoDefinido>((Analiticidad.analizarFuncion("nada", Contexto()) as Analizado.Error).error)
    }
}
