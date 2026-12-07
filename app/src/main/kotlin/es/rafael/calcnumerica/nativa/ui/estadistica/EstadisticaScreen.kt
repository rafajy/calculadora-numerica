package es.rafael.calcnumerica.nativa.ui.estadistica

import es.rafael.calcnumerica.nativa.plataforma.DespachadorES
import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
import es.rafael.calcnumerica.nativa.ui.componentes.GraficaResultado
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoModulo
import es.rafael.calcnumerica.nativa.ui.componentes.EjemploUi
import es.rafael.calcnumerica.nativa.ui.componentes.PantallaModulo
import es.rafael.calcnumerica.nativa.ui.componentes.EnlaceFicha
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.stats.Contraste
import es.rafael.calcnumerica.core.stats.ContrasteRangos
import es.rafael.calcnumerica.core.stats.EstadisticoBootstrap
import es.rafael.calcnumerica.nativa.ui.LocalNivel
import es.rafael.calcnumerica.core.stats.TipoDistribucion
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.informes.DatosInforme
import es.rafael.calcnumerica.nativa.ui.Formularios
import es.rafael.calcnumerica.nativa.ui.RecordarFormulario
import es.rafael.calcnumerica.nativa.ui.aTexto
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.ParteFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoCard
import es.rafael.calcnumerica.nativa.ui.componentes.SeccionResultado
import es.rafael.calcnumerica.nativa.ui.componentes.TituloParte
import es.rafael.calcnumerica.nativa.ui.componentes.textosRecursos
import es.rafael.calcnumerica.nativa.ui.conIndices
import es.rafael.calcnumerica.nativa.ui.graficos.LinePlot
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion
import es.rafael.calcnumerica.core.common.Nivel
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import es.rafael.calcnumerica.nativa.plataforma.ArchivoNoLegible
import es.rafael.calcnumerica.nativa.plataforma.Documentos
import es.rafael.calcnumerica.nativa.plataforma.rememberAbrirDocumento
import es.rafael.calcnumerica.nativa.ui.csv.DialogoImportarCsv
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Módulo Estadística y probabilidad (fase 17C). */
@Composable
fun EstadisticaScreen(onVolver: () -> Unit, viewModel: EstadisticaViewModel = viewModelConSesion { EstadisticaViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.ESTADISTICA, viewModel, viewModel::cambiar) // vuelve tras un cierre de la app en segundo plano
    androidx.compose.runtime.LaunchedEffect(Unit) { viewModel.recibirMetodo() } // fase 29B: el método elegido en la búsqueda
    val resolver = LocalContext.current.contentResolver
    val ambito = rememberCoroutineScope()
    var csvLeido by remember { mutableStateOf<String?>(null) }
    var errorArchivo by remember { mutableStateOf<String?>(null) }
    val abrirCsv = rememberAbrirDocumento(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "application/vnd.ms-excel", "*/*")) { uri ->
        if (uri != null) {
            ambito.launch {
                try {
                    csvLeido = withContext(DespachadorES) { Documentos.leerTexto(resolver, uri) }
                    errorArchivo = null
                } catch (e: ArchivoNoLegible) {
                    errorArchivo = e.message
                }
            }
        }
    }
    csvLeido?.let { texto ->
        DialogoImportarCsv(texto = texto, sugerencia = viewModel.nombreSugerido("datos"), onGuardar = viewModel::guardarDatosImportados, onCerrar = { csvLeido = null })
    }
    EstadisticaContenido(
        onImportarCsv = abrirCsv,
        errorArchivo = errorArchivo,
        estado = estado,
        onEntrada = viewModel::cambiar,
        onDistribucion = viewModel::distribucion,
        onCalcular = viewModel::calcular,
        onCancelar = viewModel::cancelar,
        onEjemplo = viewModel::ejemploActual,
        guardar = AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable),
        onVolver = onVolver,
        onEjemploDe = { viewModel.ejemplo(it) },
    )
}

