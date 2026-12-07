package es.rafael.calcnumerica.core.units

import java.lang.Math
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.testutil.assertCercano
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.ulp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ConversorTest {

    private fun u(m: Magnitud, id: String): Unidad = m.unidad(id) ?: error("no existe la unidad $id en $m")

    private fun conv(v: Double, m: Magnitud, de: String, a: String): Double =
        when (val r = Conversor.convertir(v, u(m, de), u(m, a))) {
            is Resultado.Exito -> r.valor.valor
            is Resultado.Fallo -> error("falló $v $de → $a: ${r.error.mensaje}")
        }

    // ---------- referencias del plan (exactas: un solo redondeo al final) ----------

    @Test
    fun `referencias del plan`() {
        assertEquals(77.0, conv(25.0, Magnitud.TEMPERATURA, "C", "F"))
        assertEquals(3.6e6, conv(1.0, Magnitud.ENERGIA, "kWh", "J"))
        assertEquals(10.0, conv(18.0, Magnitud.DIFERENCIA_TEMPERATURA, "dF", "dC"))
        assertEquals(1024.0, conv(1.0, Magnitud.INFORMACION, "KiB", "B"))
        assertEquals(1000.0, conv(1.0, Magnitud.INFORMACION, "kB", "B"))
        assertEquals(1609.344, conv(1.0, Magnitud.LONGITUD, "mi", "m"))
        assertEquals(101325.0, conv(1.0, Magnitud.PRESION, "atm", "Pa"))
    }

    @Test
    fun `menos 300 grados Celsius esta por debajo del cero absoluto`() {
        val r = Conversor.convertir(-300.0, u(Magnitud.TEMPERATURA, "C"), u(Magnitud.TEMPERATURA, "K"))
        assertIs<Resultado.Fallo>(r)
        val e = assertIs<ErrorNumerico.ParametroInvalido>(r.error)
        assertTrue("cero absoluto" in e.mensaje, e.mensaje)
        assertTrue("−273,15 °C" in e.mensaje || "-273,15 °C" in e.mensaje, e.mensaje)
    }

    @Test
    fun `el cero absoluto exacto se admite en las cuatro escalas`() {
        assertEquals(0.0, conv(-273.15, Magnitud.TEMPERATURA, "C", "K"))
        assertEquals(-459.67, conv(0.0, Magnitud.TEMPERATURA, "K", "F"))
        assertEquals(0.0, conv(-459.67, Magnitud.TEMPERATURA, "F", "R"))
        assertEquals(-273.15, conv(0.0, Magnitud.TEMPERATURA, "R", "C"))
        // por debajo, en cualquiera de las escalas
        for ((id, v) in listOf("K" to -1e-9, "F" to -459.68, "R" to -0.001, "C" to -273.16)) {
            val r = Conversor.convertir(v, u(Magnitud.TEMPERATURA, id), u(Magnitud.TEMPERATURA, "K"))
            assertIs<Resultado.Fallo>(r, "$v $id")
        }
        // una DIFERENCIA de temperatura sí puede ser negativa
        assertEquals(-300.0, conv(-300.0, Magnitud.DIFERENCIA_TEMPERATURA, "dC", "dK"))
    }

    @Test
    fun `mas valores conocidos`() {
        assertEquals(212.0, conv(100.0, Magnitud.TEMPERATURA, "C", "F"))
        assertEquals(-40.0, conv(-40.0, Magnitud.TEMPERATURA, "F", "C"))
        assertEquals(273.15, conv(0.0, Magnitud.TEMPERATURA, "C", "K"))
        assertEquals(491.67, conv(0.0, Magnitud.TEMPERATURA, "C", "R"))
        assertEquals(0.3048, conv(1.0, Magnitud.LONGITUD, "ft", "m"))
        assertEquals(2.54, conv(1.0, Magnitud.LONGITUD, "in", "cm"))
        assertEquals(1.609344, conv(1.0, Magnitud.LONGITUD, "mi", "km"))
        assertEquals(1852.0, conv(1.0, Magnitud.LONGITUD, "nmi", "m"))
        assertEquals(10000.0, conv(1.0, Magnitud.SUPERFICIE, "ha", "m2"))
        assertEquals(4046.8564224, conv(1.0, Magnitud.SUPERFICIE, "acre", "m2"))
        assertEquals(1000.0, conv(1.0, Magnitud.VOLUMEN, "m3", "L"))
        assertEquals(3.785411784, conv(1.0, Magnitud.VOLUMEN, "galUS", "L"))
        assertEquals(0.45359237, conv(1.0, Magnitud.MASA, "lb", "kg"))
        assertEquals(16.0, conv(1.0, Magnitud.MASA, "lb", "oz"))
        assertEquals(86400.0, conv(1.0, Magnitud.TIEMPO, "d", "s"))
        assertEquals(100.0, conv(360.0, Magnitud.VELOCIDAD, "km/h", "m/s"))
        assertEquals(9.80665, conv(1.0, Magnitud.ACELERACION, "g0", "m/s2"))
        assertEquals(9.80665, conv(1.0, Magnitud.FUERZA, "kgf", "N"))
        assertEquals(4.4482216152605, conv(1.0, Magnitud.FUERZA, "lbf", "N"))
        assertEquals(1e5, conv(1.0, Magnitud.PRESION, "bar", "Pa"))
        assertEquals(760.0, conv(1.0, Magnitud.PRESION, "atm", "Torr"))
        assertCercano(6894.757293168361, conv(1.0, Magnitud.PRESION, "psi", "Pa"), tolRel = 1e-15)
        assertEquals(4.184, conv(1.0, Magnitud.ENERGIA, "cal", "J"))
        assertEquals(1.602176634e-19, conv(1.0, Magnitud.ENERGIA, "eV", "J"))
        assertEquals(735.49875, conv(1.0, Magnitud.POTENCIA, "CV", "W"))
        assertCercano(745.6998715822702, conv(1.0, Magnitud.POTENCIA, "hp", "W"), tolRel = 1e-15)
        assertEquals(PI, conv(180.0, Magnitud.ANGULO, "deg", "rad"))
        assertEquals(180.0, conv(PI, Magnitud.ANGULO, "rad", "deg"))
        assertEquals(400.0, conv(360.0, Magnitud.ANGULO, "deg", "grad"))
        assertEquals(1.0, conv(3600.0, Magnitud.ANGULO, "arcsec", "deg"))
        assertEquals(60.0, conv(1.0, Magnitud.FRECUENCIA, "Hz", "rpm"))
        assertEquals(8.0, conv(1.0, Magnitud.INFORMACION, "B", "bit"))
        assertEquals(1073741824.0, conv(1.0, Magnitud.INFORMACION, "GiB", "B"))
        assertEquals(1000.0, conv(1.0, Magnitud.DENSIDAD, "g/cm3", "kg/m3"))
        assertEquals(60.0, conv(1.0, Magnitud.CAUDAL, "L/s", "L/min"))
        assertEquals(1000.0, conv(1.0, Magnitud.CONCENTRACION_MOLAR, "M", "mol/m3"))
        assertEquals(1500.0, conv(1.5, Magnitud.CORRIENTE, "A", "mA"))
        assertEquals(230.0, conv(0.23, Magnitud.TENSION, "kV", "V"))
        assertEquals(4700.0, conv(4.7, Magnitud.RESISTENCIA, "kohm", "ohm"))
        assertEquals(3600.0, conv(1.0, Magnitud.CARGA, "Ah", "C"))
        assertEquals(7.2, conv(2.0, Magnitud.CARGA, "mAh", "C"))
    }

    @Test
    fun `el decimal que se escribe es el que se convierte`() {
        // 0,1 km son 100 m exactos (no 100,00000000000001 de multiplicar dobles)
        assertEquals(100.0, conv(0.1, Magnitud.LONGITUD, "km", "m"))
        assertEquals(0.3, conv(300.0, Magnitud.LONGITUD, "mm", "m"))
        assertEquals(0.1, conv(100.0, Magnitud.MASA, "g", "kg"))
    }

    // ---------- las 23 magnitudes ----------

    @Test
    fun `hay 23 magnitudes y cada una tiene su unidad base y unidades distintas`() {
        assertEquals(23, Magnitud.entries.size)
        for (m in Magnitud.entries) {
            assertTrue(m.unidades.size >= 4, "$m tiene pocas unidades")
            assertEquals(m.unidades.size, m.unidades.map { it.id }.toSet().size, "$m repite ids")
            assertEquals(m.unidades.size, m.unidades.map { it.simbolo }.toSet().size, "$m repite símbolos")
            // la unidad base vale 1 (sin desplazamiento): convertir a ella no cambia el número
            assertEquals(2.5, conv(2.5, m, m.base.id, m.base.id))
            for (x in m.unidades) assertTrue(x.nombre.isNotBlank() && x.simbolo.isNotBlank())
        }
    }

    @Test
    fun `ida y vuelta en todas las magnitudes y todos los pares de unidades`() {
        val rng = Rng(20261111)
        for (m in Magnitud.entries) {
            for (de in m.unidades) for (a in m.unidades) {
                repeat(12) {
                    // temperaturas absolutas: valores por encima del cero absoluto de la unidad de partida
                    val v = if (m == Magnitud.TEMPERATURA) conv(1.0 + 999.0 * rng.siguienteDouble(), m, "K", de.id)
                    else (rng.siguienteDouble() * 2 - 1) * Math.pow(10.0, -6 + 12 * rng.siguienteDouble())
                    val w = conv(v, m, de.id, a.id)
                    val vuelta = conv(w, m, a.id, de.id)
                    // dos redondeos (ida y vuelta) y, en temperaturas, la resta del desplazamiento
                    val escala = if (m == Magnitud.TEMPERATURA) max(abs(v), 500.0) else abs(v)
                    assertTrue(abs(vuelta - v) <= 8 * escala.ulp, "$m: $v ${de.id} → $w ${a.id} → $vuelta")
                }
            }
        }
    }

    @Test
    fun `componer conversiones da lo mismo que la directa`() {
        // de → base → a coincide con de → a (las dos son el redondeo de un cálculo exacto)
        for (m in Magnitud.entries) for (de in m.unidades) for (a in m.unidades) {
            val v = if (m == Magnitud.TEMPERATURA) conv(300.0, m, "K", de.id) else 3.7
            val directa = conv(v, m, de.id, a.id)
            val porBase = conv(conv(v, m, de.id, m.base.id), m, m.base.id, a.id)
            assertCercano(directa, porBase, tolRel = 4e-16, tolAbs = 1e-12, mensaje = "$m ${de.id} → ${a.id}")
        }
    }

    // ---------- errores ----------

    @Test
    fun `no se mezclan magnitudes ni se aceptan valores no finitos`() {
        val r = Conversor.convertir(1.0, u(Magnitud.LONGITUD, "m"), u(Magnitud.MASA, "kg"))
        assertIs<ErrorNumerico.ParametroInvalido>((r as Resultado.Fallo).error)
        for (v in listOf(Double.NaN, Double.POSITIVE_INFINITY)) {
            val f = Conversor.convertir(v, u(Magnitud.LONGITUD, "m"), u(Magnitud.LONGITUD, "km"))
            assertIs<Resultado.Fallo>(f)
        }
        // desbordamiento del resultado: error tipado, no infinito
        val d = Conversor.convertir(1e308, u(Magnitud.LONGITUD, "ly"), u(Magnitud.LONGITUD, "nm"))
        assertIs<ErrorNumerico.ResultadoNoFinito>((d as Resultado.Fallo).error)
    }

    @Test
    fun `la conversion lleva su comprobacion de ida y vuelta`() {
        val r = Conversor.convertir(25.0, u(Magnitud.TEMPERATURA, "C"), u(Magnitud.TEMPERATURA, "F")) as Resultado.Exito
        val c = r.comprobacion!!
        assertTrue(c.superada)
        assertTrue(c.discrepancia <= 1e-15)
    }

    @Test
    fun `buscar unidades por id y por simbolo`() {
        assertEquals("°C", u(Magnitud.TEMPERATURA, "C").simbolo)
        assertEquals("KiB", u(Magnitud.INFORMACION, "KiB").simbolo)
        assertEquals(Magnitud.LONGITUD.unidad("km"), Magnitud.LONGITUD.unidades.first { it.simbolo == "km" })
        assertEquals(null, Magnitud.LONGITUD.unidad("kg"))
    }
}
