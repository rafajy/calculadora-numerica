package es.rafael.calcnumerica.nativa.ui.teclado

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fase 18B: el teclado de la app escribe en el campo de un módulo que tiene el foco. */
class ControlTecladoAppTest {
    private fun t(texto: String, inicio: Int, fin: Int = inicio) = TextoConSeleccion(texto, inicio, fin)

    @Test
    fun `insertar escribe en el cursor o sustituye lo seleccionado`() {
        assertEquals(t("sin(x)", 4), EdicionCampo.aplicar(t("x)", 0), AccionTecla.Insertar("sin(")))
        assertEquals(t("1+2", 3), EdicionCampo.aplicar(t("1+", 2), AccionTecla.Insertar("2")))
        assertEquals(t("a7c", 2), EdicionCampo.aplicar(t("abc", 1, 2), AccionTecla.Insertar("7")))
        // una selección hecha de derecha a izquierda (inicio > fin) también se sustituye
        assertEquals(t("a7", 2), EdicionCampo.aplicar(t("abc", 3, 1), AccionTecla.Insertar("7")))
    }

    @Test
    fun `borrar quita el caracter anterior al cursor o lo seleccionado`() {
        assertEquals(t("ab", 2), EdicionCampo.aplicar(t("abc", 3), AccionTecla.Borrar))
        assertEquals(t("bc", 0), EdicionCampo.aplicar(t("abc", 1), AccionTecla.Borrar))
        assertEquals(t("abc", 0), EdicionCampo.aplicar(t("abc", 0), AccionTecla.Borrar))
        assertEquals(t("ac", 1), EdicionCampo.aplicar(t("abc", 2, 1), AccionTecla.Borrar))
        assertEquals(t("", 0), EdicionCampo.aplicar(t("abc", 2), AccionTecla.Limpiar))
    }

    @Test
    fun `las flechas mueven el cursor y recogen una seleccion, y las alternativas van al principio y al final`() {
        assertEquals(t("abc", 1), EdicionCampo.aplicar(t("abc", 2), AccionTecla.Izquierda))
        assertEquals(t("abc", 0), EdicionCampo.aplicar(t("abc", 0), AccionTecla.Izquierda))
        assertEquals(t("abc", 3), EdicionCampo.aplicar(t("abc", 2), AccionTecla.Derecha))
        assertEquals(t("abc", 3), EdicionCampo.aplicar(t("abc", 3), AccionTecla.Derecha))
        assertEquals(t("abc", 1), EdicionCampo.aplicar(t("abc", 1, 3), AccionTecla.Izquierda))
        assertEquals(t("abc", 3), EdicionCampo.aplicar(t("abc", 1, 3), AccionTecla.Derecha))
        assertEquals(t("abc", 0), EdicionCampo.aplicar(t("abc", 2), AccionTecla.Inicio))
        assertEquals(t("abc", 3), EdicionCampo.aplicar(t("abc", 1), AccionTecla.Fin))
        // un cursor fuera de rango (un texto cambiado desde fuera) no rompe nada
        assertEquals(t("ab", 2), EdicionCampo.aplicar(t("ab", 9), AccionTecla.Fin))
        assertEquals(t("abX", 3), EdicionCampo.aplicar(t("ab", 9), AccionTecla.Insertar("X")))
    }

    /** Un campo de prueba: guarda lo que se le escribe. */
    private class Campo(var valor: TextoConSeleccion = TextoConSeleccion("", 0, 0), variasLineas: Boolean = false, prima: Boolean = false) {
        val destino = DestinoTeclado(variasLineas, leer = { valor }, escribir = { valor = it }, prima = prima)
    }

