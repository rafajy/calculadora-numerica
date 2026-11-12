package es.rafael.calcnumerica.nativa.dominio

import es.rafael.calcnumerica.core.common.Nivel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BuscadorTest {
    private val raices = Hallazgo(TipoHallazgo.MODULO, "Raíces de ecuaciones", "f(x) = 0", AccionHallazgo.Abrir(RUTA_RAICES))
    private val toms = Hallazgo(TipoHallazgo.METODO, "TOMS 748", "En Raíces de ecuaciones", AccionHallazgo.Abrir(RUTA_RAICES), Nivel.AVANZADO)
    private val rk4 = Hallazgo(TipoHallazgo.METODO, "Runge-Kutta clásico (RK4)", "En EDO", AccionHallazgo.Abrir(RUTA_EDO), Nivel.INTERMEDIO, claves = "rk4 runge kutta")
    private val sqrt = Hallazgo(TipoHallazgo.FUNCION, "sqrt", "Raíz cuadrada", AccionHallazgo.Insertar("sqrt("))
    private val anio = Hallazgo(TipoHallazgo.MIA, "año", "variable", AccionHallazgo.Insertar("año"))
    private val indice = listOf(toms, rk4, sqrt, raices, anio)

    @Test
    fun noDistingueMayusculasNiTildes() {
        assertEquals("raices de ecuaciones", Buscador.normalizar("  RAÍCES   de  Ecuaciones "))
        assertEquals(listOf(sqrt), Buscador.buscar("RAIZ", indice, Nivel.AVANZADO).hallazgos) // «Raíz cuadrada»
        assertEquals(listOf(anio), Buscador.buscar("ano", indice, Nivel.AVANZADO).hallazgos)
    }

    @Test
    fun lasPalabrasDebenEstarTodasYLoQueEmpiezaIgualVaPrimero() {
        // «raíces» al principio del título del módulo; en el detalle de TOMS 748 y de una función: primero el módulo, luego por tipo
        val conRaices = listOf(toms, rk4, sqrt.copy(detalle = "Raíces cuadradas"), raices, anio)
        assertEquals(listOf(raices, toms, conRaices[2]), Buscador.buscar("raic", conRaices, Nivel.AVANZADO).hallazgos)
        assertEquals(listOf(raices, toms), Buscador.buscar("raices ecuaciones", indice, Nivel.AVANZADO).hallazgos)
        assertTrue(Buscador.buscar("raices nada", indice, Nivel.AVANZADO).hallazgos.isEmpty())
        // las claves también se buscan, y una palabra dentro del título cuenta como «empieza por»
        assertEquals(listOf(rk4), Buscador.buscar("rk4", indice, Nivel.AVANZADO).hallazgos)
        assertEquals(listOf(rk4), Buscador.buscar("kutta", indice, Nivel.AVANZADO).hallazgos)
        assertTrue(Buscador.buscar("   ", indice, Nivel.AVANZADO).hallazgos.isEmpty())
    }

    @Test
    fun loDeNivelesSuperioresSeCuentaAparte() {
        val b = Buscador.buscar("raices", indice, Nivel.SIMPLE)
        assertEquals(listOf(raices), b.hallazgos)
        assertEquals(1, b.enNivelesSuperiores) // TOMS 748
        val todo = Buscador.buscar("raices", indice, Nivel.SIMPLE, todosLosNiveles = true)
        assertEquals(listOf(raices, toms), todo.hallazgos)
        assertEquals(0, todo.enNivelesSuperiores)
    }
}
