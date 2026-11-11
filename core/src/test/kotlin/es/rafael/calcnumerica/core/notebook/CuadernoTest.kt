package es.rafael.calcnumerica.core.notebook

import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.InterrupcionCalculo
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.DefinicionGuardada
import es.rafael.calcnumerica.core.expr.ModoAngulo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

class CuadernoTest {

    /** Celdas de expresión con ids 1, 2, 3… en el orden dado. */
    private fun celdas(vararg textos: String): List<CeldaFuente> =
        textos.mapIndexed { k, t -> CeldaFuente((k + 1).toLong(), TipoCelda.EXPRESION, t) }

    private fun Cuaderno.valor(id: Long): Double {
        val e = estados[id]
        val c = assertIs<EstadoCelda.Calculada>(e, "celda $id: $e")
        return (c.valor as Valor.Escalar).valor
    }

    private fun Cuaderno.error(id: Long): ErrorNumerico = assertIs<EstadoCelda.Fallida>(estados[id], "celda $id: ${estados[id]}").error

    private fun Cuaderno.todo(lista: List<CeldaFuente>, base: List<DefinicionGuardada> = emptyList(), modo: ModoAngulo = ModoAngulo.RADIANES): List<Long> {
        sincronizar(lista, base, modo)
        return recalcular()
    }

    @Test
    fun `una cadena de definiciones se calcula y al cambiar la primera se recalculan sus dependientes`() {
        val c = Cuaderno()
        var lista = celdas("a = 2", "b = a^2", "b + 1", "7*6")
        assertEquals(listOf(1L, 2L, 3L, 4L), c.todo(lista))
        assertEquals(2.0, c.valor(1)); assertEquals(4.0, c.valor(2)); assertEquals(5.0, c.valor(3)); assertEquals(42.0, c.valor(4))
        assertEquals("a", (c.estados[1L] as EstadoCelda.Calculada).nombre)
        lista = lista.toMutableList().also { it[0] = it[0].copy(texto = "a = 3") }
        // solo lo afectado: la 4 (7*6) no depende de nada y no se recalcula
        assertEquals(setOf(1L, 2L, 3L), c.sincronizar(lista))
        assertEquals(listOf(1L, 2L, 3L), c.recalcular())
        assertEquals(9.0, c.valor(2)); assertEquals(10.0, c.valor(3)); assertEquals(42.0, c.valor(4))
    }

    @Test
    fun `cambiar una celda final solo la recalcula a ella`() {
        val c = Cuaderno()
        var lista = celdas("x = 1", "y = x + 1", "z = 10", "w = z*2")
        c.todo(lista)
        lista = lista.toMutableList().also { it[3] = it[3].copy(texto = "w = z*3") }
        assertEquals(listOf(4L), c.todo(lista))
        assertEquals(30.0, c.valor(4))
        // y una cadena independiente no se entera de la otra
        lista = lista.toMutableList().also { it[0] = it[0].copy(texto = "x = 5") }
        assertEquals(listOf(1L, 2L), c.todo(lista))
        assertEquals(6.0, c.valor(2)); assertEquals(30.0, c.valor(4))
    }

    @Test
    fun `250 celdas encadenadas y recalculo solo de lo afectado`() {
        val c = Cuaderno()
        val textos = Array(Cuaderno.MAX_CELDAS) { k -> if (k == 0) "c1 = 1" else "c${k + 1} = c$k + 1" }
        var lista = celdas(*textos)
        assertEquals(250, c.todo(lista).size)
        assertEquals(250.0, c.valor(250))
        // cambiar la primera arrastra a todas…
        lista = lista.toMutableList().also { it[0] = it[0].copy(texto = "c1 = 101") }
        assertEquals(250, c.todo(lista).size)
        assertEquals(350.0, c.valor(250))
        // …cambiar la del medio, solo a la mitad final…
        lista = lista.toMutableList().also { it[124] = it[124].copy(texto = "c125 = c124 + 2") }
        assertEquals((125L..250L).toList(), c.todo(lista))
        assertEquals(351.0, c.valor(250))
        // …y la última, solo a ella
        lista = lista.toMutableList().also { it[249] = it[249].copy(texto = "c250 = 0") }
        assertEquals(listOf(250L), c.todo(lista))
        // una celda más no cabe
        val demasiadas = lista + CeldaFuente(999, TipoCelda.NOTA, "")
        assertFailsWith<IllegalArgumentException> { c.sincronizar(demasiadas) }
    }

