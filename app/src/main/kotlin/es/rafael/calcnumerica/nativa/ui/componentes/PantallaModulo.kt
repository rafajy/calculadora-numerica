package es.rafael.calcnumerica.nativa.ui.componentes

import java.lang.System
import androidx.compose.ui.semantics.liveRegion
import es.rafael.calcnumerica.nativa.ui.theme.huecoContenido
import es.rafael.calcnumerica.nativa.ui.theme.margenContenido
import es.rafael.calcnumerica.nativa.ui.theme.formaContenido
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.collectAsState
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.dominio.tarea
import es.rafael.calcnumerica.nativa.ui.conIndices
import es.rafael.calcnumerica.nativa.ui.iconos.Iconos
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lightbulb

/** Un ejemplo de un módulo, para la fila de ejemplos: su [nombre] visible, su [etiqueta] de prueba y qué hace al tocarlo. */
class EjemploUi(val nombre: String, val etiqueta: String, val descripcion: String? = null, val alTocar: () -> Unit)

/** A partir de este ancho la pantalla del módulo se parte en dos paneles: datos a la izquierda y resultado a la derecha. */
private val ANCHO_DOS_PANELES = 600.dp

/**
 * Fase 29A: el armazón común de la pantalla de un módulo, para desplazarse lo menos posible:
 * - la cabecera de siempre (la barra de la app con la Calculadora, «Volver», el título y «Calcular»), con un botón ⓘ si hay [ayuda] (el texto de
 *   ayuda ya no ocupa el principio de la pantalla);
 * - el [formulario] y el botón Calcular (`<prefijo>_calcular`, grande y con el triángulo de «ejecutar»), con el progreso y Cancelar
 *   (`<prefijo>_progreso`, `<prefijo>_cancelar`);
 * - los [ejemplos] debajo de Calcular, plegados en una línea que se despliega al tocarla (nunca una fila que haya que deslizar, ni al principio de
 *   la pantalla); al tocar uno, los ejemplos se vuelven a plegar y la pantalla sube arriba, a lo que ha rellenado: el formulario abierto o, si
 *   estaba plegado tras calcular, su resumen con los datos del ejemplo y «Cambiar los datos» (pedido tras los lotes 5 y 6); mientras ese ejemplo
 *   no se calcule, el resultado anterior (de otros datos) no se ve y Calcular va debajo del resumen;
 * - el [resultado] (con el formulario plegado, los ejemplos van después de él: para probar otro al acabar de leerlo).
 *
 * Al llegar un resultado NUEVO pedido aquí ([claveResultado] cambia tras pulsar Calcular, o tras un ejemplo que calcula) el formulario se pliega en una línea con el [resumen] de los datos (`formulario_resumen`),
 * con un botón «Cambiar los datos» (`formulario_editar`), que lo abre para volver a editarlo: así el resultado ocupa la pantalla. No se pliega al entrar con un resultado que ya estaba (al girar el móvil
 * o al volver a la pantalla) ni cuando [abrirFormulario] (un error de entrada que hay que ver). A partir de 600 dp de ancho (horizontal y tabletas)
 * hay dos paneles y el formulario se ve siempre, pero al volver a un panel queda como estaba (plegado si lo estaba), salvo que se haya editado.
 */
