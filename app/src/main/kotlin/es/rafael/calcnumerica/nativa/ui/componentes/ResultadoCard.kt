package es.rafael.calcnumerica.nativa.ui.componentes

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.aTexto
import es.rafael.calcnumerica.nativa.ui.comoTexto
import es.rafael.calcnumerica.nativa.ui.exactoComoTexto
import es.rafael.calcnumerica.nativa.ui.conDecimales
import es.rafael.calcnumerica.nativa.ui.nombreRes
import es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico

/**
 * Presenta un [Resultado] en el formato común: valor, error estimado, residuo, iteraciones,
 * criterio de parada y avisos. Un fallo NUNCA se presenta como resultado. Se ampliará con
 * "Guardar en variable" en la fase 2B.
 *
 * @param referencia valor esperado (solo en diagnóstico), para mostrar la diferencia.
 * @param sufijo se añade a las etiquetas de prueba para poder mostrar dos tarjetas a la vez.
 */
@Composable
fun ResultadoCard(
    resultado: Resultado<ConSalidas>,
    duracionMs: Long?,
    modifier: Modifier = Modifier,
    referencia: Double? = null,
    sufijo: String = "",
) {
    val exito = resultado is Resultado.Exito
    Card(
        modifier = modifier.fillMaxWidth().testTag("tarjeta_resultado$sufijo"),
        colors = CardDefaults.cardColors(
            containerColor = if (exito) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer,
        ),
    ) {
        Column(Modifier.padding(16.dp)) {
            when (resultado) {
                is Resultado.Exito -> {
                    Text(stringResource(R.string.res_titulo_exito), style = MaterialTheme.typography.titleMedium)
                    for (salida in resultado.valor.salidas()) {
                        val v = salida.valor
                        Text(stringResource(R.string.res_valor, v.comoTexto()), style = EstiloNumerico, modifier = Modifier.testTag("texto_valor$sufijo"))
                        v.exactoComoTexto()?.let {
                            Text(stringResource(R.string.res_exacto, it), style = EstiloNumerico, modifier = Modifier.testTag("texto_exacto$sufijo"))
                        }
                        if (referencia != null && v is Valor.Escalar) {
                            Text(stringResource(R.string.diag_referencia, referencia.aTexto()), style = EstiloNumerico)
                            Text(stringResource(R.string.diag_diferencia, (v.valor - referencia).aTexto()), style = EstiloNumerico)
                        }
                    }
                    val sinDato = stringResource(R.string.res_sin_dato)
                    resultado.errorEstimado?.let { e ->
                        Text(
                            stringResource(
                                R.string.res_error_estimado,
                                e.absoluto?.aTexto() ?: sinDato,
                                e.relativo?.aTexto() ?: sinDato,
                                stringResource(e.origen.textoRes()),
                            ),
                        )
                    }
                    resultado.residuo?.let { r ->
                        Text(stringResource(R.string.res_residuo, "${r.norma.aTexto()} (${r.definicion})"))
                    }
                    Text(stringResource(R.string.res_iteraciones, resultado.iteraciones))
                    Text(stringResource(R.string.res_evaluaciones, resultado.evaluaciones))
                    Text(stringResource(R.string.res_criterio, resultado.criterioParada.descripcion))
                    Text(stringResource(R.string.res_metodo, stringResource(resultado.metodo.nombreRes())))
                    resultado.comprobacion?.let { c ->
                        val estado = stringResource(if (c.superada) R.string.res_comprobacion_ok else R.string.res_comprobacion_mal)
                        Text(stringResource(R.string.res_comprobacion, c.metodo, estado))
                    }
                }
                is Resultado.Fallo -> {
                    Text(stringResource(R.string.res_titulo_fallo), style = MaterialTheme.typography.titleMedium)
                    Text(resultado.error.mensaje, modifier = Modifier.testTag("texto_error$sufijo"))
                    resultado.mejorParcial?.let { Text(stringResource(R.string.res_parcial, it.comoTexto()), style = EstiloNumerico) }
                    Text(stringResource(R.string.res_evaluaciones, resultado.evaluaciones))
                }
            }
            if (resultado.avisos.isNotEmpty()) {
                Text(stringResource(R.string.res_avisos), style = MaterialTheme.typography.titleSmall)
                for (aviso in resultado.avisos) Text(aviso.mensaje)
            }
            duracionMs?.let { Text(stringResource(R.string.res_tiempo, (it / 1000.0).conDecimales(2))) }
        }
    }
}

private fun OrigenError.textoRes(): Int = when (this) {
    OrigenError.DIFERENCIA_ENTRE_MALLAS -> R.string.origen_diferencia_entre_mallas
    OrigenError.DIFERENCIA_ENTRE_METODOS -> R.string.origen_diferencia_entre_metodos
    OrigenError.EMBEBIDO -> R.string.origen_embebido
    OrigenError.PASO_SUCESIVO -> R.string.origen_paso_sucesivo
    OrigenError.COTA_ENCIERRO -> R.string.origen_cota_encierro
    OrigenError.COTA_TEORICA -> R.string.origen_cota_teorica
}
