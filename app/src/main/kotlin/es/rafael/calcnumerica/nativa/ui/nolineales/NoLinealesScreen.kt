package es.rafael.calcnumerica.nativa.ui.nolineales

import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
import es.rafael.calcnumerica.nativa.ui.componentes.GraficaResultado
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoModulo
import es.rafael.calcnumerica.nativa.ui.componentes.EjemploUi
import es.rafael.calcnumerica.nativa.ui.componentes.PantallaModulo
import es.rafael.calcnumerica.nativa.ui.componentes.EnlaceFicha
import es.rafael.calcnumerica.nativa.ui.conSeparador
import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import es.rafael.calcnumerica.nativa.ui.componentes.OpcionesPlegables
import es.rafael.calcnumerica.nativa.ui.componentes.ParteFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.TituloParte
import es.rafael.calcnumerica.nativa.ui.componentes.resumenOpciones
import es.rafael.calcnumerica.nativa.ui.Formularios
import es.rafael.calcnumerica.nativa.ui.RecordarFormulario
import es.rafael.calcnumerica.nativa.dominio.Niveles
import es.rafael.calcnumerica.nativa.ui.LocalNivel
import es.rafael.calcnumerica.nativa.ui.delNivel
import es.rafael.calcnumerica.nativa.ui.paraInforme
import es.rafael.calcnumerica.nativa.ui.componentes.textosRecursos
import es.rafael.calcnumerica.nativa.informes.DatosInforme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.nonlinear.ComparacionNoLineales
import es.rafael.calcnumerica.core.plot.GraficosRaiz
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.componentes.SeccionEjemplos
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoCard
import es.rafael.calcnumerica.nativa.ui.conCifras
import es.rafael.calcnumerica.nativa.ui.nombreRes
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion
import java.util.Locale

/** «Sistemas no lineales» (SPEC §10): F(x) = 0 con Newton, Broyden, Levenberg-Marquardt y dogleg, su comparación y la continuación en un parámetro. */
@Composable
fun NoLinealesScreen(onVolver: () -> Unit, viewModel: NoLinealesViewModel = viewModelConSesion { NoLinealesViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.NO_LINEALES, viewModel, viewModel::cambiar) // vuelve tras un cierre de la app en segundo plano
    androidx.compose.runtime.LaunchedEffect(Unit) { viewModel.recibirMetodo() } // fase 29B: el método elegido en la búsqueda
    NoLinealesContenido(
        estado = estado, onEntrada = viewModel::cambiar, onEjemplo = viewModel::cargarEjemplo, onCalcular = viewModel::calcular, onCancelar = viewModel::cancelar,
        onVolver = onVolver, guardar = AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable),
    )
}

private fun cientifico(x: Double?): String = if (x == null) "—" else "%.2e".formatearRaiz(x).conSeparador()

