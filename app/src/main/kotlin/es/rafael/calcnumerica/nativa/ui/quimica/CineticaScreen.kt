package es.rafael.calcnumerica.nativa.ui.quimica

import es.rafael.calcnumerica.core.formato.formatearRaiz
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.reactions.AjusteCinetica
import es.rafael.calcnumerica.core.reactions.Cinetica
import es.rafael.calcnumerica.core.reactions.ComparacionEstocastica
import es.rafael.calcnumerica.core.reactions.SimulacionCinetica
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.informes.DatosInforme
import es.rafael.calcnumerica.nativa.ui.Formularios
import es.rafael.calcnumerica.nativa.ui.RecordarFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.EjemploUi
import es.rafael.calcnumerica.nativa.ui.componentes.EnlaceFicha
import es.rafael.calcnumerica.nativa.ui.componentes.GraficaResultado
import es.rafael.calcnumerica.nativa.ui.componentes.PantallaModulo
import es.rafael.calcnumerica.nativa.ui.componentes.ParteFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoModulo
import es.rafael.calcnumerica.nativa.ui.componentes.TituloParte
import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
import es.rafael.calcnumerica.nativa.ui.componentes.textosRecursos
import es.rafael.calcnumerica.nativa.ui.conIndices
import es.rafael.calcnumerica.nativa.ui.graficos.LinePlot
import es.rafael.calcnumerica.nativa.ui.nombreRes
import es.rafael.calcnumerica.nativa.ui.paraInforme
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion

/** Módulo «Cinética química» (fase 26O, nivel Avanzado). */
@Composable
fun CineticaScreen(onVolver: () -> Unit, viewModel: CineticaViewModel = viewModelConSesion { CineticaViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.CINETICA_QUIMICA, viewModel, viewModel::cambiar)
    CineticaContenido(estado, viewModel::cambiar, viewModel::calcular, viewModel::cancelar, viewModel::ejemplo, AccionGuardar({ viewModel.nombreSugerido() }, viewModel::guardarComoVariable), onVolver)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CineticaContenido(
    estado: EstadoCinetica,
    onEntrada: (EntradaCinetica) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: (EjemploCin) -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaCin.ErrorEntrada
    @Composable
    fun campo(etiqueta: Int, valor: String, tag: String, culpable: CampoCin, mod: Modifier = Modifier, ayuda: String? = null, lineas: Int = 1, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(etiqueta), valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "cq_error_entrada",
            ayuda = ayuda, lineas = lineas, alCambiar = alCambiar,
        )
    }
    @Composable
    fun metodos() {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("cq_metodos")) {
            for (m in Cinetica.METODOS) FilterChip(selected = e.metodo == m, onClick = { onEntrada(e.copy(metodo = m)) }, label = { Text(stringResource(m.nombreRes()), fontSize = 12.sp, maxLines = 1) }, modifier = Modifier.testTag("cq_metodo_${m.name.lowercase()}"))
        }
    }
    PantallaModulo(
        titulo = stringResource(R.string.mod_cinetica_quimica), etiquetaPantalla = "pantalla_cinetica_quimica", prefijo = "cq", textoCalcular = stringResource(R.string.cq_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(stringResource(e.operacion.nombreRes()), e.mecanismo.lines().firstOrNull(), e.parametros),
        claveResultado = (estado.salida as? SalidaCin.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null, usaAngulos = false,
        ejemplos = EjemploCin.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "cq_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemplo(ej) } },
        formulario = {
            TituloParte(ParteFormulario.METODO)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("cq_operaciones")) {
                for (m in OPERACIONES_CINETICA) FilterChip(selected = e.operacion == m, onClick = { onEntrada(e.copy(operacion = m)) }, label = { Text(stringResource(m.nombreRes()), fontSize = 12.sp, maxLines = 1) }, modifier = Modifier.testTag("cq_op_${m.name.lowercase()}"))
            }
            if (e.operacion != MetodoId.REAC_CINETICA_ESTOCASTICA) metodos()
            EnlaceFicha(e.operacion)
            TituloParte(ParteFormulario.PROBLEMA)
            campo(R.string.cq_mecanismo, e.mecanismo, "cq_mecanismo", CampoCin.MECANISMO, ayuda = stringResource(R.string.cq_mecanismo_ayuda), lineas = 4) { onEntrada(e.copy(mecanismo = it)) }
            campo(R.string.cq_parametros, e.parametros, "cq_parametros", CampoCin.PARAMETROS) { onEntrada(e.copy(parametros = it)) }
            campo(
                R.string.cq_iniciales, e.iniciales, "cq_iniciales", CampoCin.INICIALES,
                ayuda = stringResource(if (e.operacion == MetodoId.REAC_CINETICA_ESTOCASTICA) R.string.cq_iniciales_moleculas else R.string.cq_iniciales_ayuda),
            ) { onEntrada(e.copy(iniciales = it)) }
            when (e.operacion) {
                MetodoId.REAC_AJUSTE_K -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(R.string.cq_ajustar, e.ajustar, "cq_ajustar", CampoCin.AJUSTAR, Modifier.weight(1f)) { onEntrada(e.copy(ajustar = it)) }
                        campo(R.string.cq_observadas, e.observadas, "cq_observadas", CampoCin.OBSERVADAS, Modifier.weight(1f)) { onEntrada(e.copy(observadas = it)) }
                    }
                    campo(R.string.cq_datos, e.datos, "cq_datos", CampoCin.DATOS, ayuda = stringResource(R.string.cq_datos_ayuda), lineas = 6) { onEntrada(e.copy(datos = it)) }
                    campo(R.string.cq_nivel, e.nivel, "cq_nivel", CampoCin.NIVEL) { onEntrada(e.copy(nivel = it)) }
                }
                MetodoId.REAC_CINETICA_ESTOCASTICA -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(R.string.cq_t_final, e.tFinal, "cq_t_final", CampoCin.T_FINAL, Modifier.weight(1f)) { onEntrada(e.copy(tFinal = it)) }
                        campo(R.string.cq_puntos, e.puntos, "cq_puntos", CampoCin.PUNTOS, Modifier.weight(1f)) { onEntrada(e.copy(puntos = it)) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(R.string.cq_realizaciones, e.realizaciones, "cq_realizaciones", CampoCin.REALIZACIONES, Modifier.weight(1f)) { onEntrada(e.copy(realizaciones = it)) }
                        campo(R.string.cq_semilla, e.semilla, "cq_semilla", CampoCin.SEMILLA, Modifier.weight(1f)) { onEntrada(e.copy(semilla = it)) }
                    }
                }
                else -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(R.string.cq_t_final, e.tFinal, "cq_t_final", CampoCin.T_FINAL, Modifier.weight(1f)) { onEntrada(e.copy(tFinal = it)) }
                        campo(R.string.cq_puntos, e.puntos, "cq_puntos", CampoCin.PUNTOS, Modifier.weight(1f)) { onEntrada(e.copy(puntos = it)) }
                    }
                    FilterChip(selected = e.logaritmico, onClick = { onEntrada(e.copy(logaritmico = !e.logaritmico)) }, label = { Text(stringResource(R.string.cq_logaritmico), fontSize = 12.sp) }, modifier = Modifier.testTag("cq_logaritmico"))
                    campo(R.string.cq_intermedias, e.intermedias, "cq_intermedias", CampoCin.INTERMEDIAS, ayuda = stringResource(R.string.cq_intermedias_ayuda)) { onEntrada(e.copy(intermedias = it)) }
                }
            }
        },
        resultado = { (estado.salida as? SalidaCin.Terminada)?.let { Resultados(it, guardar) } },
    )
}

