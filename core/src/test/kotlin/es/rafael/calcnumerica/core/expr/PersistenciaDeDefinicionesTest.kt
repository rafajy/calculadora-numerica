package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Exacto
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PersistenciaDeDefinicionesTest {
    private fun sesionCon(vararg sentencias: String): Interprete = Interprete().also { i -> sentencias.forEach { i.ejecutar(it) } }

    @Test
    fun `exportar y restaurar en un contexto nuevo da las mismas variables y funciones`() {
        val origen = sesionCon("a=3", "b=a^2+1", "f(x)=x^2+b", "g(x,y)=f(x)*y")
        origen.contexto.definirConstante("r", Valor.Escalar(0.1 + 0.2, Exacto.Racional(3, 10)))
        val definiciones = origen.contexto.exportarDefiniciones()
        assertEquals(
            listOf("a", "b", "r", "f", "g"),
            definiciones.map { it.nombre },
            "primero las variables y luego las funciones",
        )
        val destino = Interprete()
        assertEquals(emptyList(), destino.restaurar(definiciones))
        assertEquals(10.0, destino.escalar("b"))
        assertEquals(19.0, destino.escalar("f(3)"))
        assertEquals(38.0, destino.escalar("g(3,2)"))
        val r = assertIs<Valor.Escalar>(destino.valor("r"))
        assertEquals(0.30000000000000004, r.valor, "los 17 dígitos")
        assertEquals(Exacto.Racional(3, 10), r.exacto)
        // y una variable viva sigue siendo viva
        destino.ejecutar("a=10")
        assertEquals(101.0, destino.escalar("b"))
    }

    @Test
    fun `las funciones se restauran aunque se hayan redefinido para usar otra posterior`() {
        val origen = sesionCon("f(x)=x+1", "g(x)=x*2", "f(x)=g(x)+1") // f queda antes que g en el orden de creación
        val destino = Interprete()
        assertEquals(emptyList(), destino.restaurar(origen.contexto.exportarDefiniciones()))
        assertEquals(11.0, destino.escalar("f(5)"))
    }

    @Test
    fun `una definicion corrupta se omite sin romper las demas`() {
        val destino = Interprete()
        val omitidas = destino.restaurar(
            listOf(
                DefinicionGuardada.VariableViva("mala", "2+*"),
                DefinicionGuardada.VariableViva("buena", "2+3"),
                DefinicionGuardada.Funcion("h", listOf("x"), "x+"),
                DefinicionGuardada.VariableFija("pi", Valor.Escalar(3.0)),
                DefinicionGuardada.VariableFija("ok", Valor.Escalar(7.0)),
            ),
        )
        assertEquals(listOf("mala", "h", "pi"), omitidas)
        assertEquals(5.0, destino.escalar("buena"))
        assertEquals(7.0, destino.escalar("ok"))
    }

    @Test
    fun `definir crea variables y funciones sin tocar Ans ni los resultados de sesion`() {
        val i = Interprete()
        i.ejecutar("2+3") // e1 = 5, Ans = 5
        assertNull(i.definir("a=7; f(x)=x*a"))
        assertEquals(5.0, (i.contexto.ans as Valor.Escalar).valor)
        assertEquals(1, i.contexto.numeroResultados)
        assertEquals(14.0, i.escalar("f(2)"))
    }

    @Test
    fun `definir rechaza expresiones sueltas, ciclos y errores con su posicion`() {
        val i = sesionCon("a=1")
        assertIs<ErrorNumerico.ExpresionInvalida>(i.definir("2+3"))
        assertIs<ErrorNumerico.ExpresionInvalida>(i.definir("2+*3"))
        i.definir("b=a+1")
        assertIs<ErrorNumerico.DependenciaCircular>(i.definir("a=b+1"))
        assertIs<ErrorNumerico.ExpresionInvalida>(i.definir("pi=3"))
        assertIs<ErrorNumerico.EvaluacionFallida>(i.definir("c=1/0"))
        assertTrue(i.contexto.nombresVariables().none { it == "c" }, "una definición que falla no se guarda")
    }

    @Test
    fun `restaurar no cambia Ans ni crea resultados de sesion`() {
        val destino = Interprete()
        destino.restaurar(listOf(DefinicionGuardada.VariableFija("v", Valor.Escalar(1.0))))
        assertNull(destino.contexto.ans)
        assertEquals(0, destino.contexto.numeroResultados)
        assertIs<Resultado.Exito<Valor>>(destino.ejecutar("v+1"))
    }
}