@Composable
fun PantallaModulo(
    titulo: String,
    etiquetaPantalla: String,
    prefijo: String,
    textoCalcular: String,
    onVolver: () -> Unit,
    onCalcular: () -> Unit,
    calculando: Boolean,
    onCancelar: () -> Unit,
    resumen: String,
    claveResultado: Any?,
    modifier: Modifier = Modifier,
    ayuda: String? = null,
    ejemplos: List<EjemploUi> = emptyList(),
    abrirFormulario: Boolean = false,
    usaAngulos: Boolean = true,
    debajoDeCalcular: @Composable ColumnScope.() -> Unit = {},
    /** La etiqueta de prueba del botón grande (por omisión `<prefijo>_calcular`; «Dibujar» en Gráficos 3D es `td_dibujar`). */
    etiquetaCalcular: String = "${prefijo}_calcular",
    /** El texto del botón de la cabecera, si no es «Calcular» («Dibujar» en Gráficos 3D). */
    textoCabecera: String? = null,
    /**
     * Fase 30A: qué hace el módulo, en palabras de tarea. Fase 30C: por omisión, la tarea del módulo de esta pantalla ([moduloDePantalla]) con sus
     * métodos debajo; se da solo para decir otra cosa.
     */
    tarea: String? = null,
    /**
     * Fase 30A: el formulario aún está vacío: los ejemplos suben arriba, destacados («Empieza con un ejemplo»). Fase 30D: por omisión (`null`), está
     * vacío si su primer campo de texto lo está ([RegistroFormulario.primeroVacio]).
     */
    vacio: Boolean? = null,
    /**
     * Entrar con el formulario ya plegado si hay resultado ([claveResultado] no nulo): Gráficos 2D, al abrirse con una gráfica pedida desde otro
     * módulo (lo que se quiere ver es la gráfica). Solo cuenta la primera vez; después manda lo que haga quien usa la pantalla.
     */
    plegadoAlEntrar: Boolean = false,
    formulario: @Composable ColumnScope.() -> Unit,
    resultado: @Composable ColumnScope.() -> Unit,
) {
    val modulo = moduloDePantalla()
    val textoTarea = tarea ?: modulo?.let { stringResource(it.tarea) }
    val metodos = if (tarea == null) modulo?.let { stringResource(it.descripcion) } else null
    var verAyuda by rememberSaveable { mutableStateOf(false) }
    var plegado by rememberSaveable { mutableStateOf(plegadoAlEntrar) }
    // tras los lotes 5 y 6: un ejemplo tocado con el formulario plegado lo deja plegado (con sus datos en el resumen) hasta que se calcule
    var ejemploSinCalcular by rememberSaveable { mutableStateOf(false) }
    val ambito = rememberCoroutineScope()
    var ejemplosAbiertos by rememberSaveable { mutableStateOf(false) }
    // fase 29D: el último ejemplo elegido, para decir qué muestra
    var ultimoEjemplo by rememberSaveable { mutableStateOf<String?>(null) }
    val clave = claveResultado?.let { System.identityHashCode(it) } ?: 0
    var ultimaClave by rememberSaveable { mutableIntStateOf(clave) }
    // solo pliega un resultado que se ha pedido aquí (Calcular, o un ejemplo con «Rellena y calcula»): no uno que llega de otra forma
    var pedido by rememberSaveable { mutableStateOf(false) }
    // fase 29E: los últimos cálculos de este módulo (si la navegación da el registro de formularios)
    val activo = es.rafael.calcnumerica.nativa.ui.LocalFormularioActivo.current
    val historiales = activo?.historiales?.collectAsState()
    val anteriores = activo?.clave?.let { historiales?.value?.get(it) }.orEmpty()
    val resumenActual by rememberUpdatedState(resumen)
    // corrección tras la 30E: los datos con los que se abrió el módulo (para saber si aún no se han tocado)
    val resumenAlAbrir = rememberSaveable { resumen }
    val calcular: () -> Unit = {
        pedido = true
        // calculado: el ejemplo ya no está «sin calcular». Si el cálculo falla (un fallo no cambia la clave: solo los éxitos pliegan), su error
        // tiene que verse; antes la zona del resultado seguía oculta y no se enseñaba nada
        ejemploSinCalcular = false
        onCalcular()
    }
    AtajoCalcular(calcular, calculando, ejemplos, claveResultado)
    val desplazamiento = rememberScrollState()
    val desplazamientoResultado = rememberScrollState()
    // fase 30D: los campos del formulario se anotan aquí (los que el método no usa, para plegarlos; el primero, para saber si está vacío)
    val registro = remember { RegistroFormulario() }
    // lo mismo cuando calcula el propio ejemplo («Rellena y calcula»)
    LaunchedEffect(calculando) {
        if (calculando) ejemploSinCalcular = false
    }
    LaunchedEffect(clave) {
        if (clave != ultimaClave) {
            ultimaClave = clave
            if (clave != 0) ejemploSinCalcular = false
            if (clave != 0 && pedido) {
                plegado = true
                pedido = false
                activo?.anotar(resumenActual)
            }
            // al plegar, arriba del todo: el resumen y el resultado entero quedan a la vista (después de que la tarjeta se haya traído a la vista)
            if (plegado) {
                withFrameNanos { }
                withFrameNanos { }
                desplazamiento.animateScrollTo(0)
            }
        }
    }
    val acciones: @Composable RowScope.() -> Unit = {
        if (ayuda != null) {
            val descripcion = stringResource(R.string.pm_ayuda)
            IconButton(onClick = { verAyuda = !verAyuda }, modifier = Modifier.size(48.dp).semantics { contentDescription = descripcion }.testTag("boton_ayuda_pantalla")) {
                Icon(Iconos.Info, contentDescription = null, modifier = Modifier.size(22.dp))
            }
        }
    }
    Scaffold(
        modifier = modifier.testTag(etiquetaPantalla),
        topBar = { CabeceraModulo(titulo, onVolver = onVolver, onCalcular = calcular, calculando = calculando, usaAngulos = usaAngulos, acciones = acciones, textoCalcular = textoCabecera) },
    ) { relleno ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(relleno)) {
            val dosPaneles = maxWidth >= ANCHO_DOS_PANELES
            // con dos paneles el formulario se ve siempre abierto, pero [plegado] no cambia: al volver a un panel (girar otra vez el móvil) la pantalla
            // queda como estaba. Solo lo abre editarlo (un campo con el foco: también si al abrir el teclado de la app se pasa a un panel) o un ejemplo
            val cerrado = !dosPaneles && plegado && !abrirFormulario && (clave != 0 || ejemploSinCalcular)
            // el formulario plegado con los datos de un ejemplo que aún no se ha calculado: el resultado que hay es de otros datos
            val sinCalcular = cerrado && ejemploSinCalcular
            val abrir = {
                plegado = false
                ejemploSinCalcular = false
            }
            val tocarEjemplo: (EjemploUi) -> Unit = { ej ->
                // plegado tras calcular, sigue plegado: el resumen enseña los datos del ejemplo, con «Cambiar los datos»
                if (cerrado) ejemploSinCalcular = true else abrir()
                ejemplosAbiertos = false
                ultimoEjemplo = ej.etiqueta
                pedido = true // por si calcula al tocarlo (Ajustes: «Rellena y calcula»)
                ej.alTocar()
                // arriba del todo, a lo que el ejemplo ha rellenado (tocado abajo, tras el resultado, no se veía), cuando ya se ha recompuesto
                ambito.launch {
                    withFrameNanos { }
                    withFrameNanos { }
                    desplazamiento.animateScrollTo(0)
                }
            }
            val alternarEjemplos = { ejemplosAbiertos = !ejemplosAbiertos }
            // fase 30A: con el formulario vacío y sin resultado, los ejemplos van arriba y destacados (un novato no tiene que buscarlos). Corrección
            // tras la 30E: también al abrir un módulo que empieza con datos (Epidemias, Optimización…), mientras no se toquen: igual en todos
            val sinTocar = resumen == resumenAlAbrir && ultimoEjemplo == null
            val ejemplosArriba = ((vacio ?: registro.primeroVacio) || sinTocar) && clave == 0 && !cerrado && ejemplos.isNotEmpty() && !calculando
            @Composable
            fun ColumnScope.datos() {
                if (verAyuda && ayuda != null) {
                    Surface(color = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer, shape = formaContenido(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(stringResource(R.string.pm_ayuda_titulo), style = MaterialTheme.typography.titleSmall, modifier = Modifier.tituloDeCaja())
                            TextoConGlosario(ayuda, MaterialTheme.typography.bodyMedium, Modifier.testTag("ayuda_pantalla"))
                        }
                    }
                }
                // fase 30C: la tarea en palabras llanas y, debajo, los métodos (la del módulo de esta pantalla si no se da otra)
                if (!cerrado && textoTarea != null) TareaModulo(modulo, textoTarea, metodos)
                if (ejemplosArriba) FilaEjemplos(ejemplos, ejemplosAbiertos, alternarEjemplos, tocarEjemplo, ejemplos.firstOrNull { it.etiqueta == ultimoEjemplo }, destacada = true)
                if (cerrado) {
                    // plegado: solo el resumen («Calcular» sigue en la cabecera); así el resultado entero cabe sin desplazarse
                    FormularioPlegado(resumen, sinCalcular, abrir)
                    // con un ejemplo aún sin calcular, Calcular a mano, debajo de sus datos
                    if (sinCalcular && !calculando) BotonCalcular(textoCalcular, etiquetaCalcular, calcular)
                } else {
                    CompositionLocalProvider(LocalRegistroFormulario provides registro) { formulario() }
                    // fase 30D: los datos que el método no usa, todos juntos y plegados (como en Raíces)
                    OtrosDatosDelRegistro(registro)
                    BotonCalcular(textoCalcular, etiquetaCalcular, calcular, enabled = !calculando)
                }
                if (calculando) {
                    // A-017 (propuestas de A): «Calculando…» en palabras (TalkBack lo anuncia), el progreso sin porcentaje inventado y Cancelar de 48 dp
                    Text(
                        stringResource(R.string.cabecera_calculando), style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite }.testTag("${prefijo}_calculando"),
                    )
                    LinearProgressIndicator(Modifier.fillMaxWidth().testTag("${prefijo}_progreso"))
                    OutlinedButton(onClick = onCancelar, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("${prefijo}_cancelar")) { Text(stringResource(R.string.rz_cancelar)) }
                }
                if (!cerrado) debajoDeCalcular()
            }
            // una sola estructura para uno y dos paneles: los datos están siempre en el mismo sitio del árbol, así que al cambiar de disposición
            // (girar, abrir el teclado de la app en horizontal) el campo con el foco no se pierde
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(if (dosPaneles) 12.dp else 0.dp)) {
                Column(Modifier.weight(if (dosPaneles) 0.45f else 1f).fillMaxHeight().verticalScroll(desplazamiento).padding(margenContenido(12.dp)).testTag("contenido_modulo"), verticalArrangement = Arrangement.spacedBy(huecoContenido(8.dp))) {
                    // editar un campo abre el formulario para siempre (hasta el próximo resultado): así, tras girar, no se pliega lo que se está cambiando
                    // fase 30E: al plegarse o abrirse el formulario, o al entrar los campos de otro método, el cambio de tamaño se anima (breve)
                    Column(Modifier.fillMaxWidth().animateContentSize(tween(220)).onFocusChanged { if (it.hasFocus) abrir() }, verticalArrangement = Arrangement.spacedBy(huecoContenido(8.dp))) { datos() }
                    // la zona del resultado, con su etiqueta (`ResultadoEnCajasTest` exige que todo su texto vaya en una caja)
                    if (!dosPaneles && !sinCalcular) Column(Modifier.fillMaxWidth().testTag("zona_resultado"), verticalArrangement = Arrangement.spacedBy(huecoContenido(8.dp))) { resultado() }
                    // los ejemplos y los últimos cálculos, siempre al final, debajo del resultado: también con el formulario abierto para cambiar los
                    // datos (antes subían bajo Calcular, entre el formulario y el resultado anterior). Solo con el formulario vacío y sin resultado
                    // van arriba, destacados ([ejemplosArriba])
                    if (ejemplos.isNotEmpty() && !ejemplosArriba) FilaEjemplos(ejemplos, ejemplosAbiertos, alternarEjemplos, tocarEjemplo, ejemplos.firstOrNull { it.etiqueta == ultimoEjemplo })
                    if (anteriores.isNotEmpty()) FilaHistorial(anteriores) { c -> abrir(); activo?.volverA(c.datos) }
                }
                if (dosPaneles) {
                    Column(Modifier.weight(0.55f).fillMaxHeight().verticalScroll(desplazamientoResultado).padding(margenContenido(12.dp)).testTag("panel_resultado"), verticalArrangement = Arrangement.spacedBy(huecoContenido(8.dp))) {
                        Column(Modifier.fillMaxWidth().testTag("zona_resultado"), verticalArrangement = Arrangement.spacedBy(huecoContenido(8.dp))) { resultado() }
                    }
                }
            }
        }
    }
}

