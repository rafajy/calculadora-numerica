package es.rafael.calcnumerica.core.physics

import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Fase 24A (F12): circuitos lineales. Validación del fichero: RLC serie con ω₀ = 1/√(LC), respuesta RC exponencial y balance energético. Más: el
 * divisor y el puente de Wheatstone (fracciones exactas), la bobina y el condensador en continua, la impedancia Z(ω) = R + i(ωL − 1/(ωC)) y sus
 * potencias, el filtro RC (−3,0103 dB y −45° en f_c), la banda y el Q de la resonancia, RL, RLC subamortiguado, condiciones iniciales, la energía
 * disipada al cargar un condensador (½CV²), el orden 2 del trapecio, los errores tipados y la escala de las impedancias.
 */
class CircuitosTest {
    private fun <V : ConSalidas> exito(r: Resultado<V>) = assertIs<Resultado.Exito<V>>(r, r.toString())
    private fun leer(t: String): Circuito = exito(Circuitos.leer(t)).valor
    private fun error(r: Resultado<*>): ErrorNumerico = assertIs<Resultado.Fallo>(r, r.toString()).error

    @Test
    fun `los valores con sufijos SPICE y unidades`() {
        assertEquals(1000.0, Circuitos.valor("1k"))
        assertEquals(1e-5, Circuitos.valor("10u")!!, 1e-20)
        assertEquals(4.7e6, Circuitos.valor("4.7meg")!!, 1e-6)
        assertEquals(4.7e6, Circuitos.valor("4.7MEG")!!, 1e-6)
        assertEquals(2.2e-6, Circuitos.valor("2.2µF")!!, 1e-20)
        assertEquals(1e-7, Circuitos.valor("100nF")!!, 1e-22)
        assertEquals(1000.0, Circuitos.valor("1kΩ"))
        assertEquals(1000.0, Circuitos.valor("1e3"))
        assertEquals(-2.5, Circuitos.valor("-2.5V"))
        assertEquals(3e-12, Circuitos.valor("3p")!!, 1e-27)
        assertEquals(2e9, Circuitos.valor("2G"))
        assertEquals(1e-3, Circuitos.valor("1M")!!, 1e-18) // convenio SPICE: M es mili
        assertNull(Circuitos.valor("k1"))
        assertNull(Circuitos.valor(""))
    }

    @Test
    fun `lectura - nodos con nombre, comentarios, fuentes y condiciones iniciales`() {
        val c = leer(
            """
            * divisor con nombres
            V1 ent 0 DC 5 AC 1 30
            R1 ent sal 1k   # resistencia de arriba
            R2 sal gnd 1k
            C1 sal 0 1u IC=2
            V2 x 0 SIN(1 2 50 90)
            R3 x 0 10
            I1 0 sal 2m
            """.trimIndent(),
        )
        assertEquals(listOf("ent", "sal", "x"), c.nodos)
        assertEquals(7, c.elementos.size)
        val v1 = c.elementos[0]
        assertEquals(TipoElemento.V, v1.tipo)
        assertEquals(5.0, v1.fuente!!.dc)
        assertEquals(1.0, v1.fuente.acAmplitud)
        assertEquals(30.0, v1.fuente.acFaseGrados)
        assertEquals(2.0, c.elementos[3].ic)
        val s = c.elementos[4].fuente!!.seno!!
        assertEquals(listOf(1.0, 2.0, 50.0, 90.0), listOf(s.offset, s.amplitud, s.frecuencia, s.faseGrados))
        assertEquals(1.0, c.elementos[4].fuente!!.dc) // en continua, el offset
        assertTrue(c.avisos.isEmpty())
        // M (mili, convenio SPICE) da un aviso
        assertTrue(leer("V1 1 0 1\nR1 1 0 1M").avisos.any { "mili" in it.mensaje })
    }

