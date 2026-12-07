package es.rafael.calcnumerica.nativa.ui.fisica

import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
import es.rafael.calcnumerica.nativa.ui.componentes.GraficaResultado
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoModulo
import es.rafael.calcnumerica.nativa.ui.componentes.EjemploUi
import es.rafael.calcnumerica.nativa.ui.componentes.PantallaModulo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Switch
import androidx.compose.ui.Alignment
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.physics.EvolucionSchrodinger
import es.rafael.calcnumerica.core.plot.GraficosSchrodingerTiempo
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.informes.DatosInforme
import es.rafael.calcnumerica.nativa.ui.Formularios
import es.rafael.calcnumerica.nativa.ui.RecordarFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.EnlaceFicha
import es.rafael.calcnumerica.nativa.ui.componentes.ParteFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.Reproductor
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoCard
import es.rafael.calcnumerica.nativa.ui.componentes.SeccionEjemplos
import es.rafael.calcnumerica.nativa.ui.componentes.SeccionResultado
import es.rafael.calcnumerica.nativa.ui.componentes.TituloParte
import es.rafael.calcnumerica.nativa.ui.componentes.textosRecursos
import es.rafael.calcnumerica.nativa.ui.graficos.LinePlot
import es.rafael.calcnumerica.nativa.ui.paraInforme
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion

