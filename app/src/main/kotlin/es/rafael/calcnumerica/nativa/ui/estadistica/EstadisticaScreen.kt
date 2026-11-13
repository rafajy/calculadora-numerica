package es.rafael.calcnumerica.nativa.ui.estadistica

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.stats.Contraste
import es.rafael.calcnumerica.core.stats.TipoDistribucion
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.informes.DatosInforme
import es.rafael.calcnumerica.nativa.ui.Formularios
import es.rafael.calcnumerica.nativa.ui.RecordarFormulario
import es.rafael.calcnumerica.nativa.ui.aTexto
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.ParteFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoCard
import es.rafael.calcnumerica.nativa.ui.componentes.SeccionResultado
import es.rafael.calcnumerica.nativa.ui.componentes.TituloParte
import es.rafael.calcnumerica.nativa.ui.componentes.textosRecursos
import es.rafael.calcnumerica.nativa.ui.conIndices
import es.rafael.calcnumerica.nativa.ui.graficos.LinePlot
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion

/** Módulo Estadística y probabilidad (fase 17C). */
@Composable
fun EstadisticaScreen(onVolver: () -> Unit, viewModel: EstadisticaViewModel = viewModelConSesion { EstadisticaViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.ESTADISTICA, viewModel, viewModel::cambiar) // vuelve tras un cierre de la app en segundo plano
    EstadisticaContenido(
        estado = estado,
        onEntrada = viewModel::cambiar,
        onDistribucion = viewModel::distribucion,
        onCalcular = viewModel::calcular,
        onCancelar = viewModel::cancelar,
        onEjemplo = viewModel::ejemplo,
        guardar = AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable),
        onVolver = onVolver,
    )
}

internal fun OperacionEstad.nombreRes(): Int = when (this) {
    OperacionEstad.DESCRIPTIVA -> R.string.st_op_descriptiva
    OperacionEstad.DISTRIBUCION -> R.string.st_op_distribucion
    OperacionEstad.INTERVALO_MEDIA -> R.string.st_op_intervalo_media
    OperacionEstad.INTERVALO_PROPORCION -> R.string.st_op_intervalo_proporcion
    OperacionEstad.T_UNA -> R.string.st_op_t_una
    OperacionEstad.T_DOS -> R.string.st_op_t_dos
    OperacionEstad.CHI2 -> R.string.st_op_chi2
}

private fun OperacionEstad.ayudaRes(): Int = when (this) {
    OperacionEstad.DESCRIPTIVA -> R.string.st_ayuda_descriptiva
    OperacionEstad.DISTRIBUCION -> R.string.st_ayuda_distribucion
    OperacionEstad.INTERVALO_MEDIA -> R.string.st_ayuda_intervalo_media
    OperacionEstad.INTERVALO_PROPORCION -> R.string.st_ayuda_intervalo_proporcion
    OperacionEstad.T_UNA -> R.string.st_ayuda_t_una
    OperacionEstad.T_DOS -> R.string.st_ayuda_t_dos
    OperacionEstad.CHI2 -> R.string.st_ayuda_chi2
}

internal fun TipoDistribucion.nombreRes(): Int = when (this) {
    TipoDistribucion.NORMAL -> R.string.st_dist_normal
    TipoDistribucion.T -> R.string.st_dist_t
    TipoDistribucion.CHI2 -> R.string.st_dist_chi2
    TipoDistribucion.BINOMIAL -> R.string.st_dist_binomial
    TipoDistribucion.POISSON -> R.string.st_dist_poisson
}