/**
 * Los ejemplos, plegados en una sola línea «Ejemplos para probar (N) ▾» (`seccion_ejemplos`, como los de la fase 20E): al tocarla se despliegan, en
 * tantas líneas como hagan falta (sin desplazamiento a lo ancho), y al elegir uno se vuelven a plegar. Con un solo ejemplo, la línea es el propio
 * ejemplo («Probar un ejemplo: …»): no hay nada que desplegar.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilaEjemplos(ejemplos: List<EjemploUi>, abiertos: Boolean, onAlternar: () -> Unit, alTocar: (EjemploUi) -> Unit, elegido: EjemploUi? = null, destacada: Boolean = false) {
    if (destacada && ejemplos.size > 1) {
        EjemplosDestacados(ejemplos, abiertos, onAlternar, alTocar)
        return
    }
    OutlinedCard(Modifier.fillMaxWidth().testTag("fila_ejemplos")) {
        // fase 29D: qué muestra el ejemplo elegido (una línea, bajo la cabecera)
        @Composable
        fun QueMuestra() {
            val d = elegido?.descripcion ?: return
            Text(
                stringResource(R.string.pm_que_muestra, elegido.nombre, d).conIndices(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp).testTag("ejemplo_descripcion"),
            )
        }
        val unico = ejemplos.singleOrNull()
        if (unico != null) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { alTocar(unico) }.padding(horizontal = 12.dp, vertical = 10.dp).testTag(unico.etiqueta),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Iconos.Ejecutar, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                // el «Ejemplo» de siempre (un solo ejemplo sin nombre propio): «Probar con un ejemplo»
                val texto = if (unico.nombre == stringResource(R.string.rz_ejemplo)) stringResource(R.string.pm_probar_ejemplo) else stringResource(R.string.pm_un_ejemplo, unico.nombre)
                Text(texto.conIndices(), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f).tituloDeCaja())
            }
            QueMuestra()
            return@OutlinedCard
        }
        val estado = stringResource(if (abiertos) R.string.seccion_abierta else R.string.seccion_cerrada)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onAlternar).semantics { stateDescription = estado }
                .padding(horizontal = 12.dp, vertical = 10.dp).testTag("seccion_ejemplos"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.pm_ejemplos_n, ejemplos.size), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f).tituloDeCaja())
            Text(stringResource(if (abiertos) R.string.ay_cerrar else R.string.ay_abrir), style = MaterialTheme.typography.titleMedium)
        }
        if (!abiertos) QueMuestra()
        if (abiertos) {
            FlowRow(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 8.dp).testTag("lista_ejemplos"), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (ej in ejemplos) {
                    AssistChip(onClick = { alTocar(ej) }, label = { Text(ej.nombre.conIndices(), fontSize = 14.sp, maxLines = 1) }, modifier = Modifier.heightIn(min = 48.dp).testTag(ej.etiqueta))
                }
            }
        }
    }
}

/** Cuántos ejemplos se destacan (con lo que muestran) al desplegar «Empieza con un ejemplo»; los demás van debajo, en fichas. */
private const val DESTACADOS = 3