    @Test
    fun `el orden es el de las dependencias y no el de la posicion`() {
        val c = Cuaderno()
        val lista = celdas("total = precio * cantidad", "precio = 2.5", "cantidad = 4")
        assertEquals(listOf(2L, 3L, 1L), c.todo(lista))
        assertEquals(10.0, c.valor(1))
        // mover las celdas no recalcula nada
        assertEquals(emptySet(), c.sincronizar(lista.reversed()))
        assertEquals(emptyList(), c.recalcular())
        assertEquals(10.0, c.valor(1))
    }

    @Test
    fun `los ciclos se rechazan y sus dependientes lo dicen`() {
        val c = Cuaderno()
        var lista = celdas("a = b + 1", "b = a * 2", "c = a + 1", "d = d + 1", "5 + 5")
        c.todo(lista)
        val e1 = assertIs<ErrorNumerico.DependenciaCircular>(c.error(1))
        assertTrue(e1.ruta.first() == e1.ruta.last() && e1.ruta.toSet() == setOf("a", "b"), e1.ruta.toString())
        assertIs<ErrorNumerico.DependenciaCircular>(c.error(2))
        assertTrue("«a»" in c.error(3).mensaje, c.error(3).mensaje)
        assertEquals(listOf("d", "d"), assertIs<ErrorNumerico.DependenciaCircular>(c.error(4)).ruta)
        assertEquals(10.0, c.valor(5))
        // romper el ciclo lo arregla todo
        lista = lista.toMutableList().also { it[1] = it[1].copy(texto = "b = 4") }
        c.todo(lista)
        assertEquals(5.0, c.valor(1)); assertEquals(4.0, c.valor(2)); assertEquals(6.0, c.valor(3))
    }

    @Test
    fun `un nombre definido en dos celdas es un error en las dos hasta que se quita una`() {
        val c = Cuaderno()
        var lista = celdas("a = 1", "a = 2", "a + 10")
        c.todo(lista)
        assertTrue("más de una celda" in c.error(1).mensaje)
        assertTrue("más de una celda" in c.error(2).mensaje)
        assertTrue("«a»" in c.error(3).mensaje)
        lista = lista.filter { it.id != 1L }
        c.todo(lista)
        assertEquals(2.0, c.valor(2)); assertEquals(12.0, c.valor(3))
        assertEquals(null, c.estados[1L])
    }

    @Test
    fun `borrar una definicion deja a sus usuarios sin ella`() {
        val c = Cuaderno()
        var lista = celdas("k = 3", "k^2")
        c.todo(lista)
        lista = lista.filter { it.id == 2L }
        assertEquals(listOf(2L), c.todo(lista))
        assertIs<ErrorNumerico.NombreNoDefinido>(c.error(2))
    }

    @Test
    fun `funciones del cuaderno y sus dependencias`() {
        val c = Cuaderno()
        var lista = celdas("f(x) = x^2 + k", "k = 2", "f(3)")
        c.todo(lista)
        assertEquals("f(x)", assertIs<EstadoCelda.Funcion>(c.estados[1L]).firma)
        assertEquals(11.0, c.valor(3))
        lista = lista.toMutableList().also { it[1] = it[1].copy(texto = "k = 5") }
        assertEquals(listOf(2L, 1L, 3L), c.todo(lista))
        assertEquals(14.0, c.valor(3))
    }

    @Test
    fun `notas, celdas vacias y errores de una celda`() {
        val c = Cuaderno()
        val lista = listOf(
            CeldaFuente(1, TipoCelda.NOTA, "Datos del problema"),
            CeldaFuente(2, TipoCelda.EXPRESION, "   "),
            CeldaFuente(3, TipoCelda.EXPRESION, "q = 1/0"),
            CeldaFuente(4, TipoCelda.EXPRESION, "q + 1"),
            CeldaFuente(5, TipoCelda.EXPRESION, "2 +"),
            CeldaFuente(6, TipoCelda.EXPRESION, "Ans + 1"),
            CeldaFuente(7, TipoCelda.EXPRESION, "a = 1; b = 2"),
            CeldaFuente(8, TipoCelda.EXPRESION, "pi = 3"),
        )
        val evaluadas = c.todo(lista)
        assertTrue(1L !in evaluadas && 2L !in evaluadas)
        assertEquals(EstadoCelda.Nota, c.estados[1L])
        assertEquals(EstadoCelda.Vacia, c.estados[2L])
        assertTrue("cero" in c.error(3).mensaje, c.error(3).mensaje)
        assertTrue("«q»" in c.error(4).mensaje, c.error(4).mensaje)
        assertIs<ErrorNumerico.ExpresionInvalida>(c.error(5))
        assertTrue("Ans" in c.error(6).mensaje, c.error(6).mensaje)
        assertTrue("una sola" in c.error(7).mensaje, c.error(7).mensaje)
        assertTrue("reservad" in c.error(8).mensaje, c.error(8).mensaje)
    }

