package es.rafael.calcnumerica.nativa.ui.conversor

import es.rafael.calcnumerica.nativa.ui.Formularios
import es.rafael.calcnumerica.nativa.ui.RecordarFormulario
import es.rafael.calcnumerica.nativa.informes.DatosInforme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import es.rafael.calcnumerica.nativa.ui.componentes.EjemploUi
import es.rafael.calcnumerica.nativa.ui.componentes.PantallaModulo
import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.units.Magnitud
import es.rafael.calcnumerica.core.units.Unidad
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.aTexto
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoModulo
import es.rafael.calcnumerica.nativa.ui.componentes.SeccionResultado
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion

/** Conversor de unidades (SPEC §15). */
@Composable
fun ConversorScreen(onVolver: () -> Unit, viewModel: ConversorViewModel = viewModelConSesion { ConversorViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.CONVERSOR, viewModel, viewModel::cambiar) // vuelve tras un cierre de la app en segundo plano
    ConversorContenido(
        estado = estado,
        onEntrada = viewModel::cambiar,
        onMagnitud = viewModel::magnitud,
        onIntercambiar = viewModel::intercambiar,
        onConvertir = viewModel::convertir,
        guardar = AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable),
        onVolver = onVolver,
        onEjemplo = viewModel::ejemplo,
    )
}

/**
 * El Conversor con el armazón común de los módulos ([PantallaModulo]; propuesta aceptada tras los lotes 5 y 6: tenía cabecera propia y ningún
 * ejemplo): la magnitud, el valor y las unidades con «Convertir» grande y los ejemplos ([EjemploConversor]) debajo; el resultado, con la
 * igualdad, su tarjeta y el valor en todas las unidades, pliega el formulario en su resumen.
 */
@Composable
fun ConversorContenido(
    estado: EstadoConversor,
    onEntrada: (EntradaConversor) -> Unit,
    onMagnitud: (Magnitud) -> Unit,
    onIntercambiar: () -> Unit,
    onConvertir: () -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
    onEjemplo: (EjemploConversor) -> Unit = {},
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaConversor.ErrorEntrada
    PantallaModulo(
        titulo = stringResource(R.string.cv_titulo), etiquetaPantalla = "pantalla_conversor", prefijo = "cv", textoCalcular = stringResource(R.string.cv_convertir),
        onVolver = onVolver, onCalcular = onConvertir, calculando = false, onCancelar = {},
        resumen = resumenDe(stringResource(R.string.cv_resumen, e.valor, e.unidadDe.simbolo, e.unidadA.simbolo), stringResource(e.magnitud.nombreRes())),
        claveResultado = (estado.salida as? SalidaConversor.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null, etiquetaCalcular = "cv_convertir", textoCabecera = stringResource(R.string.cv_convertir),
        ejemplos = EjemploConversor.entries.map { ej -> EjemploUi(stringResource(ej.nombre), ej.etiqueta, stringResource(ej.queMuestra)) { onEjemplo(ej) } },
        formulario = {
            SelectorMagnitud(e.magnitud, onMagnitud)
            CampoTexto(
                etiqueta = stringResource(R.string.cv_valor), valor = e.valor, etiquetaTest = "cv_valor",
                mensajeError = error?.let { textoDelMotivo(it.motivo) }, etiquetaError = "cv_error_entrada",
                ayuda = stringResource(R.string.cv_ayuda_valor),
            ) { onEntrada(e.copy(valor = it)) }
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                SelectorUnidad(stringResource(R.string.cv_de), e.magnitud, e.unidadDe, "cv_de", Modifier.weight(1f)) { onEntrada(e.copy(de = it.id)) }
                TextButton(onClick = onIntercambiar, modifier = Modifier.heightIn(min = 48.dp).testTag("cv_intercambiar")) { Text(stringResource(R.string.cv_intercambiar), fontSize = 18.sp) }
                SelectorUnidad(stringResource(R.string.cv_a), e.magnitud, e.unidadA, "cv_a", Modifier.weight(1f)) { onEntrada(e.copy(a = it.id)) }
            }
        },
        resultado = {
            (estado.salida as? SalidaConversor.Terminada)?.let { s ->
                val r = s.resultado
                val valor = ((r as? Resultado.Exito)?.valor as? es.rafael.calcnumerica.core.common.Valor.Escalar)?.valor
                // tras probar los ejemplos: la igualdad, dentro de la tarjeta del resultado, y la tabla de todas las unidades, en su recuadro con
                // título (antes, las dos sueltas)
                ResultadoModulo(
                    r, s.duracionMs, sufijo = "_cv", guardar = guardar,
                    informe = DatosInforme(R.string.mod_conversor, listOf(R.string.inf_valor to "${s.valor.aTexto()} ${s.de.simbolo}", R.string.inf_unidad_destino to s.a.simbolo)),
                    explicacion = if (valor == null) null else {
                        {
                            Text(
                                stringResource(R.string.cv_igualdad, s.valor.aTexto(), s.de.simbolo, valor.aTexto(), s.a.simbolo),
                                style = EstiloNumerico.copy(fontSize = 20.sp),
                                modifier = Modifier.testTag("cv_resultado"),
                            )
                        }
                    },
                )
                if (s.todas.isNotEmpty()) SeccionResultado(stringResource(R.string.cv_todas), Modifier.testTag("seccion_cv_todas")) {
                    for (f in s.todas) {
                        Row(Modifier.fillMaxWidth().testTag("cv_todas_${f.unidad.id}"), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(f.valor?.aTexto() ?: "—", style = EstiloNumerico, modifier = Modifier.weight(1f).testTag("cv_todas_valor_${f.unidad.id}"))
                            Text(f.unidad.simbolo, style = MaterialTheme.typography.bodyMedium)
                        }
                        Text(f.unidad.nombre, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        HorizontalDivider()
                    }
                }
            }
        },
    )
}

@Composable
private fun SelectorMagnitud(actual: Magnitud, onElegir: (Magnitud) -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    Column {
        Text(stringResource(R.string.cv_magnitud), style = MaterialTheme.typography.labelMedium)
        OutlinedButton(onClick = { abierto = true }, modifier = Modifier.fillMaxWidth().testTag("cv_magnitud")) { Text(stringResource(actual.nombreRes()) + "  ▾", maxLines = 1) }
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            for (m in Magnitud.entries) {
                DropdownMenuItem(text = { Text(stringResource(m.nombreRes())) }, onClick = { abierto = false; onElegir(m) }, modifier = Modifier.testTag("cv_mag_${m.name.lowercase()}"))
            }
        }
    }
}

@Composable
private fun SelectorUnidad(etiqueta: String, magnitud: Magnitud, actual: Unidad, tag: String, modifier: Modifier, onElegir: (Unidad) -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    Column(modifier) {
        Text(etiqueta, style = MaterialTheme.typography.labelMedium)
        OutlinedButton(onClick = { abierto = true }, modifier = Modifier.fillMaxWidth().testTag(tag)) {
            Text(actual.simbolo + " ▾", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            for (u in magnitud.unidades) {
                DropdownMenuItem(text = { Text(stringResource(R.string.cv_unidad_item, u.simbolo, u.nombre)) }, onClick = { abierto = false; onElegir(u) }, modifier = Modifier.testTag("${tag}_${u.id}"))
            }
        }
    }
}

@Composable
private fun textoDelMotivo(m: Motivo): String = when (m) {
    Motivo.Falta -> stringResource(R.string.rz_falta)
    Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
    Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
    is Motivo.Texto -> m.mensaje
}
