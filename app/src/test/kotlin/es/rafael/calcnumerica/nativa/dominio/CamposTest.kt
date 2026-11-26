package es.rafael.calcnumerica.nativa.dominio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fase 29B: los 21 campos del catálogo y los recientes y favoritos. */
class CamposTest {
    @Test
    fun todoModuloEstaEnUnSoloCampoYNingunCampoTieneUnoSolo() {
        assertEquals(21, Campo.entries.size)
        for (m in Modulo.entries) {
            val donde = Campo.entries.filter { m in it.modulos }
            assertEquals("$m está en $donde", 1, donde.size)
            assertEquals(donde.single(), Campo.de(m))
        }
        for (c in Campo.entries) {
            assertTrue("$c tiene ${c.modulos.size} módulos", c.modulos.size >= 2)
            assertEquals("$c repite módulos", c.modulos.size, c.modulos.distinct().size)
        }
        assertEquals(Modulo.entries.size, Campo.entries.sumOf { it.modulos.size })
        // la Calculadora está en su campo (y el primero), los colores son distintos y opacos
        assertEquals(Campo.NUMEROS, Campo.de(Modulo.CALCULADORA))
        assertEquals(Campo.entries.size, Campo.entries.map { it.colorClaro }.distinct().size)
        for (c in Campo.entries) assertTrue(c.name, c.colorClaro ushr 24 == 0xFFL && c.colorOscuro ushr 24 == 0xFFL)
    }

    @Test
    fun losRecientesSonLosCuatroUltimosSinRepetirYSinLaCalculadora() {
        var r = emptyList<Modulo>()
        for (m in listOf(Modulo.RAICES, Modulo.EDO, Modulo.CALCULADORA, Modulo.MATRICES, Modulo.RAICES, Modulo.FOURIER, Modulo.ESTADISTICA)) r = CatalogoPersonal.anadirReciente(r, m)
        assertEquals(listOf(Modulo.ESTADISTICA, Modulo.FOURIER, Modulo.RAICES, Modulo.MATRICES), r)
        assertEquals(r, CatalogoPersonal.leer(CatalogoPersonal.escribir(r)))
        // un nombre que ya no existe (otra versión) se omite
        assertEquals(listOf(Modulo.EDO), CatalogoPersonal.leer("NO_EXISTE, EDO,EDO"))
        assertEquals(emptyList<Modulo>(), CatalogoPersonal.leer(null))
    }

    @Test
    fun losFavoritosSeMarcanYSeQuitanEnOrden() {
        var f = emptyList<Modulo>()
        f = CatalogoPersonal.alternarFavorito(f, Modulo.EDO)
        f = CatalogoPersonal.alternarFavorito(f, Modulo.RAICES)
        f = CatalogoPersonal.alternarFavorito(f, Modulo.EDO)
        f = CatalogoPersonal.alternarFavorito(f, Modulo.FOURIER)
        assertEquals(listOf(Modulo.RAICES, Modulo.FOURIER), f)
    }

    @Test
    fun elModuloDeUnaRuta() {
        assertEquals(Modulo.RAICES, CatalogoPersonal.moduloDeRuta(RUTA_RAICES))
        assertEquals(Modulo.QUE_NUMERO, CatalogoPersonal.moduloDeRuta("$RUTA_QUE_NUMERO?ans={ans}"))
        assertEquals(Modulo.GRAFICOS, CatalogoPersonal.moduloDeRuta(RUTA_GRAFICOS))
        assertNull(CatalogoPersonal.moduloDeRuta(RUTA_AJUSTES))
        assertNull(CatalogoPersonal.moduloDeRuta(null))
    }
}
