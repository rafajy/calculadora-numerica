package es.rafael.calcnumerica.flujo

import android.content.Intent
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * El flujo completo en la APK con R8 (PLAN 15B), como una persona: sin acceso al código de la app, solo a lo que se ve (las etiquetas de prueba
 * llegan como identificadores de recurso). Cada prueba empieza como una instalación nueva (`pm clear`: nivel Simple).
 */
@RunWith(AndroidJUnit4::class)
class FlujoCompletoTest {
    private val instrumentacion = InstrumentationRegistry.getInstrumentation()
    private val dispositivo = UiDevice.getInstance(instrumentacion)

    private fun shell(orden: String): String = dispositivo.executeShellCommand(orden).trim()

    private fun abrir(limpiando: Boolean) {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setClassName(APP, "$APP.MainActivity")
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or (if (limpiando) Intent.FLAG_ACTIVITY_CLEAR_TASK else 0))
        instrumentacion.context.startActivity(intent)
        assertNotNull("la app no se abre", dispositivo.wait(Until.hasObject(By.pkg(APP).depth(0)), ESPERA))
        // fase 30A: en una instalación nueva sale la bienvenida (tres pantallas); quien la usa puede saltarla
        dispositivo.wait(Until.findObject(By.res("bienvenida_saltar")), 3_000)?.click()
    }

    @Before
    fun instalacionNueva() {
        shell("pm clear $APP")
        dispositivo.setOrientationNatural()
        abrir(limpiando = true)
        esperar("boton_modulos", ARRANQUE) // tras `pm clear`, el emulador de Android 7 tarda a veces más de 10 s en abrirla
    }

    @After
    fun alFinal() {
        dispositivo.unfreezeRotation()
    }

    private fun esperar(etiqueta: String, ms: Long = ESPERA): UiObject2 =
        dispositivo.wait(Until.findObject(By.res(etiqueta)), ms) ?: throw AssertionError("no aparece «$etiqueta»")

    /**
     * Busca [etiqueta] en pantalla y, si no está, desplazando la lista hacia abajo (y luego hacia arriba). Si la pantalla se recompone mientras se
     * desplaza (llega un resultado, se pliega el formulario), la lista queda obsoleta y se vuelve a buscar.
     */
    private fun buscar(etiqueta: String): UiObject2 {
        repeat(3) {
            try {
                return buscarUnaVez(etiqueta)
            } catch (_: StaleObjectException) {
                dispositivo.waitForIdle()
            }
        }
        return buscarUnaVez(etiqueta)
    }

    private fun buscarUnaVez(etiqueta: String): UiObject2 {
        dispositivo.wait(Until.findObject(By.res(etiqueta)), 1_500)?.let { return it }
        val lista = dispositivo.findObject(By.scrollable(true)) ?: return esperar(etiqueta)
        lista.scrollUntil(Direction.DOWN, Until.findObject(By.res(etiqueta)))?.let { return it }
        lista.scrollUntil(Direction.UP, Until.findObject(By.res(etiqueta)))?.let { return it }
        return esperar(etiqueta)
    }

    private fun pulsar(etiqueta: String) = buscar(etiqueta).click()

    /**
     * Escribe en un campo por accesibilidad, SIN pulsarlo: así no se abre el teclado del emulador (que a veces sale a pantalla completa y deja el
     * campo fuera de la vista). Si la pantalla se recompone entre buscar y escribir, el objeto queda obsoleto y se vuelve a buscar.
     */
    private fun escribir(etiqueta: String, texto: String) {
        repeat(5) {
            try {
                buscar(etiqueta).text = texto
                return
            } catch (_: StaleObjectException) {
                dispositivo.waitForIdle()
            }
        }
        buscar(etiqueta).text = texto
    }

    private fun hay(etiqueta: String) = dispositivo.hasObject(By.res(etiqueta))

    private fun abrirModulo(modulo: String) {
        pulsar("boton_modulos")
        esperar("pantalla_catalogo")
        pulsar("modulo_$modulo")
    }

    @Test
    fun unEjemploDeLaAyudaSeCalculaEnLaCalculadora() {
        pulsar("boton_perfil")
        // el menú es una ventana aparte (sus etiquetas no llegan como identificadores): se busca por su texto
        (dispositivo.wait(Until.findObject(By.text("Ayuda")), ESPERA) ?: throw AssertionError("no aparece el menú")).click()
        pulsar("ay_seccion_operadores")
        pulsar("ay_ejemplo_operadores_0_probar")
        // de vuelta en la calculadora, con el ejemplo escrito
        if (!dispositivo.wait(Until.hasObject(By.textContains("2^3^2")), ESPERA)) {
            val salida = java.io.ByteArrayOutputStream()
            dispositivo.dumpWindowHierarchy(salida)
            Log.i("FlujoCompleto", salida.toString().take(20_000))
            throw AssertionError("el ejemplo no llega al editor")
        }
        pulsar("boton_calcular_abajo")
        val salida = esperar("salida_simple")
        assertTrue("2^3^2 debería dar 512 y da «${salida.text}»", dispositivo.wait(Until.hasObject(By.res("salida_simple").textContains("512")), ESPERA))
    }

    @Test
    fun raicesCalculaElEjemploYMuestraSuResultado() {
        abrirModulo("raices")
        esperar("pantalla_raices")
        // los ejemplos van plegados en una línea: se despliegan y se elige el clásico
        pulsar("seccion_ejemplos")
        pulsar("rz_ejemplo")
        pulsar("rz_calcular")
        esperar("tarjeta_resultado_rz", 30_000)
        val valor = buscar("texto_valor_rz").text
        assertTrue("falta la raíz de x³ − 2x − 5: «$valor»", valor.contains("2,0945514815"))
    }

    @Test
    fun elNivelSeGuardaAlCerrarLaApp() {
        pulsar("boton_modulos")
        assertTrue("una instalación nueva es Simple", !hay("modulo_practicas") && !hay("modulo_optimizacion"))
        pulsar("nivel_avanzado")
        // el catálogo de Avanzado ya no cabe en unos pocos desplazamientos: se filtra por nombre
        escribir("cat_buscar", "Prácticas")
        buscar("modulo_practicas")
        // cerrar del todo y volver a abrir
        shell("am force-stop $APP")
        abrir(limpiando = true)
        pulsar("boton_modulos")
        escribir("cat_buscar", "Prácticas")
        buscar("modulo_practicas")
    }

    @Test
    fun loEscritoVuelveSiAndroidCierraLaAppEnSegundoPlano() {
        abrirModulo("raices")
        escribir("rz_funcion", "x^2 - 7")
        dispositivo.waitForIdle()
        // la calculadora también guarda su editor, pero aquí se comprueba el módulo abierto
        dispositivo.pressHome()
        dispositivo.waitForIdle()
        val antes = shell("pidof $APP")
        assertTrue("la app debería seguir viva en segundo plano", antes.isNotEmpty())
        // `am kill` solo mata un proceso en segundo plano «seguro de matar»; en Android 7 puede tardar un poco en serlo
        for (intento in 1..20) {
            shell("am kill $APP")
            Thread.sleep(500)
            if (shell("pidof $APP") != antes) break
        }
        // Android 7: `am kill` no mata un proceso en caché (comprobado: sigue vivo con oom_adj 900). Allí la restauración la prueban
        // `RecordarFormularioTest` (estado guardado y ViewModel nuevo) y, de verdad, esta prueba en las versiones modernas.
        assumeTrue("en Android 7 `am kill` no mata la app", android.os.Build.VERSION.SDK_INT >= 26 || shell("pidof $APP") != antes)
        assertNotEquals("el proceso debería haber muerto", antes, shell("pidof $APP"))
        // al volver, la misma pantalla con lo escrito
        abrir(limpiando = false)
        esperar("pantalla_raices")
        assertTrue("se perdió lo escrito", dispositivo.wait(Until.hasObject(By.res("rz_funcion").hasDescendant(By.text("x^2 - 7"))), ESPERA) || buscar("rz_funcion").text == "x^2 - 7")
    }

    @Test
    fun alGirarElMovilNoSePierdeNada() {
        abrirModulo("integrales")
        escribir("ig_funcion", "sin(x)^2")
        dispositivo.setOrientationLeft()
        dispositivo.waitForIdle()
        esperar("pantalla_integrales")
        assertEquals("sin(x)^2", buscar("ig_funcion").text)
        dispositivo.setOrientationNatural()
        dispositivo.waitForIdle()
        assertEquals("sin(x)^2", buscar("ig_funcion").text)
    }

    @Test
    fun laSumaDeBasileaDeMilMillonesDeTerminosSeMide() {
        pulsar("boton_modulos")
        pulsar("nivel_avanzado")
        // Diagnóstico es el último del catálogo y, con la lista más larga, el desplazamiento de UiAutomator no siempre llega: se busca
        escribir("cat_buscar", "Diagnóstico")
        pulsar("modulo_diagnostico")
        val inicio = System.nanoTime()
        pulsar("boton_1e9")
        esperar("tarjeta_resultado", 180_000)
        val segundos = (System.nanoTime() - inicio) / 1e9
        Log.i("FlujoCompleto", "Basilea 1e9 (APK con R8): %.1f s".format(segundos))
        instrumentacion.sendStatus(0, android.os.Bundle().apply { putString("basilea_s", "%.2f".format(segundos)) })
        assertTrue("10⁹ términos en $segundos s", segundos < 180)
    }

    private companion object {
        const val APP = "es.rafael.calcnumerica.nativa"
        const val ESPERA = 10_000L
        const val ARRANQUE = 30_000L
    }
}
