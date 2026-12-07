package es.rafael.calcnumerica.core.linalg

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import es.rafael.calcnumerica.core.testutil.ReferenciasMatrices
import kotlin.math.abs
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Sistemas lineales directos (SPEC §10): Gauss/LU, QR y mínimos cuadrados, diagnóstico de una solución dada, recomendador y comparación. */
class SistemasDirectosTest {
    private fun <V : ConSalidas> exito(r: Resultado<V>): Resultado.Exito<V> = assertIs<Resultado.Exito<V>>(r, r.toString())

    private fun fallo(r: Resultado<*>): ErrorNumerico = assertIs<Resultado.Fallo>(r, r.toString()).error

    private fun m(vararg filas: DoubleArray) = Valor.Matriz(filas.size, filas[0].size, filas.flatMap { it.toList() }.toDoubleArray())

    private fun a(nombre: String): Valor.Matriz = m(*ReferenciasMatrices.SISTEMAS_A.getValue(nombre))

    private fun escalada(a: Valor.Matriz, s: Double) = Valor.Matriz(a.filas, a.columnas, a.aArray().map { it * s }.toDoubleArray())

    private fun errorRelativo(x: DoubleArray, ref: DoubleArray): Double {
        var d = 0.0
        var n = 0.0
        for (i in x.indices) { d = max(d, abs(x[i] - ref[i])); n = max(n, abs(ref[i])) }
        return d / n
    }

    private fun etaAtras(a: Valor.Matriz, x: DoubleArray, b: DoubleArray): Double {
        var r = 0.0
        var an = 0.0
        for (i in 0 until a.filas) {
            var s = b[i]
            var fila = 0.0
            for (j in 0 until a.columnas) { s -= a[i, j] * x[j]; fila += abs(a[i, j]) }
            r = max(r, abs(s)); an = max(an, fila)
        }
        return r / (an * x.maxOf { abs(it) } + b.maxOf { abs(it) })
    }

    // ---------- Gauss / LU ----------

    @Test
    fun `el sistema del ejemplo da 2, 3, -1 y trae su residuo, su comprobacion y su criterio`() {
        val r = exito(SistemasLineales.lu(a("ejemplo3"), ReferenciasMatrices.SISTEMAS_B.getValue("ejemplo3")))
        val x = r.valor.x
        assertEquals(2.0, x[0], 1e-13); assertEquals(3.0, x[1], 1e-13); assertEquals(-1.0, x[2], 1e-13)
        assertEquals(MetodoId.SISTEMAS_LU, r.metodo)
        assertEquals(CriterioParada.MetodoDirecto, r.criterioParada)
        assertNotNull(r.residuo); assertNotNull(r.errorEstimado)
        assertTrue(r.comprobacion!!.superada, "la comprobación posterior del error hacia atrás")
        assertEquals("x", r.valor.salidas().first().nombre)
    }

    @Test
    fun `LU y QR coinciden con mpmath en los sistemas cuadrados de referencia`() {
        for (nombre in listOf("ejemplo3", "tridiagonal6", "dominante4")) {
            val ref = ReferenciasMatrices.SISTEMAS_X.getValue(nombre)
            val b = ReferenciasMatrices.SISTEMAS_B.getValue(nombre)
            val lu = exito(SistemasLineales.lu(a(nombre), b)).valor.x.aArray()
            val qr = exito(SistemasLineales.qr(a(nombre), b)).valor.x.aArray()
            assertTrue(errorRelativo(lu, ref) < 1e-13, "LU $nombre: ${errorRelativo(lu, ref)}")
            assertTrue(errorRelativo(qr, ref) < 1e-13, "QR $nombre: ${errorRelativo(qr, ref)}")
        }
    }

    @Test
    fun `una matriz singular es un fallo tipado que propone QR o la solucion de norma minima, tambien a escala 1e-8 y 1e8`() {
        CasosDeEscala.paraCadaEscala { s ->
            val sing = escalada(m(doubleArrayOf(1.0, 2.0), doubleArrayOf(2.0, 4.0)), s)
            val e = fallo(SistemasLineales.lu(sing, doubleArrayOf(s, 2 * s)))
            assertIs<ErrorNumerico.MatrizSingular>(e)
            assertTrue("norma mínima" in e.mensaje, e.mensaje)
        }
    }

