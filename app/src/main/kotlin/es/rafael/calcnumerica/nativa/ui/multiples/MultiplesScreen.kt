package es.rafael.calcnumerica.nativa.ui.multiples

import es.rafael.calcnumerica.nativa.ui.componentes.SeccionResultado
import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import es.rafael.calcnumerica.nativa.ui.componentes.OpcionesPlegables
import es.rafael.calcnumerica.nativa.ui.componentes.ParteFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.TituloParte
import es.rafael.calcnumerica.nativa.ui.componentes.resumenOpciones
import es.rafael.calcnumerica.nativa.ui.Formularios
import es.rafael.calcnumerica.nativa.ui.RecordarFormulario
import es.rafael.calcnumerica.nativa.ui.paraInforme
import es.rafael.calcnumerica.nativa.ui.componentes.textosRecursos
import es.rafael.calcnumerica.nativa.informes.DatosInforme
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
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.multi.Coordenadas
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.componentes.SeccionEjemplos
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.nativa.ui.integrales.SelectorMuestreo
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoCard
import es.rafael.calcnumerica.nativa.ui.componentes.TablaTraza
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion

/** Módulo Integrales múltiples (SPEC §7). */
@Composable
fun MultiplesScreen(onVolver: () -> Unit, viewModel: MultiplesViewModel = viewModelConSesion { MultiplesViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.MULTIPLES, viewModel, viewModel::cambiar) // vuelve tras un cierre de la app en segundo plano
    MultiplesContenido(
        estado = estado,
        onEntrada = viewModel::cambiar,
        onCalcular = viewModel::calcular,
        onCancelar = viewModel::cancelar,
        onEjemplo = viewModel::ejemplo,
        guardar = AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable),
        onVolver = onVolver,
    )
}

internal fun nombreDe(c: Coordenadas): Int = when (c) {
    Coordenadas.CARTESIANAS -> R.string.mu_cartesianas
    Coordenadas.POLARES -> R.string.mu_polares
    Coordenadas.CILINDRICAS -> R.string.mu_cilindricas
    Coordenadas.ESFERICAS -> R.string.mu_esfericas
}