    @Test
    fun `el teclado escribe en el campo con el foco, aunque se pulse dos veces seguidas`() {
        val control = ControlTecladoApp()
        val a = Campo()
        val b = Campo(TextoConSeleccion("1", 1, 1))
        control.enfocado(a.destino)
        control.pulsar(AccionTecla.Insertar("2"))
        control.pulsar(AccionTecla.Insertar("×"))
        assertEquals("2×", a.valor.texto)
        control.enfocado(b.destino)
        control.pulsar(AccionTecla.Insertar("0"))
        assertEquals("10", b.valor.texto)
        assertEquals("2×", a.valor.texto)
        // perder el foco de otro campo no quita el del activo; perder el suyo, sí
        control.desenfocado(a.destino)
        assertSame(b.destino, control.destino)
        control.desenfocado(b.destino)
        assertNull(control.destino)
        control.pulsar(AccionTecla.Insertar("9")) // sin campo, no hace nada
        assertEquals("10", b.valor.texto)
    }

    @Test
    fun `la tecla shift vale una pulsacion y las mayusculas se quedan`() {
        val control = ControlTecladoApp()
        val a = Campo()
        control.enfocado(a.destino)
        control.pulsar(AccionTecla.Alternativa)
        assertTrue(control.alternativa)
        control.pulsar(AccionTecla.Insertar("["))
        assertFalse(control.alternativa)
        control.pulsar(AccionTecla.Alternativa)
        control.pulsar(AccionTecla.Alternativa)
        assertFalse("⇧ dos veces vuelve al teclado normal", control.alternativa)
        control.pulsar(AccionTecla.Alternativa)
        control.cambiarFamilia(FamiliaTeclas.ABC)
        assertFalse("cambiar de familia apaga la ⇧", control.alternativa)
        control.pulsar(AccionTecla.Mayusculas)
        assertTrue(control.mayusculas)
        control.pulsar(AccionTecla.Insertar("A"))
        assertTrue(control.mayusculas)
        assertEquals("[A", a.valor.texto)
        // sin el teclado alternativo, la ⇧ no se enciende
        control.tecladoAlternativo = false
        control.pulsar(AccionTecla.Alternativa)
        assertFalse(control.alternativa)
    }

    @Test
    fun `el teclado de Android vale solo para el campo en que se pidio`() {
        val control = ControlTecladoApp()
        val a = Campo()
        val b = Campo()
        control.enfocado(a.destino)
        assertTrue(control.tecladoVisible)
        control.usarAndroid()
        assertTrue(control.android)
        assertFalse(control.tecladoVisible)
        control.enfocado(b.destino)
        assertFalse("en otro campo vuelve el de la app", control.android)
        assertTrue(control.tecladoVisible)
        control.desenfocado(b.destino)
        assertFalse(control.tecladoVisible)
    }

    @Test
    fun `salto de linea solo en los campos de varias lineas`() {
        val control = ControlTecladoApp()
        val una = Campo(TextoConSeleccion("a", 1, 1))
        val varias = Campo(TextoConSeleccion("a", 1, 1), variasLineas = true)
        control.enfocado(una.destino)
        assertFalse(control.admiteSaltoDeLinea)
        control.saltoDeLinea()
        assertEquals("a", una.valor.texto)
        control.enfocado(varias.destino)
        assertTrue(control.admiteSaltoDeLinea)
        control.saltoDeLinea()
        assertEquals("a\n", varias.valor.texto)
    }

    /** Fase 18C: la tecla prima, solo en los campos donde se escribe una derivada (EDO, contorno). */
    @Test
    fun `la prima solo en los campos que la admiten`() {
        val control = ControlTecladoApp()
        val raiz = Campo(TextoConSeleccion("x", 1, 1))
        val edo = Campo(TextoConSeleccion("y = -y", 1, 1), variasLineas = true, prima = true)
        control.enfocado(raiz.destino)
        assertFalse(control.admitePrima)
        control.prima()
        assertEquals("x", raiz.valor.texto)
        control.enfocado(edo.destino)
        assertTrue(control.admitePrima)
        control.prima()
        control.prima()
        assertEquals("y'' = -y", edo.valor.texto)
        assertEquals(3, edo.valor.inicio)
        // con el teclado de Android pedido para ese campo, la barra no la ofrece
        control.usarAndroid()
        assertFalse(control.admitePrima)
    }
}