    @Test
    fun `la solucion es la misma si se escalan A y b y x se escala si solo se escala b`() {
        val b = ReferenciasMatrices.SISTEMAS_B.getValue("ejemplo3")
        CasosDeEscala.paraCadaEscala { s ->
            val x1 = exito(SistemasLineales.lu(escalada(a("ejemplo3"), s), b.map { it * s }.toDoubleArray())).valor.x.aArray()
            assertTrue(errorRelativo(x1, doubleArrayOf(2.0, 3.0, -1.0)) < 1e-12, "A y b a escala $s")
            val x2 = exito(SistemasLineales.lu(a("ejemplo3"), b.map { it * s }.toDoubleArray())).valor.x.aArray()
            assertTrue(errorRelativo(x2, doubleArrayOf(2.0 * s, 3.0 * s, -1.0 * s)) < 1e-12, "solo b a escala $s")
        }
    }

    @Test
    fun `una matriz mal condicionada avisa de las cifras que se pierden y lo dice en el error estimado`() {
        val h = Generadores.hilbert(8)
        val ref = DoubleArray(8) { 1.0 }
        val b = DoubleArray(8) { i -> (0 until 8).sumOf { j -> h[i, j] } }
        val r = exito(SistemasLineales.lu(h, b))
        assertTrue(r.avisos.any { it.codigo == CodigoAviso.MATRIZ_MAL_CONDICIONADA }, "κ₂(H₈) ≈ 1.5e10")
        // el error hacia atrás es de máquina aunque x tenga pocas cifras: el error estimado (κ·η) lo cubre
        val real = errorRelativo(r.valor.x.aArray(), ref)
        assertTrue(real <= r.errorEstimado!!.relativo!! * 10.0 + 1e-15, "real $real frente a ${r.errorEstimado}")
        assertTrue(r.comprobacion!!.superada)
    }

    @Test
    fun `cien sistemas aleatorios bien condicionados tienen error hacia atras de maquina y recuperan x`() {
        val rng = Rng(7L)
        repeat(100) { k ->
            val n = 2 + rng.siguienteInt(11)
            val base = Generadores.aleatoria(n, n, 100L + k)
            val a = Valor.Matriz(n, n, DoubleArray(n * n) { base[it / n, it % n] + if (it / n == it % n) n.toDouble() else 0.0 })
            val xv = DoubleArray(n) { rng.siguienteDouble(-5.0, 5.0) }
            val b = DoubleArray(n) { i -> (0 until n).sumOf { j -> a[i, j] * xv[j] } }
            val x = exito(SistemasLineales.lu(a, b)).valor.x.aArray()
            assertTrue(etaAtras(a, x, b) < 1e-14, "n=$n η=${etaAtras(a, x, b)}")
            assertTrue(errorRelativo(x, xv) < 1e-11, "n=$n")
        }
    }

    @Test
    fun `los datos que no valen son errores tipados`() {
        val a = a("ejemplo3")
        assertIs<ErrorNumerico.ProblemaIncompatible>(fallo(SistemasLineales.lu(a, doubleArrayOf(1.0, 2.0))))
        assertIs<ErrorNumerico.ProblemaIncompatible>(fallo(SistemasLineales.lu(m(doubleArrayOf(1.0, 2.0, 3.0), doubleArrayOf(4.0, 5.0, 6.0)), doubleArrayOf(1.0, 2.0))))
        assertIs<ErrorNumerico.ParametroInvalido>(fallo(SistemasLineales.lu(a, doubleArrayOf(1.0, Double.NaN, 3.0))))
        assertIs<ErrorNumerico.ParametroInvalido>(fallo(SistemasLineales.lu(m(doubleArrayOf(1.0, Double.POSITIVE_INFINITY), doubleArrayOf(0.0, 1.0)), doubleArrayOf(1.0, 1.0))))
    }