    @Test
    fun `errores de lectura con el numero de linea`() {
        fun motivo(t: String): String = error(Circuitos.leer(t)).mensaje
        assertTrue("línea 2" in motivo("V1 1 0 5\nR1 1 2"), motivo("V1 1 0 5\nR1 1 2"))
        assertTrue("línea 1" in motivo("Q1 1 0 5"))
        assertTrue("positiv" in motivo("V1 1 0 5\nR1 1 0 -3"))
        assertTrue("positiv" in motivo("V1 1 0 5\nC1 1 0 0"))
        assertTrue("repetid" in motivo("V1 1 0 5\nR1 1 0 1\nR1 1 0 2"))
        assertTrue("mismo nodo" in motivo("V1 1 0 5\nR1 1 1 2"))
        assertTrue("línea 2" in motivo("V1 1 0 5\nR1 1 0 1k2x"))
        assertTrue("vací" in motivo("* solo un comentario"))
        assertTrue("SIN" in motivo("V1 1 0 SIN(1 2)"))
    }

    @Test
    fun `divisor de tension, potencias y balance`() {
        val r = exito(Circuitos.continua(leer("V1 1 0 10\nR1 1 2 1k\nR2 2 0 3k")))
        assertEquals(MetodoId.CIRC_CONTINUA, r.metodo)
        val s = r.valor
        assertEquals(7.5, s.tension("2")!!, 1e-13)
        assertEquals(2.5e-3, s.corriente("R1")!!, 1e-16)
        assertEquals(2.5e-3, s.corriente("V1")!!, 1e-16) // la que entrega la fuente
        assertEquals(-25e-3, s.potencia("V1")!!, 1e-15) // absorbe −25 mW: entrega 25 mW
        assertEquals(6.25e-3, s.potencia("R1")!!, 1e-16)
        assertEquals(18.75e-3, s.potencia("R2")!!, 1e-15)
        assertTrue(r.comprobacion!!.superada)
        assertTrue(r.comprobacion.discrepancia < 1e-14)
    }

    @Test
    fun `puente de Wheatstone desequilibrado - 126 entre 17 y 116 entre 17`() {
        val s = exito(Circuitos.continua(leer("V1 1 0 10\nR1 1 2 100\nR2 1 3 200\nR3 2 0 300\nR4 3 0 400\nR5 2 3 500"))).valor
        assertEquals(126.0 / 17, s.tension("2")!!, 1e-13)
        assertEquals(116.0 / 17, s.tension("3")!!, 1e-13)
        assertEquals((126.0 / 17 - 116.0 / 17) / 500, s.corriente("R5")!!, 1e-16)
        assertEquals((126.0 / 17 - 116.0 / 17), s.tensionElemento("R5")!!, 1e-13)
    }

    @Test
    fun `fuente de corriente, bobina en cortocircuito y condensador abierto en continua`() {
        assertEquals(2.0, exito(Circuitos.continua(leer("I1 0 1 2m\nR1 1 0 1k"))).valor.tension("1")!!, 1e-13)
        val l = exito(Circuitos.continua(leer("V1 1 0 5\nR1 1 2 10\nL1 2 0 1m"))).valor
        assertEquals(0.5, l.corriente("L1")!!, 1e-14)
        assertEquals(0.0, l.tension("2")!!, 1e-14)
        val c = exito(Circuitos.continua(leer("V1 1 0 5\nR1 1 2 10\nC1 2 0 1u\nR2 2 0 10"))).valor
        assertEquals(2.5, c.tension("2")!!, 1e-13)
        assertEquals(0.0, c.corriente("C1")!!, 0.0)
    }

