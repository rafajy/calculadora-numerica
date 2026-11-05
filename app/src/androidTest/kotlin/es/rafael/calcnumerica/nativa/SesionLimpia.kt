package es.rafael.calcnumerica.nativa

import androidx.test.core.app.ApplicationProvider
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement

/**
 * Cada prueba de interfaz empieza como una instalación nueva: borra lo guardado y crea una sesión vacía ANTES de abrir
 * la actividad (úsese como regla EXTERIOR: `RuleChain.outerRule(SesionLimpia()).around(reglaCompose)`). Sin esto,
 * las variables de una prueba se verían en la siguiente (la aplicación y su base de datos viven todo el proceso).
 */
class SesionLimpia : TestRule {
    override fun apply(base: Statement, description: Description): Statement = object : Statement() {
        override fun evaluate() {
            ApplicationProvider.getApplicationContext<CalculadoraApp>().reiniciarSesionParaPruebas()
            base.evaluate()
        }
    }
}