/**
 * Fase 30A (usabilidad, U7): con el formulario vacío, los ejemplos arriba, en una línea **plegada** «Empieza con un ejemplo (N) ▾»
 * (`seccion_ejemplos`; pedido al probar la 30A: no debe salir desplegada). Al desplegarla, los [DESTACADOS] primeros con lo que muestran y los
 * demás en fichas (`lista_ejemplos`). Mismas etiquetas que la fila de siempre.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EjemplosDestacados(ejemplos: List<EjemploUi>, abiertos: Boolean, onAlternar: () -> Unit, alTocar: (EjemploUi) -> Unit) {
    val colores = MaterialTheme.colorScheme
    Surface(color = colores.secondaryContainer, contentColor = colores.onSecondaryContainer, shape = formaContenido(16.dp), modifier = Modifier.fillMaxWidth().testTag("fila_ejemplos")) {
        Column(Modifier.padding(vertical = 4.dp)) {
            val estado = stringResource(if (abiertos) R.string.seccion_abierta else R.string.seccion_cerrada)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onAlternar).semantics { stateDescription = estado }
                    .padding(horizontal = 14.dp, vertical = 8.dp).testTag("seccion_ejemplos"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Lightbulb, contentDescription = null, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.pm_empieza_ejemplo_n, ejemplos.size), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).tituloDeCaja().testTag("ejemplos_arriba"))
                Text(stringResource(if (abiertos) R.string.ay_cerrar else R.string.ay_abrir), style = MaterialTheme.typography.titleMedium)
            }
            if (abiertos) {
                for (ej in ejemplos.take(DESTACADOS)) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button) { alTocar(ej) }.padding(horizontal = 14.dp, vertical = 8.dp).testTag(ej.etiqueta),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Iconos.Ejecutar, contentDescription = null, modifier = Modifier.size(18.dp), tint = colores.primary)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(ej.nombre.conIndices(), style = MaterialTheme.typography.titleSmall)
                            ej.descripcion?.let { Text(it.replaceFirstChar { c -> c.uppercase() }.conIndices(), style = MaterialTheme.typography.bodySmall, color = colores.onSecondaryContainer.copy(alpha = 0.8f), maxLines = 2, overflow = TextOverflow.Ellipsis) }
                        }
                    }
                }
                val resto = ejemplos.drop(DESTACADOS)
                if (resto.isNotEmpty()) {
                    FlowRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).testTag("lista_ejemplos"), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (ej in resto) {
                            AssistChip(onClick = { alTocar(ej) }, label = { Text(ej.nombre.conIndices(), fontSize = 14.sp, maxLines = 1) }, modifier = Modifier.heightIn(min = 48.dp).testTag(ej.etiqueta))
                        }
                    }
                }
            }
        }
    }
}

/**
 * Fase 29E: los últimos cálculos del módulo, plegados en una línea «↺ Últimos cálculos (N) ▾» (`historial_calculos`); al desplegarla, uno por línea
 * con su resumen (`historial_k`), y al tocar uno sus datos vuelven al formulario.
 */