    @Test
    fun `nodo flotante, lazo de fuentes y nodo que solo unen condensadores`() {
        val flotante = error(Circuitos.continua(leer("V1 1 0 5\nR1 1 0 1k\nR2 2 3 1k")))
        assertIs<ErrorNumerico.MatrizSingular>(flotante)
        assertTrue("2" in flotante.mensaje && "tierra" in flotante.mensaje, flotante.mensaje)
        val lazo = error(Circuitos.continua(leer("V1 1 0 5\nV2 1 0 3\nR1 1 0 1")))
        assertTrue("lazo" in lazo.mensaje, lazo.mensaje)
        val bobinas = error(Circuitos.continua(leer("V1 1 0 5\nL1 1 0 1m")))
        assertTrue("lazo" in bobinas.mensaje && "bobina" in bobinas.mensaje, bobinas.mensaje)
        val cond = error(Circuitos.continua(leer("V1 1 0 5\nC1 1 2 1u\nR1 2 3 1k\nC2 3 0 1u")))
        assertTrue("condensador" in cond.mensaje, cond.mensaje)
        // en alterna el mismo circuito sí tiene solución
        exito(Circuitos.alterna(leer("V1 1 0 AC 1\nC1 1 2 1u\nR1 2 3 1k\nC2 3 0 1u"), 1000.0))
        // dos bobinas en paralelo con una fuente: en alterna, lazo legítimo
        exito(Circuitos.alterna(leer("V1 1 0 AC 1\nR1 1 2 10\nL1 2 0 1m\nL2 2 0 2m"), 50.0))
    }

    private val rlc = "V1 1 0 AC 1\nR1 1 2 10\nL1 2 3 10m\nC1 3 0 10u"

    @Test
    fun `RLC serie en alterna - impedancia R mas i por omega L menos 1 entre omega C, y potencias`() {
        val f = 1000.0
        val w = 2 * PI * f
        val x = w * 0.01 - 1 / (w * 1e-5)
        val r = exito(Circuitos.alterna(leer(rlc), f))
        assertEquals(MetodoId.CIRC_ALTERNA, r.metodo)
        val s = r.valor
        val z = assertNotNull(s.impedanciaEntrada)
        assertEquals(10.0, z.re, 1e-12)
        assertEquals(x, z.im, 1e-11)
        // I = 1/Z (amplitud de pico)
        val mod2 = 100 + x * x
        val i = s.corriente("R1")!!
        assertEquals(10 / mod2, i.re, 1e-15)
        assertEquals(-x / mod2, i.im, 1e-15)
        // P = ½|I|²R; Q = ½|I|²X; fp = R/|Z|
        assertEquals(0.5 * 10 / mod2, s.potenciaActiva, 1e-15)
        assertEquals(0.5 * x / mod2, s.potenciaReactiva, 1e-14)
        assertEquals(10 / sqrt(mod2), s.factorPotencia!!, 1e-14)
        // en resonancia: Z = R, fp = 1
        val f0 = 1 / (2 * PI * sqrt(0.01 * 1e-5))
        val res = exito(Circuitos.alterna(leer(rlc), f0)).valor
        assertEquals(10.0, res.impedanciaEntrada!!.re, 1e-10)
        assertEquals(0.0, res.impedanciaEntrada.im, 1e-9)
        assertEquals(1.0, res.factorPotencia!!, 1e-12)
        assertEquals(0.05, res.potenciaActiva, 1e-12)
    }

    @Test
    fun `fase de la fuente y fuente senoidal sin parte AC`() {
        // V = 2∠30° sobre R = 4: I = 0,5∠30°
        val s = exito(Circuitos.alterna(leer("V1 1 0 AC 2 30\nR1 1 0 4"), 50.0)).valor
        val i = s.corriente("R1")!!
        assertEquals(0.5, hypot(i.re, i.im), 1e-15)
        assertEquals(30.0, atan2(i.im, i.re) * 180 / PI, 1e-12)
        // SIN(0 3 50 0) = 3·sin(ωt) = 3·cos(ωt − 90°): fasor 3∠−90° a su frecuencia (si no se da f)
        val sen = exito(Circuitos.alterna(leer("V1 1 0 SIN(0 3 50)\nR1 1 0 1"), null)).valor
        assertEquals(50.0, sen.frecuencia, 0.0)
        val v = sen.tension("1")!!
        assertEquals(0.0, v.re, 1e-14)
        assertEquals(-3.0, v.im, 1e-14)
        // sin fuente con parte alterna: error claro
        assertTrue("alterna" in error(Circuitos.alterna(leer("V1 1 0 5\nR1 1 0 1"), 50.0)).mensaje)
    }

