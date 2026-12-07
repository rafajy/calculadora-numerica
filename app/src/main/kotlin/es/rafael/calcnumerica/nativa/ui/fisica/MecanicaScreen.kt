package es.rafael.calcnumerica.nativa.ui.fisica

import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.nativa.ui.componentes.SEPARADOR_RESUMEN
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.physics.DoblePendulo
import es.rafael.calcnumerica.core.physics.PenduloSimple
import es.rafael.calcnumerica.core.physics.Proyectil
import es.rafael.calcnumerica.core.physics.Rozamiento
import es.rafael.calcnumerica.core.plot.GraficosMecanica
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.informes.DatosInforme
import es.rafael.calcnumerica.nativa.ui.Formularios
import es.rafael.calcnumerica.nativa.ui.RecordarFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.EnlaceFicha
import es.rafael.calcnumerica.nativa.ui.componentes.PantallaModulo
import es.rafael.calcnumerica.nativa.ui.componentes.EjemploUi
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoModulo
import es.rafael.calcnumerica.nativa.ui.componentes.Loseta
import es.rafael.calcnumerica.nativa.ui.componentes.GraficaResultado
import es.rafael.calcnumerica.nativa.ui.componentes.ParteFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.Reproductor
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoCard
import es.rafael.calcnumerica.nativa.ui.componentes.SeccionEjemplos
import es.rafael.calcnumerica.nativa.ui.componentes.SeccionResultado
import es.rafael.calcnumerica.nativa.ui.componentes.TituloParte
import es.rafael.calcnumerica.nativa.ui.componentes.textosRecursos
import es.rafael.calcnumerica.nativa.ui.graficos.LinePlot
import es.rafael.calcnumerica.nativa.ui.nombreRes
import es.rafael.calcnumerica.nativa.ui.paraInforme
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion
import kotlin.math.PI

/** Módulo «Mecánica» (fase 26D, nivel Intermedio). */
@Composable
fun MecanicaScreen(onVolver: () -> Unit, viewModel: MecanicaViewModel = viewModelConSesion { MecanicaViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.MECANICA, viewModel, viewModel::cambiar)
    MecanicaContenido(estado, viewModel::cambiar, viewModel::calcular, viewModel::cancelar, viewModel::ejemplo, AccionGuardar({ viewModel.nombreSugerido() }, viewModel::guardarComoVariable), onVolver)
}

