package es.rafael.calcnumerica.nativa

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.nativa.dominio.EjecutorEjemplos
import es.rafael.calcnumerica.nativa.dominio.Fichas
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Las fichas en ART (riesgo R4 del plan: la JVM y ART difieren en los últimos bits de algunas funciones): se leen del recurso empaquetado y
 * TODO ejemplo da en el dispositivo el resultado que declara su ficha, con la misma tolerancia que en la JVM.
 */
@RunWith(AndroidJUnit4::class)
class FichasEnDispositivoTest {
    @Test
    fun lasFichasSeLeenDelApkYTodoEjemploCuadraEnArt() {
        val fichas = Fichas.cargar(InstrumentationRegistry.getInstrumentation().targetContext.resources)
        assertEquals(MetodoId.entries.toSet(), fichas.keys)
        val errores = ArrayList<String>()
        for (f in fichas.values) {
            val ej = f.ejemplo ?: continue
            val r = try {
                EjecutorEjemplos.ejecutar(f.metodo, ej, Contexto(), ContextoLimitado(LIMITES))
            } catch (e: Exception) {
                errores.add("${f.metodo}: ${e.message}"); continue
            }
            when (r) {
                is Resultado.Fallo -> errores.add("${f.metodo}: ${r.error.mensaje}")
                is Resultado.Exito -> {
                    val esperado = ej.esperado ?: continue
                    val n = r.valor.salidas().getOrNull(ej.salida)?.valor?.let { Fichas.numeros(it, ej.columnas) }
                    if (n == null || !Fichas.coincide(n, esperado, ej.tolerancia)) errores.add("${f.metodo}: da $n y la ficha dice $esperado")
                }
            }
        }
        assertTrue(errores.joinToString("\n"), errores.isEmpty())
    }

    companion object {
        /**
         * Los de la app salvo el tiempo, de 120 s por ejemplo: esta prueba mira que ART da los mismos números que la JVM, no la rapidez, y en el
         * emulador cargado algún ejemplo pasaba a veces de los 30 s (tandas 30D, 30G y la de los lotes 5 y 6).
         */
        val LIMITES = Limites.Predeterminados.copy(maxTiempoMs = 120_000L)
    }
}