    @Test
    fun `Bode del RLC serie - pico en omega0, banda R entre 2 pi L y Q`() {
        val r = exito(Circuitos.bode(leer(rlc), "V1", "V(1,2)", 10.0, 1e5, 60))
        assertEquals(MetodoId.CIRC_BODE, r.metodo)
        val b = r.valor
        val f0 = 1 / (2 * PI * sqrt(0.01 * 1e-5))
        val pico = assertNotNull(b.pico)
        assertEquals(f0, pico.frecuencia, f0 * 1e-9)
        assertEquals(0.0, pico.db, 1e-9)
        assertEquals(2, b.cortes.size)
        assertEquals(10 / (2 * PI * 0.01), b.cortes[1] - b.cortes[0], 1e-6)
        // f₀ es la media geométrica de los cortes
        assertEquals(f0, sqrt(b.cortes[0] * b.cortes[1]), 1e-6)
        assertEquals(sqrt(0.01 / 1e-5) / 10, b.q!!, 1e-9)
        // la fase en f₀ es 0 y tiende a ±90° lejos
        assertTrue(abs(b.fase.first() - 90) < 2 && abs(b.fase.last() + 90) < 2, "${b.fase.first()} ${b.fase.last()}")
    }

    @Test
    fun `filtro RC paso bajo - menos 3,0103 dB y menos 45 grados en la frecuencia de corte`() {
        val rr = 1e3
        val cc = 1e-6
        val fc = 1 / (2 * PI * rr * cc)
        val b = exito(Circuitos.bode(leer("V1 1 0 1\nR1 1 2 1k\nC1 2 0 1u"), null, "V(2)", 1.0, 1e5, 40)).valor
        assertNull(b.pico) // el máximo está en el extremo: no hay resonancia
        assertNull(b.q)
        assertEquals(1, b.cortes.size)
        // el corte se mide respecto al máximo del barrido (|H(1 Hz)| ≈ 1 − 2e-5)
        val maxH = 1 / sqrt(1 + (2 * PI * 1.0 * rr * cc).let { it * it })
        val esperado = fc * sqrt(1 / (maxH * maxH * 0.5) - 1) / 1.0 // |H| = maxH/√2
        assertEquals(esperado, b.cortes[0], 1e-6 * fc)
        val h = b.evaluar(fc)
        assertEquals(-10 * log10(2.0), 20 * log10(hypot(h.re, h.im)), 1e-12)
        assertEquals(-45.0, atan2(h.im, h.re) * 180 / PI, 1e-10)
        // la salida como corriente y como tensión entre dos nodos
        exito(Circuitos.bode(leer("V1 1 0 1\nR1 1 2 1k\nC1 2 0 1u"), "V1", "I(C1)", 1.0, 1e4, 20))
        assertTrue("salida" in error(Circuitos.bode(leer("V1 1 0 1\nR1 1 2 1k"), null, "V(9)", 1.0, 1e4, 20)).mensaje)
        assertTrue("salida" in error(Circuitos.bode(leer("V1 1 0 1\nR1 1 2 1k"), null, "W(2)", 1.0, 1e4, 20)).mensaje)
        assertTrue("entrada" in error(Circuitos.bode(leer("V1 1 0 1\nR1 1 2 1k"), "R1", "V(2)", 1.0, 1e4, 20)).mensaje)
    }