internal fun OperacionEstad.nombreRes(): Int = when (this) {
    OperacionEstad.DESCRIPTIVA -> R.string.st_op_descriptiva
    OperacionEstad.DISTRIBUCION -> R.string.st_op_distribucion
    OperacionEstad.INTERVALO_MEDIA -> R.string.st_op_intervalo_media
    OperacionEstad.INTERVALO_PROPORCION -> R.string.st_op_intervalo_proporcion
    OperacionEstad.T_UNA -> R.string.st_op_t_una
    OperacionEstad.T_DOS -> R.string.st_op_t_dos
    OperacionEstad.CHI2 -> R.string.st_op_chi2
    OperacionEstad.REGRESION -> R.string.st_op_regresion
    OperacionEstad.CORRELACION -> R.string.st_op_correlacion
    OperacionEstad.ANOVA -> R.string.st_op_anova
    OperacionEstad.MANN_WHITNEY -> R.string.st_op_mann_whitney
    OperacionEstad.WILCOXON -> R.string.st_op_wilcoxon
    OperacionEstad.BOOTSTRAP -> R.string.st_op_bootstrap
    OperacionEstad.QQ -> R.string.st_op_qq
    OperacionEstad.KRUSKAL_WALLIS -> R.string.st_op_kruskal
}

private fun OperacionEstad.ayudaRes(): Int = when (this) {
    OperacionEstad.DESCRIPTIVA -> R.string.st_ayuda_descriptiva
    OperacionEstad.DISTRIBUCION -> R.string.st_ayuda_distribucion
    OperacionEstad.INTERVALO_MEDIA -> R.string.st_ayuda_intervalo_media
    OperacionEstad.INTERVALO_PROPORCION -> R.string.st_ayuda_intervalo_proporcion
    OperacionEstad.T_UNA -> R.string.st_ayuda_t_una
    OperacionEstad.T_DOS -> R.string.st_ayuda_t_dos
    OperacionEstad.CHI2 -> R.string.st_ayuda_chi2
    OperacionEstad.REGRESION -> R.string.st_ayuda_regresion
    OperacionEstad.CORRELACION -> R.string.st_ayuda_correlacion
    OperacionEstad.ANOVA -> R.string.st_ayuda_anova
    OperacionEstad.MANN_WHITNEY -> R.string.st_ayuda_mann_whitney
    OperacionEstad.WILCOXON -> R.string.st_ayuda_wilcoxon
    OperacionEstad.BOOTSTRAP -> R.string.st_ayuda_bootstrap
    OperacionEstad.QQ -> R.string.st_ayuda_qq
    OperacionEstad.KRUSKAL_WALLIS -> R.string.st_ayuda_kruskal
}

internal fun EstadisticoBootstrap.nombreRes(): Int = when (this) {
    EstadisticoBootstrap.MEDIA -> R.string.st_est_media
    EstadisticoBootstrap.MEDIANA -> R.string.st_est_mediana
    EstadisticoBootstrap.DESVIACION -> R.string.st_est_desviacion
}

internal fun TipoDistribucion.nombreRes(): Int = when (this) {
    TipoDistribucion.NORMAL -> R.string.st_dist_normal
    TipoDistribucion.T -> R.string.st_dist_t
    TipoDistribucion.CHI2 -> R.string.st_dist_chi2
    TipoDistribucion.BINOMIAL -> R.string.st_dist_binomial
    TipoDistribucion.POISSON -> R.string.st_dist_poisson
    TipoDistribucion.UNIFORME -> R.string.st_dist_uniforme
    TipoDistribucion.EXPONENCIAL -> R.string.st_dist_exponencial
    TipoDistribucion.GAMMA -> R.string.st_dist_gamma
    TipoDistribucion.BETA -> R.string.st_dist_beta
    TipoDistribucion.F -> R.string.st_dist_f
    TipoDistribucion.LOGNORMAL -> R.string.st_dist_lognormal
    TipoDistribucion.WEIBULL -> R.string.st_dist_weibull
    TipoDistribucion.GEOMETRICA -> R.string.st_dist_geometrica
    TipoDistribucion.HIPERGEOMETRICA -> R.string.st_dist_hipergeometrica
    TipoDistribucion.BINOMIAL_NEGATIVA -> R.string.st_dist_binomial_negativa
}

