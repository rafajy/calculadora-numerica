package es.rafael.calcnumerica.nativa.ui.componentes

import es.rafael.calcnumerica.nativa.ui.theme.formaContenido
import androidx.compose.foundation.layout.heightIn
import es.rafael.calcnumerica.nativa.ui.conCifras
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.material3.contentColorFor
import androidx.compose.material3.Surface
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.BorderStroke
import es.rafael.calcnumerica.nativa.ui.conIndices
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.withFrameNanos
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
import es.rafael.calcnumerica.nativa.ui.delMotor

/** Cómo guardar un resultado en una variable (SPEC §3, «Guardar en variable» en CUALQUIER resultado de CUALQUIER módulo). */
class AccionGuardar(
    val nombreSugerido: () -> String,
    val onGuardar: (nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) -> Unit,
)

/** El estado de un resultado, que encabeza la tarjeta: lo primero que hay que saber de un cálculo. */
enum class EstadoResultado { CORRECTO, CON_AVISOS, SIN_CONFIRMAR, FALLO }

/**
 * El estado de [r]: un fallo es FALLO; un éxito cuya comprobación posterior NO se superó es SIN_CONFIRMAR (el número existe pero no está
 * respaldado); con avisos, CON_AVISOS; si no, CORRECTO.
 */
fun estadoDe(r: Resultado<*>): EstadoResultado = when {
    r is Resultado.Fallo -> EstadoResultado.FALLO
    r is Resultado.Exito && r.comprobacion?.superada == false -> EstadoResultado.SIN_CONFIRMAR
    r.avisos.isNotEmpty() -> EstadoResultado.CON_AVISOS
    else -> EstadoResultado.CORRECTO
}

/**
 * Presenta un [Resultado] en el formato común (fase 16C): arriba el estado y el método; después el valor (o los valores, cada uno con su nombre),
 * grande, con «Guardar en variable» y «CSV»; una rejilla con la calidad del resultado (error estimado, residuo, comprobación, iteraciones,
 * criterio de parada y tiempo); y los avisos destacados. Un fallo NUNCA se presenta como resultado: su mejor aproximación va aparte y dice que no
 * lo es.
 *
 * @param referencia valor esperado (solo en diagnóstico), para mostrar la diferencia.
 * @param sufijo se añade a las etiquetas de prueba para poder mostrar dos tarjetas a la vez.
 */
