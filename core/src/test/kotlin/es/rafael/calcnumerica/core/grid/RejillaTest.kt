package es.rafael.calcnumerica.core.grid

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Fase 24G (T7): rejillas discretas. Validación del fichero: en el juego de la vida un planeador se desplaza (1, 1) cada 4 generaciones y un
 * parpadeador tiene periodo 2; misma semilla, misma evolución; ninguna celda en dos estados (ni fuera de los válidos). Más: las reglas B/S, los
 * bordes fijos y periódicos, la vecindad de von Neumann, los recuentos, la actualización aleatoria con semilla y el límite de fotogramas.
 */
class RejillaTest {
    private fun <V : ConSalidas> exito(r: Resultado<V>) = assertIs<Resultado.Exito<V>>(r, r.toString())
    private fun error(r: Resultado<*>): ErrorNumerico = assertIs<Resultado.Fallo>(r, r.toString()).error

    private fun conVivas(filas: Int, columnas: Int, vivas: List<Pair<Int, Int>>) = Rejilla(filas, columnas, 2).also { r -> for ((i, j) in vivas) r[i, j] = 1 }

    private fun vivas(f: ByteArray, columnas: Int): Set<Pair<Int, Int>> = f.indices.filter { f[it].toInt() == 1 }.map { it / columnas to it % columnas }.toSet()

    @Test
    fun `reglas B-S`() {
        val vida = assertNotNull(Automatas.leerRegla("B3/S23"))
        assertEquals(setOf(3), vida.nacer)
        assertEquals(setOf(2, 3), vida.sobrevivir)
        val seeds = assertNotNull(Automatas.leerRegla("b2/s"))
        assertEquals(setOf(2), seeds.nacer)
        assertTrue(seeds.sobrevivir.isEmpty())
        assertEquals(setOf(3, 6), Automatas.leerRegla("B36/S23")!!.nacer) // HighLife
        assertNull(Automatas.leerRegla("B9/S2"))
        assertNull(Automatas.leerRegla("hola"))
        assertNull(Automatas.leerRegla("S23/B3/x"))
        assertEquals(setOf(3), Automatas.leerRegla("S23/B3")!!.nacer)
    }

    @Test
    fun `el planeador se desplaza 1, 1 cada 4 generaciones y el parpadeador tiene periodo 2`() {
        val planeador = listOf(0 to 1, 1 to 2, 2 to 0, 2 to 1, 2 to 2)
        val r = exito(Automatas.vida(conVivas(12, 12, planeador), Automatas.leerRegla("B3/S23")!!, 8, BordeRejilla.PERIODICO, Vecindad.MOORE))
        assertEquals(MetodoId.REJILLA_AUTOMATA, r.metodo)
        val e = r.valor
        assertEquals(9, e.fotogramas.size) // 0…8
        val v0 = vivas(e.fotogramas[0], 12)
        assertEquals(v0.map { (i, j) -> i + 1 to j + 1 }.toSet(), vivas(e.fotogramas[4], 12))
        assertEquals(v0.map { (i, j) -> i + 2 to j + 2 }.toSet(), vivas(e.fotogramas[8], 12))
        for (k in 0..8) assertEquals(5, e.recuentos[k][1])
        // parpadeador: periodo 2 (y no 1)
        val p = exito(Automatas.vida(conVivas(5, 5, listOf(2 to 1, 2 to 2, 2 to 3)), Automatas.leerRegla("B3/S23")!!, 4, BordeRejilla.FIJO, Vecindad.MOORE)).valor
        assertContentEquals(p.fotogramas[0], p.fotogramas[2])
        assertContentEquals(p.fotogramas[1], p.fotogramas[3])
        assertFalse(p.fotogramas[0].contentEquals(p.fotogramas[1]))
        assertEquals(setOf(1 to 2, 2 to 2, 3 to 2), vivas(p.fotogramas[1], 5))
    }