    // ---------- QR y mínimos cuadrados ----------

    @Test
    fun `el ajuste de una parabola a 6 puntos coincide con mpmath y cumple las ecuaciones normales`() {
        val r = exito(SistemasLineales.qr(a("ajuste6x3"), ReferenciasMatrices.SISTEMAS_B.getValue("ajuste6x3")))
        val ref = ReferenciasMatrices.SISTEMAS_X.getValue("ajuste6x3")
        assertTrue(errorRelativo(r.valor.x.aArray(), ref) < 1e-13, "x = ${r.valor.x.aArray().toList()}")
        assertEquals(MetodoId.SISTEMAS_QR, r.metodo)
        assertTrue(r.comprobacion!!.superada, "Aᵀ·(b − A·x) ≈ 0")
        assertTrue(r.avisos.any { "incompatible" in it.mensaje || "mínimos cuadrados" in it.mensaje }, "avisa de que el residuo no es 0")
        assertTrue(r.residuo!!.norma > 0.1, "el residuo de un ajuste con ruido no es 0")
    }

    @Test
    fun `un sistema subdeterminado o de rango deficiente no se resuelve con QR sino que remite a la norma minima`() {
        val ancha = m(doubleArrayOf(1.0, 2.0, 3.0), doubleArrayOf(4.0, 5.0, 6.0))
        val e1 = fallo(SistemasLineales.qr(ancha, doubleArrayOf(1.0, 2.0)))
        assertIs<ErrorNumerico.ProblemaIncompatible>(e1)
        assertTrue("norma mínima" in e1.mensaje, e1.mensaje)
        val deficiente = m(doubleArrayOf(1.0, 1.0), doubleArrayOf(2.0, 2.0), doubleArrayOf(3.0, 3.0), doubleArrayOf(4.0, 4.0))
        val e2 = fallo(SistemasLineales.qr(deficiente, doubleArrayOf(1.0, 2.0, 3.0, 4.0)))
        assertIs<ErrorNumerico.MatrizSingular>(e2)
        assertTrue("norma mínima" in e2.mensaje, e2.mensaje)
    }

    @Test
    fun `los minimos cuadrados valen en las tres escalas`() {
        val b = ReferenciasMatrices.SISTEMAS_B.getValue("ajuste6x3")
        val ref = ReferenciasMatrices.SISTEMAS_X.getValue("ajuste6x3")
        CasosDeEscala.paraCadaEscala { s ->
            val x = exito(SistemasLineales.qr(escalada(a("ajuste6x3"), s), b.map { it * s }.toDoubleArray())).valor.x.aArray()
            assertTrue(errorRelativo(x, ref) < 1e-12, "escala $s")
        }
    }

    // ---------- diagnóstico de una solución dada ----------

    @Test
    fun `la solucion exacta tiene error hacia atras de maquina y una perturbada de 1e-6 se detecta con su error relativo`() {
        val a = a("ejemplo3")
        val b = ReferenciasMatrices.SISTEMAS_B.getValue("ejemplo3")
        val bueno = exito(DiagnosticoSolucion.de(a, b, doubleArrayOf(2.0, 3.0, -1.0))).valor
        assertTrue(bueno.errorHaciaAtras < 1e-15, "η = ${bueno.errorHaciaAtras}")
        val xm = doubleArrayOf(2.0 + 1e-6, 3.0, -1.0)
        val malo = exito(DiagnosticoSolucion.de(a, b, xm))
        val d = malo.valor
        assertTrue(d.errorHaciaAtras > 1e-8, "η = ${d.errorHaciaAtras}")
        assertFalse(malo.comprobacion!!.superada, "x con un error de 1e-6 no es una solución a precisión de máquina")
        val real = assertNotNull(d.errorRelativoReal)
        assertEquals(1e-6 / kotlin.math.sqrt(14.0), real, 1e-9)
        assertTrue(real <= assertNotNull(d.cotaError) * (1 + 1e-5), "la cota ‖A⁻¹‖·‖r‖/‖x‖ no queda por debajo del error real (salvo el 1e-6 de diferencia entre x y su referencia)")
        assertEquals(3, d.residuo.tamano)
        assertEquals("x de referencia", d.salidas().first { it.nombre == "x de referencia" }.nombre)
    }