/** El nombre de cada tipo de rozamiento. */
fun nombreRozamiento(r: Rozamiento): Int = when (r) {
    Rozamiento.NINGUNO -> R.string.me_rozamiento_ninguno
    Rozamiento.LINEAL -> R.string.me_rozamiento_lineal
    Rozamiento.CUADRATICO -> R.string.me_rozamiento_cuadratico
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MecanicaContenido(
    estado: EstadoMecanica,
    onEntrada: (EntradaMecanica) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: (EjemploMec) -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaMec.ErrorEntrada
    @Composable
    fun campo(etiqueta: Int, valor: String, tag: String, culpable: CampoMec, mod: Modifier = Modifier, ayuda: Int? = null, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(etiqueta), valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "me_error_entrada",
            ayuda = ayuda?.let { stringResource(it) }, alCambiar = alCambiar,
        )
    }
    val terminada = estado.salida as? SalidaMec.Terminada
    PantallaModulo(
        titulo = stringResource(R.string.mod_mecanica), etiquetaPantalla = "pantalla_mecanica", prefijo = "me", textoCalcular = stringResource(R.string.me_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenMecanica(e), claveResultado = terminada?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, ayuda = stringResource(R.string.me_ayuda), abrirFormulario = error != null, usaAngulos = false,
        ejemplos = EjemploMec.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "me_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemplo(ej) } },
        formulario = {
    TituloParte(ParteFormulario.METODO)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("me_operaciones")) {
        for (m in OPERACIONES_MECANICA) FilterChip(selected = e.operacion == m, onClick = { onEntrada(e.copy(operacion = m)) }, label = { Text(stringResource(m.nombreRes()), fontSize = 12.sp, maxLines = 1) }, modifier = Modifier.testTag("me_op_${m.name.lowercase()}"))
    }
    EnlaceFicha(e.operacion)
    TituloParte(ParteFormulario.PROBLEMA)
    when (e.operacion) {
        MetodoId.FIS_PENDULO -> {
            Text(stringResource(R.string.me_formula_pendulo), style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(R.string.me_longitud, e.longitud, "me_longitud", CampoMec.LONGITUD, Modifier.weight(1f)) { onEntrada(e.copy(longitud = it)) }
                campo(R.string.me_amplitud, e.amplitud, "me_amplitud", CampoMec.AMPLITUD, Modifier.weight(1f)) { onEntrada(e.copy(amplitud = it)) }
            }
            campo(R.string.me_g, e.gravedad, "me_g", CampoMec.GRAVEDAD) { onEntrada(e.copy(gravedad = it)) }
        }
        MetodoId.FIS_DOBLE_PENDULO -> {
            Text(stringResource(R.string.me_formula_doble), style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(R.string.me_m1, e.m1, "me_m1", CampoMec.M1, Modifier.weight(1f)) { onEntrada(e.copy(m1 = it)) }
                campo(R.string.me_m2, e.m2, "me_m2", CampoMec.M2, Modifier.weight(1f)) { onEntrada(e.copy(m2 = it)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(R.string.me_l1, e.l1, "me_l1", CampoMec.L1, Modifier.weight(1f)) { onEntrada(e.copy(l1 = it)) }
                campo(R.string.me_l2, e.l2, "me_l2", CampoMec.L2, Modifier.weight(1f)) { onEntrada(e.copy(l2 = it)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(R.string.me_theta1, e.theta1, "me_theta1", CampoMec.THETA1, Modifier.weight(1f)) { onEntrada(e.copy(theta1 = it)) }
                campo(R.string.me_theta2, e.theta2, "me_theta2", CampoMec.THETA2, Modifier.weight(1f)) { onEntrada(e.copy(theta2 = it)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(R.string.me_omega1, e.omega1, "me_omega1", CampoMec.OMEGA1, Modifier.weight(1f)) { onEntrada(e.copy(omega1 = it)) }
                campo(R.string.me_omega2, e.omega2, "me_omega2", CampoMec.OMEGA2, Modifier.weight(1f)) { onEntrada(e.copy(omega2 = it)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(R.string.me_t_final, e.tFinal, "me_t_final", CampoMec.T_FINAL, Modifier.weight(1f)) { onEntrada(e.copy(tFinal = it)) }
                campo(R.string.me_paso, e.paso, "me_h", CampoMec.PASO, Modifier.weight(1f)) { onEntrada(e.copy(paso = it)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(R.string.me_delta, e.delta, "me_delta", CampoMec.DELTA, Modifier.weight(1f), ayuda = R.string.me_delta_ayuda) { onEntrada(e.copy(delta = it)) }
                campo(R.string.me_g, e.gravedad, "me_g", CampoMec.GRAVEDAD, Modifier.weight(1f)) { onEntrada(e.copy(gravedad = it)) }
            }
        }
        else -> {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(R.string.me_v0, e.v0, "me_v0", CampoMec.V0, Modifier.weight(1f)) { onEntrada(e.copy(v0 = it)) }
                campo(R.string.me_angulo, e.angulo, "me_angulo", CampoMec.ANGULO, Modifier.weight(1f)) { onEntrada(e.copy(angulo = it)) }
            }
            Text(stringResource(R.string.me_rozamiento), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("me_rozamientos")) {
                for (r in Rozamiento.entries) FilterChip(selected = e.rozamiento == r, onClick = { onEntrada(e.copy(rozamiento = r)) }, label = { Text(stringResource(nombreRozamiento(r)), fontSize = 12.sp) }, modifier = Modifier.testTag("me_rozamiento_${r.name.lowercase()}"))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (e.rozamiento != Rozamiento.NINGUNO) campo(R.string.me_k, e.k, "me_k", CampoMec.K, Modifier.weight(1f), ayuda = if (e.rozamiento == Rozamiento.LINEAL) R.string.me_k_lineal else R.string.me_k_cuadratico) { onEntrada(e.copy(k = it)) }
                campo(R.string.me_g, e.gravedad, "me_g", CampoMec.GRAVEDAD, Modifier.weight(1f)) { onEntrada(e.copy(gravedad = it)) }
            }
        }
    }
        },
        resultado = { terminada?.let { Resultados(it, guardar) } },
    )
}

/** El resumen del formulario plegado: la operación y sus datos principales. */
@Composable
private fun resumenMecanica(e: EntradaMecanica): String = (listOf(stringResource(e.operacion.nombreRes())) + when (e.operacion) {
    MetodoId.FIS_PENDULO -> listOf("L = ${e.longitud}", "θ₀ = ${e.amplitud}°")
    MetodoId.FIS_DOBLE_PENDULO -> listOf("θ₁ = ${e.theta1}", "θ₂ = ${e.theta2}", "t = ${e.tFinal}")
    else -> listOf("v₀ = ${e.v0}", "α = ${e.angulo}°", stringResource(nombreRozamiento(e.rozamiento)))
}).joinToString(SEPARADOR_RESUMEN)

@Composable
private fun textoDelError(e: SalidaMec.ErrorEntrada): String {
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
private fun Resultados(s: SalidaMec.Terminada, guardar: AccionGuardar?) {
    val p = s.presentacion
    val titulos = when (s.metodo) {
        MetodoId.FIS_PENDULO -> R.string.me_grafica_periodo to R.string.me_grafica_angulo
        MetodoId.FIS_DOBLE_PENDULO -> R.string.me_grafica_separacion to R.string.me_grafica_energia
        else -> R.string.me_grafica_trayectorias to R.string.me_grafica_alcance
    }
    val informe = DatosInforme(R.string.mod_mecanica, s.entrada?.paraInforme(textosRecursos()).orEmpty(), listOfNotNull(p?.primera?.let { titulos.first to it }, p?.segunda?.let { titulos.second to it }))
    val v = (s.resultado as? Resultado.Exito)?.valor
    // la información de siempre (las frases de la 26D), repartida en la interpretación y las losetas: no se pierde ningún dato
    var principal = 0
    var etiquetaInterp: String? = null
    val etiquetas = mutableMapOf<Int, String>()
    val losetas = mutableListOf<Loseta>()
    val interpretacion: String? = when (v) {
        is PenduloSimple -> {
            etiquetas[2] = "me_res_periodo"
            losetas += Loseta(stringResource(R.string.me_loseta_serie), fmt(v.periodoSerie, 10), nota = stringResource(R.string.me_loseta_serie_nota), etiqueta = "me_res_periodo_edo")
            stringResource(R.string.me_interp_pendulo, s.entrada?.amplitud.orEmpty(), fmt((v.cociente - 1) * 100, 4))
        }
        is DoblePendulo -> {
            principal = if (v.lyapunov != null) 2 else 1
            etiquetaInterp = "me_res_lyapunov"
            losetas += Loseta(stringResource(R.string.me_loseta_pasos), v.pasos.toString(), etiqueta = "me_res_energia")
            (v.lyapunov?.let { stringResource(R.string.me_res_lyapunov, fmt(it, 4)) } ?: stringResource(R.string.me_res_sin_lyapunov)) + ". " +
                stringResource(R.string.me_res_energia, fmt(v.derivaMaxima, 3), v.pasos) + "."
        }
        is Proyectil -> {
            etiquetas[3] = "me_res_optimo"
            etiquetaInterp = "me_res_alcance"
            stringResource(R.string.me_interp_proyectil, fmt(v.angulo * 180 / PI, 6), fmt(v.alcance, 8), fmt(v.tiempoVuelo, 6), fmt(v.alturaMaxima, 6), fmt(v.anguloOptimo * 180 / PI, 6), fmt(v.alcanceMaximo, 8))
        }
        else -> null
    }
    val graficas = buildList {
        if (v is DoblePendulo) {
            val t = stringResource(R.string.me_animacion)
            add(GraficaResultado(t, "me_animacion") { alto ->
                var k by remember(v) { mutableIntStateOf(0) }
                LinePlot(GraficosMecanica.fotograma(v, k), stringResource(R.string.rz_grafica_descripcion, t), Modifier.testTag("me_animacion"), alto = alto)
                Text(stringResource(R.string.me_instante, fmt(v.t[k], 5)), style = MaterialTheme.typography.bodySmall)
                Reproductor(v.t.size, k, { k = it }, "me", clave = v)
            })
        }
        p?.primera?.let { esc -> val t = stringResource(titulos.first); add(GraficaResultado(t, "me_grafica_1") { alto -> LinePlot(esc, stringResource(R.string.rz_grafica_descripcion, t), Modifier.testTag("me_grafica_1"), alto = alto) }) }
        p?.segunda?.let { esc -> val t = stringResource(titulos.second); add(GraficaResultado(t, "me_grafica_2") { alto -> LinePlot(esc, stringResource(R.string.rz_grafica_descripcion, t), Modifier.testTag("me_grafica_2"), alto = alto) }) }
    }
    ResultadoModulo(
        s.resultado, s.duracionMs, sufijo = "_me", principal = principal, interpretacion = interpretacion, losetas = losetas, graficas = graficas,
        guardar = guardar, informe = informe, etiquetasSalidas = etiquetas, etiquetaInterpretacion = etiquetaInterp,
    )
}
