package es.rafael.calcnumerica.nativa.datos

import es.rafael.calcnumerica.core.common.Exacto
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.DefinicionGuardada
import es.rafael.calcnumerica.core.expr.ModoAngulo
import es.rafael.calcnumerica.core.notebook.TipoCelda
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ExportImportJsonTest {
    private val proyecto = ProyectoExportado(
        "Mi proyecto ñandú",
        ModoAngulo.GRADOS,
        listOf(
            DefinicionGuardada.VariableFija("t", Valor.Escalar(0.1 + 0.2, Exacto.Racional(3, 10))),
            DefinicionGuardada.VariableFija("m", Valor.Matriz(2, 2, doubleArrayOf(1.0, 2.0, 3.0, 4.0))),
            DefinicionGuardada.VariableFija("tab", Valor.FuncionTabulada(doubleArrayOf(0.0, 1.0, 3.0), doubleArrayOf(0.0, 2.0, 3.0))),
            DefinicionGuardada.VariableViva("b", "t^2+1"),
            DefinicionGuardada.Funcion("f", listOf("x", "y"), "x*y+b"),
        ),
        listOf(Reciente(1, Valor.Escalar(5.0), "2+3", true), Reciente(2, Valor.Vector(doubleArrayOf(1.0, 2.0)), null, false)),
    )

    private fun invalido(texto: String): String = assertThrows(ImportacionInvalida::class.java) { ExportImportJson.decodificar(texto) }.message!!

    /** Un JSON de proyecto con [extra] en lugar de la sección de variables. */
    private fun json(variables: String = "[]", funciones: String = "[]", version: Int = 1, formato: String = ExportImportJson.FORMATO, nombre: String = "P") =
        """{"formato":"$formato","version":$version,"nombre":"$nombre","modoAngulo":"RADIANES","variables":$variables,"funciones":$funciones,"recientes":[]}"""

    @Test
    fun `ida y vuelta conserva todo, con la version de formato`() {
        val texto = ExportImportJson.codificar(proyecto)
        assertTrue("\"version\": 2" in texto && ExportImportJson.FORMATO in texto)
        val leido = ExportImportJson.decodificar(texto)
        assertEquals(proyecto.nombre, leido.nombre)
        assertEquals(ModoAngulo.GRADOS, leido.modoAngulo)
        assertEquals(proyecto.definiciones, leido.definiciones)
        assertEquals(proyecto.recientes.map { it.copy(id = 0) }, leido.recientes.map { it.copy(id = 0) })
        val t = (leido.definiciones[0] as DefinicionGuardada.VariableFija).valor as Valor.Escalar
        assertEquals(0.30000000000000004, t.valor, 0.0)
    }

    @Test
    fun `rechaza un JSON que no es JSON o que no es un proyecto`() {
        assertTrue("JSON" in invalido("esto no es json"))
        assertTrue("JSON" in invalido(""))
        assertTrue("no es un proyecto" in invalido("{}"))
        assertTrue("no es un proyecto" in invalido(json(formato = "otro")))
        assertTrue("formato" in invalido("""{"formato":"${ExportImportJson.FORMATO}","version":1,"variables":3}"""))
    }

    @Test
    fun `rechaza una version de formato futura con un mensaje claro`() {
        val m = invalido(json(version = 3))
        assertTrue(m, "más nueva" in m && "3" in m)
        assertTrue("versión" in invalido(json(version = 0)))
        assertTrue("versión" in invalido("""{"formato":"${ExportImportJson.FORMATO}","nombre":"P"}"""))
    }

    @Test
    fun `rechaza nombres invalidos, reservados o repetidos`() {
        for (malo in listOf("2x", "a b", "pi", "sin", "e1", "Ans", "i", "", "a-b")) {
            val m = invalido(json(variables = """[{"nombre":"$malo","tipo":"viva","fuente":"1"}]"""))
            assertTrue("«$malo» → $m", "nombre" in m)
        }
        assertTrue("repetidos" in invalido(json(variables = """[{"nombre":"a","tipo":"viva","fuente":"1"},{"nombre":"a","tipo":"viva","fuente":"2"}]""")))
        assertTrue("repetidos" in invalido(json(variables = """[{"nombre":"a","tipo":"viva","fuente":"1"}]""", funciones = """[{"nombre":"a","parametros":["x"],"cuerpo":"x"}]""")))
        assertTrue("parámetro" in invalido(json(funciones = """[{"nombre":"f","parametros":["pi"],"cuerpo":"1"}]""")))
        assertTrue("repite" in invalido(json(funciones = """[{"nombre":"f","parametros":["x","x"],"cuerpo":"1"}]""")))
    }

    @Test
    fun `un archivo de antes de la 19D con nombres que ahora son funciones especiales se sigue leyendo`() {
        // «gamma», «beta» y «zeta» eran nombres libres hasta la fase 19D: un proyecto exportado (o una copia de recuperación) de antes no se pierde
        val viejo = json(
            variables = """[{"nombre":"gamma","tipo":"viva","fuente":"0.5772"},{"nombre":"g2","tipo":"viva","fuente":"2*gamma"}]""",
            funciones = """[{"nombre":"zeta","parametros":["beta"],"cuerpo":"beta^2"}]""",
        )
        val leido = ExportImportJson.decodificar(viejo)
        assertEquals(listOf("gamma", "g2", "zeta"), leido.definiciones.map { it.nombre })
        // los de SPEC siguen sin valer (no pueden venir de una versión anterior)
        assertTrue("nombre" in invalido(json(variables = """[{"nombre":"sin","tipo":"viva","fuente":"1"}]""")))
    }

    @Test
    fun `rechaza expresiones ilegibles, ciclos y valores corruptos`() {
        assertTrue("a" in invalido(json(variables = """[{"nombre":"a","tipo":"viva","fuente":"2+*"}]""")))
        val ciclo = """[{"nombre":"a","tipo":"viva","fuente":"b+1"},{"nombre":"b","tipo":"viva","fuente":"a+1"}]"""
        assertTrue("ciclo" in invalido(json(variables = ciclo)))
        assertTrue("valor" in invalido(json(variables = """[{"nombre":"a","tipo":"fija","valor":{"v":1,"t":"E","x":"zz"}}]""")))
        assertTrue("tipo" in invalido(json(variables = """[{"nombre":"a","tipo":"rara"}]""")))
        assertTrue("fuente" in invalido(json(variables = """[{"nombre":"a","tipo":"viva"}]""")))
    }

    @Test
    fun `rechaza un archivo enorme sin intentar leerlo`() {
        val enorme = " ".repeat(ExportImportJson.MAX_CARACTERES + 1)
        val m = invalido(enorme)
        assertTrue(m, "demasiado grande" in m)
        // y demasiadas definiciones
        val muchas = (1..ExportImportJson.MAX_DEFINICIONES + 1).joinToString(",", "[", "]") { """{"nombre":"v$it","tipo":"viva","fuente":"1"}""" }
        assertTrue("demasiadas" in invalido(json(variables = muchas)))
    }

    @Test
    fun `un nombre de proyecto vacio se sustituye y uno invalido se rechaza`() {
        assertEquals("Proyecto importado", ExportImportJson.decodificar(json(nombre = "")).nombre)
        assertTrue("caracteres" in invalido(json(nombre = "mal\\u0001nombre")))
    }

    @Test
    fun `los tamanos grandes caben dentro del limite`() {
        val m = Valor.Matriz(300, 300, DoubleArray(90_000) { it * 0.1 })
        val texto = ExportImportJson.codificar(ProyectoExportado("grande", ModoAngulo.RADIANES, listOf(DefinicionGuardada.VariableFija("g", m))))
        assertTrue(texto.length < ExportImportJson.MAX_CARACTERES)
        assertEquals(m, ((ExportImportJson.decodificar(texto).definiciones[0]) as DefinicionGuardada.VariableFija).valor)
    }

    // ---------- cuaderno (versión 2 del formato, fase 13A) ----------

    @Test
    fun `el cuaderno va y vuelve en el archivo, con sus notas`() {
        val cuaderno = listOf(
            CeldaGuardada(TipoCelda.NOTA, "Datos: «ñ», acentos y\nvarias líneas"),
            CeldaGuardada(TipoCelda.EXPRESION, "a = 2"),
            CeldaGuardada(TipoCelda.EXPRESION, ""),
            CeldaGuardada(TipoCelda.EXPRESION, "f(x) = x^2 + a"),
        )
        val leido = ExportImportJson.decodificar(ExportImportJson.codificar(ProyectoExportado("C", ModoAngulo.RADIANES, emptyList(), cuaderno = cuaderno)))
        assertEquals(cuaderno, leido.cuaderno)
    }

    @Test
    fun `un archivo de la version 1 se sigue leyendo, sin cuaderno`() {
        val leido = ExportImportJson.decodificar(json(version = 1))
        assertTrue(leido.cuaderno.isEmpty())
    }

    @Test
    fun `rechaza un cuaderno demasiado grande o con celdas desconocidas`() {
        fun conCuaderno(celdas: String) = """{"formato":"${ExportImportJson.FORMATO}","version":2,"nombre":"P","modoAngulo":"RADIANES","variables":[],"funciones":[],"recientes":[],"cuaderno":$celdas}"""
        val muchas = (1..ExportImportJson.MAX_CELDAS + 1).joinToString(",", "[", "]") { """{"tipo":"expresion","texto":"$it"}""" }
        assertTrue("250" in invalido(conCuaderno(muchas)))
        assertTrue("tipo" in invalido(conCuaderno("""[{"tipo":"grafico","texto":"x"}]""")))
        assertTrue("texto" in invalido(conCuaderno("""[{"tipo":"nota"}]""")))
        assertEquals(1, ExportImportJson.decodificar(conCuaderno("""[{"tipo":"nota","texto":"hola"}]""")).cuaderno.size)
    }
}