    @Test
    fun `carga de un condensador - exponencial, orden 2 del trapecio y energia disipada un medio C V cuadrado`() {
        val tau = 1e-3
        val v = 5.0
        val c = leer("V1 1 0 DC 5\nR1 1 2 1k\nC1 2 0 1u")
        val r = exito(Circuitos.transitorio(c, 5e-3, 1e-6))
        assertEquals(MetodoId.CIRC_TRANSITORIO, r.metodo)
        val s = r.valor
        var peor = 0.0
        for (k in s.t.indices) peor = max(peor, abs(s.tension("2", k)!! - v * (1 - exp(-s.t[k] / tau))))
        assertTrue(peor < 1e-6, "error $peor")
        assertEquals(0.0, s.tension("2", 0)!!, 0.0) // desde el reposo
        assertEquals(5e-3, s.corriente("R1", 0)!!, 1e-15) // en 0⁺ toda la tensión cae en R
        // energía: W_R = ½CV²(1 − e^(−2t/τ)), W_fuente = CV²(1 − e^(−t/τ))
        val tf = s.t.last()
        val wr = 0.5 * 1e-6 * v * v * (1 - exp(-2 * tf / tau))
        assertEquals(wr, s.energiaDisipada.last(), wr * 1e-6)
        assertEquals(1e-6 * v * v * (1 - exp(-tf / tau)), s.energiaFuentes.last(), 1e-6 * v * v * 1e-6)
        assertTrue(s.residuoBalance < 1e-12, "balance ${s.residuoBalance}")
        assertNotNull(r.errorEstimado)
        // orden 2: el error a la mitad del paso baja ~4
        fun err(h: Double): Double {
            val ss = exito(Circuitos.transitorio(c, 2e-3, h)).valor
            return ss.t.indices.maxOf { abs(ss.tension("2", it)!! - v * (1 - exp(-ss.t[it] / tau))) }
        }
        val razon = err(4e-5) / err(2e-5)
        assertTrue(razon in 3.7..4.3, "razón $razon")
    }

    @Test
    fun `RL, descarga con condicion inicial y RLC subamortiguado`() {
        val rl = exito(Circuitos.transitorio(leer("V1 1 0 10\nR1 1 2 5\nL1 2 0 0.1"), 0.1, 1e-5)).valor
        for (k in rl.t.indices step 50) assertEquals(2 * (1 - exp(-50 * rl.t[k])), rl.corriente("L1", k)!!, 2e-7)
        val des = exito(Circuitos.transitorio(leer("C1 1 0 1u IC=2\nR1 1 0 1k"), 3e-3, 1e-6)).valor
        for (k in des.t.indices step 40) assertEquals(2 * exp(-des.t[k] / 1e-3), des.tension("1", k)!!, 1e-6)
        // RLC: v_C = 1 − e^(−αt)(cos ω_d t + (α/ω_d) sin ω_d t)
        val alfa = 500.0
        val wd = sqrt(1e7 - alfa * alfa)
        val s = exito(Circuitos.transitorio(leer("V1 1 0 DC 1\nR1 1 2 10\nL1 2 3 10m\nC1 3 0 10u"), 0.01, 1e-6)).valor
        var peor = 0.0
        for (k in s.t.indices) {
            val t = s.t[k]
            peor = max(peor, abs(s.tension("3", k)!! - (1 - exp(-alfa * t) * (cos(wd * t) + alfa / wd * sin(wd * t)))))
        }
        assertTrue(peor < 1e-5, "error $peor")
        assertTrue(s.residuoBalance < 1e-12)
        // energía final almacenada ≈ ½CV² (casi en reposo tras 5τ)
        assertEquals(0.5 * 1e-5, s.energiaAlmacenada.last(), 1e-7)
    }

    @Test
    fun `senoidal en un RC - la amplitud estacionaria del transitorio coincide con el fasor`() {
        val f = 1000.0
        val c = leer("V1 1 0 SIN(0 1 1k)\nR1 1 2 100\nC1 2 0 1u")
        val s = exito(Circuitos.transitorio(c, 20e-3, 1e-6)).valor
        // en los dos últimos periodos
        var amp = 0.0
        for (k in s.t.indices) if (s.t[k] > 18e-3) amp = max(amp, abs(s.tension("2", k)!!))
        val w = 2 * PI * f
        val esperado = 1 / sqrt(1 + (w * 100 * 1e-6).let { it * it })
        assertEquals(esperado, amp, 1e-3) // el máximo de las muestras guardadas (unas 100 por periodo)
        val fasor = exito(Circuitos.alterna(c, null)).valor.tension("2")!!
        assertEquals(esperado, hypot(fasor.re, fasor.im), 1e-12)
    }

