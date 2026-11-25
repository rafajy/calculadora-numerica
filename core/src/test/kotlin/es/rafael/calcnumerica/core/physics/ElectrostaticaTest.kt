package es.rafael.calcnumerica.core.physics

import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.plot.Vista
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import es.rafael.calcnumerica.core.testutil.ReferenciasFase26
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Fase 26E (PF02): electrostática y magnetostática. Validación del fichero: |E| ∝ 1/r² de una carga y ∝ 1/r³ lejos de un dipolo; el flujo por una
 * curva que rodea hilos con carga es Σλ/ε₀; condensador plano: C → ε₀A/d al reducir los bordes. Más: Biot–Savart y Ampère, un disco en una caja
 * cuadrada frente al radio conforme (mpmath), la energía frente a la carga, las líneas de campo y la escala de las cargas.
 */
class ElectrostaticaTest {
    private fun exito(r: Resultado<CampoPlano>) = assertIs<Resultado.Exito<CampoPlano>>(r, r.toString())
    private fun error(r: Resultado<*>): ErrorNumerico = assertIs<Resultado.Fallo>(r, r.toString()).error
    private val vista = Vista(-2.0, 2.0, -2.0, 2.0)

    private fun e(puntuales: List<Fuente>, hilos: List<Fuente>, x: Double, y: Double, mag: Boolean = false) =
        Electrostatica.evaluar(puntuales, hilos, mag, x, y)!!.let { hypot(it[0], it[1]) }

    @Test
    fun `una carga da 1 sobre r2 y un dipolo 1 sobre r3 lejos`() {
        val q = listOf(Fuente(0.0, 0.0, 1e-9))
        assertEquals(Electrostatica.K * 1e-9 / 4, e(q, emptyList(), 2.0, 0.0), 1e-15 * Electrostatica.K * 1e-9)
        val pendiente1 = ln(e(q, emptyList(), 20.0, 0.0) / e(q, emptyList(), 10.0, 0.0)) / ln(2.0)
        assertEquals(-2.0, pendiente1, 1e-12)
        val a = 0.01
        val dipolo = listOf(Fuente(a, 0.0, 1e-9), Fuente(-a, 0.0, -1e-9))
        val p = 2 * a * 1e-9
        // en el eje, E → 2kp/r³; la pendiente log-log entre 100a y 200a es −3 a 1e-3
        assertEquals(2 * Electrostatica.K * p / 1.0, e(dipolo, emptyList(), 1.0, 0.0), 2 * Electrostatica.K * p * 3e-4)
        val pendiente3 = ln(e(dipolo, emptyList(), 2.0, 0.0) / e(dipolo, emptyList(), 1.0, 0.0)) / ln(2.0)
        assertEquals(-3.0, pendiente3, 1e-3)
        // en el plano perpendicular, la mitad
        assertEquals(Electrostatica.K * p, e(dipolo, emptyList(), 0.0, 1.0), Electrostatica.K * p * 3e-4)
    }

    @Test
    fun `el flujo por una circunferencia es la carga de dentro entre epsilon0`() {
        val hilos = listOf(Fuente(0.0, 0.0, 2e-9), Fuente(0.3, 0.2, -1e-9), Fuente(1.5, 1.5, 5e-9))
        val r = exito(Electrostatica.campo(emptyList(), hilos, false, vista, circulo = doubleArrayOf(0.0, 0.0, 1.0)))
        assertEquals(1e-9 / Electrostatica.EPSILON0, r.valor.flujo!!, 1e-9 * 8e-9 / Electrostatica.EPSILON0)
        assertEquals(1e-9 / Electrostatica.EPSILON0, r.valor.flujoLey!!, 1e-12 * r.valor.flujoLey)
        assertTrue(r.comprobacion!!.superada, r.comprobacion.toString())
        // una que no encierra nada: 0
        val fuera = exito(Electrostatica.campo(emptyList(), hilos, false, vista, circulo = doubleArrayOf(-1.5, -1.5, 0.3)))
        assertEquals(0.0, fuera.valor.flujo!!, 1e-9 * 8e-9 / Electrostatica.EPSILON0)
        assertEquals(MetodoId.FIS_ELECTROSTATICA, r.metodo)
    }

    @Test
    fun `Biot-Savart y la ley de Ampere`() {
        val i = listOf(Fuente(0.0, 0.0, 3.0))
        assertEquals(Electrostatica.MU0 * 3.0 / (2 * PI * 0.5), e(emptyList(), i, 0.5, 0.0, true), 1e-15 * Electrostatica.MU0)
        // B es tangente: perpendicular al radio
        val b = Electrostatica.evaluar(emptyList(), i, true, 0.3, 0.4)!!
        assertEquals(0.0, b[0] * 0.3 + b[1] * 0.4, 1e-20)
        val dos = listOf(Fuente(0.0, 0.0, 3.0), Fuente(0.5, 0.0, -1.0), Fuente(1.8, 0.0, 7.0))
        val r = exito(Electrostatica.campo(emptyList(), dos, true, vista, circulo = doubleArrayOf(0.0, 0.0, 1.0)))
        assertEquals(Electrostatica.MU0 * 2.0, r.valor.flujo!!, 1e-9 * Electrostatica.MU0 * 11)
        assertTrue(r.comprobacion!!.superada)
        // las líneas de B son curvas de nivel de A_z: hay niveles
        assertTrue(r.valor.niveles.any { !it.trazado.vacio })
        assertEquals(MetodoId.FIS_MAGNETOSTATICA, r.metodo)
    }