@Composable
private fun textoMotivo(m: Motivo): String = when (m) {
    Motivo.Falta -> stringResource(R.string.rz_falta)
    Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
    Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
    is Motivo.Texto -> m.mensaje
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NoLinealesContenido(
    estado: EstadoNoLineales,
    onEntrada: (EntradaNoLineal) -> Unit,
    onEjemplo: (EjemploNoLineal) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onVolver: () -> Unit,
    guardar: AccionGuardar?,
    modifier: Modifier = Modifier,
) {
    val e = estado.entrada
    val error = (estado.salida as? SalidaNoLineal.ErrorEntrada)?.error
    val continuacion = e.operacion == MetodoId.NOLINEAL_CONTINUACION
    val ejemplos = EjemploNoLineal.entries.filter { ej -> Niveles.ve(LocalNivel.current, ej.entrada.operacion) }
    PantallaModulo(
        titulo = stringResource(R.string.nl_titulo), etiquetaPantalla = "pantalla_no_lineales", prefijo = "nl", textoCalcular = stringResource(R.string.nl_resolver),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(e.ecuaciones.replace("\n", "; "), e.punto.takeIf { it.isNotBlank() }?.let { "x₀ = $it" }, stringResource(e.operacion.nombreRes())), claveResultado = (estado.salida as? SalidaNoLineal.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null,
        ejemplos = ejemplos.map { ej -> EjemploUi(stringResource(ej.nombre), "nl_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemplo(ej) } },
        formulario = {
            Text(stringResource(R.string.nl_ayuda), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("nl_ayuda"))
            fun errorDe(c: CampoNoLineal) = error?.takeIf { it.campo == c }
            TituloParte(ParteFormulario.PROBLEMA)
            Campo(stringResource(R.string.nl_ecuaciones), e.ecuaciones, "nl_ecuaciones", errorDe(CampoNoLineal.ECUACIONES), lineas = 3) { onEntrada(e.copy(ecuaciones = it)) }
            Campo(stringResource(R.string.nl_variables), e.variables, "nl_variables", errorDe(CampoNoLineal.VARIABLES)) { onEntrada(e.copy(variables = it)) }
            Campo(stringResource(R.string.nl_punto), e.punto, "nl_punto", errorDe(CampoNoLineal.PUNTO)) { onEntrada(e.copy(punto = it)) }
            TituloParte(ParteFormulario.METODO)
            Selector(stringResource(R.string.nl_metodo), e.operacion, METODOS_NO_LINEALES_PUBLICOS) { onEntrada(e.copy(operacion = it)) }
            if (e.operacion != MetodoId.NOLINEAL_CONTINUACION) es.rafael.calcnumerica.nativa.ui.componentes.SelectorDerivada(e.derivadaAutomatica, { onEntrada(e.copy(derivadaAutomatica = it)) })
            EnlaceFicha(e.operacion)
            if (continuacion) {
                Campo(stringResource(R.string.nl_parametro), e.parametro, "nl_parametro", errorDe(CampoNoLineal.PARAMETRO)) { onEntrada(e.copy(parametro = it)) }
                Campo(stringResource(R.string.nl_lambda0), e.lambda0, "nl_lambda0", errorDe(CampoNoLineal.LAMBDA0)) { onEntrada(e.copy(lambda0 = it)) }
                Campo(stringResource(R.string.nl_lambda1), e.lambda1, "nl_lambda1", errorDe(CampoNoLineal.LAMBDA1)) { onEntrada(e.copy(lambda1 = it)) }
                Campo(stringResource(R.string.nl_pasos), e.pasos, "nl_pasos", errorDe(CampoNoLineal.PASOS)) { onEntrada(e.copy(pasos = it)) }
            }
            val resumen = if (continuacion) resumenOpciones(stringResource(R.string.nl_tolerancia) to e.tolerancia)
            else resumenOpciones(stringResource(R.string.nl_tolerancia) to e.tolerancia, stringResource(R.string.nl_max_iter) to e.maxIteraciones)
            OpcionesPlegables(resumen, abrir = error?.campo == CampoNoLineal.TOLERANCIA || error?.campo == CampoNoLineal.MAX_ITER) {
                Campo(stringResource(R.string.nl_tolerancia), e.tolerancia, "nl_tolerancia", errorDe(CampoNoLineal.TOLERANCIA)) { onEntrada(e.copy(tolerancia = it)) }
                if (!continuacion) Campo(stringResource(R.string.nl_max_iter), e.maxIteraciones, "nl_max_iter", errorDe(CampoNoLineal.MAX_ITER)) { onEntrada(e.copy(maxIteraciones = it)) }
            }
            if (error != null) {
                Text(stringResource(R.string.nl_error_campo, stringResource(error.campo.nombre), textoMotivo(error.motivo)), color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("nl_error_entrada"))
            }
        },
        resultado = {

            (estado.salida as? SalidaNoLineal.Terminada)?.let { Resultados(it, guardar) }

        },
    )
}

@Composable
private fun Campo(etiqueta: String, valor: String, tag: String, error: ErrorEntradaNoLineal?, lineas: Int = 1, alCambiar: (String) -> Unit) {
    CampoTexto(etiqueta = etiqueta, valor = valor, etiquetaTest = tag, mensajeError = error?.let { textoMotivo(it.motivo) }, etiquetaError = "${tag}_error", lineas = lineas, alCambiar = alCambiar)
}

@Composable
private fun Selector(titulo: String, actual: MetodoId, opciones: List<MetodoId>, alElegir: (MetodoId) -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    Column {
        Text(titulo, style = MaterialTheme.typography.labelMedium)
        OutlinedButton(onClick = { abierto = true }, modifier = Modifier.fillMaxWidth().testTag("nl_operacion")) { Text(stringResource(actual.nombreRes()) + "  ▾", maxLines = 1) }
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            for (m in opciones.delNivel()) DropdownMenuItem(text = { Text(stringResource(m.nombreRes())) }, onClick = { abierto = false; alElegir(m) }, modifier = Modifier.testTag("nl_op_${m.name.lowercase()}"))
        }
    }
}

@Composable
private fun Resultados(s: SalidaNoLineal.Terminada, guardar: AccionGuardar?) {
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_nl", guardar = guardar, informe = DatosInforme(R.string.mod_sistemas, s.entrada?.paraInforme(textosRecursos()).orEmpty()), hayDetalles = true) {
        val exito = s.resultado as? Resultado.Exito<ConSalidas> ?: return@ResultadoModulo
        (exito.valor as? ComparacionNoLineales)?.let { TablaNoLineales(it, Modifier.padding(top = 4.dp)) }
        val tabla = exito.valor.salidas().firstNotNullOfOrNull { it.valor as? Valor.Tabla }
        if (s.metodo == MetodoId.NOLINEAL_CONTINUACION && tabla != null) Rama(tabla, Modifier.padding(top = 4.dp))
    }
}

/** La comparación de métodos: una fila por método con su residuo, iteraciones, evaluaciones de F, tiempo y discrepancia; lo que no se aplica lleva su motivo. */
@Composable
fun TablaNoLineales(c: ComparacionNoLineales, modifier: Modifier = Modifier) {
    val filas = c.comparacion.filas
    Column(modifier.fillMaxWidth().testTag("nl_tabla")) {
        Row(Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.nl_tabla_metodo), style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
            Text(stringResource(R.string.nl_tabla_residuo), style = MaterialTheme.typography.labelMedium)
        }
        for ((i, fila) in filas.withIndex()) {
            val color = Color(GraficosRaiz.COLORES_RAICES[i % GraficosRaiz.COLORES_RAICES.size])
            Column(Modifier.padding(top = 4.dp).testTag("nl_fila_${fila.metodo.name.lowercase()}")) {
                Row(Modifier.fillMaxWidth()) {
                    Text(stringResource(if (fila === c.comparacion.referencia) R.string.nl_fila_referencia else R.string.nl_fila_titulo, stringResource(fila.metodo.nombreRes())), color = color, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Text(if (fila.exito) cientifico(fila.residuo) else "—", style = EstiloNumerico.copy(fontSize = 12.sp))
                }
                if (fila.exito) {
                    Text(stringResource(R.string.nl_tabla_detalle, fila.iteraciones.toString(), fila.evaluaciones.toString(), fila.tiempoMs, cientifico(fila.discrepancia)), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Text(stringResource(R.string.nl_tabla_no_aplica, fila.mensaje ?: ""), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Text(stringResource(R.string.nl_tabla_leyenda), style = MaterialTheme.typography.bodySmall, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
    }
}

/** Una muestra (≤ 12 puntos) de la rama recorrida por la continuación: «λ = … → x₁, x₂…». */
@Composable
private fun Rama(t: Valor.Tabla, modifier: Modifier = Modifier) {
    val total = t.numFilas
    val muestra = if (total <= 12) (0 until total).toList() else (0 until 12).map { it * (total - 1) / 11 }.distinct()
    Column(modifier.fillMaxWidth().testTag("nl_rama")) {
        Text(stringResource(R.string.nl_rama_titulo, total, muestra.size), style = MaterialTheme.typography.labelMedium)
        for (i in muestra) {
            val x = (1 until t.columnas.size - 1).joinToString(", ") { t[i, it].conCifras(6) }
            Text(stringResource(R.string.nl_rama_fila, t[i, 0].conCifras(6), x), style = EstiloNumerico.copy(fontSize = 12.sp))
        }
    }
}