@Composable
private fun textoDelError(e: SalidaCin.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

private fun fmt(x: Double?, p: Int = 5) = x?.let { "%.${p}g".formatearRaiz(it).replace('.', ',') } ?: "—"

@Composable
private fun Resultados(s: SalidaCin.Terminada, guardar: AccionGuardar?) {
    val p = s.presentacion
    val titulos = when (s.metodo) {
        MetodoId.REAC_AJUSTE_K -> R.string.cq_grafica_ajuste to R.string.cq_grafica_ajuste
        MetodoId.REAC_CINETICA_ESTOCASTICA -> R.string.cq_grafica_estocastica to R.string.cq_grafica_trayectorias
        else -> R.string.cq_grafica_concentraciones to if ((s.resultado as? Resultado.Exito)?.valor.let { it is SimulacionCinetica && it.aproximacion != null }) R.string.cq_grafica_estacionario else R.string.cq_grafica_logaritmica
    }
    val informe = DatosInforme(R.string.mod_cinetica_quimica, s.entrada?.paraInforme(textosRecursos()).orEmpty(), listOfNotNull(p?.primera?.let { titulos.first to it }, p?.segunda?.let { titulos.second to it }))
    val graficas = listOfNotNull(
        p?.primera?.let { GraficaResultado(stringResource(titulos.first), "cq_grafica_1") { alto -> LinePlot(it, stringResource(R.string.rz_grafica_descripcion, stringResource(titulos.first)), Modifier.testTag("cq_grafica_1"), alto = alto) } },
        p?.segunda?.let { GraficaResultado(stringResource(titulos.second), "cq_grafica_2") { alto -> LinePlot(it, stringResource(R.string.rz_grafica_descripcion, stringResource(titulos.second)), Modifier.testTag("cq_grafica_2"), alto = alto) } },
    )
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_cq", guardar = guardar, informe = informe, graficas = graficas, explicacion = {
        when (val v = (s.resultado as? Resultado.Exito)?.valor) {
            is SimulacionCinetica -> {
                val fin = v.y.last()
                Text(stringResource(R.string.cq_res_final, fmt(v.t.last(), 4), v.especies.indices.joinToString("; ") { "${v.especies[it]} = ${fmt(fin[it], 6)}" }), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("cq_res_final"))
                if (v.conservadas.isNotEmpty()) Text(stringResource(R.string.cq_res_conservadas, v.conservadas.size, fmt(v.derivaConservadas, 2)), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("cq_res_conservadas"))
                Text(stringResource(R.string.cq_res_pasos, v.pasos, v.rechazados), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("cq_res_pasos"))
                v.aproximacion?.let { a -> Text(stringResource(R.string.cq_res_estacionario, a.intermedias.joinToString(", "), fmt(a.diferencia, 3)), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("cq_res_estacionario")) }
            }
            is AjusteCinetica -> {
                for (k in v.parametros.indices) {
                    val ic = v.intervalos
                    val texto = if (ic != null) stringResource(R.string.en_res_parametro_ic, v.nombres[k], fmt(v.parametros[k]), fmt(v.nivel * 100, 3), fmt(ic[k].first), fmt(ic[k].second))
                    else stringResource(R.string.en_res_parametro, v.nombres[k], fmt(v.parametros[k]))
                    Text(texto.conIndices(), style = if (k == 0) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("cq_res_param_$k"))
                }
                Text(stringResource(R.string.cq_res_r2, fmt(v.r2, 6), fmt(v.sumaCuadrados, 3)), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("cq_res_r2"))
            }
            is ComparacionEstocastica -> {
                val e = v.ensayo
                val k = e.t.size - 1
                Text(stringResource(R.string.cq_res_estocastica, e.realizaciones, e.especies.indices.joinToString("; ") { "${e.especies[it]} = ${fmt(e.media[k][it], 4)} (${fmt(v.determinista[k][it], 4)})" }), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("cq_res_estocastica"))
            }
            else -> Unit
        }
    })
}
