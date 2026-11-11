package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Valor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TabuladasYFusionTest {
    private fun interpreteConTabulada(): Interprete = Interprete().also {
        assertNull(it.contexto.definirConstante("t", Valor.FuncionTabulada(doubleArrayOf(0.0, 1.0, 3.0), doubleArrayOf(0.0, 2.0, 3.0))))
    }

    // ---------- funciones tabuladas ----------

    @Test
    fun `interpolacion lineal por tramos (referencia del plan)`() {
        val t = Valor.FuncionTabulada(doubleArrayOf(0.0, 1.0, 3.0), doubleArrayOf(0.0, 2.0, 3.0))
        assertEquals(2.5, t.evaluar(2.0))
        assertEquals(1.0, t.evaluar(0.5))
        assertEquals(0.0, t.evaluar(0.0), "exacta en el nodo")
        assertEquals(3.0, t.evaluar(3.0))
        assertNull(t.evaluar(4.0))
        assertNull(t.evaluar(-1e-300))
        assertNull(t.evaluar(Double.NaN))
        assertNull(t.evaluar(Double.POSITIVE_INFINITY))
    }

    @Test
    fun `en el lenguaje t de 2 vale 2,5 y t de 4 da un error de dominio`() {
        val i = interpreteConTabulada()
        assertEquals(2.5, i.escalar("t(2)"))
        assertEquals(2.5 * 2 + 1, i.escalar("2*t(2)+1"))
        assertEquals(2.0, i.escalar("t(t(0.5)/2+0.5)"), "composición: t(0,5) = 1, t(1) = 2... t(1/2+0,5) = 2")
        val e = assertIs<ErrorNumerico.EvaluacionFallida>(i.error("t(4)"))
        assertTrue("fuera del dominio" in e.mensaje && "[0, 3]" in e.mensaje, e.mensaje)
        assertIs<ErrorNumerico.EvaluacionFallida>(i.error("t(1,2)"))
        assertIs<ErrorNumerico.EvaluacionFallida>(i.error("t(i)"))
        assertIs<ErrorNumerico.EvaluacionFallida>(i.error("t+1"))
        assertIs<Valor.FuncionTabulada>(i.valor("t"), "por sí sola se muestra")
    }

    @Test
    fun `una funcion de usuario puede usar una tabulada y el error se atribuye a la llamada`() {
        val i = interpreteConTabulada()
        i.definir("g(x)=t(x)*2")
        assertEquals(5.0, i.escalar("g(2)"))
        val e = assertIs<ErrorNumerico.EvaluacionFallida>(i.error("g(10)"))
        assertTrue("en «g»" in e.mensaje && "dominio" in e.mensaje, e.mensaje)
    }

    @Test
    fun `compilada da NaN fuera del dominio y no es analitica`() {
        val i = interpreteConTabulada()
        val f = (CompiladorReal.compilar("t(x)+1", listOf("x"), i.contexto) as Analizado.Ok).valor
        assertEquals(3.5, f.evaluar(2.0))
        assertTrue(f.evaluar(4.0).isNaN())
        assertTrue(f.evaluar(Double.NaN).isNaN())
        assertIs<Analizado.Error>(CompiladorReal.compilar("t", emptyList(), i.contexto))
        val informe = (Analiticidad.analizar("t(x)", listOf("x"), i.contexto) as Analizado.Ok).valor
        assertEquals(listOf("t"), informe.noAnaliticas)
    }

    // ---------- nombres, ciclos y fusión ----------

    @Test
    fun `motivoNombreInvalido`() {
        val c = Contexto()
        assertNull(c.motivoNombreInvalido("abc_1"))
        for (malo in listOf("", "2x", "a b", "pi", "e", "i", "sin", "Ans", "e1", "a-b")) assertTrue(c.motivoNombreInvalido(malo) != null, malo)
    }

    @Test
    fun `restaurar descarta los ciclos de un archivo manipulado`() {
        val i = Interprete()
        val omitidas = i.restaurar(
            listOf(
                DefinicionGuardada.VariableViva("a", "b+1"),
                DefinicionGuardada.VariableViva("b", "a+1"),
                DefinicionGuardada.VariableViva("c", "a*2"),
                DefinicionGuardada.VariableViva("ok", "3"),
                DefinicionGuardada.Funcion("f", listOf("x"), "f(x)"),
            ),
        )
        assertEquals(setOf("a", "b", "f"), omitidas.toSet())
        assertEquals(3.0, i.escalar("ok"))
    }

    @Test
    fun `vaciar borra definiciones, Ans y resultados pero no el modo de angulo`() {
        val i = Interprete()
        i.ejecutar("a=3; f(x)=x")
        i.contexto.modoAngulo = ModoAngulo.GRADOS
        i.contexto.vaciar()
        assertEquals(emptyList(), i.contexto.exportarDefiniciones())
        assertNull(i.contexto.ans)
        assertEquals(0, i.contexto.numeroResultados)
        assertEquals(ModoAngulo.GRADOS, i.contexto.modoAngulo)
    }

    @Test
    fun `renombrar trabaja sobre el arbol, no sobre el texto`() {
        val m = mapOf("a" to "a_2", "f" to "f_2")
        assertEquals("a_2+ab+a2*a_2", Fusion.renombrar("a+ab+a2*a", m, emptySet()))
        assertEquals("f_2(a_2)+f_2(2)", Fusion.renombrar("f(a)+f(2)", m, emptySet()))
        assertEquals("a+x", Fusion.renombrar("a+x", m, setOf("a")), "los parámetros son locales")
        assertEquals("sin(a_2)^2", Fusion.renombrar("sin(a)^2", m, emptySet()))
        assertEquals("[a_2,2][1]", Fusion.renombrar("[a,2][1]", m, emptySet()))
        assertNull(Fusion.renombrar("a+*", m, emptySet()))
        assertEquals("a+1", Fusion.renombrar("a+1", emptyMap(), emptySet()))
    }

    @Test
    fun `la fusion renombra lo que choca y mantiene el significado de las referencias`() {
        val existentes = setOf("a", "k", "g")
        val nuevas = listOf(
            DefinicionGuardada.VariableFija("a", Valor.Escalar(100.0)),
            DefinicionGuardada.VariableViva("b", "a+1"),
            DefinicionGuardada.Funcion("g", listOf("x", "a"), "x*a+k"),
            DefinicionGuardada.Funcion("h", listOf("x"), "g(x,a)"),
            DefinicionGuardada.VariableFija("a_2", Valor.Escalar(7.0)),
        )
        val r = Fusion.fusionar(existentes, nuevas)
        assertEquals(mapOf("a" to "a_3", "g" to "g_2"), r.renombradas, "a_2 ya está en uso por una importada")
        assertEquals(
            listOf(
                DefinicionGuardada.VariableFija("a_3", Valor.Escalar(100.0)),
                DefinicionGuardada.VariableViva("b", "a_3+1"),
                DefinicionGuardada.Funcion("g_2", listOf("x", "a"), "x*a+k"),
                DefinicionGuardada.Funcion("h", listOf("x"), "g_2(x,a_3)"),
                DefinicionGuardada.VariableFija("a_2", Valor.Escalar(7.0)),
            ),
            r.definiciones,
        )
        // fusionadas en un contexto con las existentes, todo sigue valiendo lo que valía
        val i = Interprete()
        i.ejecutar("a=10; k=5; g(x)=x")
        i.restaurar(r.definiciones)
        assertEquals(10.0, i.escalar("a"), "la existente no se sobrescribe")
        assertEquals(101.0, i.escalar("b"))
        assertEquals(2.0 * 100.0 + 5.0, i.escalar("h(2)"))
        assertEquals(4.0, i.escalar("g(4)"), "la g existente sigue siendo la suya")
    }

    @Test
    fun `renombrar una celda del cuaderno cambia las referencias y no lo que define ni los parametros`() {
        val m = mapOf("a" to "a_2", "g" to "g_2")
        assertEquals("a_2 + g_2(a_2)", Fusion.renombrarCelda("a + g(a)", m))
        assertEquals("b = 2*a_2", Fusion.renombrarCelda("b = 2*a", m))
        assertEquals("a = a_2 + 1", Fusion.renombrarCelda("a = a + 1", m))
        assertEquals("f(a) = a + g_2(1)", Fusion.renombrarCelda("f(a) = a + g(1)", m))
        assertEquals("2 +", Fusion.renombrarCelda("2 +", m)) // ilegible: sin cambios
        assertEquals("ab + a2", Fusion.renombrarCelda("ab + a2", m))
    }
}
