package es.rafael.calcnumerica.nativa.ui.componentes

import es.rafael.calcnumerica.nativa.ui.conIndices
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.csv.CsvEscritor
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.informes.ConstructorInforme
import es.rafael.calcnumerica.nativa.informes.DatosInforme
import es.rafael.calcnumerica.nativa.informes.TextosInforme
import es.rafael.calcnumerica.nativa.ui.aTexto
import es.rafael.calcnumerica.nativa.ui.comoTexto
import es.rafael.calcnumerica.nativa.ui.comoTextoResumido
import es.rafael.calcnumerica.nativa.ui.exactoComoTexto
import es.rafael.calcnumerica.nativa.ui.conDecimales
import es.rafael.calcnumerica.nativa.ui.nombreRes
import es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico

/** Cómo guardar un resultado en una variable (SPEC §3, «Guardar en variable» en CUALQUIER resultado de CUALQUIER módulo). */
class AccionGuardar(
    val nombreSugerido: () -> String,
    val onGuardar: (nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) -> Unit,
)

/**
 * Presenta un [Resultado] en el formato común: valor, error estimado, residuo, iteraciones,
 * criterio de parada y avisos. Un fallo NUNCA se presenta como resultado. Con [guardar], cada
 * valor de la salida (escalar, vector, matriz, tabla…) tiene su botón «Guardar en variable».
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
    guardar: AccionGuardar? = null,
    /** Las matrices se resumen como «matriz 4×4» (la pantalla ya las dibuja en una rejilla): evita repetir una pared de números. */
    resumirMatrices: Boolean = false,
    /** Los vectores largos se resumen con sus primeros y últimos elementos (sistemas dispersos: cientos de miles de componentes). */
    resumirVectores: Boolean = false,
    /** Lo que el módulo añade al informe PDF (su nombre, los datos usados y sus gráficas); sin él, el informe lleva solo el resultado. */
    informe: DatosInforme? = null,
) {
    var guardando by remember { mutableStateOf<Valor?>(null) }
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
                    val salidas = resultado.valor.salidas()
                    for ((k, salida) in salidas.withIndex()) {
                        val v = salida.valor
                        // con varias salidas (p. ej. la raíz y f(raíz)) cada una lleva su nombre, y la principal conserva la etiqueta de siempre
                        val varias = salidas.size > 1
                        val textoValor = if (resumirMatrices && v is Valor.Matriz) stringResource(R.string.res_matriz_resumen, v.filas, v.columnas) else if (resumirVectores) v.comoTextoResumido() else v.comoTexto()
                        Text(
                            (if (varias) stringResource(R.string.res_salida, salida.nombre, textoValor) else stringResource(R.string.res_valor, textoValor)).conIndices(),
                            style = EstiloNumerico,
                            modifier = Modifier.testTag(if (k == 0) "texto_valor$sufijo" else "texto_valor${sufijo}_$k"),
                        )
                        v.exactoComoTexto()?.let {
                            Text(stringResource(R.string.res_exacto, it), style = EstiloNumerico, modifier = Modifier.testTag("texto_exacto$sufijo"))
                        }
                        if (guardar != null && v !is Valor.FuncionDefinida) {
                            TextButton(onClick = { guardando = v }, modifier = Modifier.testTag("boton_guardar${sufijo}_$k")) {
                                Text((if (varias) stringResource(R.string.guardar_boton_nombre, salida.nombre) else stringResource(R.string.guardar_boton)).conIndices())
                            }
                        }
                        // toda tabla de un resultado se puede exportar (SPEC §15)
                        if (v is Valor.Tabla || v is Valor.Matriz || v is Valor.FuncionTabulada || (v is Valor.Vector && v.tamano > 1)) {
                            BotonExportarCsv(nombreArchivoCsv(salida.nombre), "boton_csv${sufijo}_$k") { op, bom -> CsvEscritor.deValor(v, op, bom) }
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
                            ).conIndices(),
                        )
                    }
                    resultado.residuo?.let { r ->
                        Text(stringResource(R.string.res_residuo, "${r.norma.aTexto()} (${r.definicion})").conIndices())
                    }
                    Text(stringResource(R.string.res_iteraciones, resultado.iteraciones))
                    Text(stringResource(R.string.res_evaluaciones, resultado.evaluaciones))
                    Text(stringResource(R.string.res_criterio, resultado.criterioParada.descripcion).conIndices())
                    Text(stringResource(R.string.res_metodo, stringResource(resultado.metodo.nombreRes())).conIndices())
                    resultado.comprobacion?.let { c ->
                        val estado = stringResource(if (c.superada) R.string.res_comprobacion_ok else R.string.res_comprobacion_mal)
                        Text(stringResource(R.string.res_comprobacion, c.metodo, estado).conIndices())
                    }
                }
                is Resultado.Fallo -> {
                    Text(stringResource(R.string.res_titulo_fallo), style = MaterialTheme.typography.titleMedium)
                    Text(resultado.error.mensaje.conIndices(), modifier = Modifier.testTag("texto_error$sufijo"))
                    resultado.mejorParcial?.let { Text(stringResource(R.string.res_parcial, if (resumirVectores) it.comoTextoResumido() else it.comoTexto()).conIndices(), style = EstiloNumerico) }
                    Text(stringResource(R.string.res_evaluaciones, resultado.evaluaciones))
                }
            }
            if (resultado.avisos.isNotEmpty()) {
                Text(stringResource(R.string.res_avisos), style = MaterialTheme.typography.titleSmall)
                for (aviso in resultado.avisos) Text(aviso.mensaje.conIndices())
            }
            duracionMs?.let { Text(stringResource(R.string.res_tiempo, (it / 1000.0).conDecimales(2))) }
            // todo resultado, de cualquier módulo, se puede guardar como informe (SPEC §15)
            val recursos = LocalResources.current
            BotonInformePdf("boton_pdf$sufijo") {
                ConstructorInforme.construir(resultado, duracionMs, informe, TextosInforme.deRecursos(recursos), fechaInforme())
            }
        }
    }
    val valorAGuardar = guardando
    if (guardar != null && valorAGuardar != null) {
        DialogoGuardarVariable(
            sugerencia = guardar.nombreSugerido(),
            onGuardar = { nombre, alTerminar -> guardar.onGuardar(nombre, valorAGuardar, alTerminar) },
            onCerrar = { guardando = null },
        )
    }
}

internal fun OrigenError.textoRes(): Int = when (this) {
    OrigenError.DIFERENCIA_ENTRE_MALLAS -> R.string.origen_diferencia_entre_mallas
    OrigenError.DIFERENCIA_ENTRE_METODOS -> R.string.origen_diferencia_entre_metodos
    OrigenError.EMBEBIDO -> R.string.origen_embebido
    OrigenError.PASO_SUCESIVO -> R.string.origen_paso_sucesivo
    OrigenError.COTA_ENCIERRO -> R.string.origen_cota_encierro
    OrigenError.COTA_TEORICA -> R.string.origen_cota_teorica
    OrigenError.ERROR_ESTANDAR -> R.string.origen_error_estandar
}