@OptIn(ExperimentalLayoutApi::class)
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
    /** Al aparecer un resultado NUEVO la pantalla baja sola hasta él (fase 16D); no al girar el móvil ni al volver a la pantalla. */
    desplazarAlAparecer: Boolean = true,
    /** Fase 19B: «Comparar con el valor exacto» (no en el diagnóstico, que ya tiene su [referencia]). */
    compararExacto: Boolean = referencia == null,
) {
    var guardando by remember { mutableStateOf<Valor?>(null) }
    val traer = remember { BringIntoViewRequester() }
    var ultimoMostrado by rememberSaveable { mutableIntStateOf(0) }
    val clave = System.identityHashCode(resultado)
    LaunchedEffect(clave) {
        if (desplazarAlAparecer && ultimoMostrado != clave) {
            ultimoMostrado = clave
            withFrameNanos { } // tras la primera medida: la tarjeta ya tiene su sitio en la columna desplazable
            traer.bringIntoView()
        }
    }
    val estado = estadoDe(resultado)
    val colores = MaterialTheme.colorScheme
    val acento = when (estado) {
        EstadoResultado.CORRECTO, EstadoResultado.CON_AVISOS -> colores.primary
        EstadoResultado.SIN_CONFIRMAR -> colores.tertiary
        EstadoResultado.FALLO -> colores.error
    }
    Card(
        modifier = modifier.fillMaxWidth().bringIntoViewRequester(traer).testTag("tarjeta_resultado$sufijo"),
        colors = CardDefaults.cardColors(containerColor = if (estado == EstadoResultado.FALLO) colores.errorContainer else colores.surfaceContainerLow),
        border = BorderStroke(1.5.dp, acento),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // estado y método
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(color = acento, contentColor = contentColorFor(acento), shape = RoundedCornerShape(50)) {
                    Text(stringResource(estado.textoRes()), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp).testTag("estado_resultado$sufijo"))
                }
                Spacer(Modifier.weight(1f))
                val metodo = (resultado as? Resultado.Exito)?.metodo
                if (metodo != null) {
                    Text(stringResource(metodo.nombreRes()).conIndices(), style = MaterialTheme.typography.labelMedium, color = colores.onSurfaceVariant, textAlign = TextAlign.End, maxLines = 2, modifier = Modifier.padding(start = 8.dp))
                }
            }
            when (resultado) {
                is Resultado.Exito -> {
                    val salidas = resultado.valor.salidas()
                    for ((k, salida) in salidas.withIndex()) {
                        val v = salida.valor
                        // con varias salidas (p. ej. la raíz y f(raíz)) cada una lleva su nombre encima
                        val varias = salidas.size > 1
                        val textoValor = if (resumirMatrices && v is Valor.Matriz) stringResource(R.string.res_matriz_resumen, v.filas, v.columnas) else if (resumirVectores) v.comoTextoResumido() else v.comoTexto()
                        // el valor principal, grande; las demás salidas (f(raíz), el residuo…), un poco menos
                        val numero = v is Valor.Escalar || v is Valor.Complejo
                        val estiloValor = when {
                            numero && k == 0 -> MaterialTheme.typography.headlineSmall
                            numero -> MaterialTheme.typography.titleMedium
                            else -> MaterialTheme.typography.bodyMedium
                        }.merge(EstiloNumerico)
                        val etiquetaNombre = MaterialTheme.typography.labelMedium.toSpanStyle().copy(color = colores.onSurfaceVariant)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                buildAnnotatedString {
                                    if (varias) withStyle(etiquetaNombre) { append(salida.nombre.conIndices()); append("\n") }
                                    append(textoValor.conIndices())
                                },
                                style = estiloValor,
                                modifier = Modifier.testTag(if (k == 0) "texto_valor$sufijo" else "texto_valor${sufijo}_$k"),
                            )
                            v.exactoComoTexto()?.let {
                                Text(stringResource(R.string.res_exacto, it), style = EstiloNumerico, color = colores.onSurfaceVariant, modifier = Modifier.testTag("texto_exacto$sufijo"))
                            }
                            if (referencia != null && v is Valor.Escalar) {
                                Text(stringResource(R.string.diag_referencia, referencia.aTexto()), style = EstiloNumerico)
                                Text(stringResource(R.string.diag_diferencia, (v.valor - referencia).aTexto()), style = EstiloNumerico)
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (guardar != null && v !is Valor.FuncionDefinida) {
                                    TextButton(onClick = { guardando = v }, modifier = Modifier.heightIn(min = 48.dp).testTag("boton_guardar${sufijo}_$k")) {
                                        Text((if (varias) stringResource(R.string.guardar_boton_nombre, salida.nombre) else stringResource(R.string.guardar_boton)).conIndices())
                                    }
                                }
                                // toda tabla de un resultado se puede exportar (SPEC §15)
                                if (v is Valor.Tabla || v is Valor.Matriz || v is Valor.FuncionTabulada || (v is Valor.Vector && v.tamano > 1)) {
                                    BotonExportarCsv(nombreArchivoCsv(salida.nombre), "boton_csv${sufijo}_$k", que = salida.nombre.takeIf { varias }) { op, bom -> CsvEscritor.deValor(v, op, bom) }
                                }
                            }
                        }
                    }
                    HorizontalDivider()
                    // la calidad del resultado, en una rejilla
                    val sinDato = stringResource(R.string.res_sin_dato)
                    FlowRow(Modifier.fillMaxWidth().testTag("calidad_resultado$sufijo"), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        resultado.errorEstimado?.let { e ->
                            Dato(
                                stringResource(R.string.res_dato_error),
                                stringResource(R.string.res_error_valor, e.absoluto?.aTextoCorto() ?: sinDato, e.relativo?.aTextoCorto() ?: sinDato),
                                stringResource(e.origen.textoRes()),
                            )
                        }
                        resultado.residuo?.let { r -> Dato(stringResource(R.string.res_dato_residuo), r.norma.aTextoCorto(), r.definicion.delMotor()) }
                        resultado.comprobacion?.let { c ->
                            Dato(
                                stringResource(R.string.res_dato_comprobacion),
                                stringResource(if (c.superada) R.string.res_comprobacion_si else R.string.res_comprobacion_no),
                                c.metodo.delMotor(),
                                color = if (c.superada) colores.primary else colores.tertiary,
                                etiqueta = "dato_comprobacion$sufijo",
                            )
                        }
                        Dato(stringResource(R.string.res_dato_iteraciones), stringResource(R.string.res_iteraciones_valor, resultado.iteraciones.toString(), resultado.evaluaciones.toString()))
                        Dato(stringResource(R.string.res_dato_criterio), resultado.criterioParada.descripcion.delMotor(), ancho = true, numerico = false)
                        duracionMs?.let { Dato(stringResource(R.string.res_dato_tiempo), stringResource(R.string.res_tiempo_valor, (it / 1000.0).conDecimales(2))) }
                    }
                    if (compararExacto) CompararConExacto(resultado, sufijo)
                }
                is Resultado.Fallo -> {
                    Text(resultado.error.mensaje.delMotor().conIndices(), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.testTag("texto_error$sufijo"))
                    resultado.mejorParcial?.let { parcial ->
                        Surface(color = colores.surface, shape = formaContenido(8.dp), modifier = Modifier.fillMaxWidth().testTag("parcial$sufijo")) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(stringResource(R.string.res_parcial_titulo), style = MaterialTheme.typography.labelMedium, color = colores.error)
                                Text((if (resumirVectores) parcial.comoTextoResumido() else parcial.comoTexto()).conIndices(), style = EstiloNumerico)
                            }
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Dato(stringResource(R.string.res_dato_iteraciones), stringResource(R.string.res_iteraciones_valor, resultado.iteraciones.toString(), resultado.evaluaciones.toString()))
                        duracionMs?.let { Dato(stringResource(R.string.res_dato_tiempo), stringResource(R.string.res_tiempo_valor, (it / 1000.0).conDecimales(2))) }
                    }
                }
            }
            // los avisos, destacados (cada uno en su recuadro)
            for ((k, aviso) in resultado.avisos.withIndex()) {
                Surface(color = colores.tertiaryContainer, contentColor = colores.onTertiaryContainer, shape = formaContenido(8.dp), modifier = Modifier.fillMaxWidth().testTag("aviso${sufijo}_$k")) {
                    Text(stringResource(R.string.res_aviso, aviso.mensaje.delMotor()).conIndices(), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(10.dp))
                }
            }
            // todo resultado, de cualquier módulo, se puede guardar como informe (SPEC §15)
            val recursos = LocalResources.current
            androidx.compose.foundation.layout.Row {
                BotonInformePdf("boton_pdf$sufijo") {
                    ConstructorInforme.construir(resultado, duracionMs, informe, TextosInforme.deRecursos(recursos), fechaInforme())
                }
                // fase 25I: copiar el resultado como LaTeX o Markdown (en la misma fila: la tarjeta no crece)
                if (resultado is Resultado.Exito) BotonCopiar(resultado.valor, sufijo)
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

/** Un dato de la rejilla de calidad: su nombre, el valor y una nota pequeña (de dónde sale). [ancho]: ocupa toda la fila. */
@Composable
internal fun Dato(
    nombre: String,
    valor: String,
    nota: String? = null,
    color: Color = Color.Unspecified,
    ancho: Boolean = false,
    etiqueta: String? = null,
    numerico: Boolean = true,
) {
    Column(
        Modifier
            // dos por fila en un móvil normal (en 320 dp, uno)
            .then(if (ancho) Modifier.fillMaxWidth() else Modifier.widthIn(min = 140.dp, max = 180.dp))
            .then(if (etiqueta != null) Modifier.testTag(etiqueta) else Modifier),
    ) {
        Text(nombre, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(valor.conIndices(), style = if (numerico) EstiloNumerico else MaterialTheme.typography.bodyMedium, color = color)
        nota?.let { Text(it.conIndices(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

internal fun EstadoResultado.textoRes(): Int = when (this) {
    EstadoResultado.CORRECTO -> R.string.res_estado_ok
    EstadoResultado.CON_AVISOS -> R.string.res_estado_avisos
    EstadoResultado.SIN_CONFIRMAR -> R.string.res_estado_dudoso
    EstadoResultado.FALLO -> R.string.res_estado_fallo
}

/** Un número de la rejilla de calidad: con 3 cifras significativas basta para un error o un residuo. */
internal fun Double.aTextoCorto(): String = conCifras(3)

internal fun OrigenError.textoRes(): Int = when (this) {
    OrigenError.DIFERENCIA_ENTRE_MALLAS -> R.string.origen_diferencia_entre_mallas
    OrigenError.DIFERENCIA_ENTRE_METODOS -> R.string.origen_diferencia_entre_metodos
    OrigenError.EMBEBIDO -> R.string.origen_embebido
    OrigenError.PASO_SUCESIVO -> R.string.origen_paso_sucesivo
    OrigenError.COTA_ENCIERRO -> R.string.origen_cota_encierro
    OrigenError.COTA_TEORICA -> R.string.origen_cota_teorica
    OrigenError.ERROR_ESTANDAR -> R.string.origen_error_estandar
    OrigenError.INTERVALO_CONFIANZA -> R.string.origen_intervalo_confianza
    OrigenError.DIFERENCIA_ENTRE_MUESTRAS -> R.string.origen_diferencia_entre_muestras
}
