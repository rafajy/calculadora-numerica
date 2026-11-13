package es.rafael.calcnumerica.nativa.ui.teclado

import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Interprete
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DisposicionTecladoTest {
    @Test
    fun `cada familia tiene 42 teclas en 7 filas de 6`() {
        for (f in FamiliaTeclas.entries) {
            val filas = DisposicionTeclado.filas(f, listOf("f", "g"))
            assertEquals("filas de $f", 7, filas.size)
            assertTrue("columnas de $f", filas.all { it.size == 6 })
            assertEquals(42, filas.sumOf { it.size })
        }
    }

    @Test
    fun `hay 12 familias y cada una cambia las teclas cientificas`() {
        assertEquals(12, FamiliaTeclas.entries.size) // 10 + Polinomios (fase 17B) + Física (fase 17H)
        val cientificas = FamiliaTeclas.entries.associateWith { f ->
            DisposicionTeclado.filas(f, listOf("f", "g")).take(2).flatten().map { it.etiqueta }
        }
        for (a in FamiliaTeclas.entries) for (b in FamiliaTeclas.entries) {
            if (a < b) assertNotEquals("$a y $b tienen las mismas teclas científicas", cientificas.getValue(a), cientificas.getValue(b))
        }
    }

    @Test
    fun `las cinco filas inferiores no cambian con la familia (salvo ABC, que conserva las dos ultimas)`() {
        val referencia = DisposicionTeclado.filas(FamiliaTeclas.TRIG).drop(2)
        for (f in FamiliaTeclas.entries.filter { it != FamiliaTeclas.ABC }) assertEquals("filas fijas de $f", referencia, DisposicionTeclado.filas(f, listOf("f")).drop(2))
        assertEquals(referencia.takeLast(2), DisposicionTeclado.filas(FamiliaTeclas.ABC).takeLast(2))
    }

    @Test
    fun `todas las funciones del lenguaje estan en alguna pestana del teclado`() {
        val teclas = FamiliaTeclas.entries.flatMap { DisposicionTeclado.filas(it).flatten() }
        val funciones = teclas.mapNotNull { it.funcion }.toSet()
        val faltan = es.rafael.calcnumerica.nativa.dominio.FuncionesLenguaje.TODAS
            .filter { it.grupo != es.rafael.calcnumerica.nativa.dominio.GrupoFuncion.CONSTANTES && it.grupo != es.rafael.calcnumerica.nativa.dominio.GrupoFuncion.FISICA }
            .map { it.nombre }.filter { it !in funciones }
        assertTrue("funciones sin tecla: $faltan", faltan.isEmpty())
        // y las constantes: π y e entre las fijas, i en Complejos
        val etiquetas = teclas.map { it.etiqueta }.toSet()
        assertTrue(etiquetas.containsAll(listOf("π", "e", "i")))
    }

    @Test
    fun `matrices tiene sus funciones y lo necesario para escribir una matriz`() {
        val cientificas = DisposicionTeclado.filas(FamiliaTeclas.MATRICES).take(2).flatten()
        assertEquals(listOf("det", "trace", "rank", "cond", "matnorm"), cientificas.mapNotNull { it.funcion })
        assertTrue(cientificas.map { it.etiqueta }.containsAll(listOf("[", "]", ";", "^-1")))
        assertEquals(AccionTecla.Insertar("^-1"), cientificas.first { it.etiqueta == "^-1" }.accion)
    }

    @Test
    fun `mis variables muestra las variables del usuario`() {
        val cientificas = DisposicionTeclado.filas(FamiliaTeclas.MIS_VAR, misVariables = listOf("precio", "A")).take(2).flatten()
        assertEquals(listOf("precio", "A"), cientificas.filter { it.activa }.map { it.etiqueta })
        assertEquals(AccionTecla.Insertar("precio"), cientificas[0].accion)
        assertEquals(10, cientificas.count { !it.activa })
    }

    @Test
    fun `ABC tiene las 27 letras, el guion bajo, mayusculas y borrar`() {
        val letras = DisposicionTeclado.filas(FamiliaTeclas.ABC).take(5).flatten()
        val insertan = letras.mapNotNull { (it.accion as? AccionTecla.Insertar)?.texto }
        assertEquals(("abcdefghijklmnñopqrstuvwxyz").map { it.toString() } + "_", insertan)
        assertTrue(letras.any { it.accion == AccionTecla.Mayusculas })
        assertTrue(letras.any { it.accion == AccionTecla.Borrar })
        // con mayúsculas, las letras se ven y se escriben en mayúscula
        val grandes = DisposicionTeclado.filas(FamiliaTeclas.ABC, mayusculas = true).take(5).flatten().mapNotNull { (it.accion as? AccionTecla.Insertar)?.texto }
        assertEquals(("ABCDEFGHIJKLMNÑOPQRSTUVWXYZ").map { it.toString() } + "_", grandes)
    }

    @Test
    fun `las teclas fijas cubren cifras e operadores parentesis edicion Ans y pi`() {
        val etiquetas = DisposicionTeclado.filas(FamiliaTeclas.TRIG).drop(2).flatten().map { it.etiqueta }
        assertEquals("no hay teclas repetidas en las filas fijas", etiquetas.size, etiquetas.toSet().size)
        assertEquals(30, etiquetas.size)
        assertTrue(etiquetas.containsAll(("0123456789").map { it.toString() }))
        assertTrue(etiquetas.containsAll(listOf("e", "+", "−", "×", "÷", "^", "(", ")", ".", ",", "⌫", "C", "←", "→", "Ans", "π", "!", "%", "=", "x")))
    }

    @Test
    fun `la tecla e esta siempre, para la constante, los resultados e1 e2 y la notacion cientifica`() {
        val interprete = Interprete()
        for (f in FamiliaTeclas.entries) {
            assertTrue("falta la «e» en $f", DisposicionTeclado.filas(f).drop(2).flatten().any { it.etiqueta == "e" && it.accion == AccionTecla.Insertar("e") })
        }
        fun valor(t: String) = ((interprete.ejecutar(t) as Resultado.Exito<Valor>).valor as Valor.Escalar).valor
        assertEquals(Math.E, valor("e"), 0.0)
        assertEquals(0.1, valor("1e-1"), 0.0)
        assertEquals(Math.E, valor("e1"), 0.0)
    }

    @Test
    fun `toda tecla de funcion existe en el lenguaje (y solo se escribe con parentesis)`() {
        val interprete = Interprete()
        val funciones = FamiliaTeclas.entries
            .flatMap { DisposicionTeclado.filas(it).flatten() }
            .mapNotNull { it.funcion }
            .toSet()
        assertTrue("pocas funciones: $funciones", funciones.size >= 40)
        for (nombre in funciones) {
            val r = interprete.ejecutar(nombre)
            val error = (r as? Resultado.Fallo)?.error as? ErrorNumerico.EvaluacionFallida
            assertTrue("«$nombre» no es una función del lenguaje: $r", error != null && "es una función" in error.detalle)
        }
    }

    @Test
    fun `todas las teclas de simbolo se aceptan en una expresion`() {
        val interprete = Interprete()
        val ejemplos = mapOf(
            "e" to "2e", "i" to "2i", "π" to "2π", "^2" to "3^2", "!" to "3!", "%" to "50%", "Ans" to "2",
            // fase 17H: las teclas de Física, en el orden en que se pulsan
            "{" to "3{km/h}", "→{" to "3{km/h} →{m/s}", "_c" to "_c*2{s}", "_hbar" to "_hbar", "_kB" to "_kB*300{K}", "_NA" to "_NA", "_G" to "_G", "_me" to "_me",
            "_g0" to "_g0", "_e" to "_e", "_h" to "_h",
        )
        for ((tecla, expresion) in ejemplos) {
            assertTrue("$tecla → $expresion", interprete.ejecutar(expresion) is Resultado.Exito<*>)
        }
        assertTrue("la coma suelta es un error de sintaxis, no un valor", interprete.ejecutar("2×3÷1−1+0.5,") is Resultado.Fallo)
        assertEquals(Valor.Escalar(5.0).valor, ((interprete.ejecutar("2×3÷1−1") as Resultado.Exito<Valor>).valor as Valor.Escalar).valor, 0.0)
    }

    @Test
    fun `Mis f x muestra las funciones del usuario y deja el resto desactivado`() {
        val filas = DisposicionTeclado.filas(FamiliaTeclas.MIS_FX, listOf("f", "g", "area"))
        val cientificas = filas.take(2).flatten()
        assertEquals(12, cientificas.size)
        assertEquals(listOf("f", "g", "area"), cientificas.filter { it.activa }.map { it.etiqueta })
        assertEquals(9, cientificas.count { !it.activa })
        assertEquals(AccionTecla.Insertar("area("), cientificas[2].accion)
        assertFalse(cientificas.last().activa)
        assertEquals(12, DisposicionTeclado.filas(FamiliaTeclas.MIS_FX, List(25) { "f$it" }).take(2).flatten().count { it.activa })
    }

    @Test
    fun `los perfiles ofrecen 11 familias sin repetir y abren con la suya`() {
        for (p in PerfilTeclado.entries) {
            assertEquals(11, p.orden.size)
            assertEquals(11, p.orden.toSet().size)
            assertEquals(p.inicial, p.orden.first())
            // Física solo en «Ciencias», que deja fuera Polinomios (decisión de la fase 17H: las pestañas siguen en dos filas de 6)
            val fuera = if (p == PerfilTeclado.CIENCIAS) FamiliaTeclas.POLINOMIOS else FamiliaTeclas.FISICA
            assertEquals(FamiliaTeclas.entries.toSet() - fuera, p.orden.toSet())
        }
        // todas las teclas de Física están en el teclado de Ciencias
        assertEquals(FamiliaTeclas.FISICA, PerfilTeclado.CIENCIAS.inicial)
    }
}