    @Test
    fun `bordes periodicos frente a fijos`() {
        // el planeador que cruza el borde: con el periódico reaparece por el otro lado; con el fijo deja de ser un planeador
        val planeador = listOf(0 to 1, 1 to 2, 2 to 0, 2 to 1, 2 to 2).map { (i, j) -> i + 3 to j + 3 }
        val per = exito(Automatas.vida(conVivas(6, 6, planeador), Automatas.leerRegla("B3/S23")!!, 12, BordeRejilla.PERIODICO, Vecindad.MOORE)).valor
        assertEquals(5, per.recuentos.last()[1])
        val v0 = vivas(per.fotogramas[0], 6)
        assertEquals(v0.map { (i, j) -> (i + 3) % 6 to (j + 3) % 6 }.toSet(), vivas(per.fotogramas[12], 6))
        val fijo = exito(Automatas.vida(conVivas(6, 6, planeador), Automatas.leerRegla("B3/S23")!!, 12, BordeRejilla.FIJO, Vecindad.MOORE)).valor
        assertTrue(fijo.recuentos.last()[1] != 5 || vivas(fijo.fotogramas[12], 6) != vivas(per.fotogramas[12], 6))
        // el bloque 2×2 en la esquina es estable con borde fijo
        val bloque = exito(Automatas.vida(conVivas(4, 4, listOf(0 to 0, 0 to 1, 1 to 0, 1 to 1)), Automatas.leerRegla("B3/S23")!!, 3, BordeRejilla.FIJO, Vecindad.MOORE)).valor
        assertContentEquals(bloque.fotogramas[0], bloque.fotogramas[3])
    }

    @Test
    fun `vecindad de von Neumann y vecinos con borde`() {
        val r = Rejilla(3, 3, 2)
        assertEquals(-1, r.vecino(0, 0, -1, 0, BordeRejilla.FIJO))
        assertEquals(6, r.vecino(0, 0, -1, 0, BordeRejilla.PERIODICO))
        assertEquals(4, Vecindad.VON_NEUMANN.desplazamientos.size)
        assertEquals(8, Vecindad.MOORE.desplazamientos.size)
        // B1/S con von Neumann desde un punto: un rombo que crece
        val c = exito(Automatas.vida(conVivas(9, 9, listOf(4 to 4)), Automatas.leerRegla("B1/S01234")!!, 2, BordeRejilla.FIJO, Vecindad.VON_NEUMANN)).valor
        assertEquals(1, c.recuentos[0][1])
        assertEquals(5, c.recuentos[1][1])
        assertEquals(9, c.recuentos[2][1]) // nacen las 4 puntas a distancia 2; las diagonales tienen 2 vecinas y no nacen
    }

    @Test
    fun `misma semilla, misma evolucion y ninguna celda fuera de sus estados`() {
        val a = Automatas.aleatoria(30, 30, doubleArrayOf(0.7, 0.3), Rng(42))
        val b = Automatas.aleatoria(30, 30, doubleArrayOf(0.7, 0.3), Rng(42))
        assertContentEquals(a.celdas, b.celdas)
        val c = Automatas.aleatoria(30, 30, doubleArrayOf(0.7, 0.3), Rng(43))
        assertFalse(a.celdas.contentEquals(c.celdas))
        val ea = exito(Automatas.vida(a, Automatas.leerRegla("B3/S23")!!, 50, BordeRejilla.PERIODICO, Vecindad.MOORE)).valor
        val eb = exito(Automatas.vida(b, Automatas.leerRegla("B3/S23")!!, 50, BordeRejilla.PERIODICO, Vecindad.MOORE)).valor
        for (k in ea.fotogramas.indices) assertContentEquals(ea.fotogramas[k], eb.fotogramas[k])
        for (f in ea.fotogramas) assertTrue(f.all { it.toInt() in 0..1 })
        for ((k, rc) in ea.recuentos.withIndex()) assertEquals(900, rc.sum(), "paso $k")
        // tres estados con la regla «Brian's Brain» escrita como síncrona propia: los estados siguen en 0..2
        val brain = SincronaRejilla { estado, vecinos, _, _ -> when (estado) { 1 -> 2; 2 -> 0; else -> if (vecinos[1] == 2) 1 else 0 } }
        val br = exito(Automatas.sincrona(Automatas.aleatoria(20, 20, doubleArrayOf(0.8, 0.1, 0.1), Rng(3)), 3, brain, 30, BordeRejilla.PERIODICO, Vecindad.MOORE)).valor
        for (f in br.fotogramas) assertTrue(f.all { it.toInt() in 0..2 })
    }

