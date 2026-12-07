package es.rafael.calcnumerica.nativa.ui.raices

import es.rafael.calcnumerica.core.formato.formatearEs
import es.rafael.calcnumerica.nativa.ui.componentes.SEPARADOR_RESUMEN
import es.rafael.calcnumerica.nativa.ui.componentes.aTextoCorto
import es.rafael.calcnumerica.nativa.ui.componentes.BotonAbrirEn
import es.rafael.calcnumerica.nativa.sesion.DestinoApertura
import es.rafael.calcnumerica.nativa.sesion.Apertura
import androidx.compose.runtime.LaunchedEffect
import es.rafael.calcnumerica.nativa.ui.componentes.AyudaMetodo
import es.rafael.calcnumerica.nativa.ui.componentes.ProblemaAsistente
import es.rafael.calcnumerica.nativa.ui.componentes.tituloTraza
import es.rafael.calcnumerica.nativa.ui.componentes.SeccionResultado
import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import es.rafael.calcnumerica.nativa.ui.componentes.OpcionesPlegables
import es.rafael.calcnumerica.nativa.ui.componentes.OtrosDatos
import es.rafael.calcnumerica.nativa.ui.componentes.MiniGrafica
import es.rafael.calcnumerica.nativa.ui.conIndices
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.RadioButton
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.Alignment
import es.rafael.calcnumerica.core.plot.PlotScene
import androidx.compose.runtime.produceState
import androidx.compose.material3.Surface
import androidx.compose.foundation.shape.RoundedCornerShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import es.rafael.calcnumerica.nativa.ui.componentes.ParteFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.TituloParte
import es.rafael.calcnumerica.nativa.ui.componentes.resumenOpciones
import es.rafael.calcnumerica.nativa.ui.Formularios
import es.rafael.calcnumerica.nativa.ui.RecordarFormulario
import es.rafael.calcnumerica.nativa.ui.delNivel
import es.rafael.calcnumerica.nativa.ui.paraInforme
import es.rafael.calcnumerica.nativa.ui.componentes.textosRecursos
import es.rafael.calcnumerica.nativa.informes.DatosInforme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.core.common.Area
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.ParametroId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.roots.TipoConvergencia
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoModulo
import es.rafael.calcnumerica.nativa.ui.componentes.PantallaModulo
import es.rafael.calcnumerica.nativa.ui.componentes.EjemploUi
import es.rafael.calcnumerica.nativa.ui.componentes.Loseta
import es.rafael.calcnumerica.nativa.ui.componentes.GraficaResultado
import es.rafael.calcnumerica.nativa.ui.aTexto
import es.rafael.calcnumerica.core.roots.Raiz
import es.rafael.calcnumerica.core.roots.ListaRaices
import androidx.compose.ui.res.pluralStringResource
import es.rafael.calcnumerica.nativa.ui.componentes.TablaTraza
import es.rafael.calcnumerica.nativa.ui.graficos.LinePlot
import es.rafael.calcnumerica.nativa.ui.nombreRes
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion

/** Los métodos de raíces en el orden del menú: el automático primero (es el recomendado). */
internal val METODOS_RAICES: List<MetodoId> =
    listOf(MetodoId.RAICES_AUTOMATICO, MetodoId.TODAS_LAS_RAICES) +
        MetodoId.entries.filter { it.area == Area.ROOTS && it !in setOf(MetodoId.RAICES_AUTOMATICO, MetodoId.TODAS_LAS_RAICES, MetodoId.COMPARACION_RAICES, MetodoId.REGIONES_ATRACCION, MetodoId.SENSIBILIDAD_RAIZ) }

