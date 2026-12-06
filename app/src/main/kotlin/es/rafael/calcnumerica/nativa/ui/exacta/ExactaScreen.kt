package es.rafael.calcnumerica.nativa.ui.exacta

import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
import es.rafael.calcnumerica.nativa.ui.componentes.EjemploUi
import es.rafael.calcnumerica.nativa.ui.componentes.PantallaModulo
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.linalg.MatrizRacional
import es.rafael.calcnumerica.core.linalg.Racional
import es.rafael.calcnumerica.core.linalg.Reduccion
import es.rafael.calcnumerica.core.linalg.TipoSistema
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.informes.InformeExacta
import es.rafael.calcnumerica.nativa.informes.TextosInforme
import es.rafael.calcnumerica.nativa.ui.Formularios
import es.rafael.calcnumerica.nativa.ui.RecordarFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.BotonInformePdf
import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.AccionesResultado
import es.rafael.calcnumerica.nativa.informes.ResumenResultado
import es.rafael.calcnumerica.nativa.informes.TablaResumen
import es.rafael.calcnumerica.nativa.informes.paresDeFrases
import es.rafael.calcnumerica.nativa.ui.componentes.ParteFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.SeccionResultado
import es.rafael.calcnumerica.nativa.ui.componentes.TituloParte
import es.rafael.calcnumerica.nativa.ui.componentes.fechaInforme
import es.rafael.calcnumerica.nativa.ui.conIndices
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion

/** Módulo «Álgebra exacta» (fase 21H). */
@Composable
fun ExactaScreen(onVolver: () -> Unit, viewModel: ExactaViewModel = viewModelConSesion { ExactaViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.ALGEBRA_EXACTA, viewModel, viewModel::cambiar)
    ExactaContenido(
        estado, viewModel.matricesGuardadas, viewModel::cambiar, viewModel::calcular, viewModel::cancelar, viewModel::ejemploActual, viewModel::irAPaso,
        AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable), onVolver,
        onEjemploDe = { viewModel.ejemplo(it) },
    )
}

private fun OperacionExacta.nombreRes(): Int = when (this) {
    OperacionExacta.ESCALONADA -> R.string.ex_op_escalonada
    OperacionExacta.ESPACIOS -> R.string.ex_op_espacios
    OperacionExacta.INVERSA -> R.string.ex_op_inversa
    OperacionExacta.SISTEMA -> R.string.ex_op_sistema
    OperacionExacta.GRAM_SCHMIDT -> R.string.ex_op_gram_schmidt
}