/** Las etiquetas de los dos parámetros de cada distribución. */
private fun TipoDistribucion.parametros(): Pair<Int, Int?> = when (this) {
    TipoDistribucion.NORMAL -> R.string.st_param_mu to R.string.st_param_sigma
    TipoDistribucion.T -> R.string.st_param_nu to null
    TipoDistribucion.CHI2 -> R.string.st_param_k to null
    TipoDistribucion.BINOMIAL -> R.string.st_param_n to R.string.st_param_p
    TipoDistribucion.POISSON -> R.string.st_param_lambda to null
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EstadisticaContenido(
    estado: EstadoEstad,
    onEntrada: (EntradaEstad) -> Unit,
    onDistribucion: (TipoDistribucion) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: () -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val e = estado.entrada
    val usa = e.operacion.campos(e.distribucion)
    val error = estado.salida as? SalidaEstad.ErrorEntrada
    @Composable
    fun campo(etiqueta: String, valor: String, tag: String, culpable: CampoEstad, ayuda: Int? = null, alCambiar: (String) -> Unit) {
        if (culpable !in usa) return
        CampoTexto(
            etiqueta = etiqueta, valor = valor, etiquetaTest = tag,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "st_error_entrada", ayuda = ayuda?.let { stringResource(it) },
            alCambiar = alCambiar,
        )
    }
    Scaffold(
        modifier = modifier.testTag("pantalla_estadistica"),
        topBar = { CabeceraModulo(stringResource(R.string.st_titulo), onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, usaAngulos = false) },
    ) { relleno ->
        Column(
            Modifier.fillMaxSize().padding(relleno).verticalScroll(rememberScrollState()).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TituloParte(ParteFormulario.PROBLEMA)
            if (e.operacion == OperacionEstad.DISTRIBUCION) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("st_distribuciones")) {
                    for (t in TipoDistribucion.entries) {
                        FilterChip(selected = e.distribucion == t, onClick = { onDistribucion(t) }, label = { Text(stringResource(t.nombreRes())) }, modifier = Modifier.testTag("st_dist_${t.name.lowercase()}"))
                    }
                }
            }
            val etiquetaDatos = stringResource(if (e.operacion == OperacionEstad.CHI2) R.string.st_observados else if (e.operacion == OperacionEstad.T_DOS) R.string.st_muestra1 else R.string.st_datos)
            campo(etiquetaDatos, e.datos, "st_datos", CampoEstad.DATOS, R.string.st_datos_ayuda) { onEntrada(e.copy(datos = it)) }
            campo(stringResource(R.string.st_muestra2), e.datos2, "st_datos2", CampoEstad.DATOS2) { onEntrada(e.copy(datos2 = it)) }
            campo(stringResource(R.string.st_esperados), e.esperados, "st_esperados", CampoEstad.ESPERADOS, R.string.st_esperados_ayuda) { onEntrada(e.copy(esperados = it)) }
            val (pa, pb) = e.distribucion.parametros()
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) { campo(stringResource(pa), e.a, "st_a", CampoEstad.A) { onEntrada(e.copy(a = it)) } }
                if (pb != null) Column(Modifier.weight(1f)) { campo(stringResource(pb), e.b, "st_b", CampoEstad.B) { onEntrada(e.copy(b = it)) } }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) { campo(stringResource(R.string.st_x), e.x, "st_x", CampoEstad.X) { onEntrada(e.copy(x = it)) } }
                Column(Modifier.weight(1f)) { campo(stringResource(R.string.st_p), e.p, "st_p", CampoEstad.P) { onEntrada(e.copy(p = it)) } }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) { campo(stringResource(R.string.st_exitos), e.exitos, "st_exitos", CampoEstad.EXITOS) { onEntrada(e.copy(exitos = it)) } }
                Column(Modifier.weight(1f)) { campo(stringResource(R.string.st_n), e.n, "st_n", CampoEstad.N) { onEntrada(e.copy(n = it)) } }
            }
            campo(stringResource(R.string.st_mu0), e.mu0, "st_mu0", CampoEstad.MU0) { onEntrada(e.copy(mu0 = it)) }
            campo(stringResource(R.string.st_nivel), e.nivel, "st_nivel", CampoEstad.NIVEL, R.string.st_nivel_ayuda) { onEntrada(e.copy(nivel = it)) }

            TituloParte(ParteFormulario.METODO)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("st_operaciones")) {
                for (op in OperacionEstad.entries) {
                    FilterChip(selected = e.operacion == op, onClick = { onEntrada(e.copy(operacion = op)) }, label = { Text(stringResource(op.nombreRes())) }, modifier = Modifier.testTag("st_op_${op.name.lowercase()}"))
                }
            }
            Text(stringResource(e.operacion.ayudaRes()).conIndices(), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("st_ayuda"))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onCalcular, enabled = !estado.enCurso, modifier = Modifier.weight(1f).testTag("st_calcular")) { Text(stringResource(R.string.cabecera_calcular), maxLines = 1) }
                OutlinedButton(onClick = onEjemplo, modifier = Modifier.testTag("st_ejemplo")) { Text(stringResource(R.string.rz_ejemplo)) }
            }
            if (estado.enCurso) {
                LinearProgressIndicator(Modifier.fillMaxWidth().testTag("st_progreso"))
                OutlinedButton(onClick = onCancelar, modifier = Modifier.fillMaxWidth().testTag("st_cancelar")) { Text(stringResource(R.string.rz_cancelar)) }
            }
            (estado.salida as? SalidaEstad.Terminada)?.let { Resultados(it, guardar) }
        }
    }
}

@Composable
private fun textoDelError(e: SalidaEstad.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

@Composable
private fun Resultados(s: SalidaEstad.Terminada, guardar: AccionGuardar?) {
    val t = textosRecursos()
    val entradas = s.entrada?.let { en ->
        val usa = en.operacion.campos(en.distribucion)
        listOf(R.string.st_campo_operacion to t(en.operacion.nombreRes())) + listOfNotNull(
            if (en.operacion == OperacionEstad.DISTRIBUCION) R.string.st_campo_distribucion to t(en.distribucion.nombreRes()) else null,
        ) + CampoEstad.entries.filter { it in usa }.map { c ->
            c.nombre to when (c) {
                CampoEstad.DATOS -> en.datos; CampoEstad.DATOS2 -> en.datos2; CampoEstad.A -> en.a; CampoEstad.B -> en.b; CampoEstad.X -> en.x; CampoEstad.P -> en.p
                CampoEstad.NIVEL -> en.nivel; CampoEstad.MU0 -> en.mu0; CampoEstad.EXITOS -> en.exitos; CampoEstad.N -> en.n; CampoEstad.ESPERADOS -> en.esperados
            }
        }
    }.orEmpty()
    ResultadoCard(s.resultado, s.duracionMs, sufijo = "_st", guardar = guardar, informe = DatosInforme(R.string.mod_estadistica, entradas, s.graficos.map { it.titulo to it.escena }))
    // la lectura de un contraste al 5 %, en palabras (sin ocultar que es una convención)
    ((s.resultado as? Resultado.Exito<*>)?.valor as? Contraste)?.let { c ->
        Text(
            stringResource(if (c.p < 0.05) R.string.st_conclusion_rechaza else R.string.st_conclusion_no_rechaza, c.p.aTexto()),
            style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("st_conclusion"),
        )
    }
    for (g in s.graficos) {
        SeccionResultado(stringResource(g.titulo)) {
            LinePlot(g.escena, stringResource(R.string.rz_grafica_descripcion, stringResource(g.titulo)), Modifier.testTag(g.etiqueta))
        }
    }
}