/** Módulo «Schrödinger en el tiempo» (fase 26J, nivel Avanzado). */
@Composable
fun SchrodingerTiempoScreen(onVolver: () -> Unit, viewModel: SchrodingerTiempoViewModel = viewModelConSesion { SchrodingerTiempoViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.SCHRODINGER_TIEMPO, viewModel, viewModel::cambiar)
    SchrodingerTiempoContenido(estado, viewModel::cambiar, viewModel::calcular, viewModel::cancelar, viewModel::ejemplo, AccionGuardar({ viewModel.nombreSugerido() }, viewModel::guardarComoVariable), onVolver)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SchrodingerTiempoContenido(
    estado: EstadoSchrodingerTiempo,
    onEntrada: (EntradaSchrodingerTiempo) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: (EjemploSchT) -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaSchT.ErrorEntrada
    @Composable
    fun campo(etiqueta: Int, valor: String, tag: String, culpable: CampoSchT, mod: Modifier = Modifier, ayuda: Int? = null, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(etiqueta), valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "st_error_entrada",
            ayuda = ayuda?.let { stringResource(it) }, alCambiar = alCambiar,
        )
    }
    PantallaModulo(
        titulo = stringResource(R.string.mod_schrodinger_tiempo), etiquetaPantalla = "pantalla_schrodinger_tiempo", prefijo = "st", textoCalcular = stringResource(R.string.sq_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(e.potencial, "x₀ = ${e.x0}", "k₀ = ${e.k0}"), claveResultado = (estado.salida as? SalidaSchT.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null, usaAngulos = false,
        ejemplos = EjemploSchT.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "st_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemplo(ej) } },
        formulario = {
            Text(stringResource(R.string.sq_ayuda), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("st_ayuda"))
            EnlaceFicha(MetodoId.FIS_SCHRODINGER_TIEMPO)
            TituloParte(ParteFormulario.PROBLEMA)
            campo(R.string.sq_potencial, e.potencial, "st_potencial", CampoSchT.POTENCIAL, ayuda = R.string.sq_potencial_ayuda) { onEntrada(e.copy(potencial = it)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(R.string.sq_a, e.a, "st_a", CampoSchT.A, Modifier.weight(1f)) { onEntrada(e.copy(a = it)) }
                campo(R.string.sq_b, e.b, "st_b", CampoSchT.B, Modifier.weight(1f)) { onEntrada(e.copy(b = it)) }
                campo(R.string.sq_masa, e.masa, "st_masa", CampoSchT.MASA, Modifier.weight(1f)) { onEntrada(e.copy(masa = it)) }
            }
            Text(stringResource(R.string.sq_paquete), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(R.string.sq_x0, e.x0, "st_x0", CampoSchT.X0, Modifier.weight(1f)) { onEntrada(e.copy(x0 = it)) }
                campo(R.string.sq_sigma0, e.sigma0, "st_sigma0", CampoSchT.SIGMA0, Modifier.weight(1f)) { onEntrada(e.copy(sigma0 = it)) }
                campo(R.string.sq_k0, e.k0, "st_k0", CampoSchT.K0, Modifier.weight(1f)) { onEntrada(e.copy(k0 = it)) }
            }
            TituloParte(ParteFormulario.METODO)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(R.string.sq_n, e.n, "st_n", CampoSchT.N, Modifier.weight(1f)) { onEntrada(e.copy(n = it)) }
                campo(R.string.sq_dt, e.dt, "st_dt", CampoSchT.DT, Modifier.weight(1f)) { onEntrada(e.copy(dt = it)) }
                campo(R.string.sq_t_final, e.tFinal, "st_t_final", CampoSchT.T_FINAL, Modifier.weight(1f)) { onEntrada(e.copy(tFinal = it)) }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Switch(checked = e.absorbente, onCheckedChange = { onEntrada(e.copy(absorbente = it)) }, modifier = Modifier.testTag("st_absorbente"))
                Text(stringResource(R.string.sq_absorbente), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            }
            campo(R.string.sq_umbral, e.umbral, "st_umbral", CampoSchT.UMBRAL, ayuda = R.string.sq_umbral_ayuda) { onEntrada(e.copy(umbral = it)) }
        },
        resultado = {
            (estado.salida as? SalidaSchT.Terminada)?.let { Resultados(it, guardar) }

        },
    )
}

@Composable
private fun textoDelError(e: SalidaSchT.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

private fun fmt(x: Double?, p: Int = 6) = x?.let { "%.${p}g".formatearRaiz(it).replace('.', ',') } ?: "—"

@Composable
private fun Resultados(s: SalidaSchT.Terminada, guardar: AccionGuardar?) {
    val p = s.presentacion
    val informe = DatosInforme(R.string.mod_schrodinger_tiempo, s.entrada?.paraInforme(textosRecursos()).orEmpty(), listOfNotNull(p?.posicion?.let { R.string.sq_grafica_posicion to it }, p?.probabilidades?.let { R.string.sq_grafica_probabilidades to it }))
    val v = (s.resultado as? Resultado.Exito)?.valor as? EvolucionSchrodinger
    val graficasAntes = buildList {                    if (v != null) {
                        add(GraficaResultado(stringResource(R.string.sq_animacion), "st_animacion") { alto ->
                 Column {
                            var k by remember(v) { mutableIntStateOf(0) }
                            LinePlot(GraficosSchrodingerTiempo.fotograma(v, k), stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.sq_animacion)), Modifier.testTag("st_animacion"), alto = alto)
                            Text(stringResource(R.string.sq_instante, fmt(v.tiemposFotograma[k], 5)), style = MaterialTheme.typography.bodySmall)
                            Reproductor(v.tiemposFotograma.size, k, { k = it }, "st", clave = v)
                        }
                })
        }
                    p?.posicion?.let {
         add(GraficaResultado(stringResource(R.string.sq_grafica_posicion), "st_grafica_posicion") { alto ->
                 Column { LinePlot(it, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.sq_grafica_posicion)), Modifier.testTag("st_grafica_posicion"), alto = alto) }
                }) 
        }
                    p?.probabilidades?.let {
         add(GraficaResultado(stringResource(R.string.sq_grafica_probabilidades), "st_grafica_probabilidades") { alto ->
                 Column { LinePlot(it, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.sq_grafica_probabilidades)), Modifier.testTag("st_grafica_probabilidades"), alto = alto) }
                }) 
        }
    }
    // la probabilidad transmitida y los observables al final, dentro de la tarjeta del resultado (no sueltos bajo las gráficas)
    ResultadoModulo(
        s.resultado, s.duracionMs, sufijo = "_st", guardar = guardar, informe = informe, graficas = graficasAntes,
        explicacion = v?.let { r ->
            {
                Text(stringResource(R.string.sq_res_transmitida, fmt(r.transmitida, 6), fmt(r.umbralTransmision, 4)), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("st_res_transmitida"))
                Text(stringResource(R.string.sq_res_observables, fmt(r.norma.last(), 12), fmt(r.posicion.last(), 6), fmt(r.momento.last(), 6)), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("st_res_observables"))
            }
        },
    )
}
