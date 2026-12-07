package es.rafael.calcnumerica.nativa.ui.quenumero

import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
import es.rafael.calcnumerica.nativa.ui.componentes.GraficaResultado
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoModulo
import es.rafael.calcnumerica.nativa.ui.componentes.EjemploUi
import es.rafael.calcnumerica.nativa.ui.componentes.PantallaModulo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.numtheory.ReconocimientoNumero
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.informes.DatosInforme
import es.rafael.calcnumerica.nativa.ui.Formularios
import es.rafael.calcnumerica.nativa.ui.RecordarFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.EnlaceFicha
import es.rafael.calcnumerica.nativa.ui.componentes.ParteFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoCard
import es.rafael.calcnumerica.nativa.ui.componentes.SeccionEjemplos
import es.rafael.calcnumerica.nativa.ui.componentes.TituloParte
import es.rafael.calcnumerica.nativa.ui.componentes.textosRecursos
import es.rafael.calcnumerica.nativa.ui.paraInforme
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion

/** Módulo «¿Qué número es?» (fase 25D, nivel Intermedio); con [desdeCalculadora] reconoce Ans nada más abrirse. */
@Composable
fun QueNumeroScreen(onVolver: () -> Unit, desdeCalculadora: Boolean = false, viewModel: QueNumeroViewModel = viewModelConSesion { QueNumeroViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.QUE_NUMERO, viewModel, viewModel::cambiar)
    LaunchedEffect(desdeCalculadora) { if (desdeCalculadora) viewModel.desdeAns() }
    QueNumeroContenido(estado, viewModel::cambiar, viewModel::calcular, viewModel::ejemplo, AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable), onVolver)
}

@Composable
fun QueNumeroContenido(
    estado: EstadoQueNumero,
    onEntrada: (EntradaQueNumero) -> Unit,
    onCalcular: () -> Unit,
    onEjemplo: (EjemploQueNumero) -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
    /** Fase 29C: el armazón lo pide; este cálculo no se cancela. */
    onCancelar: () -> Unit = {},
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaQueNumero.ErrorEntrada
    @Composable
    fun campo(culpable: CampoQueNumero, valor: String, tag: String, mod: Modifier = Modifier, ayuda: Int? = null, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(culpable.nombre), valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "qn_error_entrada",
            ayuda = ayuda?.let { stringResource(it) }, alCambiar = alCambiar,
        )
    }
    PantallaModulo(
        titulo = stringResource(R.string.mod_que_numero), etiquetaPantalla = "pantalla_que_numero", prefijo = "qn", textoCalcular = stringResource(R.string.qn_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(e.numero, e.cifras), claveResultado = (estado.salida as? SalidaQueNumero.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null, usaAngulos = false,
        ejemplos = EjemploQueNumero.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "qn_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemplo(ej) } },
        formulario = {
            Text(stringResource(R.string.qn_ayuda), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("qn_ayuda"))
            TituloParte(ParteFormulario.PROBLEMA)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(CampoQueNumero.NUMERO, e.numero, "qn_numero", Modifier.weight(2f), R.string.qn_numero_ayuda) { onEntrada(e.copy(numero = it)) }
                campo(CampoQueNumero.CIFRAS, e.cifras, "qn_cifras", Modifier.weight(1f), R.string.qn_cifras_ayuda) { onEntrada(e.copy(cifras = it)) }
            }
            EnlaceFicha(MetodoId.RECONOCER_CONSTANTE)
        },
        resultado = {
            (estado.salida as? SalidaQueNumero.Terminada)?.let { Resultados(it, guardar) }

        },
    )
}

@Composable
private fun textoDelError(e: SalidaQueNumero.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

private fun fmt(x: Double, p: Int) = "%.${p}g".formatearRaiz(x).replace('.', ',')

@Composable
private fun Resultados(s: SalidaQueNumero.Terminada, guardar: AccionGuardar?) {
    val informe = DatosInforme(R.string.mod_que_numero, s.entrada?.paraInforme(textosRecursos()).orEmpty(), emptyList())
    val v = (s.resultado as? Resultado.Exito)?.valor as? ReconocimientoNumero
    if (v != null) {
        if (v.candidatos.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("qn_candidatos")) {
            for ((i, c) in v.candidatos.withIndex()) OutlinedCard(Modifier.fillMaxWidth().testTag("qn_candidato_$i")) {
                Column(Modifier.padding(10.dp)) {
                    Text(c.texto, style = MaterialTheme.typography.titleLarge, modifier = Modifier.testTag("qn_texto_$i"))
                    Text(stringResource(R.string.qn_detalle, fmt(c.cifras, 3), fmt(c.complejidad, 2), fmt(c.residuo, 2)), style = MaterialTheme.typography.bodySmall)
                    Text(stringResource(R.string.qn_conjetura), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                }
            }
        }
    }
    // «Ninguna forma sencilla», dentro de la tarjeta del resultado (no suelta encima)
    val ninguna = v != null && v.candidatos.isEmpty()
    ResultadoModulo(
        s.resultado, s.duracionMs, sufijo = "_qn", guardar = guardar, informe = informe,
        explicacion = if (ninguna) ({ Text(stringResource(R.string.qn_ninguna), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("qn_ninguna")) }) else null,
    )
}