    @Test
    fun `actualizacion aleatoria secuencial con semilla`() {
        // difusión de un estado: cada celda copia a una vecina al azar (votante); misma semilla, mismo resultado; los estados siguen siendo válidos
        val regla = AsincronaRejilla { r, i, j, borde, rng ->
            val d = Vecindad.MOORE.desplazamientos[rng.siguienteInt(8)]
            val k = r.vecino(i, j, d.first, d.second, borde)
            if (k >= 0) r.celdas[i * r.columnas + j] = r.celdas[k]
        }
        val ini = Automatas.aleatoria(20, 20, doubleArrayOf(0.5, 0.5), Rng(1))
        val x = exito(Automatas.asincrona(ini, regla, 40, BordeRejilla.PERIODICO, 99)).valor
        val y = exito(Automatas.asincrona(ini, regla, 40, BordeRejilla.PERIODICO, 99)).valor
        for (k in x.fotogramas.indices) assertContentEquals(x.fotogramas[k], y.fotogramas[k])
        assertContentEquals(ini.celdas, Automatas.aleatoria(20, 20, doubleArrayOf(0.5, 0.5), Rng(1)).celdas) // la inicial no se toca
        for (f in x.fotogramas) assertTrue(f.all { it.toInt() in 0..1 })
    }

    @Test
    fun `limite de fotogramas guardados y errores`() {
        val e = exito(Automatas.vida(Automatas.aleatoria(10, 10, doubleArrayOf(0.5, 0.5), Rng(2)), Automatas.leerRegla("B3/S23")!!, 1000, BordeRejilla.PERIODICO, Vecindad.MOORE, maxFotogramas = 101)).valor
        assertEquals(101, e.fotogramas.size)
        assertEquals(0, e.pasos.first())
        assertEquals(1000, e.pasos.last())
        assertEquals(1001, e.recuentos.size) // los recuentos de todos los pasos
        assertIs<ErrorNumerico.ParametroInvalido>(error(Automatas.vida(Rejilla(10, 10, 2), Automatas.leerRegla("B3/S23")!!, -1, BordeRejilla.FIJO, Vecindad.MOORE)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Automatas.vida(Rejilla(10, 10, 3), Automatas.leerRegla("B3/S23")!!, 5, BordeRejilla.FIJO, Vecindad.MOORE)))
        assertTrue(runCatching { Rejilla(0, 5, 2) }.isFailure)
        assertTrue(runCatching { Rejilla(5, 5, 200) }.isFailure)
        val r = Rejilla(3, 3, 2)
        assertTrue(runCatching { r[1, 1] = 2 }.isFailure) // fuera de los estados
    }
}

class GraficosRejillaTest {
    @Test
    fun `el fotograma pone la fila 0 arriba y los recuentos van por estado`() {
        val r = Rejilla(3, 4, 2).also { it[0, 3] = 1 }
        val e = (Automatas.vida(r, Automatas.leerRegla("B3/S23")!!, 2, BordeRejilla.FIJO, Vecindad.MOORE) as Resultado.Exito).valor
        val esc = es.rafael.calcnumerica.core.plot.GraficosRejilla.fotograma(e, 0)
        val rej = esc.primitivas.single() as es.rafael.calcnumerica.core.plot.Rejilla
        val pal = es.rafael.calcnumerica.core.plot.GraficosRejilla.paleta(2)
        // la celda (0, 3) es la de arriba a la derecha: en la primitiva, la última fila (la de arriba)
        assertEquals(pal[1], rej.colores[2 * 4 + 3])
        assertEquals(pal[0], rej.colores[3])
        assertEquals(1, es.rafael.calcnumerica.core.plot.GraficosRejilla.recuentos(e).primitivas.size)
        assertEquals(2, es.rafael.calcnumerica.core.plot.GraficosRejilla.recuentos(e, sinCero = false).primitivas.size)
    }
}