    @Test
    fun `usa las definiciones del proyecto pero no las redefine`() {
        val c = Cuaderno()
        val base = listOf(DefinicionGuardada.Funcion("g", listOf("x"), "2*x"), DefinicionGuardada.VariableViva("r", "10"))
        c.todo(celdas("g(r) + 1", "r = 3", "h = g(4)"), base)
        assertEquals(21.0, c.valor(1))
        assertTrue("proyecto" in c.error(2).mensaje, c.error(2).mensaje)
        assertEquals(8.0, c.valor(3))
        // si cambia el proyecto, se recalcula todo
        val base2 = listOf(DefinicionGuardada.Funcion("g", listOf("x"), "3*x"), DefinicionGuardada.VariableViva("r", "10"))
        assertEquals(setOf(1L, 2L, 3L), c.sincronizar(celdas("g(r) + 1", "r = 3", "h = g(4)"), base2))
        c.recalcular()
        assertEquals(31.0, c.valor(1)); assertEquals(12.0, c.valor(3))
    }

    @Test
    fun `el modo de angulo cuenta y cambiarlo recalcula todo`() {
        val c = Cuaderno()
        val lista = celdas("sin(90)", "n = 2")
        c.todo(lista, modo = ModoAngulo.GRADOS)
        assertEquals(1.0, c.valor(1))
        assertEquals(setOf(1L, 2L), c.sincronizar(lista, emptyList(), ModoAngulo.RADIANES))
        c.recalcular()
        assertEquals(kotlin.math.sin(90.0), c.valor(1))
    }

    @Test
    fun `cancelar deja pendientes que el siguiente recalculo completa`() {
        val c = Cuaderno()
        val lista = celdas(*Array(40) { k -> if (k == 0) "c1 = 1" else "c${k + 1} = c$k + 1" })
        c.sincronizar(lista)
        var cancelar = false
        var puntos = 0
        val ctx = ContextoLimitado(Limites.Predeterminados, cancelado = { puntos++; cancelar })
        // se cancela a mitad: lo ya calculado se queda y lo demás sigue pendiente
        val r = assertFailsWith<InterrupcionCalculo> {
            c.recalcular(ContextoLimitado(Limites.Predeterminados, cancelado = { puntos++; puntos > 60 }))
        }
        assertEquals(ErrorNumerico.Cancelado, r.error)
        val hechas = c.estados.values.count { it is EstadoCelda.Calculada }
        assertTrue(hechas in 1..39, "hechas: $hechas")
        assertEquals(40 - hechas, c.pendientes.size)
        assertTrue(c.estados.values.count { it == EstadoCelda.Pendiente } == 40 - hechas)
        val resto = c.recalcular(ctx)
        assertEquals(40 - hechas, resto.size)
        assertEquals(40.0, c.valor(40))
        cancelar = true
    }

    @Test
    fun `una celda que agota su limite no bloquea a las demas`() {
        val c = Cuaderno()
        val larga = (1..400).joinToString("+") { "1" }
        c.sincronizar(celdas(larga, "2 + 3"))
        c.recalcular(limitesCelda = Limites(maxEvaluaciones = 100, maxTiempoMs = 30_000, maxCeldas = 1000))
        assertIs<ErrorNumerico.LimiteEvaluaciones>(c.error(1))
        assertEquals(5.0, c.valor(2))
    }

    @Test
    fun `el grafo halla ciclos, orden y afectados`() {
        // 0: a = b ; 1: b = a ; 2: c = 1 ; 3: d = c + a ; 4: e = d
        val define = listOf("a", "b", "c", "d", "e")
        val refs = listOf(setOf("b"), setOf("a"), emptySet(), setOf("c", "a"), setOf("d"))
        val g = GrafoDependencias(5, { define[it] }, { refs[it] })
        assertEquals(setOf(0, 1), g.enCiclo().keys)
        val orden = g.ordenTopologico()
        assertTrue(orden.indexOf(2) < orden.indexOf(3) && orden.indexOf(3) < orden.indexOf(4))
        assertEquals(setOf(2, 3, 4), g.afectados(setOf("c")))
        assertEquals(setOf(0, 1, 3, 4), g.afectados(setOf("a")))
    }
}