/** Las etiquetas de los parámetros de cada distribución (hasta tres). */
private fun TipoDistribucion.parametros(): List<Int> = when (this) {
    TipoDistribucion.NORMAL -> listOf(R.string.st_param_mu, R.string.st_param_sigma)
    TipoDistribucion.T -> listOf(R.string.st_param_nu)
    TipoDistribucion.CHI2 -> listOf(R.string.st_param_k)
    TipoDistribucion.BINOMIAL -> listOf(R.string.st_param_n, R.string.st_param_p)
    TipoDistribucion.POISSON -> listOf(R.string.st_param_lambda)
    TipoDistribucion.UNIFORME -> listOf(R.string.st_param_minimo, R.string.st_param_maximo)
    TipoDistribucion.EXPONENCIAL -> listOf(R.string.st_param_tasa)
    TipoDistribucion.GAMMA -> listOf(R.string.st_param_forma, R.string.st_param_escala_theta)
    TipoDistribucion.BETA -> listOf(R.string.st_param_alfa, R.string.st_param_beta)
    TipoDistribucion.F -> listOf(R.string.st_param_d1, R.string.st_param_d2)
    TipoDistribucion.LOGNORMAL -> listOf(R.string.st_param_mu_log, R.string.st_param_sigma_log)
    TipoDistribucion.WEIBULL -> listOf(R.string.st_param_forma, R.string.st_param_escala_lambda)
    TipoDistribucion.GEOMETRICA -> listOf(R.string.st_param_p)
    TipoDistribucion.HIPERGEOMETRICA -> listOf(R.string.st_param_poblacion, R.string.st_param_exitos_pob, R.string.st_param_extracciones)
    TipoDistribucion.BINOMIAL_NEGATIVA -> listOf(R.string.st_param_r, R.string.st_param_p)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EstadisticaContenido(
    estado: EstadoEstad,
    onEntrada: (EntradaEstad) -> Unit,
    onDistribucion: (TipoDistribucion) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: () -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
    onImportarCsv: (() -> Unit)? = null,
    errorArchivo: String? = null,
    /** Fase 29D: los ejemplos con nombre. */
    onEjemploDe: (EjemploEstadisticaNombrado) -> Unit = {},
) {
    val e = estado.entrada
    val usa = e.operacion.campos(e.distribucion)
    val error = estado.salida as? SalidaEstad.ErrorEntrada
    @Composable
    fun campo(etiqueta: String, valor: String, tag: String, culpable: CampoEstad, ayuda: Int? = null, alCambiar: (String) -> Unit) {
        if (culpable !in usa) return
        CampoTexto(
            etiqueta = etiqueta, valor = valor, etiquetaTest = tag,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "st_error_entrada", ayuda = ayuda?.let { stringResource(it) },
            alCambiar = alCambiar,
        )
    }
    PantallaModulo(
        titulo = stringResource(R.string.st_titulo), etiquetaPantalla = "pantalla_estadistica", prefijo = "st", textoCalcular = stringResource(R.string.cabecera_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(e.datos.take(60), e.datos2.take(40), e.x, e.p), claveResultado = (estado.salida as? SalidaEstad.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null, usaAngulos = false,
        ejemplos = listOf(EjemploUi(stringResource(R.string.pm_ej_actual), "st_ejemplo", stringResource(R.string.pm_ej_actual_qm)) { onEjemplo() }) + EjemploEstadisticaNombrado.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "st_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemploDe(ej) } },
        formulario = {
            // fase 21J: dos pestañas, una variable o varias (una tabla)
            // la pestaña de varias variables es del nivel Intermedio (si ya está abierta, se sigue viendo)
            if (LocalNivel.current >= Nivel.INTERMEDIO || e.operacion.varias) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("st_pestanas")) {
                for (varias in listOf(false, true)) {
                    FilterChip(
                        selected = e.operacion.varias == varias,
                        onClick = { if (e.operacion.varias != varias) onEntrada(e.copy(operacion = OperacionEstad.entries.first { it.varias == varias })) },
                        label = { Text(stringResource(if (varias) R.string.st_pestana_varias else R.string.st_pestana_una)) },
                        modifier = Modifier.testTag(if (varias) "st_pestana_varias" else "st_pestana_una"),
                    )
                }
            }
            TituloParte(ParteFormulario.PROBLEMA)
            if (CampoEstad.TABLA in usa) {
                CampoTexto(
                    etiqueta = stringResource(R.string.st_tabla), valor = e.tabla, etiquetaTest = "st_tabla", lineas = 5,
                    mensajeError = error?.takeIf { it.campo == CampoEstad.TABLA }?.let { textoDelError(it) }, etiquetaError = "st_error_entrada",
                    ayuda = stringResource(R.string.st_tabla_ayuda), alCambiar = { onEntrada(e.copy(tabla = it)) },
                )
                if (onImportarCsv != null) {
                    OutlinedButton(onClick = onImportarCsv, modifier = Modifier.fillMaxWidth().testTag("st_importar_csv")) { Text(stringResource(R.string.st_importar_csv), maxLines = 1) }
                }
                errorArchivo?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                val etiquetaY = stringResource(when (e.operacion) { OperacionEstad.REGRESION -> R.string.st_respuesta; OperacionEstad.ANOVA -> R.string.st_valores; else -> R.string.st_columna_y })
                val etiquetaX = stringResource(if (e.operacion == OperacionEstad.REGRESION) R.string.st_predictoras else R.string.st_columna_x)
                campo(etiquetaX, e.columnasX, "st_columnas_x", CampoEstad.COLUMNAS_X, if (e.operacion == OperacionEstad.REGRESION) R.string.st_predictoras_ayuda else R.string.st_columna_ayuda) { onEntrada(e.copy(columnasX = it)) }
                campo(etiquetaY, e.columnaY, "st_columna_y", CampoEstad.COLUMNA_Y, R.string.st_columna_ayuda) { onEntrada(e.copy(columnaY = it)) }
                campo(stringResource(R.string.st_grupos), e.grupos, "st_grupos", CampoEstad.GRUPOS, R.string.st_grupos_ayuda) { onEntrada(e.copy(grupos = it)) }
            }
            if (e.operacion == OperacionEstad.DISTRIBUCION || e.operacion == OperacionEstad.QQ) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("st_distribuciones")) {
                    for (t in TipoDistribucion.entries) {
                        FilterChip(selected = e.distribucion == t, onClick = { onDistribucion(t) }, label = { Text(stringResource(t.nombreRes())) }, modifier = Modifier.testTag("st_dist_${t.name.lowercase()}"))
                    }
                }
            }
            val etiquetaDatos = stringResource(if (e.operacion == OperacionEstad.CHI2) R.string.st_observados else if (e.operacion == OperacionEstad.T_DOS) R.string.st_muestra1 else R.string.st_datos)
            campo(etiquetaDatos, e.datos, "st_datos", CampoEstad.DATOS, R.string.st_datos_ayuda) { onEntrada(e.copy(datos = it)) }
            campo(stringResource(if (e.operacion == OperacionEstad.WILCOXON) R.string.st_muestra2_pareada else R.string.st_muestra2), e.datos2, "st_datos2", CampoEstad.DATOS2) { onEntrada(e.copy(datos2 = it)) }
            campo(stringResource(R.string.st_esperados), e.esperados, "st_esperados", CampoEstad.ESPERADOS, R.string.st_esperados_ayuda) { onEntrada(e.copy(esperados = it)) }
            val ps = e.distribucion.parametros()
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) { campo(stringResource(ps[0]), e.a, "st_a", CampoEstad.A) { onEntrada(e.copy(a = it)) } }
                if (ps.size >= 2) Column(Modifier.weight(1f)) { campo(stringResource(ps[1]), e.b, "st_b", CampoEstad.B) { onEntrada(e.copy(b = it)) } }
            }
            if (ps.size >= 3) campo(stringResource(ps[2]), e.c, "st_c", CampoEstad.C) { onEntrada(e.copy(c = it)) }
            if (e.operacion == OperacionEstad.BOOTSTRAP) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("st_estadisticos")) {
                    for (est in EstadisticoBootstrap.entries) {
                        FilterChip(selected = e.estadistico == est, onClick = { onEntrada(e.copy(estadistico = est)) }, label = { Text(stringResource(est.nombreRes())) }, modifier = Modifier.testTag("st_est_${est.name.lowercase()}"))
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) { campo(stringResource(R.string.st_replicas), e.replicas, "st_replicas", CampoEstad.REPLICAS) { onEntrada(e.copy(replicas = it)) } }
                Column(Modifier.weight(1f)) { campo(stringResource(R.string.st_semilla), e.semilla, "st_semilla", CampoEstad.SEMILLA, R.string.st_semilla_ayuda) { onEntrada(e.copy(semilla = it)) } }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) { campo(stringResource(R.string.st_x), e.x, "st_x", CampoEstad.X) { onEntrada(e.copy(x = it)) } }
                Column(Modifier.weight(1f)) { campo(stringResource(R.string.st_p), e.p, "st_p", CampoEstad.P) { onEntrada(e.copy(p = it)) } }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) { campo(stringResource(R.string.st_exitos), e.exitos, "st_exitos", CampoEstad.EXITOS) { onEntrada(e.copy(exitos = it)) } }
                Column(Modifier.weight(1f)) { campo(stringResource(R.string.st_n), e.n, "st_n", CampoEstad.N) { onEntrada(e.copy(n = it)) } }
            }
            campo(stringResource(R.string.st_mu0), e.mu0, "st_mu0", CampoEstad.MU0) { onEntrada(e.copy(mu0 = it)) }
            campo(stringResource(R.string.st_nivel), e.nivel, "st_nivel", CampoEstad.NIVEL, R.string.st_nivel_ayuda) { onEntrada(e.copy(nivel = it)) }

            TituloParte(ParteFormulario.METODO)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("st_operaciones")) {
                // las operaciones de la 21K son del nivel Intermedio (la elegida se sigue viendo)
                val nivel = LocalNivel.current
                for (op in OperacionEstad.entries.filter { it.varias == e.operacion.varias && (nivel >= it.metodo.nivelMinimo || it == e.operacion) }) {
                    FilterChip(selected = e.operacion == op, onClick = { onEntrada(e.copy(operacion = op)) }, label = { Text(stringResource(op.nombreRes())) }, modifier = Modifier.testTag("st_op_${op.name.lowercase()}"))
                }
            }
            Text(stringResource(e.operacion.ayudaRes()).conIndices(), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("st_ayuda"))
            EnlaceFicha(e.operacion.metodo)
        },
        resultado = {
            (estado.salida as? SalidaEstad.Terminada)?.let { Resultados(it, guardar) }

        },
    )
}