    @Test
    fun `el diagnostico de una matriz singular o rectangular da el residuo sin error relativo y lo explica`() {
        val sing = m(doubleArrayOf(1.0, 2.0), doubleArrayOf(2.0, 4.0))
        val r = exito(DiagnosticoSolucion.de(sing, doubleArrayOf(1.0, 2.0), doubleArrayOf(1.0, 0.0)))
        assertTrue(r.valor.errorHaciaAtras < 1e-15, "x = (1, 0) resuelve el sistema compatible")
        assertNull(r.valor.errorRelativoReal)
        assertTrue(r.avisos.any { "única" in it.mensaje })
        val alta = exito(DiagnosticoSolucion.de(a("ajuste6x3"), ReferenciasMatrices.SISTEMAS_B.getValue("ajuste6x3"), ReferenciasMatrices.SISTEMAS_X.getValue("ajuste6x3")))
        assertNull(alta.valor.errorRelativoReal)
        assertTrue(alta.valor.errorHaciaAtras > 1e-4, "el residuo de mínimos cuadrados no es 0: η grande aunque x sea la mejor")
        assertIs<ErrorNumerico.ProblemaIncompatible>(fallo(DiagnosticoSolucion.de(a("ejemplo3"), doubleArrayOf(1.0, 2.0, 3.0), doubleArrayOf(1.0, 2.0))))
    }

    @Test
    fun `el error hacia atras no depende de la escala`() {
        val b = ReferenciasMatrices.SISTEMAS_B.getValue("ejemplo3")
        val x = doubleArrayOf(2.0 + 1e-6, 3.0, -1.0)
        val base = exito(DiagnosticoSolucion.de(a("ejemplo3"), b, x)).valor.errorHaciaAtras
        CasosDeEscala.paraCadaEscala { s ->
            val d = exito(DiagnosticoSolucion.de(escalada(a("ejemplo3"), s), b.map { it * s }.toDoubleArray(), x)).valor
            assertEquals(base, d.errorHaciaAtras, base * 1e-8)
        }
    }

    // ---------- recomendador ----------

    @Test
    fun `una SPD diagonalmente dominante admite todos los metodos y una indefinida o no simetrica no admite gradiente conjugado`() {
        val spd = exito(Recomendador.de(m(doubleArrayOf(4.0, 1.0), doubleArrayOf(1.0, 3.0)))).valor
        assertTrue(spd.simetrica && spd.definidaPositiva && spd.dominanteFilas)
        for (id in listOf(MetodoId.SISTEMAS_LU, MetodoId.SISTEMAS_QR, MetodoId.SISTEMAS_GRADIENTE_CONJUGADO, MetodoId.SISTEMAS_JACOBI, MetodoId.SISTEMAS_GAUSS_SEIDEL, MetodoId.SISTEMAS_SOR)) {
            assertTrue(id in spd.aplicables, "$id debería aplicarse: ${spd.aplicables}")
        }
        assertEquals(MetodoId.SISTEMAS_LU, spd.principal, "un sistema pequeño y denso: directo")
        val indef = exito(Recomendador.de(m(doubleArrayOf(1.0, 2.0), doubleArrayOf(2.0, 1.0)))).valor
        assertTrue(indef.simetrica); assertFalse(indef.definidaPositiva)
        assertFalse(MetodoId.SISTEMAS_GRADIENTE_CONJUGADO in indef.aplicables)
        assertFalse(MetodoId.SISTEMAS_JACOBI in indef.aplicables, "ρ(T_J) = 2 > 1: Jacobi diverge")
        val gen = exito(Recomendador.de(m(doubleArrayOf(1.0, 2.0), doubleArrayOf(3.0, 4.0)))).valor
        assertFalse(gen.simetrica); assertFalse(gen.dominanteFilas)
        assertFalse(MetodoId.SISTEMAS_GRADIENTE_CONJUGADO in gen.aplicables)
    }