@Composable
private fun FilaHistorial(anteriores: List<es.rafael.calcnumerica.nativa.sesion.CalculoAnterior>, onElegir: (es.rafael.calcnumerica.nativa.sesion.CalculoAnterior) -> Unit) {
    var abierta by rememberSaveable { mutableStateOf(false) }
    val estado = stringResource(if (abierta) R.string.seccion_abierta else R.string.seccion_cerrada)
    OutlinedCard(Modifier.fillMaxWidth().testTag("historial")) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { abierta = !abierta }.semantics { stateDescription = estado }
                .padding(horizontal = 12.dp, vertical = 10.dp).testTag("historial_calculos"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.pm_historial, anteriores.size), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f).tituloDeCaja())
            Text(stringResource(if (abierta) R.string.ay_cerrar else R.string.ay_abrir), style = MaterialTheme.typography.titleMedium)
        }
        if (abierta) {
            for ((k, c) in anteriores.withIndex()) {
                Text(
                    c.resumen.conIndices(), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { abierta = false; onElegir(c) }.padding(horizontal = 12.dp, vertical = 8.dp).testTag("historial_$k"),
                )
            }
        }
    }
}

/** El botón grande de calcular (`etiqueta`): del color principal y con el triángulo de «ejecutar», que no haya duda de dónde se calcula. */
/**
 * Versión de ordenador: Intro o Ctrl+Intro pulsan Calcular en esta pantalla ([es.rafael.calcnumerica.nativa.ui.RegistroAtajos]). Intro no
 * calcula en un campo de varias líneas (allí añade una línea) ni con un botón con el foco (lo pulsa), y mientras se calcula no se vuelve a
 * empezar. En Android no hay registro y no hace nada.
 */
