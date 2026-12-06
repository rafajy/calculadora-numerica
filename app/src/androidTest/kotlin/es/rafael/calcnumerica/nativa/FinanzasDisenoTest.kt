package es.rafael.calcnumerica.nativa

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.finanzas.CampoFinanzas
import es.rafael.calcnumerica.nativa.ui.finanzas.EntradaFinanzas
import es.rafael.calcnumerica.nativa.ui.finanzas.EstadoFinanzas
import es.rafael.calcnumerica.nativa.ui.finanzas.FinanzasContenido
import es.rafael.calcnumerica.nativa.ui.finanzas.InterpreteFinanzas
import es.rafael.calcnumerica.nativa.ui.finanzas.OperacionFinanzas
import es.rafael.calcnumerica.nativa.ui.finanzas.SalidaFinanzas
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño del módulo «Finanzas» (fase 21F) en 320×640, 360×780 y horizontal: los seis formularios, un error y los resultados (con un capital de 1e8 €). */
@RunWith(AndroidJUnit4::class)
class FinanzasDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    private fun salida(e: EntradaFinanzas) = InterpreteFinanzas.calcular(e, Contexto(), ContextoLimitado(Limites.Predeterminados))

    @Test
    fun losFormulariosYLosResultadosCabenEnTresTamanos() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoFinanzas())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        FinanzasContenido(estado, {}, {}, {}, {}, AccionGuardar({ "x" }, { _, _, _ -> }), {})
                    }
                }
            }
        }
        val base = EntradaFinanzas()
        val comunes = OperacionFinanzas.entries.map { "fi_op_${it.name.lowercase()}" } + listOf("fi_ayuda", "fi_calcular", "fi_ejemplo")
        fun formulario(op: OperacionFinanzas, extra: List<String>) = EstadoFinanzas(base.copy(operacion = op)) to comunes + base.copy(operacion = op).campos().map { "fi_${it.name.lowercase()}" } + extra
        val grande = base.copy(capital = "1e8")
        val casos = listOf(
            formulario(OperacionFinanzas.PRESTAMO, listOf("fi_es_tin", "fi_es_tae", "fi_periodos_12", "fi_sistema_americano", "fi_centimos")),
            formulario(OperacionFinanzas.TIPOS, listOf("fi_periodos_1")),
            formulario(OperacionFinanzas.CAPITAL, emptyList()),
            formulario(OperacionFinanzas.RENTA, listOf("fi_prepagable")),
            formulario(OperacionFinanzas.VAN_TIR, emptyList()),
            formulario(OperacionFinanzas.BONO, listOf("fi_dar_precio")),
            formulario(OperacionFinanzas.OPCIONES, listOf("fi_call", "fi_put", "fi_europea", "fi_americana")),
            base.copy(operacion = OperacionFinanzas.OPCIONES, pasos = "200", simulaciones = "20000").let { o -> EstadoFinanzas(o, salida(o)) } to
                listOf("fi_opcion_precio", "fi_opcion_bs", "fi_opcion_arbol", "fi_opcion_mc", "fi_opcion_griegas", "fi_grafica_convergencia", "boton_guardar_fi"),
            EstadoFinanzas(base.copy(capital = ""), SalidaFinanzas.ErrorEntrada(CampoFinanzas.CAPITAL, Motivo.Falta)) to listOf("fi_error_entrada"),
            EstadoFinanzas(grande, salida(grande)) to listOf("fi_cuota", "fi_cuota_exacta", "fi_ultima", "fi_pagado", "fi_grafica", "fi_tabla", "fi_ver_todas", "boton_csv_fi_0", "boton_pdf_fi", "boton_guardar_fi"),
            EstadoFinanzas(base.copy(operacion = OperacionFinanzas.VAN_TIR), salida(base.copy(operacion = OperacionFinanzas.VAN_TIR))) to listOf("fi_van", "fi_descartes", "fi_tir_0", "fi_tir_1", "fi_varias_tir", "boton_guardar_fi"),
            EstadoFinanzas(base.copy(operacion = OperacionFinanzas.VAN_TIR, flujos = "100; 5"), salida(base.copy(operacion = OperacionFinanzas.VAN_TIR, flujos = "100; 5"))) to listOf("fi_sin_tir"),
            EstadoFinanzas(base.copy(operacion = OperacionFinanzas.BONO), salida(base.copy(operacion = OperacionFinanzas.BONO))) to listOf("fi_precio_resultado", "fi_macaulay", "fi_convexidad"),
            EstadoFinanzas(base, enCurso = true) to listOf("fi_progreso", "fi_cancelar"),
        )
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for ((k, caso) in casos.withIndex()) {
                ancho = w
                alto = h
                estado = caso.first
                regla.waitForIdle()
                val donde = "${w}x$h, caso $k"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                for (tag in caso.second) {
                    val nodo = regla.enFormulario(tag, useUnmergedTree = true)
                    nodo.performScrollTo()
                    val b = nodo.getUnclippedBoundsInRoot()
                    // la tabla del cuadro se desplaza de lado a propósito: solo se exige que empiece dentro
                    val anchoOk = if (tag == "fi_tabla") b.left >= dentro.left - 0.5.dp else b.left >= dentro.left - 0.5.dp && b.right <= dentro.right + 0.5.dp
                    assertTrue("$tag se sale del ancho en $donde: $b", anchoOk)
                    assertTrue("$tag queda fuera del marco en $donde: $b", masAltoQueElMarco(b, dentro) || b.bottom - b.top > h.dp * 0.8f || (b.top >= dentro.top - 0.5.dp && b.bottom <= dentro.bottom + 0.5.dp))
                }
            }
        }
    }
}