    @Test
    fun `singular, alta y ancha tienen su recomendacion`() {
        val sing = exito(Recomendador.de(m(doubleArrayOf(1.0, 2.0), doubleArrayOf(2.0, 4.0))))
        assertEquals(MetodoId.MATRICES_MINIMA_NORMA, sing.valor.principal)
        assertEquals(1, sing.valor.rango)
        assertTrue(sing.avisos.isNotEmpty())
        assertEquals(MetodoId.SISTEMAS_QR, exito(Recomendador.de(a("ajuste6x3"))).valor.principal)
        assertEquals(MetodoId.MATRICES_MINIMA_NORMA, exito(Recomendador.de(m(doubleArrayOf(1.0, 2.0, 3.0), doubleArrayOf(4.0, 5.0, 6.0)))).valor.principal)
        val tri = exito(Recomendador.de(a("tridiagonal6"))).valor
        assertTrue(tri.definidaPositiva && !tri.dominanteFilas, "la tridiagonal 2, -1 solo es dominante en sentido débil")
        assertTrue(MetodoId.SISTEMAS_GAUSS_SEIDEL in tri.aplicables)
        val rj = assertNotNull(tri.radioJacobi)
        assertTrue(rj < 1.0 && abs(rj - kotlin.math.cos(Math.PI / 7.0)) < 1e-10, "ρ(T_J) = cos(π/(n+1))")
    }

    @Test
    fun `el recomendador no cambia con la escala`() {
        CasosDeEscala.paraCadaEscala { s ->
            val r = exito(Recomendador.de(escalada(a("dominante4"), s))).valor
            assertTrue(r.dominanteFilas && r.simetrica && r.definidaPositiva)
            assertEquals(MetodoId.SISTEMAS_LU, r.principal)
        }
    }

    // ---------- comparación ----------

    @Test
    fun `la comparacion pone lado a lado los seis metodos y todos coinciden con la referencia en un sistema que los admite`() {
        val c = exito(CompararSistemas.de(a("tridiagonal6"), ReferenciasMatrices.SISTEMAS_B.getValue("tridiagonal6"), omega = 1.3)).valor.comparacion
        assertEquals(
            listOf(MetodoId.SISTEMAS_LU, MetodoId.SISTEMAS_QR, MetodoId.SISTEMAS_JACOBI, MetodoId.SISTEMAS_GAUSS_SEIDEL, MetodoId.SISTEMAS_SOR, MetodoId.SISTEMAS_GRADIENTE_CONJUGADO),
            c.filas.map { it.metodo },
        )
        assertTrue(c.filas.all { it.exito }, c.filas.map { it.mensaje }.toString())
        assertTrue(c.filas.all { (it.discrepancia ?: 1.0) < 1e-8 }, c.filas.map { it.discrepancia }.toString())
        assertTrue(c.filas.first { it.metodo == MetodoId.SISTEMAS_GAUSS_SEIDEL }.iteraciones < c.filas.first { it.metodo == MetodoId.SISTEMAS_JACOBI }.iteraciones)
        assertNotNull(c.referencia)
    }

    @Test
    fun `un metodo que no se aplica es una fila con su motivo y no tira la comparacion`() {
        val sistema = m(doubleArrayOf(1.0, 2.0), doubleArrayOf(2.0, 1.0)) // Jacobi diverge, CG no (no es SPD)
        val c = exito(CompararSistemas.de(sistema, doubleArrayOf(3.0, 3.0), omega = 1.0)).valor.comparacion
        assertTrue(c.filas.first { it.metodo == MetodoId.SISTEMAS_LU }.exito)
        assertFalse(c.filas.first { it.metodo == MetodoId.SISTEMAS_JACOBI }.exito)
        assertFalse(c.filas.first { it.metodo == MetodoId.SISTEMAS_GRADIENTE_CONJUGADO }.exito)
        assertTrue(c.filas.first { it.metodo == MetodoId.SISTEMAS_JACOBI }.mensaje!!.isNotBlank())
    }
}
