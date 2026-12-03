package es.rafael.calcnumerica.nativa

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.nativa.ui.inicio.Bienvenida
import es.rafael.calcnumerica.nativa.ui.inicio.EnPruebas
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Fase 30A (decisión 11): la bienvenida pasa sus tres pantallas con «Siguiente» y termina con «Empezar» o, en cualquier momento, con «Saltar». */
@RunWith(AndroidJUnit4::class)
class BienvenidaTest {
    @get:Rule
    val regla = createComposeRule()

    @Test
    fun tresPantallasYEmpezar() {
        var terminada by mutableIntStateOf(0)
        regla.setContent { CalculadoraTheme { Bienvenida(onTerminar = { terminada++ }) } }
        regla.onNodeWithTag("bienvenida_pagina_0").assertIsDisplayed()
        regla.onNodeWithTag("bienvenida_siguiente").performClick()
        regla.onNodeWithTag("bienvenida_pagina_1").assertIsDisplayed()
        regla.onNodeWithTag("bienvenida_siguiente").performClick()
        regla.onNodeWithTag("bienvenida_pagina_2").assertIsDisplayed()
        regla.onNodeWithTag("bienvenida_empezar").performClick()
        assertEquals(1, terminada)
    }

    @Test
    fun saltarLaTermina() {
        var terminada by mutableIntStateOf(0)
        regla.setContent { CalculadoraTheme { Bienvenida(onTerminar = { terminada++ }) } }
        regla.onNodeWithTag("bienvenida_saltar").performClick()
        assertEquals(1, terminada)
    }

    /** Fase 30B: la última pantalla ofrece además el recorrido con globos. */
    @Test
    fun alFinalOfreceElRecorrido() {
        var recorrido by mutableIntStateOf(0)
        regla.setContent { CalculadoraTheme { Bienvenida(onTerminar = {}, onRecorrido = { recorrido++ }) } }
        regla.onNodeWithTag("bienvenida_siguiente").performClick()
        regla.onNodeWithTag("bienvenida_siguiente").performClick()
        regla.onNodeWithTag("bienvenida_recorrido").assertIsDisplayed().performClick()
        assertEquals(1, recorrido)
    }

    @Test
    fun bajoLasPruebasNoSaleSola() = assertTrue("las pruebas instrumentadas deberían detectarse", EnPruebas.activas)
}
