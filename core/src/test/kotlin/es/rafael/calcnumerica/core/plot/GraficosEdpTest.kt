package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.pde.Calor
import es.rafael.calcnumerica.core.pde.EsquemaCalor
import es.rafael.calcnumerica.core.pde.Frontera
import es.rafael.calcnumerica.core.pde.Poisson
import es.rafael.calcnumerica.core.pde.ProblemaCalor
import es.rafael.calcnumerica.core.pde.ProblemaPoisson
import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GraficosEdpTest {
    private val cero = Frontera.Dirichlet { 0.0 }

    @Test
    fun `perfiles con ventana fija y mapa x-t acotado`() {
        val s = (Calor.resolver(ProblemaCalor(1.0, 0.0, 1.0, 0.2, { x -> sin(PI * x) }, cero, cero), 300, 1000, EsquemaCalor.CRANK_NICOLSON) as Resultado.Exito).valor
        assertEquals(201, s.perfiles.size, "perfiles guardados")
        val v = GraficosEdp.ventana(s)
        val a = GraficosEdp.perfil(s, 0, v)
        val b = GraficosEdp.perfil(s, 200, v)
        assertEquals(a.ejeY, b.ejeY, "la animación no reescala")
        val (m, rango) = GraficosEdp.espacioTiempo(s)
        val r = m.primitivas.single() as Rejilla
        assertTrue(r.filas <= GraficosEdp.MAX_CELDAS && r.columnas <= GraficosEdp.MAX_CELDAS)
        assertEquals(1.0, rango.second, 1e-3) // las 120 columnas muestreadas no incluyen x = ½ exactamente
        assertTrue(rango.first >= -1e-12)
    }

    @Test
    fun `mapa x-y y corte de poisson`() {
        val p = ProblemaPoisson(0.0, 2.0, 0.0, 1.0, { _, _ -> 0.0 }, cero, cero, cero, Frontera.Dirichlet { x -> sin(PI * x / 2) })
        val s = (Poisson.resolver(p, 20, 10) as Resultado.Exito).valor
        val (m, _) = GraficosEdp.mapa(s)
        val r = m.primitivas.single() as Rejilla
        assertEquals(11, r.filas); assertEquals(21, r.columnas)
        assertEquals(2.0, r.xMax)
        assertTrue(GraficosEdp.corte(s).primitivas.isNotEmpty())
    }
}
