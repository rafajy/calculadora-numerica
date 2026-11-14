package es.rafael.calcnumerica.nativa.sesion

import es.rafael.calcnumerica.core.common.Nivel
import es.rafael.calcnumerica.core.expr.Interprete
import es.rafael.calcnumerica.nativa.datos.AjustesApp
import es.rafael.calcnumerica.nativa.datos.AlmacenEnMemoria
import es.rafael.calcnumerica.nativa.datos.CeldaGuardada
import es.rafael.calcnumerica.nativa.datos.Tema
import es.rafael.calcnumerica.core.notebook.TipoCelda
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Niveles de uso por proyecto y ajustes de la aplicación (PLAN 15A). */
class SesionNivelesTest {
    private fun sesion(almacen: AlmacenEnMemoria = AlmacenEnMemoria()) =
        SesionCalculo(Interprete(), almacen, esperaCarga = true).also { runBlocking { it.cargar() } }

    @Test
    fun `una instalacion nueva empieza en el nivel simple`() {
        assertEquals(Nivel.SIMPLE, sesion().proyectoActivo.value.nivel)
    }

    @Test
    fun `el nivel es de cada proyecto, se guarda y cambiarlo no borra nada`() = runBlocking<Unit> {
        val almacen = AlmacenEnMemoria()
        val s = sesion(almacen)
        s.definir("a = 3")
        s.definir("f(x) = x^2")
        s.guardarCuaderno(listOf(CeldaGuardada(TipoCelda.EXPRESION, "a + 1")))
        val p1 = s.proyectoActivo.value
        s.cambiarNivel(Nivel.AVANZADO)
        assertEquals(Nivel.AVANZADO, s.proyectoActivo.value.nivel)
        s.cambiarNivel(Nivel.SIMPLE)
        s.cambiarNivel(Nivel.INTERMEDIO)
        // nada se ha perdido por el camino
        assertEquals(listOf("a"), s.definiciones.value.variables.map { it.nombre })
        assertEquals(listOf("f"), s.definiciones.value.funciones.map { it.nombre })
        assertEquals(1, s.cuaderno.value.size)
        // un proyecto nuevo empieza con el nivel del que estaba abierto; luego cada uno tiene el suyo
        val p2 = s.crearProyecto("Otro")
        assertEquals(Nivel.INTERMEDIO, s.proyectoActivo.value.nivel)
        s.cambiarNivel(Nivel.AVANZADO)
        s.cambiarProyecto(p1.id)
        assertEquals(Nivel.INTERMEDIO, s.proyectoActivo.value.nivel)
        // y sobrevive a cerrar y abrir
        val reabierta = sesion(almacen)
        assertEquals(Nivel.INTERMEDIO, reabierta.proyectoActivo.value.nivel)
        assertEquals(Nivel.AVANZADO, reabierta.proyectos.value.first { it.id == p2.id }.nivel)
    }

    @Test
    fun `duplicar, exportar e importar conservan el nivel`() = runBlocking<Unit> {
        val s = sesion()
        s.cambiarNivel(Nivel.AVANZADO)
        val id = s.proyectoActivo.value.id
        val copia = s.duplicarProyecto(id)
        assertEquals(Nivel.AVANZADO, s.proyectos.value.first { it.id == copia.id }.nivel)
        val json = s.exportarProyecto(id)
        assertTrue(json.contains("\"nivel\": \"AVANZADO\""))
        s.cambiarNivel(Nivel.SIMPLE)
        val importado = s.importarComoNuevo(json)
        assertEquals(Nivel.AVANZADO, s.proyectos.value.first { it.id == importado.id }.nivel)
        // un archivo sin nivel (de antes de esta fase) toma el del proyecto abierto
        val sinNivel = s.importarComoNuevo(json.replace(Regex("\\s*\"nivel\": \"AVANZADO\","), ""))
        assertEquals(Nivel.SIMPLE, s.proyectos.value.first { it.id == sinNivel.id }.nivel)
    }

