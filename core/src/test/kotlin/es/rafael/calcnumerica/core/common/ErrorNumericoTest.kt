package es.rafael.calcnumerica.core.common

import kotlin.test.Test
import kotlin.test.assertTrue

class ErrorNumericoTest {
    @Test
    fun `todos los errores tienen mensaje en espanol con sus datos`() {
        val casos: List<Pair<ErrorNumerico, List<String>>> = listOf(
            ErrorNumerico.NoConverge(iteraciones = 100, maxIteraciones = 100) to listOf("100", "converge"),
            ErrorNumerico.SinEncierro(a = 1.0, b = 2.0, fa = 3.0, fb = 4.0) to listOf("cambio de signo"),
            ErrorNumerico.FuncionNoDefinida(x = 0.0, detalle = "división por cero") to listOf("0", "división por cero"),
            ErrorNumerico.MatrizSingular("pivote nulo") to listOf("singular"),
            ErrorNumerico.JacobianoSingular("rango 1") to listOf("jacobiano"),
            ErrorNumerico.NoSPD("pivote negativo") to listOf("definida positiva"),
            ErrorNumerico.RupturaMetodo("ρ = 0") to listOf("ρ = 0"),
            ErrorNumerico.ProblemaIncompatible("Neumann-Neumann") to listOf("Neumann-Neumann"),
            ErrorNumerico.ParametroInvalido("tolerancia", "debe ser positiva") to listOf("tolerancia", "positiva"),
            ErrorNumerico.ExpresionInvalida(posicion = 4, detalle = "paréntesis sin cerrar") to listOf("4", "paréntesis"),
            ErrorNumerico.Cancelado to listOf("cancel"),
            ErrorNumerico.LimiteTiempo(maxMs = 30_000) to listOf("30"),
            ErrorNumerico.LimiteEvaluaciones(max = 10_000_000L) to listOf("10"),
            ErrorNumerico.MemoriaInsuficiente("matriz de 10000×10000") to listOf("memoria", "10000×10000"),
            ErrorNumerico.ResultadoNoFinito("NaN en la posición 3") to listOf("finito", "NaN en la posición 3"),
            ErrorNumerico.ErrorInterno("índice fuera de rango", null) to listOf("interno", "índice"),
        )
        for ((error, trozos) in casos) {
            val m = error.mensaje.lowercase()
            assertTrue(m.isNotBlank(), "mensaje vacío en $error")
            for (t in trozos) assertTrue(t.lowercase() in m, "«${error.mensaje}» debería contener «$t»")
        }
    }
}