    @Test
    fun `parametros del transitorio y nodo inicial inconsistente`() {
        val c = leer("V1 1 0 5\nR1 1 2 1k\nC1 2 0 1u")
        assertIs<ErrorNumerico.ParametroInvalido>(error(Circuitos.transitorio(c, -1.0, 1e-6)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Circuitos.transitorio(c, 1.0, 0.0)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Circuitos.transitorio(c, 1.0, 1e-9))) // demasiados pasos
        // un condensador en paralelo directo con una fuente de tensión y IC distinta: lazo de fuente y condensador
        val lazo = error(Circuitos.transitorio(leer("V1 1 0 5\nC1 1 0 1u IC=1\nR1 1 0 1k"), 1e-3, 1e-6))
        assertTrue("lazo" in lazo.mensaje, lazo.mensaje)
    }

    @Test
    fun `escala de las impedancias - tensiones iguales, corrientes entre s y frecuencias iguales`() {
        CasosDeEscala.paraCadaEscala { s ->
            fun n(v: Double) = "%.17g".formatearRaiz(v)
            val dc = exito(Circuitos.continua(leer("V1 1 0 10\nR1 1 2 ${n(100 * s)}\nR2 1 3 ${n(200 * s)}\nR3 2 0 ${n(300 * s)}\nR4 3 0 ${n(400 * s)}\nR5 2 3 ${n(500 * s)}"))).valor
            assertEquals(126.0 / 17, dc.tension("2")!!, 1e-12)
            assertEquals((10.0 / 17) / 500 / s, dc.corriente("R5")!!, 1e-12 / s)
            val b = exito(Circuitos.bode(leer("V1 1 0 AC 1\nR1 1 2 ${n(10 * s)}\nL1 2 3 ${n(0.01 * s)}\nC1 3 0 ${n(1e-5 / s)}"), null, "V(1,2)", 10.0, 1e5, 40)).valor
            assertEquals(1 / (2 * PI * sqrt(0.01 * 1e-5)), b.pico!!.frecuencia, 1e-6)
            val tr = exito(Circuitos.transitorio(leer("V1 1 0 DC 5\nR1 1 2 ${n(1000 * s)}\nC1 2 0 ${n(1e-6 / s)}"), 5e-3, 1e-6)).valor
            val k = tr.t.indices.minBy { abs(tr.t[it] - 1e-3) }
            assertEquals(5 * (1 - exp(-tr.t[k] / 1e-3)), tr.tension("2", k)!!, 1e-6)
        }
    }
}

class GraficosCircuitosTest {
    @Test
    fun `las escenas del Bode y del transitorio`() {
        val c = (Circuitos.leer("V1 1 0 AC 1\nR1 1 2 10\nL1 2 3 10m\nC1 3 0 10u") as Resultado.Exito).valor
        val b = (Circuitos.bode(c, null, "V(1,2)", 10.0, 1e5, 20) as Resultado.Exito).valor
        val (m, f) = es.rafael.calcnumerica.core.plot.GraficosBode.de(b)
        assertEquals(es.rafael.calcnumerica.core.plot.TipoEscala.LOGARITMICA, m.ejeX.escala)
        assertEquals(2 + 1 + 1, m.primitivas.size) // dos cortes, la curva y el pico
        assertEquals(3, f.primitivas.size)
        val s = (Circuitos.transitorio(c, 5e-3, 1e-5) as Resultado.Exito).valor
        assertEquals(3, es.rafael.calcnumerica.core.plot.GraficosCircuitos.tensiones(s)!!.primitivas.size)
        assertEquals(4, es.rafael.calcnumerica.core.plot.GraficosCircuitos.corrientes(s)!!.primitivas.size)
        assertEquals(4, es.rafael.calcnumerica.core.plot.GraficosCircuitos.energia(s)!!.primitivas.size)
    }
}
