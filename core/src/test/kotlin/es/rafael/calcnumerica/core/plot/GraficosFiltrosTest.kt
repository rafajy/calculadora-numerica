package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.signal.DisenoFiltros
import es.rafael.calcnumerica.core.signal.Espectrograma
import es.rafael.calcnumerica.core.signal.FamiliaIir
import es.rafael.calcnumerica.core.signal.FamiliaOndicula
import es.rafael.calcnumerica.core.signal.Ondiculas
import es.rafael.calcnumerica.core.signal.TipoFiltroDigital
import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Fase 25H: el diagrama de polos y ceros, el espectrograma y los coeficientes de ondícula. */
class GraficosFiltrosTest {
    @Test
    fun `polos, ceros, espectrograma y coeficientes`() {
        val f = (DisenoFiltros.iir(FamiliaIir.BUTTERWORTH, TipoFiltroDigital.PASO_BAJO, 4, 100.0, 1000.0) as Resultado.Exito).valor
        val e = GraficosFiltros.polosCeros(f)
        assertTrue(e.primitivas.any { it is Polilinea && it.color == GraficosFiltros.COLOR_POLO })
        assertTrue(e.primitivas.any { it is Polilinea && it.color == GraficosFiltros.COLOR_CERO })
        val s = (Espectrograma.calcular(DoubleArray(2000) { sin(2 * PI * 100 * it / 1000.0) }, 1000.0, 128, 64) as Resultado.Exito).valor
        val r = GraficosFiltros.espectrograma(s).primitivas.filterIsInstance<Rejilla>().single()
        assertEquals(s.tiempos.size * s.frecuencias.size, r.colores.size)
        val o = (Ondiculas.transformar(DoubleArray(64) { it.toDouble() }, FamiliaOndicula.HAAR, 3) as Resultado.Exito).valor
        assertEquals(3, GraficosFiltros.coeficientes(o).primitivas.count { it is LineaHorizontal })
    }
}
