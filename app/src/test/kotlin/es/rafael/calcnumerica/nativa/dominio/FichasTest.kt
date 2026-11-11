package es.rafael.calcnumerica.nativa.dominio

import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.expr.Contexto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.test.assertFailsWith

/**
 * Las fichas docentes (SPEC §15, PLAN 14A): todo [MetodoId] tiene su ficha completa, y TODO ejemplo se ejecuta con el intérprete de su módulo
 * y da el resultado que la ficha declara. Los fallos se reúnen y se informan juntos (una ficha mala no tapa a las demás).
 */
class FichasTest {
    private val fichas: List<Ficha> by lazy { Fichas.leer(File("src/main/res/raw/fichas.json").readText(Charsets.UTF_8)) }

    @Test
    fun todoMetodoTieneExactamenteUnaFicha() {
        val repetidas = fichas.groupBy { it.metodo }.filter { it.value.size > 1 }.keys
        assertTrue("fichas repetidas: $repetidas", repetidas.isEmpty())
        val faltan = MetodoId.entries.toSet() - fichas.map { it.metodo }.toSet()
        assertTrue("métodos sin ficha (${faltan.size}): $faltan", faltan.isEmpty())
    }

    @Test
    fun cadaFichaEstaCompleta() {
        val malas = fichas.filter { f ->
            f.idea.isBlank() || f.formula.isBlank() || f.convergencia.isBlank() || f.referencia.isBlank() || f.hipotesis.isEmpty() || f.cuando.isEmpty() ||
                f.ejemplo == null || f.ejemplo.descripcion.isBlank()
        }.map { it.metodo }
        assertTrue("fichas incompletas: $malas", malas.isEmpty())
    }

    @Test
    fun todoEjemploSeEjecutaYDaElResultadoDeclarado() {
        val errores = ArrayList<String>()
        for (f in fichas) {
            val ej = f.ejemplo ?: continue
            val r = try {
                EjecutorEjemplos.ejecutar(f.metodo, ej, Contexto(), ContextoLimitado(Limites.Predeterminados))
            } catch (e: Exception) {
                errores.add("${f.metodo}: ${e.message}")
                continue
            }
            when (r) {
                is Resultado.Fallo -> errores.add("${f.metodo}: falló: ${r.error.mensaje}")
                is Resultado.Exito -> {
                    if (r.metodo != f.metodo) errores.add("${f.metodo}: el resultado es de ${r.metodo}")
                    val esperado = ej.esperado ?: continue
                    val salidas = r.valor.salidas()
                    val v = salidas.getOrNull(ej.salida)?.valor
                    val numeros = v?.let { Fichas.numeros(it, ej.columnas) }
                    if (numeros == null) errores.add("${f.metodo}: la salida ${ej.salida} no es numérica (${salidas.map { it.nombre }})")
                    else if (!Fichas.coincide(numeros, esperado, ej.tolerancia)) errores.add("${f.metodo}: da $numeros y la ficha dice $esperado")
                }
            }
        }
        assertTrue("ejemplos que no cuadran (${errores.size}):\n" + errores.joinToString("\n"), errores.isEmpty())
    }

    @Test
    fun lasPlantillasDelPasoAPasoNombranColumnasDeLaTabla() {
        val errores = ArrayList<String>()
        for (f in fichas.filter { it.plantilla != null }) {
            val r = EjecutorEjemplos.ejecutar(f.metodo, f.ejemplo!!, Contexto(), ContextoLimitado(Limites.Predeterminados))
            val traza = r.traza
            if (traza == null || traza.filas.isEmpty()) { errores.add("${f.metodo}: tiene plantilla pero su ejemplo no da tabla de iteraciones"); continue }
            val desconocidas = PasoAPaso.columnasDesconocidas(f.plantilla!!, traza.columnas)
            if (desconocidas.isNotEmpty()) errores.add("${f.metodo}: $desconocidas no están en ${traza.columnas}")
        }
        assertTrue(errores.joinToString("\n"), errores.isEmpty())
    }

    @Test
    fun elPasoAPasoSustituyeLosValoresDeCadaFila() {
        val traza = Traza(listOf("k", "xₖ", "f(xₖ)"), listOf(doubleArrayOf(0.0, 2.0, -1.0), doubleArrayOf(1.0, 2.5, 5.625)))
        val p = PasoAPaso(traza, "x = {xₖ}, f(x) = {f(xₖ)} {nada}")
        assertEquals(2, p.total)
        val paso = p.paso(1)
        assertEquals(2, paso.numero)
        assertEquals(listOf("k" to "1", "xₖ" to "2,5", "f(xₖ)" to "5,625"), paso.valores)
        assertEquals("x = 2,5, f(x) = 5,625 {nada}", paso.explicacion)
        assertEquals(listOf("nada"), PasoAPaso.columnasDesconocidas(p.plantilla!!, traza.columnas))
        assertNull(PasoAPaso(traza, null).paso(0).explicacion)
    }

    @Test
    fun unArchivoMalFormadoSeRechaza() {
        assertFailsWith<IllegalArgumentException> { Fichas.leer("""{"version":1,"fichas":[{"metodo":"NO_EXISTE"}]}""") }
        assertFailsWith<IllegalArgumentException> { Fichas.leer("""{"version":1,"fichas":[{"metodo":"BRENT","idea":"x"}]}""") }
        assertFailsWith<IllegalArgumentException> { Fichas.leer("""{"version":2,"fichas":[]}""") }
    }

    @Test
    fun coincideUsaErrorRelativoYAbsolutoCercaDeCero() {
        assertTrue(Fichas.coincide(listOf(1e8 + 0.5), listOf(1e8), 1e-8))
        assertTrue(Fichas.coincide(listOf(1e-12), listOf(0.0), 1e-10))
        assertTrue(!Fichas.coincide(listOf(1.0, 2.0), listOf(1.0), 1e-8))
        assertTrue(!Fichas.coincide(listOf(1.001), listOf(1.0), 1e-8))
    }

}