@Composable
private fun AtajoCalcular(calcular: () -> Unit, calculando: Boolean, ejemplos: List<EjemploUi>, claveResultado: Any?) {
    val atajos = es.rafael.calcnumerica.nativa.ui.LocalAtajos.current ?: return
    val calcularActual by rememberUpdatedState(calcular)
    val calculandoActual by rememberUpdatedState(calculando)
    val ejemplosActuales by rememberUpdatedState(ejemplos)
    val resultadoActual by rememberUpdatedState(claveResultado)
    // para la autoprueba de la versión web: el primer ejemplo y el resultado de esta pantalla
    androidx.compose.runtime.DisposableEffect(atajos) {
        val p = es.rafael.calcnumerica.nativa.ui.RegistroAtajos.Pantalla(
            primerEjemplo = { ejemplosActuales.firstOrNull()?.alTocar?.invoke() },
            resultado = { resultadoActual?.let { java.lang.System.identityHashCode(it) } ?: 0 },
            calculando = { calculandoActual },
        )
        atajos.anotarPantalla(p)
        onDispose { atajos.quitarPantalla(p) }
    }
    androidx.compose.runtime.DisposableEffect(atajos) {
        val accion = es.rafael.calcnumerica.nativa.ui.RegistroAtajos.Accion { tecla ->
            // Intro antes que el foco: solo desde un campo de una línea del formulario (el de varias líneas, o un botón, se quedan su Intro)
            if (tecla == es.rafael.calcnumerica.nativa.ui.RegistroAtajos.Tecla.INTRO_EN_CAMPO && !atajos.enCampoDeUnaLinea) return@Accion false
            if (!calculandoActual) calcularActual()
            true
        }
        atajos.anotar(accion)
        onDispose { atajos.quitar(accion) }
    }
}

