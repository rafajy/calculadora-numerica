package es.rafael.calcnumerica.core.common

import es.rafael.calcnumerica.core.recursoDePrueba
import java.lang.Math
import java.lang.System
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Fase 21E: la batería de autoverificación. En la JVM pasa entera; tiene todas las referencias de mpmath de los CSV; una referencia alterada
 * hace fallar exactamente ese caso (y dice a cuántos ulps); se cancela en menos de 500 ms.
 */
class BateriaReferenciasTest {
    private val casos = BateriaReferencias.casos()

    @Test
    fun `la bateria pasa entera en la JVM`() {
        val informe = BateriaReferencias.ejecutar(casos)
        val malos = informe.discrepancias.joinToString("\n") { "${it.caso.area} ${it.caso.descripcion}: ${it.obtenido ?: it.error} frente a ${it.caso.esperado} (${it.ulps} ulps)" }
        assertTrue(informe.discrepancias.isEmpty(), malos)
        assertFalse(informe.cancelada)
        assertEquals(casos.size, informe.total)
        assertEquals(casos.size, informe.correctas)
    }

    @Test
    fun `contiene todas las referencias de los CSV y cada area`() {
        fun n(recurso: String) = recursoDePrueba("/referencias/$recurso")!!.lines().count { it.isNotBlank() }
        val porArea = casos.groupingBy { it.area }.eachCount()
        assertEquals(n("funciones.csv"), porArea[AreaReferencia.FUNCIONES])
        assertEquals(n("integrales.csv"), porArea[AreaReferencia.INTEGRALES])
        assertEquals(n("impropias.csv"), porArea[AreaReferencia.IMPROPIAS])
        assertEquals(n("derivadas.csv"), porArea[AreaReferencia.DERIVADAS])
        assertEquals(BateriaReferencias.EXACTOS.size, porArea[AreaReferencia.EXACTOS])
        assertEquals(BateriaReferencias.BASILEA.size, porArea[AreaReferencia.SUMAS])
        assertTrue(porArea.getValue(AreaReferencia.RAICES) >= 3 && porArea.getValue(AreaReferencia.ALGEBRA) >= 3)
        assertTrue(casos.size >= 330, "${casos.size} casos")
        assertFalse(AreaReferencia.FICHAS in porArea, "las fichas las añade la app")
    }

    @Test
    fun `una referencia alterada hace fallar exactamente ese caso y dice a cuantos ulps`() {
        val k = casos.indexOfFirst { it.descripcion == "sin(1)" }
        val bueno = casos[k]
        // 5 ulps más allá: la tolerancia de sin es 4
        var e = bueno.esperado.single()
        repeat(5) { e = Math.nextUp(e) }
        val alterado = CasoReferencia(bueno.area, bueno.descripcion, listOf(e), bueno.tolerancia, bueno.calcular)
        val mutados = casos.toMutableList().also { it[k] = alterado }
        val informe = BateriaReferencias.ejecutar(mutados)
        assertEquals(listOf(alterado), informe.discrepancias.map { it.caso })
        assertEquals(5L, informe.discrepancias.single().ulps)
        assertEquals(mutados.size - 1, informe.correctas)
        // y una tolerancia más estricta de la cuenta, en un caso que no es exacto, también
        val m = casos.indexOfFirst { it.area == AreaReferencia.INTEGRALES && it.descripcion.startsWith("integral(exp(-x^2), x, 0") }
        val r = BateriaReferencias.comprobar(casos[m], ContextoLimitado(Limites.Predeterminados))
        assertTrue(r.correcto)
        val estricto = CasoReferencia(casos[m].area, casos[m].descripcion, casos[m].esperado, ToleranciaCaso.Relativa(0.0), casos[m].calcular)
        assertEquals(r.errorRelativo != 0.0, !BateriaReferencias.comprobar(estricto, ContextoLimitado(Limites.Predeterminados)).correcto)
    }

    @Test
    fun `un error del calculo es una discrepancia con su mensaje, no una excepcion`() {
        val roto = BateriaReferencias.expresion(AreaReferencia.FUNCIONES, "sqrt(", 1.0, ToleranciaCaso.Ulps(0))
        val r = BateriaReferencias.comprobar(roto, ContextoLimitado(Limites.Predeterminados))
        assertFalse(r.correcto)
        assertNotNull(r.error)
        val forma = CasoReferencia(AreaReferencia.FICHAS, "dos números", listOf(1.0, 2.0), ToleranciaCaso.Ulps(0)) { Calculado.Numeros(listOf(1.0)) }
        assertFalse(BateriaReferencias.comprobar(forma, ContextoLimitado(Limites.Predeterminados)).correcto)
    }

    @Test
    fun `tolerancias - ulps, relativa con suelo y el cero`() {
        assertTrue(BateriaReferencias.dentro(0.30000000000000004, 0.3, ToleranciaCaso.Ulps(1)))
        assertFalse(BateriaReferencias.dentro(0.30000000000000004, 0.3, ToleranciaCaso.Ulps(0)))
        assertTrue(BateriaReferencias.dentro(1e-9, 0.0, ToleranciaCaso.Relativa(1e-8, suelo = 1.0)))
        assertTrue(BateriaReferencias.dentro(1e-9, 0.0, ToleranciaCaso.Relativa(1e-8)))
        assertFalse(BateriaReferencias.dentro(1e-7, 0.0, ToleranciaCaso.Relativa(1e-8)))
        // escala: relativa de verdad en 1e-8 y en 1e8
        assertTrue(BateriaReferencias.dentro(1e8 * (1 + 1e-13), 1e8, ToleranciaCaso.Relativa(1e-12)))
        assertFalse(BateriaReferencias.dentro(1e-8 * (1 + 1e-11), 1e-8, ToleranciaCaso.Relativa(1e-12)))
        assertFalse(BateriaReferencias.dentro(Double.NaN, 1.0, ToleranciaCaso.Relativa(1.0)))
    }

    @Test
    fun `se cancela en menos de 500 ms y conserva lo hecho`() {
        val cancelar = AtomicBoolean(false)
        var avisos = 0
        var informe: InformeBateria? = null
        // casos lentos: la suma de 10⁷ términos repetida; se cancela a mitad de uno
        val lentos = List(50) { casos.last { it.area == AreaReferencia.SUMAS } }
        val hilo = Thread {
            informe = BateriaReferencias.ejecutar(lentos, cancelado = { cancelar.get() }, alProgreso = { _, _ -> avisos++ })
        }
        hilo.start()
        Thread.sleep(300)
        val t0 = System.nanoTime()
        cancelar.set(true)
        hilo.join(5_000)
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertTrue(ms < 500, "tardó $ms ms en cancelarse")
        val i = assertNotNull(informe)
        assertTrue(i.cancelada)
        assertEquals(50, i.total)
        assertTrue(i.resultados.size < 50 && i.resultados.all { it.correcto }, "lo cortado no cuenta como discrepancia")
        assertTrue(avisos >= 1)
    }
}