    @Test
    fun `los ajustes de la app se guardan, se leen al reabrir y vuelven a los de por omision al borrar todo`() = runBlocking<Unit> {
        val almacen = AlmacenEnMemoria()
        val s = sesion(almacen)
        assertEquals(AjustesApp(), s.ajustes.value)
        s.cambiarAjustes { it.copy(tema = Tema.OSCURO, escala = 1.15f, tiempoMaximoS = 120, evaluacionesMaximas = 100_000_000L, favoritas = setOf("sin", "sqrt")) }
        assertEquals(120_000L, s.limites.maxTiempoMs)
        assertEquals(100_000_000L, s.limites.maxEvaluaciones)
        val reabierta = sesion(almacen)
        assertEquals(Tema.OSCURO, reabierta.ajustes.value.tema)
        assertEquals(1.15f, reabierta.ajustes.value.escala)
        assertEquals(setOf("sin", "sqrt"), reabierta.ajustes.value.favoritas)
        assertEquals(120_000L, reabierta.limites.maxTiempoMs)
        // los ajustes no son de un proyecto: cambiar de proyecto no los toca
        reabierta.crearProyecto("Otro")
        assertEquals(Tema.OSCURO, reabierta.ajustes.value.tema)
        reabierta.borrarTodo()
        assertEquals(AjustesApp(), reabierta.ajustes.value)
        assertEquals(AjustesApp(), sesion(almacen).ajustes.value)
    }

    @Test
    fun `un ajuste ilegible o fuera de las opciones se lee como el de por omision`() {
        val a = AjustesApp.desde(mapOf(AjustesApp.TEMA to "MORADO", AjustesApp.ESCALA to "7", AjustesApp.TIEMPO to "abc", AjustesApp.EVALUACIONES_CLAVE to "5", AjustesApp.FAVORITAS to " sin, ,cos"))
        assertEquals(AjustesApp(favoritas = setOf("sin", "cos")), a)
        assertEquals(AjustesApp.desde(AjustesApp(tema = Tema.CLARO, escala = 0.85f, perfilTeclado = "ALGEBRA").aClaves()), AjustesApp(tema = Tema.CLARO, escala = 0.85f, perfilTeclado = "ALGEBRA"))
    }

    @Test
    fun `el teclado alternativo esta activado por omision, se guarda y lo ilegible vuelve a activado`() {
        assertTrue(AjustesApp().tecladoAlternativo)
        val sin = AjustesApp(tecladoAlternativo = false)
        assertEquals(sin, AjustesApp.desde(sin.aClaves()))
        assertTrue(AjustesApp.desde(mapOf(AjustesApp.TECLADO_ALTERNATIVO to "quizá")).tecladoAlternativo)
    }

    @Test
    fun `fase 18B - el tamano de las alternativas es mediano por omision y el teclado de los modulos el de la app`() {
        val d = AjustesApp()
        assertEquals(es.rafael.calcnumerica.nativa.datos.TamanoAlternativas.MEDIANO, d.tamanoAlternativas)
        assertTrue(d.tecladoAppEnModulos)
        // también para quien ya tenía la app (sin las claves nuevas) y con un valor ilegible
        assertEquals(d.tamanoAlternativas, AjustesApp.desde(emptyMap()).tamanoAlternativas)
        assertTrue(AjustesApp.desde(mapOf(AjustesApp.TECLADO_MODULOS to "otro")).tecladoAppEnModulos)
        for (t in es.rafael.calcnumerica.nativa.datos.TamanoAlternativas.entries) for (app in listOf(true, false)) {
            val a = AjustesApp(tamanoAlternativas = t, tecladoAppEnModulos = app)
            assertEquals(a, AjustesApp.desde(a.aClaves()))
        }
        // tres tamaños crecientes: el actual (9 sp) y dos mayores
        assertEquals(listOf(9f, 11f, 13f), es.rafael.calcnumerica.nativa.datos.TamanoAlternativas.entries.map { it.sp })
    }
}
