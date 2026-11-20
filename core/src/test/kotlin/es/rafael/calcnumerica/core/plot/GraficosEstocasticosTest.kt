package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.ode.EsquemaEde
import es.rafael.calcnumerica.core.ode.Estocasticas
import es.rafael.calcnumerica.core.ode.ProblemaEstocastico
import es.rafael.calcnumerica.core.ode.ProblemaRetardo
import es.rafael.calcnumerica.core.ode.Retardo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Fase 25F: los dibujos de retardos y estocásticas: discontinuidades, banda, muestras, histograma de área 1 y órdenes en log-log. */
class GraficosEstocasticosTest {
    @Test
    fun `retardo y estocasticas`() {
        val s = (Retardo.resolver(ProblemaRetardo({ _, _, r -> doubleArrayOf(-r[0][0]) }, doubleArrayOf(1.0), { doubleArrayOf(1.0) }, 0.0, 3.0)) as Resultado.Exito).valor
        val e = GraficosEstocasticos.retardo(s, listOf("y"))
        assertEquals(3, e.primitivas.count { it is LineaVertical })
        val p = ProblemaEstocastico({ _, x -> doubleArrayOf(-x[0]) }, { _, _ -> doubleArrayOf(1.0) }, doubleArrayOf(0.0), 0.0, 1.0)
        val sim = (Estocasticas.simular(p, EsquemaEde.EULER_MARUYAMA, 100, 500, 1) as Resultado.Exito).valor
        val t = GraficosEstocasticos.trayectorias(sim, 0, "x")
        assertEquals(1, t.primitivas.count { it is Relleno })
        assertEquals(20, t.primitivas.count { it is Polilinea && it.color == GraficosEstocasticos.COLOR_MUESTRA })
        val h = GraficosEstocasticos.histograma(sim, 0, "x", 20)
        val area = h.primitivas.filterIsInstance<Relleno>().sumOf { (it.xs[1] - it.xs[0]) * it.ys[2] }
        assertEquals(1.0, area, 1e-12)
        val o = (Estocasticas.ordenes(p, trayectorias = 50, kMin = 2, kMax = 4) as Resultado.Exito).valor
        assertTrue(GraficosEstocasticos.ordenes(o).ejeX.escala == TipoEscala.LOGARITMICA)
    }
}
