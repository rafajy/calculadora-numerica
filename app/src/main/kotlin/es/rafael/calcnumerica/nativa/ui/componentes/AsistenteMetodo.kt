package es.rafael.calcnumerica.nativa.ui.componentes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.core.common.AreaAsistente
import es.rafael.calcnumerica.core.common.Asistente
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.Hallazgo
import es.rafael.calcnumerica.core.common.InterrupcionCalculo
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.MotivoMetodo
import es.rafael.calcnumerica.core.common.PreguntaAsistente
import es.rafael.calcnumerica.core.common.Respuesta
import es.rafael.calcnumerica.core.common.Sondeo
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.dominio.nombreRes
import es.rafael.calcnumerica.nativa.ui.LocalNivel
import es.rafael.calcnumerica.nativa.ui.nombreRes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/**
 * El problema que ve el asistente (fase 21L): su área, el sondeo del problema ya escrito en el formulario (o por qué no se puede examinar) y lo
 * que el formulario ya dice por sí mismo (p. ej., que hay una derivada escrita).
 */
class ProblemaAsistente(
    val area: AreaAsistente,
    val sondear: ((ContextoCalculo) -> Sondeo)?,
    val sinSondeo: String? = null,
    val delFormulario: List<Hallazgo> = emptyList(),
)

/**
 * El enlace «Ficha del método» (fase 21L): abre la ficha docente del método elegido (Atrás vuelve al módulo). Fase 30F: con [comoFunciona], a su
 * lado «Cómo funciona» ([BotonComoFunciona]), en todos los módulos.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EnlaceFicha(metodo: MetodoId, modifier: Modifier = Modifier, comoFunciona: Boolean = true) {
    val navegacion = LocalNavegacion.current
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BotonAyudaMetodo(stringResource(R.string.as_ficha_metodo), "enlace_ficha") { navegacion.ficha(metodo) }
        if (comoFunciona) BotonComoFunciona(metodo)
    }
}

/**
 * A-008 (propuestas de A): un botón de ayuda del método («Ficha del método», «¿Qué método uso?», «Cómo funciona»), con contorno y 48 dp de alto,
 * para que se vean como lo que son (se pulsan) y vayan juntos en un mismo bloque.
 */
@Composable
fun BotonAyudaMetodo(texto: String, etiqueta: String, onClick: () -> Unit) {
    androidx.compose.material3.OutlinedButton(
        onClick = onClick, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
        modifier = Modifier.heightIn(min = 48.dp).testTag(etiqueta),
    ) { Text(texto, maxLines = 1) }
}

/**
 * Debajo del selector de método (fase 21L): el enlace a su ficha y, si el módulo tiene asistente, el botón «¿Qué método uso?». Fase 30F: con
 * [comoFunciona], también «Cómo funciona» (Raíces lo quita: tiene el suyo de la 30A).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AyudaMetodo(
    metodo: MetodoId,
    problema: (() -> ProblemaAsistente)?,
    modifier: Modifier = Modifier,
    comoFunciona: Boolean = true,
    /** A-008: otra ayuda del módulo que va en el mismo bloque (el «Cómo funciona» propio de Raíces). */
    otra: (@Composable () -> Unit)? = null,
    onUsar: (MetodoId) -> Unit,
) {
    FlowRow(modifier.fillMaxWidth().testTag("ayuda_metodo"), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val navegacion = LocalNavegacion.current
        BotonAyudaMetodo(stringResource(R.string.as_ficha_metodo), "enlace_ficha") { navegacion.ficha(metodo) }
        if (problema != null) BotonAsistente(problema, onUsar)
        if (comoFunciona) BotonComoFunciona(metodo)
        otra?.invoke()
    }
}