@Composable
private fun textoDelError(e: SalidaEstad.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

@Composable
private fun Resultados(s: SalidaEstad.Terminada, guardar: AccionGuardar?) {
    val t = textosRecursos()
    val entradas = s.entrada?.let { en ->
        val usa = en.operacion.campos(en.distribucion)
        listOf(R.string.st_campo_operacion to t(en.operacion.nombreRes())) + listOfNotNull(
            if (en.operacion == OperacionEstad.DISTRIBUCION) R.string.st_campo_distribucion to t(en.distribucion.nombreRes()) else null,
        ) + CampoEstad.entries.filter { it in usa }.map { c ->
            c.nombre to when (c) {
                CampoEstad.DATOS -> en.datos; CampoEstad.DATOS2 -> en.datos2; CampoEstad.A -> en.a; CampoEstad.B -> en.b; CampoEstad.X -> en.x; CampoEstad.P -> en.p
                CampoEstad.NIVEL -> en.nivel; CampoEstad.MU0 -> en.mu0; CampoEstad.EXITOS -> en.exitos; CampoEstad.N -> en.n; CampoEstad.ESPERADOS -> en.esperados
                CampoEstad.C -> en.c; CampoEstad.REPLICAS -> en.replicas; CampoEstad.SEMILLA -> en.semilla
                CampoEstad.TABLA -> en.tabla.lineSequence().firstOrNull().orEmpty().let { if ('\n' in en.tabla) "$it…" else it }
                CampoEstad.COLUMNA_Y -> en.columnaY; CampoEstad.COLUMNAS_X -> en.columnasX; CampoEstad.GRUPOS -> en.grupos
            }
        }
    }.orEmpty()
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_st", guardar = guardar, informe = DatosInforme(R.string.mod_estadistica, entradas, s.graficos.map { it.titulo to it.escena }), graficas = s.graficos.map { g -> GraficaResultado(stringResource(g.titulo), g.etiqueta) { alto -> LinePlot(g.escena, stringResource(R.string.rz_grafica_descripcion, stringResource(g.titulo)), Modifier.testTag(g.etiqueta), alto = alto) } }, hayDetalles = true) {
        // la lectura de un contraste al 5 %, en palabras (sin ocultar que es una convención)
        // tras probar los ejemplos: la lectura, en su recuadro con título (antes, suelta)
        ((s.resultado as? Resultado.Exito<*>)?.valor as? Contraste)?.let { c ->
            SeccionResultado(stringResource(R.string.st_seccion_conclusion)) {
                Text(
                    stringResource(if (c.p < 0.05) R.string.st_conclusion_rechaza else R.string.st_conclusion_no_rechaza, c.p.aTexto()),
                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("st_conclusion"),
                )
            }
        }
        ((s.resultado as? Resultado.Exito<*>)?.valor as? ContrasteRangos)?.let { c ->
            SeccionResultado(stringResource(R.string.st_seccion_conclusion)) {
                Text(
                    stringResource(if (c.exacta) R.string.st_p_exacta_linea else R.string.st_p_aproximada_linea),
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("st_tipo_p"),
                )
                Text(
                    stringResource(if (c.p < 0.05) R.string.st_conclusion_rechaza else R.string.st_conclusion_no_rechaza, c.p.aTexto()),
                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("st_conclusion"),
                )
            }
        }
        TablasVarias((s.resultado as? Resultado.Exito<*>)?.valor)
    }
}
