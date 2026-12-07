package es.rafael.calcnumerica.nativa.ui.fisica

import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
import es.rafael.calcnumerica.nativa.ui.componentes.GraficaResultado
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoModulo
import es.rafael.calcnumerica.nativa.ui.componentes.EjemploUi
import es.rafael.calcnumerica.nativa.ui.componentes.PantallaModulo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.physics.CalorFisico
import es.rafael.calcnumerica.core.physics.SolucionCalorFisico
import es.rafael.calcnumerica.core.physics.TipoFronteraTermica
import es.rafael.calcnumerica.core.plot.Graficos2D
import es.rafael.calcnumerica.core.plot.GraficosCalor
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
import es.rafael.calcnumerica.core.common.MetodoId

/** Módulo «Calor físico» (fase 24B, nivel Intermedio). */
@Composable
fun CalorFisicoScreen(onVolver: () -> Unit, viewModel: CalorFisicoViewModel = viewModelConSesion { CalorFisicoViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.CALOR_FISICO, viewModel, viewModel::cambiar)
    CalorFisicoContenido(estado, viewModel::cambiar, viewModel::calcular, viewModel::cancelar, viewModel::ejemplo, viewModel::material, AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable), onVolver)
}

/** El nombre corto de cada tipo de extremo. */
private fun nombreTipo(t: TipoFronteraTermica): Int = when (t) {
    TipoFronteraTermica.TEMPERATURA -> R.string.ca_tipo_temperatura
    TipoFronteraTermica.FLUJO -> R.string.ca_tipo_flujo
    TipoFronteraTermica.AISLADO -> R.string.ca_tipo_aislado
    TipoFronteraTermica.CONVECCION -> R.string.ca_tipo_conveccion
    TipoFronteraTermica.RADIACION -> R.string.ca_tipo_radiacion
    TipoFronteraTermica.CONVECCION_RADIACION -> R.string.ca_tipo_ambas
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CalorFisicoContenido(
    estado: EstadoCalor,
    onEntrada: (EntradaCalor) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: (EjemploCalor) -> Unit,
    onMaterial: (String) -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaCalor.ErrorEntrada
    @Composable
    fun campo(etiqueta: Int, valor: String, tag: String, culpable: CampoCalor, mod: Modifier = Modifier, ayuda: Int? = null, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(etiqueta), valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "ca_error_entrada",
            ayuda = ayuda?.let { stringResource(it) }, alCambiar = alCambiar,
        )
    }
    @Composable
    fun extremo(izquierda: Boolean) {
        val lado = if (izquierda) "izq" else "der"
        val tipo = if (izquierda) e.izqTipo else e.derTipo
        Text(stringResource(if (izquierda) R.string.ca_extremo_izquierdo else R.string.ca_extremo_derecho), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("ca_tipos_$lado")) {
            for (t in TipoFronteraTermica.entries) FilterChip(
                selected = tipo == t, onClick = { onEntrada(if (izquierda) e.copy(izqTipo = t) else e.copy(derTipo = t)) },
                label = { Text(stringResource(nombreTipo(t)), fontSize = 12.sp, maxLines = 1) }, modifier = Modifier.testTag("ca_${lado}_${t.name.lowercase()}"),
            )
        }
        val valor = if (izquierda) e.izqValor else e.derValor
        val h = if (izquierda) e.izqH else e.derH
        val tInf = if (izquierda) e.izqTInf else e.derTInf
        val eps = if (izquierda) e.izqEps else e.derEps
        val cv = if (izquierda) CampoCalor.IZQ_VALOR else CampoCalor.DER_VALOR
        val ch = if (izquierda) CampoCalor.IZQ_H else CampoCalor.DER_H
        val ct = if (izquierda) CampoCalor.IZQ_T_INF else CampoCalor.DER_T_INF
        val ce = if (izquierda) CampoCalor.IZQ_EPS else CampoCalor.DER_EPS
        when (tipo) {
            TipoFronteraTermica.TEMPERATURA -> campo(R.string.ca_temperatura, valor, "ca_${lado}_valor", cv) { onEntrada(if (izquierda) e.copy(izqValor = it) else e.copy(derValor = it)) }
            TipoFronteraTermica.FLUJO -> campo(R.string.ca_flujo, valor, "ca_${lado}_valor", cv, ayuda = R.string.ca_flujo_ayuda) { onEntrada(if (izquierda) e.copy(izqValor = it) else e.copy(derValor = it)) }
            TipoFronteraTermica.AISLADO -> Unit
            else -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (tipo != TipoFronteraTermica.RADIACION) campo(R.string.ca_h, h, "ca_${lado}_h", ch, Modifier.weight(1f)) { onEntrada(if (izquierda) e.copy(izqH = it) else e.copy(derH = it)) }
                campo(R.string.ca_t_inf, tInf, "ca_${lado}_t_inf", ct, Modifier.weight(1f)) { onEntrada(if (izquierda) e.copy(izqTInf = it) else e.copy(derTInf = it)) }
                if (tipo != TipoFronteraTermica.CONVECCION) campo(R.string.ca_eps, eps, "ca_${lado}_eps", ce, Modifier.weight(1f)) { onEntrada(if (izquierda) e.copy(izqEps = it) else e.copy(derEps = it)) }
            }
        }
    }
    PantallaModulo(
        titulo = stringResource(R.string.mod_calor_fisico), etiquetaPantalla = "pantalla_calor_fisico", prefijo = "ca", textoCalcular = stringResource(R.string.ca_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe("L = ${e.l}", e.inicial, e.fuente), claveResultado = (estado.salida as? SalidaCalor.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null, usaAngulos = false,
        ejemplos = EjemploCalor.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "ca_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemplo(ej) } },
        formulario = {
            Text(stringResource(R.string.ca_ayuda), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ca_ayuda"))
            TituloParte(ParteFormulario.PROBLEMA)
            Text(stringResource(R.string.ca_forma), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.ca_materiales), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("ca_materiales")) {
                for (m in CalorFisico.MATERIALES) AssistChip(onClick = { onMaterial(m.nombre) }, label = { Text(m.nombre, fontSize = 12.sp) }, modifier = Modifier.testTag("ca_material_${CalorFisico.MATERIALES.indexOf(m)}"))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(R.string.ca_l, e.l, "ca_l", CampoCalor.L, Modifier.weight(1f)) { onEntrada(e.copy(l = it)) }
                campo(R.string.ca_k, e.k, "ca_k", CampoCalor.K, Modifier.weight(1f)) { onEntrada(e.copy(k = it)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(R.string.ca_rho, e.rho, "ca_rho", CampoCalor.RHO, Modifier.weight(1f)) { onEntrada(e.copy(rho = it)) }
                campo(R.string.ca_c, e.c, "ca_c", CampoCalor.C, Modifier.weight(1f)) { onEntrada(e.copy(c = it)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = !e.kelvin, onClick = { onEntrada(e.copy(kelvin = false)) }, label = { Text(stringResource(R.string.ca_celsius), fontSize = 12.sp) }, modifier = Modifier.testTag("ca_celsius"))
                FilterChip(selected = e.kelvin, onClick = { onEntrada(e.copy(kelvin = true)) }, label = { Text(stringResource(R.string.ca_kelvin), fontSize = 12.sp) }, modifier = Modifier.testTag("ca_kelvin"))
            }
            campo(R.string.ca_inicial, e.inicial, "ca_inicial", CampoCalor.INICIAL, ayuda = R.string.ca_inicial_ayuda) { onEntrada(e.copy(inicial = it)) }
            campo(R.string.ca_fuente, e.fuente, "ca_fuente", CampoCalor.FUENTE, ayuda = R.string.ca_fuente_ayuda) { onEntrada(e.copy(fuente = it)) }
            extremo(true)
            extremo(false)
            TituloParte(ParteFormulario.METODO)
            EnlaceFicha(MetodoId.FIS_CALOR_CONDUCCION)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = e.crankNicolson, onClick = { onEntrada(e.copy(crankNicolson = true)) }, label = { Text(stringResource(R.string.ca_crank_nicolson), fontSize = 12.sp) }, modifier = Modifier.testTag("ca_crank_nicolson"))
                FilterChip(selected = !e.crankNicolson, onClick = { onEntrada(e.copy(crankNicolson = false)) }, label = { Text(stringResource(R.string.ca_implicito), fontSize = 12.sp) }, modifier = Modifier.testTag("ca_implicito"))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(R.string.ca_t_final, e.tFinal, "ca_t_final", CampoCalor.T_FINAL, Modifier.weight(1f)) { onEntrada(e.copy(tFinal = it)) }
                campo(R.string.ca_nx, e.nx, "ca_nx", CampoCalor.NX, Modifier.weight(1f)) { onEntrada(e.copy(nx = it)) }
                campo(R.string.ca_nt, e.nt, "ca_nt", CampoCalor.NT, Modifier.weight(1f)) { onEntrada(e.copy(nt = it)) }
            }
        },
        resultado = {
            (estado.salida as? SalidaCalor.Terminada)?.let { Resultados(it, guardar) }

        },
    )
}

@Composable
private fun textoDelError(e: SalidaCalor.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

private fun fmt(x: Double, p: Int = 6) = "%.${p}g".formatearRaiz(x).replace('.', ',')

/** Un número sin ceros de sobra (3600, 12,5, 1,25e-3). */
private fun corto(x: Double, p: Int = 5): String {
    val t = "%.${p}g".formatearRaiz(x)
    val (m, e) = t.split('e', 'E').let { it[0] to it.getOrNull(1) }
    val limpia = if ('.' in m) m.trimEnd('0').trimEnd('.') else m
    return (limpia + (e?.let { "e" + it.trimStart('+').replaceFirst(Regex("^(-?)0+(\\d)"), "$1$2") } ?: "")).replace('.', ',')
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Resultados(s: SalidaCalor.Terminada, guardar: AccionGuardar?) {
    val p = s.presentacion
    val v = (s.resultado as? Resultado.Exito)?.valor as? SolucionCalorFisico
    val graficas = listOfNotNull(p?.energia?.let { R.string.ca_grafica_energia to it }, p?.flujos?.let { R.string.ca_grafica_flujos to it }, p?.flujoFinal?.let { R.string.ca_grafica_flujo_final to it })
    val informe = DatosInforme(R.string.mod_calor_fisico, s.entrada?.paraInforme(textosRecursos()).orEmpty(), graficas)
    val graficasAntes = buildList {                    if (v != null && p != null) {
                        add(GraficaResultado(stringResource(R.string.ca_grafica_perfil), "ca_grafica_perfil") { alto ->
                 Column {
                            var indice by remember(v) { mutableIntStateOf(v.perfiles.size - 1) }
                            val escena = remember(v, indice) { GraficosCalor.perfil(v, indice, p.ventana) }
                            Text(stringResource(R.string.ca_instante, corto(v.tiempos[indice])), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("ca_instante"))
                            LinePlot(escena, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.ca_grafica_perfil)), Modifier.testTag("ca_grafica_perfil"), alto = alto)
                            Reproductor(v.perfiles.size, indice, { indice = it }, "ca", clave = v)
                        }
                })
                        p.energia?.let { esc ->

                            add(GraficaResultado(stringResource(R.string.ca_grafica_energia), "ca_grafica_energia") { alto ->
                 Column {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(stringResource(R.string.ca_leyenda_energia), color = Color(Graficos2D.color(0)), fontSize = 13.sp)
                                    Text(stringResource(R.string.ca_leyenda_calor), color = Color(Graficos2D.color(3)), fontSize = 13.sp)
                                }
                                LinePlot(esc, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.ca_grafica_energia)), Modifier.testTag("ca_grafica_energia"), alto = alto)
                            }
                })
        }
                        p.flujos?.let { esc ->

                            add(GraficaResultado(stringResource(R.string.ca_grafica_flujos), "ca_grafica_flujos") { alto ->
                 Column {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(stringResource(R.string.ca_leyenda_izquierda), color = Color(Graficos2D.color(0)), fontSize = 13.sp)
                                    Text(stringResource(R.string.ca_leyenda_derecha), color = Color(Graficos2D.color(2)), fontSize = 13.sp)
                                }
                                LinePlot(esc, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.ca_grafica_flujos)), Modifier.testTag("ca_grafica_flujos"), alto = alto)
                            }
                })
        }
                        add(GraficaResultado(stringResource(R.string.ca_grafica_flujo_final), "ca_grafica_flujo_final") { alto ->
                 Column {
                            LinePlot(p.flujoFinal, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.ca_grafica_flujo_final)), Modifier.testTag("ca_grafica_flujo_final"), alto = alto)
                        }
                })
        }
    }
    // α y r, el balance de energía y la temperatura media final, dentro de la tarjeta del resultado (no sueltos bajo las gráficas)
    ResultadoModulo(
        s.resultado, s.duracionMs, sufijo = "_ca", guardar = guardar, informe = informe, graficas = graficasAntes,
        explicacion = if (v != null && p != null) ({
            val u = stringResource(if (v.kelvin) R.string.ca_unidad_k else R.string.ca_unidad_c)
            Text(stringResource(R.string.ca_resumen, fmt(v.alfa, 4), fmt(v.numeroR, 4), v.pasos), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ca_resumen"))
            val k = v.tiempos.size - 1
            Text(
                stringResource(R.string.ca_balance, fmt(v.energia[k]), fmt(v.calorEntrado[k]), fmt(v.residuoBalance, 2)),
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ca_balance"),
            )
            Text(stringResource(R.string.ca_media_final, fmt(v.medias[k]), u), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("ca_media_final"))
        }) else null,
    )
}