/** El botón «¿Qué método uso?» y su diálogo: [problema] se lee al abrirlo; [onUsar] pone el método recomendado en el formulario. */
@Composable
fun BotonAsistente(problema: () -> ProblemaAsistente, onUsar: (MetodoId) -> Unit, modifier: Modifier = Modifier) {
    var abierto by remember { mutableStateOf<ProblemaAsistente?>(null) }
    Box(modifier) { BotonAyudaMetodo(stringResource(R.string.as_boton), "asistente_boton") { abierto = problema() } }
    abierto?.let { p -> DialogoAsistente(p, onUsar = { m -> abierto = null; onUsar(m) }, onCerrar = { abierto = null }) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DialogoAsistente(problema: ProblemaAsistente, onUsar: (MetodoId) -> Unit, onCerrar: () -> Unit) {
    val respuestas = remember { mutableStateMapOf<PreguntaAsistente, Respuesta>() }
    val detectado = remember { mutableStateMapOf<PreguntaAsistente, String>() }
    var examinando by remember { mutableStateOf(problema.sondear != null) }
    var errorSondeo by remember { mutableStateOf(problema.sinSondeo) }
    LaunchedEffect(problema) {
        for (h in problema.delFormulario) { respuestas[h.pregunta] = h.respuesta; detectado[h.pregunta] = h.detalle }
        val s = problema.sondear ?: return@LaunchedEffect
        val sondeo = withContext(Dispatchers.Default) {
            val activo = coroutineContext
            // el sondeo es barato, pero cancelable: al cerrar el diálogo se detiene en su siguiente punto de control
            val ctx = ContextoLimitado(Limites.Predeterminados, cancelado = { !activo.isActive })
            try {
                s(ctx)
            } catch (_: InterrupcionCalculo) {
                null
            }
        }
        if (sondeo != null) for (h in sondeo.hallazgos) { respuestas.getOrPut(h.pregunta) { h.respuesta }; detectado.getOrPut(h.pregunta) { h.detalle } }
        else if (errorSondeo == null) errorSondeo = ""
        examinando = false
    }
    val nivel = LocalNivel.current
    val recomendacion = Asistente.recomendar(problema.area, respuestas.toMap(), nivel)
    AlertDialog(
        onDismissRequest = onCerrar,
        modifier = Modifier.testTag("asistente_dialogo"),
        title = { Text(stringResource(R.string.as_titulo)) },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (examinando) {
                    Text(stringResource(R.string.as_examinando), style = MaterialTheme.typography.bodySmall)
                    LinearProgressIndicator(Modifier.fillMaxWidth().testTag("asistente_examinando"))
                }
                errorSondeo?.takeIf { it.isNotEmpty() }?.let { Text(stringResource(R.string.as_sin_sondeo, it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                for (p in Asistente.preguntas(problema.area)) {
                    Column(Modifier.testTag("asistente_pregunta_${p.name.lowercase()}")) {
                        Text(stringResource(p.textoRes()), style = MaterialTheme.typography.bodyMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (r in Respuesta.entries) {
                                FilterChip(
                                    selected = (respuestas[p] ?: Respuesta.NO_SE) == r,
                                    onClick = { respuestas[p] = r },
                                    label = { Text(stringResource(r.textoRes())) },
                                    modifier = Modifier.testTag("asistente_${p.name.lowercase()}_${r.name.lowercase()}"),
                                )
                            }
                        }
                        detectado[p]?.let { Text(stringResource(R.string.as_detectado, it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
                    }
                }
                HorizontalDivider()
                Text(stringResource(R.string.as_recomendado), style = MaterialTheme.typography.labelLarge)
                Text(stringResource(recomendacion.metodo.nombreRes()), style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("asistente_recomendado"))
                Text(stringResource(recomendacion.motivo.textoRes()), style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onUsar(recomendacion.metodo) }, modifier = Modifier.testTag("asistente_usar")) { Text(stringResource(R.string.as_usar), maxLines = 1) }
                    EnlaceFicha(recomendacion.metodo)
                }
                if (recomendacion.alternativas.isNotEmpty()) {
                    Text(stringResource(R.string.as_alternativas), style = MaterialTheme.typography.labelLarge)
                    for (o in recomendacion.alternativas) {
                        Column(Modifier.testTag("asistente_alternativa_${o.metodo.name.lowercase()}")) {
                            Text(stringResource(R.string.as_vineta, stringResource(o.metodo.nombreRes())), style = MaterialTheme.typography.bodyMedium)
                            Text(stringResource(o.motivo.textoRes()), style = MaterialTheme.typography.bodySmall)
                            if (o.nivelSuperior) {
                                Text(
                                    stringResource(R.string.as_nivel_superior, stringResource(o.metodo.nivelMinimo.nombreRes())),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.testTag("asistente_nivel_superior"),
                                )
                            } else {
                                OutlinedButton(onClick = { onUsar(o.metodo) }, modifier = Modifier.heightIn(min = 48.dp).testTag("asistente_usar_${o.metodo.name.lowercase()}")) { Text(stringResource(R.string.as_usar_este), maxLines = 1) }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onCerrar, modifier = Modifier.heightIn(min = 48.dp).testTag("asistente_cerrar")) { Text(stringResource(R.string.as_cerrar)) } },
    )
}

private fun Respuesta.textoRes(): Int = when (this) {
    Respuesta.SI -> R.string.as_si
    Respuesta.NO -> R.string.as_no
    Respuesta.NO_SE -> R.string.as_no_se
}

internal fun PreguntaAsistente.textoRes(): Int = when (this) {
    PreguntaAsistente.RZ_TODAS -> R.string.as_q_rz_todas
    PreguntaAsistente.RZ_CAMBIO_SIGNO -> R.string.as_q_rz_cambio_signo
    PreguntaAsistente.RZ_DERIVADA -> R.string.as_q_rz_derivada
    PreguntaAsistente.RZ_MULTIPLE -> R.string.as_q_rz_multiple
    PreguntaAsistente.QD_INFINITO -> R.string.as_q_qd_infinito
    PreguntaAsistente.QD_SINGULAR_EXTREMO -> R.string.as_q_qd_singular
    PreguntaAsistente.QD_POLO_INTERIOR -> R.string.as_q_qd_polo
    PreguntaAsistente.QD_OSCILA -> R.string.as_q_qd_oscila
    PreguntaAsistente.QD_SALTOS -> R.string.as_q_qd_saltos
    PreguntaAsistente.EDO_RIGIDA -> R.string.as_q_edo_rigida
    PreguntaAsistente.EDO_PASO_FIJO -> R.string.as_q_edo_paso_fijo
    PreguntaAsistente.EDO_PRECISION -> R.string.as_q_edo_precision
    PreguntaAsistente.OPT_UNA_VARIABLE -> R.string.as_q_opt_una
    PreguntaAsistente.OPT_RESTRICCIONES -> R.string.as_q_opt_restricciones
    PreguntaAsistente.OPT_COTAS -> R.string.as_q_opt_cotas
    PreguntaAsistente.OPT_DERIVABLE -> R.string.as_q_opt_derivable
    PreguntaAsistente.OPT_VARIOS_MINIMOS -> R.string.as_q_opt_varios
}

internal fun MotivoMetodo.textoRes(): Int = when (this) {
    MotivoMetodo.TODAS -> R.string.as_m_todas
    MotivoMetodo.ENCIERRO -> R.string.as_m_encierro
    MotivoMetodo.ENCIERRO_OPTIMO -> R.string.as_m_encierro_optimo
    MotivoMetodo.ROBUSTO -> R.string.as_m_robusto
    MotivoMetodo.MULTIPLE -> R.string.as_m_multiple
    MotivoMetodo.DERIVADA -> R.string.as_m_derivada
    MotivoMetodo.SIN_DERIVADA -> R.string.as_m_sin_derivada
    MotivoMetodo.AUTOMATICO -> R.string.as_m_automatico
    MotivoMetodo.NEWTON_NUMERICO -> R.string.as_m_newton_numerico
    MotivoMetodo.INFINITO -> R.string.as_m_infinito
    MotivoMetodo.SINGULAR_EXTREMO -> R.string.as_m_singular
    MotivoMetodo.GLOBAL -> R.string.as_m_global
    MotivoMetodo.POLO_INTERIOR -> R.string.as_m_polo
    MotivoMetodo.OSCILA -> R.string.as_m_oscila
    MotivoMetodo.SALTOS -> R.string.as_m_saltos
    MotivoMetodo.SUAVE -> R.string.as_m_suave
    MotivoMetodo.ALTERNATIVA_SUAVE -> R.string.as_m_alternativa_suave
    MotivoMetodo.RIGIDA -> R.string.as_m_rigida
    MotivoMetodo.RIGIDA_PASO_FIJO -> R.string.as_m_rigida_fijo
    MotivoMetodo.PASO_FIJO -> R.string.as_m_paso_fijo
    MotivoMetodo.REFINAMIENTO -> R.string.as_m_refinamiento
    MotivoMetodo.GENERAL -> R.string.as_m_general
    MotivoMetodo.PRECISION -> R.string.as_m_precision
    MotivoMetodo.UNA_VARIABLE -> R.string.as_m_una_variable
    MotivoMetodo.RESTRICCIONES -> R.string.as_m_restricciones
    MotivoMetodo.COTAS -> R.string.as_m_cotas
    MotivoMetodo.VARIOS_MINIMOS -> R.string.as_m_varios_minimos
    MotivoMetodo.NO_DERIVABLE -> R.string.as_m_no_derivable
    MotivoMetodo.BFGS -> R.string.as_m_bfgs
    MotivoMetodo.NEWTON_HESSIANA -> R.string.as_m_newton_hessiana
}

/**
 * Fase 22D: «Derivada: automática / numérica» en los métodos que usan derivadas. Automática = la derivada EXACTA (simbólica compilada, sin paso
 * h); si la función no se puede derivar, el método sigue con diferencias.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SelectorDerivada(automatica: Boolean, onCambio: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.testTag("selector_derivada")) {
        Text(stringResource(R.string.dr_titulo), style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(automatica, { onCambio(true) }, label = { Text(stringResource(R.string.dr_automatica), maxLines = 1) }, modifier = Modifier.testTag("derivada_automatica"))
            FilterChip(!automatica, { onCambio(false) }, label = { Text(stringResource(R.string.dr_numerica), maxLines = 1) }, modifier = Modifier.testTag("derivada_numerica"))
        }
        Text(stringResource(if (automatica) R.string.dr_ayuda_automatica else R.string.dr_ayuda_numerica), style = MaterialTheme.typography.bodySmall)
    }
}
