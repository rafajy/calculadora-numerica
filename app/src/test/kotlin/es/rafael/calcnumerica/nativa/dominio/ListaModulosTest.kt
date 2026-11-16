package es.rafael.calcnumerica.nativa.dominio

import es.rafael.calcnumerica.core.common.Nivel
import es.rafael.calcnumerica.nativa.datos.AjustesApp
import es.rafael.calcnumerica.nativa.sesion.Definiciones
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Fase 20B: el buscador de la lista de módulos, los módulos desactivados en Ajustes y la vista compacta. */
class ListaModulosTest {
    /** Nombres y descripciones de prueba: los reales en español para los que se buscan, el código para el resto. */
    private val textos = mapOf(
        Modulo.RAICES.nombre to "Raíces de ecuaciones",
        Modulo.RAICES.descripcion to "Resuelve f(x) = 0 con 12 métodos",
        Modulo.EDO.nombre to "EDO de valor inicial",
        Modulo.EDO.descripcion to "Ecuaciones diferenciales ordinarias",
        Modulo.CONTORNO.nombre to "Problemas de contorno",
        Modulo.CONTORNO.descripcion to "Ecuaciones diferenciales con condiciones en los extremos",
    )
    private val texto: (Int) -> String = { textos[it] ?: "#$it" }

    @Test
    fun sinConsultaNiOcultosSonLosDelNivel() {
        for (n in Nivel.entries) assertEquals(Niveles.modulos(n), ListaModulos.visibles(n, emptySet(), "", texto))
    }

    @Test
    fun laConsultaNoDistingueMayusculasNiTildesYBuscaEnLaDescripcion() {
        assertEquals(listOf(Modulo.RAICES), ListaModulos.visibles(Nivel.AVANZADO, emptySet(), "RAICES", texto))
        assertEquals(listOf(Modulo.RAICES), ListaModulos.visibles(Nivel.AVANZADO, emptySet(), "raíces", texto))
        // cada palabra debe aparecer, en el nombre o en la descripción
        assertEquals(listOf(Modulo.EDO, Modulo.CONTORNO), ListaModulos.visibles(Nivel.AVANZADO, emptySet(), "ecuaciones diferenciales", texto))
        assertEquals(listOf(Modulo.CONTORNO), ListaModulos.visibles(Nivel.AVANZADO, emptySet(), "diferenciales extremos", texto))
        assertTrue(ListaModulos.visibles(Nivel.AVANZADO, emptySet(), "zzz", texto).isEmpty())
        // lo de niveles superiores no sale aunque coincida
        assertTrue(ListaModulos.visibles(Nivel.SIMPLE, emptySet(), "contorno", texto).isEmpty())
    }

    @Test
    fun losDesactivadosNoSalenYLaCalculadoraNoSePuedeDesactivar() {
        val sin = ListaModulos.visibles(Nivel.AVANZADO, setOf(Modulo.RAICES, Modulo.EDO, Modulo.CALCULADORA), "", texto)
        assertFalse(Modulo.RAICES in sin)
        assertFalse(Modulo.EDO in sin)
        assertTrue(Modulo.CALCULADORA in sin)
        assertFalse(Modulo.CALCULADORA.desactivable)
        assertTrue(Modulo.entries.filter { it != Modulo.CALCULADORA }.all { it.desactivable })
    }

    @Test
    fun losAjustesGuardanLosDesactivadosYLaVistaYDescartanLoQueNoVale() {
        val a = AjustesApp(modulosOcultos = setOf(Modulo.RAICES.name, Modulo.EDO.name), catalogoCompacto = true)
        assertEquals(a, AjustesApp.desde(a.aClaves()))
        assertEquals(setOf(Modulo.RAICES, Modulo.EDO), a.ocultos)
        // por omisión: todos activados y la lista detallada
        assertTrue(AjustesApp().modulosOcultos.isEmpty())
        assertFalse(AjustesApp().catalogoCompacto)
        // un nombre que no existe y la calculadora se ignoran
        val leida = AjustesApp.desde(mapOf(AjustesApp.MODULOS_OCULTOS to "RAICES, NO_EXISTE ,CALCULADORA,", AjustesApp.CATALOGO to "rara"))
        assertEquals(setOf(Modulo.RAICES.name), leida.modulosOcultos)
        assertFalse(leida.catalogoCompacto)
    }

    @Test
    fun laBusquedaDeLaBarraNoMuestraLosModulosDesactivadosNiSusMetodos() {
        val ayuda = Ayuda.leer(File("src/main/res/raw/ayuda.json").readText(Charsets.UTF_8))
        val todo = IndiceBusqueda.construir(texto, ayuda, Definiciones(emptyList(), emptyList()))
        val sinRaices = IndiceBusqueda.construir(texto, ayuda, Definiciones(emptyList(), emptyList()), ocultos = setOf(Modulo.RAICES))
        val abreRaices = { h: Hallazgo -> h.accion == AccionHallazgo.Abrir(Modulo.RAICES.ruta) }
        assertTrue(todo.any(abreRaices))
        assertFalse(sinRaices.any(abreRaices))
        assertEquals(todo.count { it.tipo == TipoHallazgo.FUNCION }, sinRaices.count { it.tipo == TipoHallazgo.FUNCION })
    }
}
