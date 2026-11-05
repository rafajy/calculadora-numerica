package es.rafael.calcnumerica.core.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ResultadoTest {
    private fun exito(
        valor: Valor = Valor.Escalar(1.0),
        criterio: CriterioParada = CriterioParada.ToleranciaRelativa(1e-10),
        avisos: List<Aviso> = emptyList(),
    ): Resultado<Valor> = Resultado.exito(valor, criterio, MetodoId.SUMA_COMPENSADA, avisos = avisos)

    @Test
    fun `exito valido conserva todos los campos`() {
        val traza = Traza(listOf("k", "x"), listOf(doubleArrayOf(1.0, 2.0)))
        val r = Resultado.exito(
            valor = Valor.Escalar(2.5),
            criterioParada = CriterioParada.ToleranciaAbsoluta(1e-8),
            metodo = MetodoId.SUMA_COMPENSADA,
            errorEstimado = ErrorEstimado(absoluto = 1e-9, relativo = 4e-10, origen = OrigenError.PASO_SUCESIVO),
            residuo = Residuo(norma = 1e-12, escala = 2.5, definicion = "|f(x)|"),
            iteraciones = 7,
            evaluaciones = 15L,
            avisos = listOf(Aviso(CodigoAviso.PRECISION_LIMITADA, "Precisión limitada")),
            comprobacion = Comprobacion("otra regla", superada = true, discrepancia = 1e-13),
            traza = traza,
        )
        val e = assertIs<Resultado.Exito<Valor>>(r)
        assertEquals(Valor.Escalar(2.5), e.valor)
        assertEquals(7, e.iteraciones)
        assertEquals(15L, e.evaluaciones)
        assertEquals(1e-9, e.errorEstimado?.absoluto)
        assertEquals(OrigenError.PASO_SUCESIVO, e.errorEstimado?.origen)
        assertEquals(1e-12, e.residuo?.norma)
        assertEquals(CriterioParada.ToleranciaAbsoluta(1e-8), e.criterioParada)
        assertEquals(1, e.avisos.size)
        assertTrue(e.comprobacion!!.superada)
        assertEquals(traza, e.traza)
        assertEquals(MetodoId.SUMA_COMPENSADA, e.metodo)
    }

    @Test
    fun `NaN en el valor nunca es un exito`() {
        for (v in listOf(
            Valor.Escalar(Double.NaN),
            Valor.Complejo(1.0, Double.NaN),
            Valor.Vector(doubleArrayOf(1.0, Double.NaN)),
            Valor.Matriz(1, 2, doubleArrayOf(1.0, Double.NaN)),
        )) {
            val f = assertIs<Resultado.Fallo>(exito(valor = v), "debía ser Fallo para $v")
            assertIs<ErrorNumerico.ResultadoNoFinito>(f.error)
            assertNull(f.mejorParcial, "un valor con NaN no se ofrece ni como parcial")
        }
    }

    @Test
    fun `infinito sin aviso de desbordamiento es un fallo`() {
        val f = assertIs<Resultado.Fallo>(exito(valor = Valor.Escalar(Double.POSITIVE_INFINITY)))
        assertIs<ErrorNumerico.ResultadoNoFinito>(f.error)
    }

    @Test
    fun `infinito con aviso explicito de desbordamiento es un exito`() {
        val aviso = Aviso(CodigoAviso.DESBORDAMIENTO, "El resultado excede el rango de double")
        assertIs<Resultado.Exito<Valor>>(exito(valor = Valor.Escalar(Double.POSITIVE_INFINITY), avisos = listOf(aviso)))
    }

    @Test
    fun `NaN sigue siendo fallo aunque haya aviso de desbordamiento`() {
        val aviso = Aviso(CodigoAviso.DESBORDAMIENTO, "x")
        assertIs<Resultado.Fallo>(exito(valor = Valor.Escalar(Double.NaN), avisos = listOf(aviso)))
    }

    @Test
    fun `alcanzar el maximo de iteraciones es un fallo y conserva el valor como parcial`() {
        val f = assertIs<Resultado.Fallo>(exito(valor = Valor.Escalar(3.0), criterio = CriterioParada.MaxIteraciones(100)))
        val e = assertIs<ErrorNumerico.NoConverge>(f.error)
        assertEquals(100, e.maxIteraciones)
        assertEquals(Valor.Escalar(3.0), f.mejorParcial)
    }

    @Test
    fun `fallo descarta un mejor parcial no finito`() {
        val f = assertIs<Resultado.Fallo>(
            Resultado.fallo(ErrorNumerico.Cancelado, mejorParcial = Valor.Escalar(Double.NaN)),
        )
        assertNull(f.mejorParcial)
        val g = assertIs<Resultado.Fallo>(
            Resultado.fallo(ErrorNumerico.Cancelado, mejorParcial = Valor.Escalar(4.0), iteraciones = 3, evaluaciones = 9L),
        )
        assertEquals(Valor.Escalar(4.0), g.mejorParcial)
        assertEquals(3, g.iteraciones)
        assertEquals(9L, g.evaluaciones)
    }

    @Test
    fun `contadores negativos son un error de programacion`() {
        assertFailsWith<IllegalArgumentException> {
            Resultado.exito(Valor.Escalar(1.0), CriterioParada.Exacto, MetodoId.SUMA_COMPENSADA, iteraciones = -1)
        }
        assertFailsWith<IllegalArgumentException> {
            Resultado.exito(Valor.Escalar(1.0), CriterioParada.Exacto, MetodoId.SUMA_COMPENSADA, evaluaciones = -1L)
        }
        assertFailsWith<IllegalArgumentException> { Resultado.fallo(ErrorNumerico.Cancelado, iteraciones = -1) }
    }

    @Test
    fun `error estimado exige datos finitos no negativos y al menos uno`() {
        assertFailsWith<IllegalArgumentException> { ErrorEstimado(null, null, OrigenError.EMBEBIDO) }
        assertFailsWith<IllegalArgumentException> { ErrorEstimado(Double.NaN, null, OrigenError.EMBEBIDO) }
        assertFailsWith<IllegalArgumentException> { ErrorEstimado(null, Double.POSITIVE_INFINITY, OrigenError.EMBEBIDO) }
        assertFailsWith<IllegalArgumentException> { ErrorEstimado(-1e-3, null, OrigenError.EMBEBIDO) }
        assertEquals(0.0, ErrorEstimado(0.0, null, OrigenError.COTA_TEORICA).absoluto)
    }

    @Test
    fun `residuo exige datos finitos y calcula el relativo`() {
        assertFailsWith<IllegalArgumentException> { Residuo(Double.NaN, 1.0, "r") }
        assertFailsWith<IllegalArgumentException> { Residuo(-1.0, 1.0, "r") }
        assertFailsWith<IllegalArgumentException> { Residuo(1.0, Double.NaN, "r") }
        assertEquals(1e-3, Residuo(2e-3, 2.0, "‖Ax−b‖").relativo)
        assertNull(Residuo(1.0, 0.0, "r").relativo, "con escala 0 el residuo relativo no está definido")
    }

    @Test
    fun `traza valida el ancho de cada fila`() {
        assertFailsWith<IllegalArgumentException> { Traza(listOf("k", "x"), listOf(doubleArrayOf(1.0))) }
        assertEquals(1, Traza(listOf("k"), listOf(doubleArrayOf(1.0))).filas.size)
    }

    @Test
    fun `criterios de parada se describen en espanol`() {
        val todos = listOf(
            CriterioParada.ToleranciaAbsoluta(1e-8),
            CriterioParada.ToleranciaRelativa(1e-8),
            CriterioParada.ToleranciaCombinada(1e-12, 1e-8),
            CriterioParada.ResiduoPequeno(1e-10),
            CriterioParada.Exacto,
            CriterioParada.PrecisionMaquina,
            CriterioParada.PasosFijos(10),
            CriterioParada.MetodoDirecto,
            CriterioParada.MaxIteraciones(50),
        )
        for (c in todos) assertTrue(c.descripcion.isNotBlank(), "sin descripción: $c")
    }
}