    @Test
    fun `las lineas de E salen de la positiva y llegan a la negativa`() {
        val r = exito(Electrostatica.campo(listOf(Fuente(-0.5, 0.0, 1e-9), Fuente(0.5, 0.0, -1e-9)), emptyList(), false, vista, porFuente = 8))
        assertEquals(8, r.valor.lineas.size)
        // la línea que sale hacia la derecha (ángulo pequeño) acaba en la negativa
        val (xs, ys) = r.valor.lineas.first()
        assertEquals(0.5, xs.last(), 1e-12)
        assertEquals(0.0, ys.last(), 1e-12)
        assertTrue(r.valor.niveles.size >= 5)
    }

    @Test
    fun `escala de las cargas`() {
        CasosDeEscala.paraCadaEscala { c ->
            val hilos = listOf(Fuente(0.0, 0.0, 2e-9 * c), Fuente(0.3, 0.2, -1e-9 * c))
            val r = exito(Electrostatica.campo(emptyList(), hilos, false, vista, punto = doubleArrayOf(1.0, 1.0), circulo = doubleArrayOf(0.0, 0.0, 1.0)))
            assertTrue(r.comprobacion!!.superada, "c = $c")
            val base = Electrostatica.evaluar(emptyList(), listOf(Fuente(0.0, 0.0, 2e-9), Fuente(0.3, 0.2, -1e-9)), false, 1.0, 1.0)!!
            assertEquals(base[0] * c, r.valor.campo!![0], 1e-14 * abs(base[0] * c))
        }
    }

    @Test
    fun `un disco en una caja cuadrada frente al radio conforme`() {
        // caja de lado 4 a 0 V, disco de radio 0,5 a 1 V: C = 2πε₀/ln(R/a), R = 0,5393526·4 (error de la fórmula ~ (a/R)⁴ ≈ 3e-3; la
        // escalera del disco en la malla converge con h: 0,978, 0,990 y 0,995 con 100, 200 y 400 celdas)
        val r = exito(Electrostatica.conductores(listOf(Conductor(true, 0.0, 0.0, 0.5, 0.0, 1.0)), vista, celdas = 400))
        val esperada = 2 * PI * Electrostatica.EPSILON0 / ln(ReferenciasFase26.RADIO_CONFORME_CUADRADO * 4 / 0.5)
        val c = assertNotNull(r.valor.capacidad)
        assertEquals(esperada, c, 0.02 * esperada)
        assertTrue(r.comprobacion!!.superada, r.comprobacion.toString())
        assertEquals(MetodoId.FIS_CONDUCTORES, r.metodo)
    }

    @Test
    fun `condensador plano tiende a epsilon0 w sobre d al reducir los bordes`() {
        fun cociente(d: Double): Double {
            val w = 2.0
            val r = exito(
                Electrostatica.conductores(
                    listOf(Conductor(false, -w / 2, d / 2, w / 2, d / 2, 1.0), Conductor(false, -w / 2, -d / 2, w / 2, -d / 2, 0.0)),
                    Vista(-2.0, 2.0, -2.0, 2.0), celdas = 400,
                ),
            )
            assertTrue(r.comprobacion!!.superada, r.comprobacion.toString())
            return r.valor.capacidad!! * d / (Electrostatica.EPSILON0 * w)
        }
        val ancho = cociente(0.5)
        val estrecho = cociente(0.1)
        assertTrue(estrecho > 1.0 && estrecho < ancho, "w/d = 20: $estrecho; w/d = 4: $ancho")
        // con w/d = 20, la fórmula de Palmer (1937) da 1 + (d/πw)(1 + ln(2πw/d)) ≈ 1,083 (sin la caja); la caja a 0 V suma algo
        assertTrue(estrecho < 1.2, "$estrecho")
    }

    @Test
    fun `errores de entrada`() {
        assertIs<ErrorNumerico.ParametroInvalido>(error(Electrostatica.campo(emptyList(), emptyList(), false, vista)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Electrostatica.campo(listOf(Fuente(0.0, 0.0, 1.0)), emptyList(), true, vista)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Electrostatica.campo(listOf(Fuente(0.0, 0.0, 1.0), Fuente(0.0, 0.0, 2.0)), emptyList(), false, vista)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Electrostatica.campo(listOf(Fuente(0.0, 0.0, 1.0)), emptyList(), false, Vista(1.0, 0.0, 0.0, 1.0))))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Electrostatica.conductores(listOf(Conductor(true, 0.0, 0.0, 0.5, 0.0, 0.0)), vista)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Electrostatica.conductores(listOf(Conductor(true, 0.0123, 0.0123, 1e-4, 0.0, 1.0)), vista)))
    }
}