/** Módulo Raíces de f(x) = 0 (SPEC §4). */
@Composable
fun RaicesScreen(onVolver: () -> Unit, onLaboratorio: (() -> Unit)? = {}, viewModel: RaicesViewModel = viewModelConSesion { RaicesViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.RAICES, viewModel, viewModel::cambiar) // vuelve tras un cierre de la app en segundo plano
    androidx.compose.runtime.LaunchedEffect(Unit) { viewModel.recibirMetodo() } // fase 29B: el método elegido en la búsqueda
    LaunchedEffect(Unit) { viewModel.recibirApertura() } // fase 28G: lo que otro módulo dejó con «Abrir en…»
    RaicesContenido(
        estado = estado,
        onEntrada = viewModel::cambiar,
        onCalcular = viewModel::calcular,
        onCancelar = viewModel::cancelar,
        onEjemplo = { viewModel.ejemplo(EjemploRaices.CUBICA) },
        guardar = AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable),
        onVolver = onVolver,
        onLaboratorio = onLaboratorio,
        asistente = viewModel::problemaAsistente,
        onEjemploDe = viewModel::ejemplo,
        vistaPrevia = viewModel::preparaVista,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RaicesContenido(
    estado: EstadoRaices,
    onEntrada: (EntradaRaices) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: () -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
    /** Fase 21L: el problema escrito, para el asistente «¿qué método uso?» (`null`: sin asistente). */
    asistente: (() -> ProblemaAsistente)? = null,
    /** `null`: el nivel del proyecto no llega al laboratorio (Avanzado) y su botón no se muestra. */
    onLaboratorio: (() -> Unit)? = {},
    /** Fase 29A: los ejemplos con nombre (el clásico, [EjemploRaices.CUBICA], va por [onEjemplo]). */
    onEjemploDe: (EjemploRaices) -> Unit = {},
    /** Fase 30A: prepara la minigráfica de f(x) de unos datos (`null`: sin minigráfica). */
    vistaPrevia: ((EntradaRaices) -> (() -> PlotScene)?)? = null,
) {
    val e = estado.entrada
    val usa = e.metodo.parametros
    val error = (estado.salida as? SalidaRaices.ErrorEntrada)
    val terminada = estado.salida as? SalidaRaices.Terminada
    val ejemplos = EjemploRaices.entries.map { ej ->
        if (ej == EjemploRaices.CUBICA) EjemploUi(stringResource(ej.nombre), "rz_ejemplo", stringResource(ej.queMuestra)) { onEjemplo() }
        else EjemploUi(stringResource(ej.nombre), "rz_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemploDe(ej) }
    }
    PantallaModulo(
        titulo = stringResource(R.string.rz_titulo), etiquetaPantalla = "pantalla_raices", prefijo = "rz", textoCalcular = stringResource(R.string.rz_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenRaices(e), claveResultado = terminada?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, ejemplos = ejemplos, abrirFormulario = error != null,
        vacio = e.funcion.isBlank() && estado.salida == SalidaRaices.Nada,
        debajoDeCalcular = {
            if (onLaboratorio != null) OutlinedButton(onClick = onLaboratorio, modifier = Modifier.fillMaxWidth().testTag("rz_laboratorio")) { Text(stringResource(R.string.rz_laboratorio), maxLines = 2) }
        },
        formulario = {
            TituloParte(ParteFormulario.PROBLEMA)
            Campo(
                etiqueta = stringResource(if (e.metodo == MetodoId.PUNTO_FIJO) R.string.rz_funcion_g else R.string.rz_funcion),
                valor = e.funcion, etiquetaTest = "rz_funcion", error = error?.takeIf { it.campo == CampoRaices.FUNCION },
                ayuda = stringResource(R.string.rz_funcion_ayuda),
            ) { onEntrada(e.copy(funcion = it)) }
            if (vistaPrevia != null) MiniGrafica(stringResource(R.string.rz_minigrafica), "rz_minigrafica", e.funcion, e.a, e.b, e.x0, e.metodo, e.buscar) { vistaPrevia(e) }
            TituloParte(ParteFormulario.METODO)
            SelectorMetodo(e.metodo) { onEntrada(e.copy(metodo = it)) }
            // fase 30A: «Cómo funciona», la idea del método con su dibujo; A-008: en el mismo bloque que las otras ayudas
            AyudaMetodo(e.metodo, asistente, comoFunciona = false, otra = { EnlaceComoFunciona(e.metodo) }) { onEntrada(e.copy(metodo = it)) }
            if (e.metodo == MetodoId.RAICES_AUTOMATICO) {
                Text(stringResource(R.string.rz_ayuda_automatico), style = MaterialTheme.typography.bodySmall)
                // fase 30D (U3): la alternativa se elige, no se adivina
                ElegirBusqueda(e.buscarEfectivo()) { onEntrada(e.copy(buscar = it)) }
            }
            if (e.metodo == MetodoId.PUNTO_FIJO) Text(stringResource(R.string.rz_ayuda_punto_fijo), style = MaterialTheme.typography.bodySmall)
            if (e.metodo == MetodoId.TODAS_LAS_RAICES) Text(stringResource(R.string.rz_ayuda_todas), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("rz_ayuda_todas"))

            // fase 30A (usabilidad): a la vista, solo los datos que usa el método; los demás, plegados en «Otros datos de otros métodos (N)»
            val (usados, otros) = camposOpcionalesRaices(e)
            CamposOpcionales(usados, e, error, true, onEntrada)
            if (ParametroId.DERIVADA in usa || ParametroId.SEGUNDA_DERIVADA in usa) {
                es.rafael.calcnumerica.nativa.ui.componentes.SelectorDerivada(e.derivadaAutomatica, { onEntrada(e.copy(derivadaAutomatica = it)) })
            }
            OtrosDatos(otros.size) { CamposOpcionales(otros, e, error, false, onEntrada) }
            val resumen = resumenOpciones(stringResource(R.string.rz_tol_abs) to e.tolAbs, stringResource(R.string.rz_tol_rel) to e.tolRel, stringResource(R.string.rz_max_iter) to e.maxIter)
            OpcionesPlegables(resumen, abrir = error?.campo in setOf(CampoRaices.TOL_ABS, CampoRaices.TOL_REL, CampoRaices.MAX_ITER)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Campo(stringResource(R.string.rz_tol_abs), e.tolAbs, "rz_tol_abs", Modifier.weight(1f), error = error?.takeIf { it.campo == CampoRaices.TOL_ABS }) { onEntrada(e.copy(tolAbs = it)) }
                    Campo(stringResource(R.string.rz_tol_rel), e.tolRel, "rz_tol_rel", Modifier.weight(1f), error = error?.takeIf { it.campo == CampoRaices.TOL_REL }) { onEntrada(e.copy(tolRel = it)) }
                }
                Campo(stringResource(R.string.rz_max_iter), e.maxIter, "rz_max_iter", error = error?.takeIf { it.campo == CampoRaices.MAX_ITER }) { onEntrada(e.copy(maxIter = it)) }
            }
        },
        resultado = { terminada?.let { Resultados(it, guardar) } },
    )
}

/**
 * Fase 30D (usabilidad, U3): «Buscar la raíz: ◉ entre dos valores (a y b) ○ cerca de un valor (x₀)» en el método automático (`rz_buscar_entre`,
 * `rz_buscar_cerca`). Lo elegido decide qué datos se ven y se usan; el otro queda en «Otros datos», con su valor.
 */
@Composable
private fun ElegirBusqueda(actual: BuscarRaiz, onElegir: (BuscarRaiz) -> Unit) {
    Column(Modifier.fillMaxWidth().selectableGroup()) {
        Text(stringResource(R.string.rz_buscar_titulo), style = MaterialTheme.typography.labelLarge)
        for ((opcion, texto) in listOf(BuscarRaiz.ENTRE to R.string.rz_buscar_entre, BuscarRaiz.CERCA to R.string.rz_buscar_cerca)) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected = actual == opcion, role = Role.RadioButton) { onElegir(opcion) }
                    .testTag("rz_buscar_${opcion.name.lowercase()}"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = actual == opcion, onClick = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(texto).conIndices(), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** El resumen del formulario plegado: la función, el método y los datos que ese método usa. */
@Composable
private fun resumenRaices(e: EntradaRaices): String {
    val usa = e.usa()
    return listOfNotNull(
        e.funcion.takeIf { it.isNotBlank() }?.let { (if (e.metodo == MetodoId.PUNTO_FIJO) "g(x) = " else "f(x) = ") + it },
        stringResource(e.metodo.nombreRes()),
        if (ParametroId.INTERVALO in usa && (e.a.isNotBlank() || e.b.isNotBlank())) "[${e.a}, ${e.b}]" else null,
        if (ParametroId.PUNTO_INICIAL in usa && e.x0.isNotBlank()) "x₀ = ${e.x0}" else null,
        if (ParametroId.SEGUNDO_PUNTO in usa && e.x1.isNotBlank()) "x₁ = ${e.x1}" else null,
    ).joinToString(SEPARADOR_RESUMEN)
}

@Composable
private fun Resultados(s: SalidaRaices.Terminada, guardar: AccionGuardar?) {
    val todas = s.metodo == MetodoId.TODAS_LAS_RAICES
    val ordenTexto = s.orden?.let { o -> stringResource(R.string.rz_orden, o.orden.formatoOrden(), stringResource(tipoOrden(o.tipo))) }
    val graficos = listOfNotNull(s.graficoResiduo?.let { R.string.rz_grafica_residuo to it }, s.graficoFuncion?.let { (if (todas) R.string.rz_grafica_todas else R.string.rz_grafica_funcion) to it })
    val informe = DatosInforme(R.string.mod_raices, s.entrada?.paraInforme(textosRecursos()).orEmpty(), graficos, listOfNotNull(ordenTexto))
    val exito = s.resultado as? Resultado.Exito
    // la frase que dice qué significa el resultado (se añade a lo de siempre: no sustituye nada)
    val interpretacion = when (val v = exito?.valor) {
        is Raiz -> {
            val error = exito.errorEstimado?.absoluto
            val cifras = es.rafael.calcnumerica.nativa.dominio.CifrasFiables.cuantas(v.x, error) // fase 30A: la misma cuenta que el gris de la cifra
            // pedido al probar la 30A: la raíz completa, su error estimado (±) y la tolerancia pedida, con palabras; el gris no basta
            val base = stringResource(R.string.rz_interp_raiz, "= " + v.x.aTexto(), kotlin.math.abs(v.fx).aTexto())
            val tol = s.entrada?.let { en ->
                if (en.tolAbs.trim() == en.tolRel.trim()) en.tolAbs.trim() else stringResource(R.string.rz_interp_tol_ambas, en.tolAbs.trim(), en.tolRel.trim())
            }
            val precision = when {
                error != null && tol != null -> stringResource(R.string.rz_interp_precision, error.aTextoCorto(), tol)
                error != null -> stringResource(R.string.rz_interp_precision_sin_tol, error.aTextoCorto())
                tol != null -> stringResource(R.string.rz_interp_tolerancia, tol)
                else -> null
            }
            listOfNotNull(base, precision, cifras?.let { stringResource(R.string.rz_interp_cifras, it.toString()) }).joinToString(" ")
        }
        is ListaRaices -> pluralStringResource(R.plurals.rz_interp_todas, v.raices.size, v.raices.size, v.a.aTexto(), v.b.aTexto()) +
            if (v.descartadas.isNotEmpty()) " " + pluralStringResource(R.plurals.rz_interp_descartadas, v.descartadas.size, v.descartadas.size) else ""
        else -> null
    }
    val losetas = listOfNotNull(
        s.orden?.let { o -> Loseta(stringResource(R.string.rz_orden_nombre), "p ≈ ${o.orden.formatoOrden()} (${stringResource(tipoOrden(o.tipo))})", etiqueta = "rz_orden", ancha = true) },
    )
    val graficas = buildList {
        // fase 30E (U9): la gráfica intuitiva primero (la función con la raíz); el residuo, después
        s.graficoFuncion?.let { esc ->
            val t = stringResource(if (todas) R.string.rz_grafica_todas else R.string.rz_grafica_funcion)
            add(GraficaResultado(t, "rz_grafica_funcion") { alto -> LinePlot(esc, stringResource(R.string.rz_grafica_descripcion, t), Modifier.testTag("rz_grafica_funcion"), alto = alto) })
        }
        s.graficoResiduo?.let { esc ->
            val t = stringResource(R.string.rz_grafica_residuo)
            add(GraficaResultado(t, "rz_grafica_residuo") { alto -> LinePlot(esc, stringResource(R.string.rz_grafica_descripcion, t), Modifier.testTag("rz_grafica_residuo"), alto = alto) })
        }
    }
    val traza = s.resultado.traza?.takeIf { it.filas.isNotEmpty() }
    val sinGrafica = !todas && s.graficoResiduo == null && exito != null
    ResultadoModulo(
        s.resultado, s.duracionMs, sufijo = "_rz", interpretacion = interpretacion, losetas = losetas, graficas = graficas, guardar = guardar, informe = informe,
        hayDetalles = traza != null || sinGrafica,
        // fase 30F: el paso a paso genérico solo en «todas las raíces», que no tiene el dibujado de la 30A
        pasoAPaso = todas,
        acciones = {
            // fase 28G: la función a Gráficos o a Integrales, con el intervalo de búsqueda
            s.entrada?.takeIf { it.funcion.isNotBlank() }?.let { en ->
                BotonAbrirEn(Apertura.Funcion(en.funcion, en.a.ifBlank { null }, en.b.ifBlank { null }), listOf(DestinoApertura.GRAFICOS, DestinoApertura.INTEGRALES), sufijo = "_rz", compacto = true)
            }
        },
    ) {
        // fase 30A (decisión 9a): cada iteración contada en palabras y dibujada (plegado al empezar)
        traza?.takeIf { !todas }?.let { t ->
            SeccionResultado(stringResource(R.string.rz_paso_a_paso, t.filas.size), Modifier.testTag("rz_seccion_pasos"), abiertaAlEmpezar = false) {
                PasoAPasoRaices(s.metodo, t, s.graficoFuncion, exito?.criterioParada?.descripcion?.let { d -> d.replaceFirstChar { c -> c.lowercase() }.trimEnd('.') })
            }
        }
        traza?.let { t ->
            SeccionResultado(tituloTraza(t.filas.size, raices = todas)) {
                TablaTraza(t)
                if (todas) Text(stringResource(R.string.rz_tipo_leyenda), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("rz_tipo_leyenda"))
            }
        }
        if (sinGrafica) Text(stringResource(R.string.rz_sin_grafica), style = MaterialTheme.typography.bodySmall)
    }
}

/** El nombre del tipo de convergencia observado. */
private fun tipoOrden(t: TipoConvergencia?): Int = when (t) {
    TipoConvergencia.LINEAL -> R.string.rz_orden_lineal
    TipoConvergencia.SUPERLINEAL -> R.string.rz_orden_superlineal
    TipoConvergencia.CUADRATICA -> R.string.rz_orden_cuadratica
    TipoConvergencia.CUBICA_O_MAS -> R.string.rz_orden_cubica
    else -> R.string.rz_orden_no_converge
}

/** El orden p con dos decimales y coma. */
internal fun Double?.formatoOrden(): String = if (this == null) "?" else "%.2f".formatearEs(this)

@Composable
private fun SelectorMetodo(metodo: MetodoId, onElegir: (MetodoId) -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    Column {
        OutlinedButton(onClick = { abierto = true }, modifier = Modifier.fillMaxWidth().testTag("rz_metodo")) { Text(stringResource(metodo.nombreRes()) + "  ▾", maxLines = 1) }
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            for (m in METODOS_RAICES.delNivel()) {
                DropdownMenuItem(
                    text = { Text(stringResource(m.nombreRes())) },
                    onClick = {
                        abierto = false
                        onElegir(m)
                    },
                    modifier = Modifier.testTag("rz_metodo_${m.name.lowercase()}"),
                )
            }
        }
    }
}

/**
 * Fase 30A: los datos opcionales [campos] del formulario, en su orden y por parejas (a y b; x₀ y x₁), activos si el método los usa ([usados]) o
 * desactivados con su «no se usa» y su porqué si van en «Otros datos».
 */
@Composable
private fun CamposOpcionales(campos: Set<CampoRaices>, e: EntradaRaices, error: SalidaRaices.ErrorEntrada?, usados: Boolean, onEntrada: (EntradaRaices) -> Unit) {
    val err = { c: CampoRaices -> error?.takeIf { it.campo == c } }
    @Composable
    fun uno(c: CampoRaices, m: Modifier) = when (c) {
        CampoRaices.A -> Campo(stringResource(R.string.rz_a), e.a, "rz_a", m, habilitado = usados, motivoNo = R.string.rz_no_intervalo, error = err(c)) { onEntrada(e.copy(a = it)) }
        CampoRaices.B -> Campo(stringResource(R.string.rz_b), e.b, "rz_b", m, habilitado = usados, motivoNo = R.string.rz_no_intervalo, error = err(c)) { onEntrada(e.copy(b = it)) }
        CampoRaices.X0 -> Campo(stringResource(R.string.rz_x0), e.x0, "rz_x0", m, habilitado = usados, motivoNo = R.string.rz_no_x0, error = err(c)) { onEntrada(e.copy(x0 = it)) }
        CampoRaices.X1 -> Campo(stringResource(R.string.rz_x1), e.x1, "rz_x1", m, habilitado = usados, motivoNo = R.string.rz_no_x1, error = err(c)) { onEntrada(e.copy(x1 = it)) }
        CampoRaices.DERIVADA -> Campo(stringResource(R.string.rz_derivada), e.derivada, "rz_derivada", m, habilitado = usados, motivoNo = R.string.rz_no_derivada, error = err(c)) { onEntrada(e.copy(derivada = it)) }
        CampoRaices.SEGUNDA -> Campo(stringResource(R.string.rz_segunda), e.segunda, "rz_segunda", m, habilitado = usados, motivoNo = R.string.rz_no_segunda, error = err(c)) { onEntrada(e.copy(segunda = it)) }
        CampoRaices.MULTIPLICIDAD -> Campo(stringResource(R.string.rz_multiplicidad), e.multiplicidad, "rz_multiplicidad", m, habilitado = usados, motivoNo = R.string.rz_no_multiplicidad, error = err(c)) { onEntrada(e.copy(multiplicidad = it)) }
        else -> Unit
    }
    for (pareja in listOf(listOf(CampoRaices.A, CampoRaices.B), listOf(CampoRaices.X0, CampoRaices.X1), listOf(CampoRaices.DERIVADA), listOf(CampoRaices.SEGUNDA), listOf(CampoRaices.MULTIPLICIDAD))) {
        val aqui = pareja.filter { it in campos }
        when (aqui.size) {
            0 -> Unit
            1 -> uno(aqui[0], Modifier.fillMaxWidth())
            else -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (c in aqui) uno(c, Modifier.weight(1f)) }
        }
    }
}

/** Un campo del formulario de Raíces: [CampoTexto] con el error de entrada que le toque. */
@Composable
private fun Campo(
    etiqueta: String,
    valor: String,
    etiquetaTest: String,
    modifier: Modifier = Modifier,
    habilitado: Boolean = true,
    motivoNo: Int? = null,
    error: SalidaRaices.ErrorEntrada? = null,
    ayuda: String? = null,
    alCambiar: (String) -> Unit,
) {
    CampoTexto(etiqueta, valor, etiquetaTest, modifier, habilitado, motivoNo?.let { stringResource(it) }, error?.let { textoDelError(it) }, "rz_error_entrada", ayuda, alCambiar = alCambiar)
}

@Composable
private fun textoDelError(e: SalidaRaices.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}
