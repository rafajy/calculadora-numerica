package es.rafael.calcnumerica.nativa

import android.os.ParcelFileDescriptor
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import es.rafael.calcnumerica.core.common.Nivel
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement

/**
 * Cada prueba de interfaz empieza como una instalación nueva: borra lo guardado y crea una sesión vacía ANTES de abrir
 * la actividad (úsese como regla EXTERIOR: `RuleChain.outerRule(SesionLimpia()).around(reglaCompose)`). Sin esto,
 * las variables de una prueba se verían en la siguiente (la aplicación y su base de datos viven todo el proceso).
 *
 * El proyecto empieza en el [nivel] pedido: Avanzado por omisión, para que las pruebas de cada módulo vean todos sus métodos (una instalación
 * nueva de verdad empieza en Simple; eso lo prueban `NivelesUiTest` y `MigracionesTest`).
 *
 * Sin [conTeclado], el teclado del sistema se desactiva durante la prueba (como en un móvil con teclado físico): escribir en un campo de prueba lo
 * abriría en algunas versiones (Android 7) y, como la app encoge por encima de él, taparía lo que la prueba va a tocar después. El comportamiento
 * con el teclado abierto lo prueba `TecladoDelSistemaTest`. Al terminar se deja como estaba.
 *
 * Con [tecladoAppEnModulos] = `false`, los campos de los módulos usan el teclado de Android (fase 18B); por omisión, el de la app.
 */
class SesionLimpia(
    private val nivel: Nivel = Nivel.AVANZADO,
    private val conTeclado: Boolean = false,
    /** Fase 18B: Ajustes → «Teclado en los módulos»: el de la app (por omisión) o, con `false`, el de Android. */
    private val tecladoAppEnModulos: Boolean = true,
) : TestRule {
    override fun apply(base: Statement, description: Description): Statement = object : Statement() {
        override fun evaluate() {
            val teclados = shell("ime list -s").lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (!conTeclado) {
                for (t in teclados) shell("ime disable $t")
            } else { // la prueba que lo necesita lo tiene activado y elegido, aunque la anterior lo acabe de reactivar
                for (t in teclados) shell("ime enable $t")
                teclados.firstOrNull()?.let { shell("ime set $it") }
            }
            // el emulador simula un teclado físico y entonces Android NO muestra el de pantalla: así una prueba con teclado no probaba nada
            val conFisico = shell("settings get secure show_ime_with_hard_keyboard").trim()
            if (conTeclado) shell("settings put secure show_ime_with_hard_keyboard 1")
            try {
                val app = ApplicationProvider.getApplicationContext<CalculadoraApp>()
                app.reiniciarSesionParaPruebas(nivel)
                app.recorrido.terminar() // fase 30B: ninguna prueba empieza con el recorrido abierto
                if (!tecladoAppEnModulos) kotlinx.coroutines.runBlocking { app.sesion.cambiarAjustes { it.copy(tecladoAppEnModulos = false) } }
                base.evaluate()
            } finally {
                if (conTeclado) shell("settings put secure show_ime_with_hard_keyboard ${if (conFisico == "1") 1 else 0}")
                if (!conTeclado) {
                    for (t in teclados) shell("ime enable $t")
                    teclados.firstOrNull()?.let { shell("ime set $it") }
                }
            }
        }
    }

    private fun shell(orden: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(orden)).use { it.readBytes().toString(Charsets.UTF_8) }
}
