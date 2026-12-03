package es.rafael.calcnumerica.nativa.dominio

import es.rafael.calcnumerica.core.common.ErrorNumerico
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

/**
 * Fase 30A (usabilidad, decisión 17): un fallo se cuenta en tres partes: qué ha pasado (el mensaje preciso del motor, como siempre), por qué y qué
 * puedes hacer. Todo error tipado del motor tiene su «por qué» y su «qué hacer» (el `when` de [ExplicacionError.de] es exhaustivo: un error
 * nuevo no compila sin ellos).
 */
class ExplicacionErrorTest {
    private val muestras = listOf(
        ErrorNumerico.NoConverge(100, 100), ErrorNumerico.SinEncierro(-1.0, 1.0, 2.0, 2.0), ErrorNumerico.RaizNoVerificada(1.57, 1e11, "polo"),
        ErrorNumerico.SinRaices(0.0, 1.0, 100), ErrorNumerico.SinHallazgos("mínimos", 0.0, 1.0, 100), ErrorNumerico.FuncionNoDefinida(0.0, "log(0)"),
        ErrorNumerico.MatrizSingular("pivote 0"), ErrorNumerico.JacobianoSingular("det 0"), ErrorNumerico.NoSPD("pivote negativo"),
        ErrorNumerico.RupturaMetodo("división por 0"), ErrorNumerico.ProblemaIncompatible("Neumann"), ErrorNumerico.NoAcotado("lineal"),
        ErrorNumerico.SinUnicidad("autovalor"), ErrorNumerico.ParametroInvalido("tol", "negativa"), ErrorNumerico.ExpresionInvalida(0, "("),
        ErrorNumerico.EvaluacionFallida(0, "x"), ErrorNumerico.NombreNoDefinido(0, "q", null), ErrorNumerico.DependenciaCircular(listOf("a", "b")),
        ErrorNumerico.Cancelado, ErrorNumerico.LimiteTiempo(30_000), ErrorNumerico.LimiteEvaluaciones(10), ErrorNumerico.MemoriaInsuficiente("n"),
        ErrorNumerico.ResultadoNoFinito("inf"), ErrorNumerico.ErrorInterno("x", null),
    )

    @Test
    fun `todo error tiene por que y que hacer en strings xml`() {
        val xml = File("src/main/res/values/strings.xml").readText()
        val tipos = muestras.map { ExplicacionError.de(it) }.toSet()
        assertEquals(muestras.size, tipos.size, "cada error con su explicación")
        for (t in tipos) {
            assertTrue("name=\"${t.clave}_porque\"" in xml, "${t.clave}_porque")
            assertTrue("name=\"${t.clave}_hacer\"" in xml, "${t.clave}_hacer")
        }
    }
}