@Composable
private fun BotonCalcular(texto: String, etiqueta: String, onCalcular: () -> Unit, enabled: Boolean = true) {
    Button(onClick = onCalcular, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag(etiqueta)) {
        Icon(Iconos.Ejecutar, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(texto, style = MaterialTheme.typography.titleMedium, maxLines = 1)
    }
}

/**
 * El formulario plegado: los datos con los que se calculó (o, [sinCalcular], los de un ejemplo recién tocado) y un botón bien visible, «Cambiar los
 * datos» (`formulario_editar`), que lo vuelve a abrir (tocar el recuadro entero también lo abre).
 */
@Composable
private fun FormularioPlegado(resumen: String, sinCalcular: Boolean, onAbrir: () -> Unit) {
    Surface(
        onClick = onAbrir, color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = formaContenido(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("formulario_resumen"),
    ) {
        Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(if (sinCalcular) R.string.pm_datos_sin_calcular else R.string.pm_datos), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.tituloDeCaja())
            Text(resumen.conIndices(), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            FilledTonalButton(onClick = onAbrir, modifier = Modifier.padding(top = 4.dp).heightIn(min = 48.dp).testTag("formulario_editar")) {
                Icon(Iconos.Editar, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.pm_editar))
            }
        }
    }
}

/**
 * Fase 29C: el resumen del formulario plegado («Datos del cálculo»), con las [partes] no vacías (las primeras: lo que define el problema)
 * separadas por « ; » (corrección tras la 30E: el « · » se confundía con un producto).
 */
fun resumenDe(vararg partes: String?): String = partes.mapNotNull { it?.trim()?.takeIf { p -> p.isNotEmpty() } }.joinToString(SEPARADOR_RESUMEN)

/** Lo que separa los datos del resumen: el punto y coma (un punto o un « · » se leerían como un producto). */
const val SEPARADOR_RESUMEN = "; "

/**
 * Para [resumenDe]: este valor solo si el método u operación elegidos usan su campo (corrección tras la 30E: en Series, con un límite, el resumen
 * mezclaba la función del límite con el término de la serie de antes, que seguía guardado aunque no se viera).
 */
fun String.siUsa(usa: Boolean): String? = if (usa) this else null