internal fun jacobianoDe(c: Coordenadas): Int = when (c) {
    Coordenadas.CARTESIANAS -> R.string.mu_jac_cartesianas
    Coordenadas.POLARES -> R.string.mu_jac_polares
    Coordenadas.CILINDRICAS -> R.string.mu_jac_cilindricas
    Coordenadas.ESFERICAS -> R.string.mu_jac_esfericas
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MultiplesContenido(
    estado: EstadoMultiple,
    onEntrada: (EntradaMultiple) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: (EjemploMultiple) -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaMultiple.ErrorEntrada
    val vars = e.coordenadas.variables(e.dimension)
    @Composable
    fun mensaje(campo: CampoMultiple, nombre: String): String? = error?.takeIf { it.campo == campo }?.let { textoDelError(it, nombre) }
    Scaffold(
        modifier = modifier.testTag("pantalla_multiples"),
        topBar = {
            CabeceraModulo(stringResource(R.string.mu_titulo), onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso)
        },
    ) { relleno ->
        Column(
            Modifier.fillMaxSize().padding(relleno).verticalScroll(rememberScrollState()).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.mu_ayuda), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("mu_ayuda"))
            TituloParte(ParteFormulario.PROBLEMA)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (d in 2..3) FilterChip(selected = e.dimension == d, onClick = { onEntrada(e.copy(dimension = d)) }, label = { Text(stringResource(if (d == 2) R.string.mu_doble else R.string.mu_triple), fontSize = 12.sp) }, modifier = Modifier.testTag("mu_dim_$d"))
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (c in coordenadasDe(e.dimension)) FilterChip(selected = e.coordenadas == c, onClick = { onEntrada(e.copy(coordenadas = c)) }, label = { Text(stringResource(nombreDe(c)), fontSize = 12.sp) }, modifier = Modifier.testTag("mu_coord_${c.name.lowercase()}"))
            }
            Text(stringResource(jacobianoDe(e.coordenadas)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("mu_jacobiano"))
            CampoTexto(
                etiqueta = stringResource(R.string.mu_integrando), valor = e.integrando, etiquetaTest = "mu_integrando",
                mensajeError = mensaje(CampoMultiple.Integrando, stringResource(R.string.mu_integrando)), etiquetaError = "mu_error_entrada",
                ayuda = stringResource(R.string.mu_integrando_ayuda, (vars + listOf("x", "y", "z").take(e.dimension)).distinct().joinToString(", ") { simbolo(it) }),
            ) { onEntrada(e.copy(integrando = it)) }
            Text(stringResource(R.string.mu_limites), style = MaterialTheme.typography.labelLarge)
            for ((j, v) in vars.withIndex()) {
                val s = simbolo(v)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CampoTexto(
                        etiqueta = stringResource(R.string.mu_desde, s), valor = e.limites[j].first, etiquetaTest = "mu_inf_$j", modifier = Modifier.weight(1f),
                        mensajeError = mensaje(CampoMultiple.LimiteDe(j, false), stringResource(R.string.mu_desde, s)), etiquetaError = "mu_error_entrada",
                    ) { nuevo -> onEntrada(e.copy(limites = e.limites.mapIndexed { k, p -> if (k == j) nuevo to p.second else p })) }
                    CampoTexto(
                        etiqueta = stringResource(R.string.mu_hasta, s), valor = e.limites[j].second, etiquetaTest = "mu_sup_$j", modifier = Modifier.weight(1f),
                        mensajeError = mensaje(CampoMultiple.LimiteDe(j, true), stringResource(R.string.mu_hasta, s)), etiquetaError = "mu_error_entrada",
                    ) { nuevo -> onEntrada(e.copy(limites = e.limites.mapIndexed { k, p -> if (k == j) p.first to nuevo else p })) }
                }
            }
            Text(stringResource(R.string.mu_limites_ayuda), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TituloParte(ParteFormulario.METODO)
            // fase 19F: Gauss-Legendre en producto tensorial o Monte Carlo
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = !e.montecarlo, onClick = { onEntrada(e.copy(montecarlo = false)) }, label = { Text(stringResource(R.string.mu_metodo_gauss), fontSize = 12.sp) }, modifier = Modifier.testTag("mu_metodo_gauss"))
                FilterChip(selected = e.montecarlo, onClick = { onEntrada(e.copy(montecarlo = true)) }, label = { Text(stringResource(R.string.mu_metodo_monte_carlo), fontSize = 12.sp) }, modifier = Modifier.testTag("mu_metodo_monte_carlo"))
            }
            if (e.montecarlo) {
                Text(stringResource(R.string.mu_ayuda_monte_carlo), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("mu_ayuda_monte_carlo"))
                CampoTexto(
                    etiqueta = stringResource(R.string.mc_muestras), valor = e.muestras, etiquetaTest = "mu_muestras", ayuda = stringResource(R.string.mc_ayuda_muestras),
                    mensajeError = mensaje(CampoMultiple.Muestras, stringResource(R.string.mc_muestras)), etiquetaError = "mu_error_entrada",
                ) { onEntrada(e.copy(muestras = it)) }
                SelectorMuestreo(e.halton, "mu") { onEntrada(e.copy(halton = it)) }
                CampoTexto(
                    etiqueta = stringResource(R.string.mc_semilla), valor = e.semilla, etiquetaTest = "mu_semilla", habilitado = !e.halton, motivoNo = stringResource(R.string.mc_no_semilla),
                    mensajeError = mensaje(CampoMultiple.Semilla, stringResource(R.string.mc_semilla)), etiquetaError = "mu_error_entrada",
                ) { onEntrada(e.copy(semilla = it)) }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (p in intArrayOf(3, 5)) FilterChip(selected = e.puntos == p, onClick = { onEntrada(e.copy(puntos = p)) }, label = { Text(pluralStringResource(R.plurals.mu_puntos, p, p), fontSize = 12.sp) }, modifier = Modifier.testTag("mu_puntos_$p"))
                }
                OpcionesPlegables(resumenOpciones(stringResource(R.string.mu_tolerancia) to e.tolRel), abrir = error?.campo == CampoMultiple.Tolerancia) {
                    CampoTexto(
                        etiqueta = stringResource(R.string.mu_tolerancia), valor = e.tolRel, etiquetaTest = "mu_tolerancia",
                        mensajeError = mensaje(CampoMultiple.Tolerancia, stringResource(R.string.mu_tolerancia)), etiquetaError = "mu_error_entrada",
                    ) { onEntrada(e.copy(tolRel = it)) }
                }
            }
            Button(onClick = onCalcular, enabled = !estado.enCurso, modifier = Modifier.fillMaxWidth().testTag("mu_calcular")) { Text(stringResource(R.string.mu_calcular), maxLines = 1) }
            if (estado.enCurso) {
                LinearProgressIndicator(Modifier.fillMaxWidth().testTag("mu_progreso"))
                OutlinedButton(onClick = onCancelar, modifier = Modifier.fillMaxWidth().testTag("mu_cancelar")) { Text(stringResource(R.string.rz_cancelar)) }
            }
            // fase 20E: los ejemplos, plegados y después del botón Calcular (no al comienzo)
            val ejemplos = EjemploMultiple.entries
            SeccionEjemplos(ejemplos.size) {
                for (ej in ejemplos) AssistChip(onClick = { onEjemplo(ej) }, label = { Text(stringResource(ej.nombre), fontSize = 12.sp) }, modifier = Modifier.testTag("mu_ej_${ej.name.lowercase()}"))
            }
            (estado.salida as? SalidaMultiple.Terminada)?.let { s ->
                ResultadoCard(s.resultado, s.duracionMs, sufijo = "_mu", guardar = guardar, informe = DatosInforme(R.string.mod_integrales_multiples, s.entrada?.paraInforme(textosRecursos()).orEmpty()))
                s.resultado.traza?.takeIf { it.filas.isNotEmpty() }?.let {
                    SeccionResultado(stringResource(if (s.metodo == MetodoId.MULTI_MONTE_CARLO) R.string.mc_tabla else R.string.mu_tabla_mallas)) {
                        TablaTraza(it, Modifier.testTag("mu_mallas"), primeraEntera = true, maxFilas = 30)
                    }
                }
            }
        }
    }
}

@Composable
private fun textoDelError(e: SalidaMultiple.ErrorEntrada, campo: String): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, campo, motivo)
}