private fun OperacionExacta.ayudaRes(): Int = when (this) {
    OperacionExacta.ESCALONADA -> R.string.ex_ayuda_escalonada
    OperacionExacta.ESPACIOS -> R.string.ex_ayuda_espacios
    OperacionExacta.INVERSA -> R.string.ex_ayuda_inversa
    OperacionExacta.SISTEMA -> R.string.ex_ayuda_sistema
    OperacionExacta.GRAM_SCHMIDT -> R.string.ex_ayuda_gram_schmidt
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExactaContenido(
    estado: EstadoExacta,
    matrices: List<String>,
    onEntrada: (EntradaExacta) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: () -> Unit,
    onPaso: (Int) -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
    /** Fase 29D: los ejemplos con nombre. */
    onEjemploDe: (EjemploExactaNombrado) -> Unit = {},
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaExacta.ErrorEntrada
    PantallaModulo(
        titulo = stringResource(R.string.mod_algebra_exacta), etiquetaPantalla = "pantalla_exacta", prefijo = "ex", textoCalcular = stringResource(R.string.cabecera_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(e.a, e.b), claveResultado = estado.salida.takeIf { it !is SalidaExacta.Nada && it !is SalidaExacta.ErrorEntrada && it !is SalidaExacta.Interrumpido },
        modifier = modifier, abrirFormulario = error != null, usaAngulos = false,
        ejemplos = listOf(EjemploUi(stringResource(R.string.pm_ej_actual), "ex_ejemplo", stringResource(R.string.pm_ej_actual_qm)) { onEjemplo() }) + EjemploExactaNombrado.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "ex_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemploDe(ej) } },
        formulario = {
            TituloParte(ParteFormulario.METODO)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("ex_operaciones")) {
                for (op in OperacionExacta.entries) {
                    FilterChip(e.operacion == op, { onEntrada(e.copy(operacion = op)) }, label = { Text(stringResource(op.nombreRes()), maxLines = 1) }, modifier = Modifier.testTag("ex_op_${op.name.lowercase()}"))
                }
            }
            Text(stringResource(e.operacion.ayudaRes()).conIndices(), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ex_ayuda"))
            TituloParte(ParteFormulario.PROBLEMA)
            for (c in e.campos()) {
                CampoTexto(
                    etiqueta = stringResource(c.nombre), valor = e.valor(c), etiquetaTest = "ex_${c.name.lowercase()}",
                    mensajeError = error?.takeIf { it.campo == c }?.let { textoDelError(it) }, etiquetaError = "ex_error_entrada",
                    ayuda = stringResource(if (c == CampoExacta.A) R.string.ex_ayuda_a else R.string.ex_ayuda_b), lineas = if (c == CampoExacta.A) 4 else 1,
                    alCambiar = { onEntrada(e.con(c, it)) },
                )
            }
            if (matrices.isNotEmpty()) {
                Text(stringResource(R.string.ex_guardadas), style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("ex_guardadas")) {
                    for (n in matrices) AssistChip({ onEntrada(e.copy(a = n)) }, label = { Text(n) }, modifier = Modifier.testTag("ex_guardada_$n"))
                }
            }
            if (e.operacion != OperacionExacta.GRAM_SCHMIDT) {
                FilterChip(e.pasos, { onEntrada(e.copy(pasos = !e.pasos)) }, label = { Text(stringResource(R.string.ex_con_pasos)) }, modifier = Modifier.testTag("ex_con_pasos"))
            }
        },
        resultado = {
            Resultado(estado, onPaso, guardar)

        },
    )
}

@Composable
private fun textoDelError(e: SalidaExacta.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

/** Una matriz de fracciones en columnas alineadas, desplazable de lado. */
@Composable
private fun Matriz(m: MatrizRacional, etiqueta: String) {
    SelectionContainer {
        Column(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag(etiqueta)) {
            for (i in 0 until m.filas) Row {
                for (j in 0 until m.columnas) {
                    Text(InterpreteExacta.numero(m[i, j]), style = EstiloNumerico.copy(fontSize = 13.sp), textAlign = TextAlign.End, maxLines = 1, modifier = Modifier.widthIn(min = 56.dp).padding(horizontal = 6.dp, vertical = 2.dp))
                }
            }
        }
    }
}

private fun vector(v: List<Racional>) = v.joinToString("; ", "(", ")") { InterpreteExacta.numero(it) }

@Composable
private fun Linea(texto: String, etiqueta: String) {
    // con conIndices: ᵀ (‖QᵀQ − I‖) no existe en las fuentes del móvil
    SelectionContainer(Modifier.fillMaxWidth()) { Text(texto.conIndices(), style = EstiloNumerico, modifier = Modifier.testTag(etiqueta)) }
}

/** Las líneas del resultado (también para el PDF). */
@Composable
private fun resumen(s: SalidaExacta): List<String> = when (s) {
    is SalidaExacta.Escalonada -> listOf(stringResource(R.string.ex_rango, s.r.rango), stringResource(R.string.ex_pivotes, s.r.pivotes.joinToString(", ") { (it + 1).toString() }))
    is SalidaExacta.EspaciosA -> buildList {
        add(stringResource(R.string.ex_rango, s.e.rango))
        add(if (s.e.nucleo.isEmpty()) stringResource(R.string.ex_nucleo_cero) else stringResource(R.string.ex_nucleo, s.e.nucleo.joinToString(", ") { vector(it) }))
        add(stringResource(R.string.ex_imagen, s.e.imagen.joinToString(", ") { vector(it) }))
    }
    is SalidaExacta.Inversa -> if (s.inversa == null) listOf(stringResource(R.string.ex_singular, s.r.rango)) else listOf(stringResource(R.string.ex_invertible))
    is SalidaExacta.Sistema -> when (s.s.tipo) {
        TipoSistema.INCOMPATIBLE -> listOf(stringResource(R.string.ex_incompatible))
        TipoSistema.COMPATIBLE_DETERMINADO -> listOf(stringResource(R.string.ex_determinado), "x = " + vector(s.s.particular!!))
        TipoSistema.COMPATIBLE_INDETERMINADO -> listOf(
            stringResource(R.string.ex_indeterminado, s.s.parametros.size),
            "x = " + vector(s.s.particular!!) + s.s.parametros.mapIndexed { k, v -> " + t${k + 1}·" + vector(v) }.joinToString(""),
            stringResource(R.string.ex_libres, s.s.libres.joinToString(", ") { "x${it + 1}" }),
        )
    }
    else -> emptyList()
}

@Composable
private fun Resultado(estado: EstadoExacta, onPaso: (Int) -> Unit, guardar: AccionGuardar?) {
    val s = estado.salida
    when (s) {
        SalidaExacta.Nada, is SalidaExacta.ErrorEntrada -> return
        is SalidaExacta.Interrumpido -> { Text(s.mensaje, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("ex_interrumpido")); return }
        is SalidaExacta.GramSchmidt -> SeccionResultado(stringResource(R.string.ex_resultado)) {
            Linea(stringResource(R.string.ex_perdida_clasico, "%.3e".format(java.util.Locale.ROOT, s.clasico.perdida)), "ex_clasico")
            Linea(stringResource(R.string.ex_perdida_modificado, "%.3e".format(java.util.Locale.ROOT, s.modificado.perdida)), "ex_modificado")
            Text(stringResource(R.string.ex_nota_gram_schmidt), style = MaterialTheme.typography.bodySmall)
        }
        else -> {
            val lineas = resumen(s)
            SeccionResultado(stringResource(R.string.ex_resultado)) {
                for ((k, l) in lineas.withIndex()) Linea(l, "ex_resumen_$k")
                when (s) {
                    is SalidaExacta.Escalonada -> Matriz(s.r.escalonada, "ex_escalonada")
                    is SalidaExacta.Inversa -> s.inversa?.let { Matriz(it, "ex_inversa") }
                    else -> Unit
                }
            }
            InterpreteExacta.reduccion(s)?.let { r -> if (r.pasos.isNotEmpty()) Pasos(r, estado.paso, onPaso) }
        }
    }
    // rft 3: las mismas acciones que los demás módulos (Guardar, Copiar, Informe PDF y CSV); con pasos, el informe lleva cada matriz
    val recursos = LocalResources.current
    val res = stringResource(R.string.ex_resultado)
    val lineas = if (s is SalidaExacta.GramSchmidt) listOf(
        stringResource(R.string.ex_perdida_clasico, "%.3e".format(java.util.Locale.ROOT, s.clasico.perdida)),
        stringResource(R.string.ex_perdida_modificado, "%.3e".format(java.util.Locale.ROOT, s.modificado.perdida)),
    ) else resumen(s)
    val matriz = when (s) { is SalidaExacta.Escalonada -> s.r.escalonada; is SalidaExacta.Inversa -> s.inversa; else -> null }
    val tablas = listOfNotNull(matriz?.let { m -> TablaResumen(res, (1..m.columnas).map { "c$it" }, (0 until m.filas).map { i -> m.fila(i).map(InterpreteExacta::numero) }) })
    val r = InterpreteExacta.reduccion(s)?.takeIf { it.pasos.isNotEmpty() }
    AccionesResultado(
        ResumenResultado(stringResource(R.string.mod_algebra_exacta), lineas = paresDeFrases(lineas, res), tablas = tablas), "_ex", guardar, InterpreteExacta.comoValor(s),
        informe = r?.let { red -> { InformeExacta.modelo(red, lineas, TextosInforme.deRecursos(recursos), fechaInforme()) } },
    )
}

/** Los pasos navegables: |◀ ◀ ▶ ▶|, la operación y la matriz que deja. */
@Composable
private fun Pasos(r: Reduccion, paso: Int, onPaso: (Int) -> Unit) {
    SeccionResultado(stringResource(R.string.ex_pasos_n, r.pasos.size)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            TextButton({ onPaso(0) }, enabled = paso > 0, modifier = Modifier.testTag("ex_primero")) { Text(stringResource(R.string.ex_primero)) }
            TextButton({ onPaso(paso - 1) }, enabled = paso > 0, modifier = Modifier.testTag("ex_anterior")) { Text(stringResource(R.string.ex_anterior)) }
            Text(stringResource(R.string.ex_paso_de, paso, r.pasos.size), style = MaterialTheme.typography.labelLarge, modifier = Modifier.testTag("ex_paso_actual"))
            TextButton({ onPaso(paso + 1) }, enabled = paso < r.pasos.size, modifier = Modifier.testTag("ex_siguiente")) { Text(stringResource(R.string.ex_siguiente)) }
            TextButton({ onPaso(r.pasos.size) }, enabled = paso < r.pasos.size, modifier = Modifier.testTag("ex_ultimo")) { Text(stringResource(R.string.ex_ultimo)) }
        }
        Linea(if (paso == 0) stringResource(R.string.ex_paso_inicial) else InterpreteExacta.texto(r.pasos[paso - 1].operacion), "ex_operacion")
        Matriz(if (paso == 0) r.original else r.pasos[paso - 1].matriz, "ex_matriz_paso")
        // rft 3: el informe con los pasos, en la franja de acciones común (Informe PDF)
    }
}
