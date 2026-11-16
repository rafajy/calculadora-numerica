package es.rafael.calcnumerica.nativa.dominio

import es.rafael.calcnumerica.nativa.sesion.FuncionVista
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fase 20C: el buscador de «Todas f(x)» y el de la lista de funciones del usuario. */
class BusquedaFuncionesTest {
    private val texto: (Int) -> String = { "#$it" }

    @Test
    fun todasFxSeFiltraPorNombreFirmaYDescripcionYSeCombinaConElGrupo() {
        assertEquals(FuncionesLenguaje.TODAS, FuncionesLenguaje.buscar("", texto))
        assertEquals(FuncionesLenguaje.de(GrupoFuncion.entries.first()), FuncionesLenguaje.buscar("  ", texto, GrupoFuncion.entries.first()))
        val raiz = FuncionesLenguaje.buscar("SQRT", texto)
        assertTrue(raiz.any { it.nombre == "sqrt" })
        assertTrue(raiz.all { "sqrt" in Buscador.normalizar("${it.nombre} ${it.firma}") })
        // la descripción también cuenta (aquí, el texto de prueba «#id» del recurso)
        val sqrt = FuncionesLenguaje.TODAS.first { it.nombre == "sqrt" }
        assertTrue(sqrt in FuncionesLenguaje.buscar("#${sqrt.descripcion}", texto))
        // con un grupo elegido, solo los de ese grupo
        val sin = FuncionesLenguaje.TODAS.first { it.nombre == "sin" }
        val enSuGrupo = FuncionesLenguaje.buscar("sin", texto, sin.grupo)
        assertTrue(sin in enSuGrupo)
        assertTrue(enSuGrupo.all { it.grupo == sin.grupo })
        assertTrue(FuncionesLenguaje.buscar("zzzz", texto).isEmpty())
    }

    @Test
    fun lasFuncionesDelUsuarioSeFiltranPorNombreYCuerpo() {
        val f = FuncionVista("f", listOf("x"), "x^2 + 1")
        val area = FuncionVista("area", listOf("r"), "pi*r^2")
        val todas = listOf(f, area)
        assertEquals(todas, Buscador.filtrarFunciones(todas, ""))
        assertEquals(listOf(area), Buscador.filtrarFunciones(todas, "ÁREA"))
        assertEquals(listOf(f), Buscador.filtrarFunciones(todas, "x^2"))
        assertEquals(listOf(area), Buscador.filtrarFunciones(todas, "pi r"))
        assertTrue(Buscador.filtrarFunciones(todas, "zzz").isEmpty())
    }
}
