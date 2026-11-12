package es.rafael.calcnumerica.nativa.dominio

import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Nivel
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.nativa.sesion.Definiciones
import es.rafael.calcnumerica.nativa.sesion.FuncionVista
import es.rafael.calcnumerica.nativa.sesion.VariableVista
import es.rafael.calcnumerica.nativa.ui.nombreRes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** El índice de la búsqueda tiene TODO: cada módulo, cada método (que lleva a su módulo, con su nivel efectivo), cada función y lo del usuario. */
class IndiceBusquedaTest {
    private val texto: (Int) -> String = { "#$it" }
    private val ayuda = Ayuda.leer(File("src/main/res/raw/ayuda.json").readText(Charsets.UTF_8))
    private val defs = Definiciones(listOf(VariableVista("precio", null, Valor.Escalar(2.5))), listOf(FuncionVista("g", listOf("x"), "x^2")))
    private val indice = IndiceBusqueda.construir(texto, ayuda, defs)

    @Test
    fun estanTodosLosModulosMetodosYFunciones() {
        assertEquals(Modulo.entries.size, indice.count { it.tipo == TipoHallazgo.MODULO })
        assertEquals(MetodoId.entries.size, indice.count { it.tipo == TipoHallazgo.METODO })
        assertEquals(FuncionesLenguaje.TODAS.size, indice.count { it.tipo == TipoHallazgo.FUNCION })
        assertEquals(ayuda.size, indice.count { it.tipo == TipoHallazgo.AYUDA })
        for (m in MetodoId.entries) {
            val h = indice.single { it.tipo == TipoHallazgo.METODO && it.titulo == "#${m.nombreRes()}" && it.claves == m.name.replace('_', ' ') }
            assertEquals(AccionHallazgo.Abrir(Niveles.moduloDe(m).ruta), h.accion)
            assertEquals(Niveles.efectivo(m), h.nivel)
        }
    }

    @Test
    fun loDelUsuarioSeInsertaEnLaCalculadora() {
        assertEquals(AccionHallazgo.Insertar("precio"), indice.single { it.titulo == "precio" }.accion)
        assertEquals("2,5", indice.single { it.titulo == "precio" }.detalle)
        assertEquals(AccionHallazgo.Insertar("g("), indice.single { it.titulo == "g(x) = x^2" }.accion)
        assertEquals(AccionHallazgo.Insertar("det("), indice.single { it.tipo == TipoHallazgo.FUNCION && it.claves.startsWith("det ") }.accion)
    }

    @Test
    fun seBuscaPorElNombreInternoDelMetodoYLasSeccionesAbrenLaAyuda() {
        // las claves llevan el identificador («toms748», «rk4»): se encuentra aunque el nombre visible sea otro
        val rk4 = Buscador.buscar("edo rk4", indice, Nivel.AVANZADO).hallazgos
        assertTrue(rk4.any { it.tipo == TipoHallazgo.METODO && it.claves == "EDO RK4" })
        assertEquals(AccionHallazgo.Abrir(rutaAyuda("matrices")), indice.single { it.tipo == TipoHallazgo.AYUDA && it.titulo == "Vectores y matrices" }.accion)
    }
}
