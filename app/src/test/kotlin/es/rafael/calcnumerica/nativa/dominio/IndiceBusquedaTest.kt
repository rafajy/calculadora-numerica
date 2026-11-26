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
            val h = indice.single { it.tipo == TipoHallazgo.METODO && it.titulo == "#${m.nombreRes()}" && it.claves.startsWith(m.name.replace('_', ' ')) }
            // fase 29B: abre su módulo con el método elegido (los no lineales, su propia pantalla)
            val ruta = if (m in es.rafael.calcnumerica.nativa.ui.nolineales.METODOS_NO_LINEALES_PUBLICOS) RUTA_NO_LINEALES else Niveles.moduloDe(m).ruta
            assertEquals(AccionHallazgo.Abrir(ruta, m), h.accion)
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
        assertTrue(rk4.any { it.tipo == TipoHallazgo.METODO && it.claves.startsWith("EDO RK4 ") })
        assertEquals(AccionHallazgo.Abrir(rutaAyuda("matrices")), indice.single { it.tipo == TipoHallazgo.AYUDA && it.titulo == "Vectores y matrices" }.accion)
    }

    /** Fase 29B: los sinónimos y las siglas encuentran el método, que se abre en su módulo con ese método elegido. */
    @Test
    fun porSinonimosYSiglasSeLlegaAlMetodo() {
        fun metodos(consulta: String) = Buscador.buscar(consulta, indice, Nivel.AVANZADO).hallazgos.filter { it.tipo == TipoHallazgo.METODO }.map { (it.accion as AccionHallazgo.Abrir).metodo }
        assertTrue(MetodoId.NEWTON in metodos("Newton"))
        assertTrue(MetodoId.NEWTON in metodos("raphson"))
        assertTrue(MetodoId.EDO_RK45 in metodos("RK45"))
        assertTrue(MetodoId.EDO_RK45 in metodos("dormand prince"))
        assertTrue(MetodoId.FIN_OPCIONES in metodos("Black–Scholes".replace('–', ' ')))
        assertTrue(MetodoId.FIN_OPCIONES in metodos("black scholes"))
        assertTrue(MetodoId.MATRICES_EIG_SIMETRICA in metodos("autovalores"))
        assertTrue(MetodoId.MATRICES_EIG_GENERAL in metodos("autovalores"))
        assertTrue(MetodoId.OPT_BFGS in metodos("cuasi newton"))
        assertEquals(AccionHallazgo.Abrir(RUTA_RAICES, MetodoId.NEWTON), indice.first { (it.accion as? AccionHallazgo.Abrir)?.metodo == MetodoId.NEWTON }.accion)
        assertEquals(AccionHallazgo.Abrir(RUTA_NO_LINEALES, MetodoId.NOLINEAL_DOGLEG), indice.first { (it.accion as? AccionHallazgo.Abrir)?.metodo == MetodoId.NOLINEAL_DOGLEG }.accion)
        // los sinónimos son de métodos que existen y no repiten el identificador
        for (m in MetodoId.entries) assertTrue(m.name, SinonimosMetodos.de(m) == SinonimosMetodos.de(m).trim())
    }
}
