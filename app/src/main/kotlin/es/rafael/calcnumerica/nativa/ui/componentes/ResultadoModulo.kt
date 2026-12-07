package es.rafael.calcnumerica.nativa.ui.componentes

import java.lang.System
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.runtime.key
import es.rafael.calcnumerica.nativa.datos.EstiloInterfaz
import es.rafael.calcnumerica.nativa.ui.theme.LocalEstiloInterfaz
import es.rafael.calcnumerica.nativa.ui.theme.rellenoContenido
import es.rafael.calcnumerica.nativa.ui.theme.huecoContenido
import es.rafael.calcnumerica.nativa.ui.theme.formaContenido
import es.rafael.calcnumerica.nativa.ui.cuantosNumeros
import es.rafael.calcnumerica.nativa.ui.comoTextoCompacto
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.outlined.Save
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Alignment
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.csv.CsvEscritor
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.dominio.Comprobado
import es.rafael.calcnumerica.nativa.dominio.Tolerancias
import es.rafael.calcnumerica.nativa.dominio.toleranciaCompacta
import es.rafael.calcnumerica.nativa.informes.ConstructorInforme
import es.rafael.calcnumerica.nativa.informes.DatosInforme
import es.rafael.calcnumerica.nativa.informes.TextosInforme
import es.rafael.calcnumerica.nativa.ui.comoTexto
import es.rafael.calcnumerica.nativa.ui.comoTextoResumido
import es.rafael.calcnumerica.nativa.ui.conDecimales
import es.rafael.calcnumerica.nativa.ui.conIndices
import es.rafael.calcnumerica.nativa.ui.exactoComoTexto
import es.rafael.calcnumerica.nativa.ui.nombreRes
import es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico
import es.rafael.calcnumerica.nativa.ui.theme.EstiloCifra
import es.rafael.calcnumerica.nativa.ui.LocalAjustesApp
import es.rafael.calcnumerica.nativa.dominio.FormatoActual
import es.rafael.calcnumerica.nativa.datos.CifrasResultado
import es.rafael.calcnumerica.nativa.dominio.CifrasFiables
import es.rafael.calcnumerica.nativa.dominio.ExplicacionError
import es.rafael.calcnumerica.nativa.dominio.Exponente
import es.rafael.calcnumerica.nativa.dominio.FormatoNumeros
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import es.rafael.calcnumerica.nativa.ui.theme.coloresApp
import es.rafael.calcnumerica.nativa.ui.delMotor

/**
 * Una cifra secundaria del resultado (fase 29A), en su loseta: el [nombre] pequeño, el [valor] grande, su [unidad] y una [nota] (de dónde sale o con
 * qué se compara). [etiqueta]: la etiqueta de prueba del valor. [ancha]: ocupa toda la fila (un vector, una frase).
 */
data class Loseta(
    val nombre: String,
    val valor: String,
    val unidad: String? = null,
    val nota: String? = null,
    val etiqueta: String? = null,
    val ancha: Boolean = false,
    /** Corrección tras la 30E: si [valor] es la forma compacta de una lista larga, la lista entera (a un toque, «Ver la lista completa»). */
    val completo: String? = null,
    /** Cuántos números tiene la lista entera ([completo]). */
    val cuantos: Int = 0,
)

/** Una gráfica del carrusel: su [titulo], la [etiqueta] de prueba de la pestaña (`pestana_<etiqueta>`) y su [contenido], que recibe el alto. */
class GraficaResultado(val titulo: String, val etiqueta: String, val contenido: @Composable (alto: androidx.compose.ui.unit.Dp) -> Unit)

/**
 * Propuestas A-009 a A-012 (agente A): el orden de lectura es ahora la cifra principal y, justo debajo, el veredicto (A-009); las métricas (error
 * estimado, tolerancia, iteraciones y tiempo) en una rejilla (A-010); la interpretación con las demás salidas, plegada en el estilo Atlas (A-011);
 * los avisos; y las acciones adelantadas, antes que las gráficas salvo que la salida principal no sea un número o [graficaPrincipal] (A-012). Con
 * «Lectura fácil», el orden de la fase 30G (cifra, frase y veredicto; lo demás, con las métricas, en «Más datos del resultado»).
 *
 * Antes (fase 29A), en el orden de lectura acordado contigo:
 * 1. la cifra principal (la salida [principal]), destacada, con su valor exacto si lo tiene;
 * 2. la [interpretacion], una frase que dice qué significa (se AÑADE: no sustituye nada);
 * 3. las demás salidas y las [losetas] del módulo, en una rejilla de 2 columnas (3 a partir de 480 dp);
 * 4. el veredicto, en una banda de color con su resumen, que se despliega en «¿Cuánto me fío?» (error, residuo, comprobación, iteraciones,
 *    criterio, tiempo y la comparación con el valor exacto);
 * 5. las [graficas], en carrusel; 6. los [detalles] del módulo (tablas, leyendas); 7. los avisos; 8. la barra de acciones (guardar, CSV, PDF,
 *    copiar y las [acciones] del módulo, como «Abrir en…»).
 *
 * Un fallo NO tiene resultado: encabeza la tarjeta el error y, aparte, la mejor aproximación, que dice que no lo es. Conserva las etiquetas de
 * prueba de [ResultadoCard] (`tarjeta_resultado`, `texto_valor`, `estado_resultado`, `texto_error`, `aviso_k`, `boton_pdf`…).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ResultadoModulo(
    resultado: Resultado<ConSalidas>,
    duracionMs: Long?,
    sufijo: String,
    modifier: Modifier = Modifier,
    principal: Int = 0,
    interpretacion: String? = null,
    losetas: List<Loseta> = emptyList(),
    graficas: List<GraficaResultado> = emptyList(),
    guardar: AccionGuardar? = null,
    informe: DatosInforme? = null,
    resumirMatrices: Boolean = false,
    resumirVectores: Boolean = false,
    /** ¿Hay [detalles]? (para el índice del resultado). */
    hayDetalles: Boolean = false,
    /** Etiquetas de prueba propias de algunas salidas (por su índice), en lugar de `texto_valor<sufijo>_k`. */
    etiquetasSalidas: Map<Int, String> = emptyMap(),
    /** Etiqueta de prueba de la interpretación (por omisión `interpretacion<sufijo>`). */
    etiquetaInterpretacion: String? = null,
    acciones: @Composable RowScope.() -> Unit = {},
    /**
     * Fase 29C: lo que el módulo escribe del resultado con sus propios textos (una frase, un veredicto propio, una fórmula), dentro de la tarjeta
     * tras la cifra principal y la interpretación (o tras el error).
     */
    explicacion: (@Composable ColumnScope.() -> Unit)? = null,
    /** Fase 30F: «Paso a paso» de los métodos iterativos con plantilla en su ficha ([PasoAPasoResultado]); Raíces lo quita (tiene el suyo). */
    pasoAPaso: Boolean = true,
    /**
     * A-012: las gráficas son la salida principal y van antes que las acciones. Por omisión (`null`), cuando la salida principal no es un número
     * (EDO: un estado; una función tabulada…).
     */
    graficaPrincipal: Boolean? = null,
    detalles: @Composable ColumnScope.() -> Unit = {},
) {
    val colores = MaterialTheme.colorScheme
    val traer = remember { BringIntoViewRequester() }
    val aGraficas = remember { BringIntoViewRequester() }
    val aDetalles = remember { BringIntoViewRequester() }
    val aCalidad = remember { BringIntoViewRequester() }
    var ultimoMostrado by rememberSaveable { mutableIntStateOf(0) }
    var calidadAbierta by rememberSaveable { mutableStateOf(false) }
    // el enlace «Tablas y detalles» solo si los detalles muestran algo (pueden depender del resultado)
    var detallesConAlgo by remember { mutableStateOf(false) }
    var saltarACalidad by remember { mutableIntStateOf(0) }
    val clave = System.identityHashCode(resultado)
    // como la tarjeta de siempre: un resultado NUEVO se trae a la vista (no al girar el móvil ni al volver a la pantalla)
    LaunchedEffect(clave) {
        if (ultimoMostrado != clave) {
            ultimoMostrado = clave
            withFrameNanos { }
            traer.bringIntoView()
        }
    }
    LaunchedEffect(saltarACalidad) {
        if (saltarACalidad > 0) {
            withFrameNanos { }
            aCalidad.bringIntoView()
        }
    }
    val exito = resultado as? Resultado.Exito
    val salidas = exito?.valor?.salidas().orEmpty()
    fun textoDe(v: Valor): String = when {
        resumirVectores -> v.comoTextoResumido()
        else -> v.comoTexto()
    }
    // fase 30G: «Lectura fácil»: en la tarjeta, solo la cifra, la frase y el veredicto; lo demás, plegado en «Más datos del resultado»
    val facil = LocalAjustesApp.current.lecturaFacil
    val todas = if (exito == null) losetas else salidas.withIndex().filter { it.index != principal }.map { (k, s) ->
        val v = s.valor
        // corrección tras la 30E: una lista larga (vector o matriz) sale compacta, con la completa a un toque
        val compacto = if (resumirMatrices && v is Valor.Matriz) null else v.comoTextoCompacto()
        val texto = if (resumirMatrices && v is Valor.Matriz) stringResource(R.string.res_matriz_resumen, v.filas, v.columnas) else compacto ?: textoDe(v)
        Loseta(
            s.nombre, texto, etiqueta = etiquetasSalidas[k] ?: "texto_valor${sufijo}_$k", ancha = v !is Valor.Escalar && v !is Valor.Complejo,
            completo = compacto?.let { v.comoTexto() }, cuantos = v.cuantosNumeros(),
        )
    } + losetas
    val atlas = LocalEstiloInterfaz.current == EstiloInterfaz.ATLAS
    val metricas = exito?.let { metricasDe(it, duracionMs, sufijo) }.orEmpty()
    val valorPrincipal = salidas.getOrNull(principal)?.valor
    val graficasPrimero = graficaPrincipal ?: (valorPrincipal != null && valorPrincipal !is Valor.Escalar && valorPrincipal !is Valor.Complejo)
    val frase = exito?.let { interpretacion ?: fraseDePrecision(it, valorPrincipal) }
    @Composable
    fun Frase() {
        // la frase que lo explica, en su recuadro de color (se distingue de las fichas de datos); fase 30C: si el módulo no da la suya, la de
        // precisión (error estimado, tolerancia y cifras fiables), para que se diga en todos con su valor
        frase?.let {
            Surface(color = colores.primaryContainer, contentColor = colores.onPrimaryContainer, shape = formaContenido(10.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(stringResource(R.string.res_frase_titulo), style = MaterialTheme.typography.labelLarge, modifier = Modifier.tituloDeCaja())
                    TextoConGlosario(it, MaterialTheme.typography.bodyLarge, Modifier.testTag(etiquetaInterpretacion ?: "interpretacion$sufijo"))
                }
            }
        }
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(huecoContenido(10.dp))) {
        // fase 30E: cada resultado nuevo aparece con un fundido breve
        val aparicion = remember(clave) { Animatable(0f) }
        LaunchedEffect(clave) { aparicion.animateTo(1f, tween(250)) }
        Card(
            modifier = Modifier.fillMaxWidth().graphicsLayer { alpha = aparicion.value }.bringIntoViewRequester(traer).testTag("tarjeta_resultado$sufijo"),
            colors = CardDefaults.cardColors(containerColor = if (exito == null) colores.errorContainer else colores.surfaceContainerLow),
        ) {
            Column(Modifier.padding(rellenoContenido(12.dp)), verticalArrangement = Arrangement.spacedBy(huecoContenido(10.dp))) {
                // todo recuadro dice qué tiene dentro (2026-12-06, tras ver la tarjeta de Determinante sin título)
                Text(
                    stringResource(if (exito != null) R.string.res_titulo_resultado else R.string.res_titulo_fallo), style = MaterialTheme.typography.titleSmall,
                    color = if (exito != null) colores.onSurfaceVariant else colores.onErrorContainer, modifier = Modifier.tituloDeCaja().testTag("titulo_resultado$sufijo"),
                )
                when (resultado) {
                    is Resultado.Exito -> {
                        salidas.getOrNull(principal)?.let { s ->
                            val compacto = if (resumirMatrices && s.valor is Valor.Matriz) null else s.valor.comoTextoCompacto()
                            CifraPrincipal(
                                s.nombre,
                                if (resumirMatrices && s.valor is Valor.Matriz) stringResource(R.string.res_matriz_resumen, (s.valor as Valor.Matriz).filas, (s.valor as Valor.Matriz).columnas) else compacto ?: textoDe(s.valor),
                                s.valor, sufijo, resultado.errorEstimado?.absoluto, listaCompleta = compacto?.let { s.valor.comoTexto() },
                            )
                        }
                        // fase 30G: con «Lectura fácil», cifra, frase y veredicto, en ese orden
                        if (facil) Frase()
                    }
                    is Resultado.Fallo -> {
                        // fase 30A (decisión 17): en tres partes; «qué ha pasado» es el mensaje del motor de siempre
                        val tresPartes = ExplicacionError.de(resultado.error)
                        Text(stringResource(R.string.err_que_paso), style = MaterialTheme.typography.labelLarge, color = colores.onErrorContainer.copy(alpha = 0.8f))
                        Text(resultado.error.mensaje.delMotor().conIndices(), style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("texto_error$sufijo"))
                        Text(stringResource(R.string.err_por_que), style = MaterialTheme.typography.labelLarge, color = colores.onErrorContainer.copy(alpha = 0.8f))
                        TextoConGlosario(stringResource(tresPartes.porque), MaterialTheme.typography.bodyMedium, Modifier.testTag("error_porque$sufijo"))
                        Text(stringResource(R.string.err_que_hacer), style = MaterialTheme.typography.labelLarge, color = colores.onErrorContainer.copy(alpha = 0.8f))
                        TextoConGlosario(stringResource(tresPartes.hacer), MaterialTheme.typography.bodyMedium, Modifier.testTag("error_hacer$sufijo"))
                        resultado.mejorParcial?.let { parcial ->
                            Surface(color = colores.surface, shape = formaContenido(8.dp), modifier = Modifier.fillMaxWidth().testTag("parcial$sufijo")) {
                                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(stringResource(R.string.res_parcial_titulo), style = MaterialTheme.typography.labelMedium, color = colores.error, modifier = Modifier.tituloDeCaja())
                                    Text((if (resumirVectores) parcial.comoTextoResumido() else parcial.comoTexto()).conIndices(), style = EstiloNumerico)
                                }
                            }
                        }
                        explicacion?.let { Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp), content = it) }
                        if (losetas.isNotEmpty()) Losetas(losetas, sufijo)
                    }
                }
                // A-009: el veredicto, justo después de la cifra (con métricas en la rejilla, su resumen no las repite)
                Box(Modifier.bringIntoViewRequester(aCalidad)) {
                    BandaVeredicto(resultado, duracionMs, sufijo, calidadAbierta, sinMetricas = metricas.isNotEmpty() && !facil) { calidadAbierta = it }
                }
                if (exito != null && !facil) {
                    // A-010: las métricas, en su rejilla
                    if (metricas.isNotEmpty()) Metricas(metricas, sufijo)
                    // A-011: la interpretación y las demás salidas; en Atlas, plegadas tras cada cálculo (un toque las abre)
                    val hayInterpretacion = frase != null || explicacion != null || todas.isNotEmpty()
                    @Composable
                    fun Interpretacion() {
                        Frase()
                        explicacion?.let { Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp), content = it) }
                        if (todas.isNotEmpty()) Losetas(todas, sufijo)
                    }
                    if (hayInterpretacion && atlas) {
                        key(clave) {
                            SeccionResultado(stringResource(R.string.res_interpretacion_precision), Modifier.testTag("interpretacion_precision$sufijo"), abiertaAlEmpezar = false) { Interpretacion() }
                        }
                    } else if (hayInterpretacion) {
                        Interpretacion()
                    }
                }
            }
        }
        AvisosResultado(resultado, sufijo)
        @Composable
        fun Graficas() {
            if (graficas.isNotEmpty()) Box(Modifier.bringIntoViewRequester(aGraficas)) { CarruselGraficas(graficas, sufijo, clave) }
        }
        @Composable
        fun Detalles() {
            if (pasoAPaso && exito != null) PasoAPasoResultado(exito, sufijo)
            if (hayDetalles) Column(Modifier.fillMaxWidth().onSizeChanged { detallesConAlgo = it.height > 0 }.bringIntoViewRequester(aDetalles), verticalArrangement = Arrangement.spacedBy(8.dp), content = detalles)
        }
        if (facil && exito != null) {
            SeccionResultado(stringResource(R.string.res_mas_datos), Modifier.testTag("mas_datos$sufijo"), abiertaAlEmpezar = false) {
                if (metricas.isNotEmpty()) Metricas(metricas, sufijo)
                explicacion?.let { Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp), content = it) }
                if (todas.isNotEmpty()) Losetas(todas, sufijo)
                Graficas()
                Detalles()
            }
            BarraAcciones(resultado, duracionMs, sufijo, guardar, informe, acciones)
        } else {
            // A-012: las acciones adelantadas; la gráfica antes, solo si es la salida principal
            if (graficasPrimero) Graficas()
            BarraAcciones(resultado, duracionMs, sufijo, guardar, informe, acciones)
            // el índice (A-009: ya no antes de la cifra): solo si hay algo más abajo
            if (!facil && (graficas.isNotEmpty() || (hayDetalles && detallesConAlgo))) {
                Row(Modifier.fillMaxWidth().testTag("indice_resultado$sufijo"), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (graficas.isNotEmpty()) EnlaceIndice(R.string.res_indice_graficas, "indice_graficas$sufijo") { aGraficas.bringIntoView() }
                    if (hayDetalles && detallesConAlgo) EnlaceIndice(R.string.res_indice_detalles, "indice_detalles$sufijo") { aDetalles.bringIntoView() }
                    EnlaceIndice(R.string.res_indice_calidad, "indice_calidad$sufijo") {
                        calidadAbierta = true
                        saltarACalidad++
                    }
                }
            }
            if (!graficasPrimero) Graficas()
            Detalles()
        }
    }
}

/** A-010: una métrica del cálculo, para la rejilla: su [nombre], su [valor], su [etiqueta] de prueba y su nombre para TalkBack. */
private class Metrica(val nombre: String, val valor: String, val etiqueta: String, val accesible: String = nombre)

/**
 * A-010: las métricas de un resultado aproximado: error estimado, tolerancia (absoluta y relativa, cada una con su nombre), iteraciones y tiempo,
 * las que haya. Sin error estimado ni tolerancia (métodos directos o exactos, estadística) no hay rejilla: no se inventan métricas.
 */
@Composable
private fun metricasDe(r: Resultado.Exito<ConSalidas>, duracionMs: Long?, sufijo: String): List<Metrica> {
    val error = r.errorEstimado?.absoluto?.takeIf { it.isFinite() }
    val tol = Tolerancias.de(r.criterioParada)
    fun Double.texto() = toleranciaCompacta(aTextoCorto())
    val tolerancia = tol?.let { t ->
        when {
            t.absoluta != null && t.relativa != null && t.absoluta == t.relativa -> Metrica(stringResource(R.string.res_metrica_tolerancia), t.absoluta.texto(), "metrica_tolerancia$sufijo")
            t.absoluta != null && t.relativa != null -> Metrica(
                stringResource(R.string.res_metrica_tolerancias), "${t.absoluta.texto()} / ${t.relativa.texto()}", "metrica_tolerancia$sufijo", stringResource(R.string.res_metrica_tolerancias_accesible),
            )
            t.absoluta != null -> Metrica(stringResource(R.string.res_metrica_tol_abs), t.absoluta.texto(), "metrica_tolerancia$sufijo")
            t.relativa != null -> Metrica(stringResource(R.string.res_metrica_tol_rel), t.relativa.texto(), "metrica_tolerancia$sufijo")
            else -> null
        }
    }
    if (error == null && tolerancia == null) return emptyList()
    return listOfNotNull(
        error?.let { Metrica(stringResource(R.string.res_dato_error), stringResource(R.string.res_metrica_error_valor, it.aTextoCorto()), "metrica_error$sufijo") },
        tolerancia,
        Metrica(stringResource(R.string.res_metrica_iteraciones), r.iteraciones.toString(), "metrica_iteraciones$sufijo"),
        duracionMs?.let { Metrica(stringResource(R.string.res_dato_tiempo), stringResource(R.string.res_tiempo_valor, (it / 1000.0).conDecimales(2)), "metrica_tiempo$sufijo") },
    )
}

/**
 * A-010: las métricas en dos columnas de igual ancho (una, si no caben), con contorno; cada celda es un nodo para TalkBack. En filas con pesos
 * iguales (no en un FlowRow: dos mitades exactas pueden no caber por el redondeo a píxeles y bajar de línea).
 */
@Composable
private fun Metricas(metricas: List<Metrica>, sufijo: String) {
    BoxWithConstraints(Modifier.fillMaxWidth().testTag("metricas$sufijo")) {
        val hueco = huecoContenido(8.dp)
        val columnas = if (maxWidth >= ANCHO_DOS_COLUMNAS_METRICAS) 2 else 1
        Column(verticalArrangement = Arrangement.spacedBy(hueco)) {
            for (fila in metricas.chunked(columnas)) {
                Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(hueco)) {
                    for (m in fila) {
                        val descripcion = stringResource(R.string.res_metrica_accesible, m.accesible, m.valor)
                        Surface(
                            color = MaterialTheme.colorScheme.surface, shape = formaContenido(10.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.weight(1f).fillMaxHeight().semantics(mergeDescendants = true) { contentDescription = descripcion }.testTag(m.etiqueta),
                        ) {
                            Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(m.nombre, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.tituloDeCaja())
                                Text(m.valor.conIndices(), style = MaterialTheme.typography.titleMedium.merge(EstiloCifra))
                            }
                        }
                    }
                    // rft 2: sin hueco de relleno; una métrica sola en su fila la ocupa entera
                }
            }
        }
    }
}

/** A-010: con menos ancho que esto (320 dp con la interfaz al 130 %), las métricas van en una columna. */
private val ANCHO_DOS_COLUMNAS_METRICAS = 240.dp

@Composable
private fun EnlaceIndice(texto: Int, etiqueta: String, alTocar: suspend () -> Unit) {
    var pedir by remember { mutableIntStateOf(0) }
    LaunchedEffect(pedir) { if (pedir > 0) alTocar() }
    TextButton(onClick = { pedir++ }, modifier = Modifier.heightIn(min = 48.dp).testTag(etiqueta)) { Text(stringResource(texto), fontSize = 14.sp) }
}

/**
 * La cifra principal, en un recuadro del color primario: su nombre (si hay varias salidas), el valor grande y el exacto si lo hay. Fase 30A: en
 * Inter con cifras tabulares y, según Ajustes, con las cifras que el [error] estimado no avala en gris u ocultas tras «+N cifras»
 * ([CifrasFiables]); el texto que se lee, se copia o se guarda es siempre el completo.
 */
@Composable
private fun CifraPrincipal(nombre: String?, texto: String, v: Valor, sufijo: String, error: Double? = null, listaCompleta: String? = null) {
    val colores = MaterialTheme.colorScheme
    val numero = v is Valor.Escalar || v is Valor.Complejo
    val modo = LocalAjustesApp.current.cifrasResultado
    // con «Exponentes: potencia de 10» se convierte el texto entero antes de partirlo, así el exponente queda en la cola
    val completo = if (FormatoActual.formato.exponente == Exponente.POTENCIA) FormatoNumeros.conPotencias(texto) else texto
    val partes = (v as? Valor.Escalar)?.let { CifrasFiables.cuantas(it.valor, error) }?.takeIf { modo != CifrasResultado.TODAS_IGUALES }
        ?.let { CifrasFiables.partir(completo, it) }?.takeIf { it.dudosa.isNotEmpty() }
    var verTodas by rememberSaveable { mutableStateOf(false) }
    Surface(color = colores.primaryContainer, contentColor = colores.onPrimaryContainer, shape = formaContenido(12.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            // el título del recuadro: el nombre de la salida (antes solo con varias salidas)
            Text((nombre?.takeIf { it.isNotBlank() } ?: stringResource(R.string.res_valor_principal)).conIndices(), style = MaterialTheme.typography.labelLarge, modifier = Modifier.tituloDeCaja())
            val estilo = if (numero) MaterialTheme.typography.headlineMedium.merge(EstiloCifra) else MaterialTheme.typography.bodyMedium.merge(EstiloNumerico)
            if (partes == null && listaCompleta != null) {
                // corrección tras la 30E: una lista larga, compacta; la completa, a un toque
                var entera by rememberSaveable { mutableStateOf(false) }
                Text((if (entera) listaCompleta else texto).conIndices(), style = estilo, modifier = Modifier.testTag("texto_valor$sufijo"))
                BotonListaCompleta(entera, v.cuantosNumeros(), "lista_completa$sufijo") { entera = !entera }
            } else if (partes == null) {
                Text(texto.conIndices(), style = estilo, modifier = Modifier.testTag("texto_valor$sufijo"))
            } else {
                val gris = SpanStyle(color = LocalContentColor.current.copy(alpha = 0.42f))
                val ocultar = modo == CifrasResultado.SOLO_FIABLES && !verTodas
                val dibujo = buildAnnotatedString {
                    append(partes.fiable.conIndices())
                    if (ocultar) withStyle(gris) { append("…") } else withStyle(gris) { append(partes.dudosa.conIndices()) }
                    append(partes.cola.conIndices())
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // TalkBack y las pruebas leen el número completo aunque se vea recortado
                    Text(dibujo, style = estilo, modifier = Modifier.weight(1f, fill = false).semantics { text = AnnotatedString(completo) }.testTag("texto_valor$sufijo"))
                    if (modo == CifrasResultado.SOLO_FIABLES) {
                        TextButton(onClick = { verTodas = !verTodas }, modifier = Modifier.heightIn(min = 48.dp).testTag("cifras_mas$sufijo")) {
                            Text(if (verTodas) stringResource(R.string.res_cifras_menos) else pluralStringResource(R.plurals.res_cifras_mas, partes.dudosasCifras, partes.dudosasCifras))
                        }
                    }
                }
                if (modo == CifrasResultado.DUDOSAS_EN_GRIS) {
                    Text(stringResource(R.string.res_cifras_gris), style = MaterialTheme.typography.labelSmall, color = LocalContentColor.current.copy(alpha = 0.7f), modifier = Modifier.testTag("cifras_nota$sufijo"))
                }
            }
            v.exactoComoTexto()?.let { Text(stringResource(R.string.res_exacto, it).conIndices(), style = EstiloNumerico, modifier = Modifier.testTag("texto_exacto$sufijo")) }
        }
    }
}

/**
 * Las losetas en una rejilla de 2 columnas (3 a partir de 480 dp de ancho); las anchas ocupan la fila entera. Las de cada fila se reparten el
 * ancho, así que una loseta sola en su fila (la última de un número impar) también la ocupa entera, nunca a media anchura (rft.txt, 2026-12-05).
 */
@Composable
fun Losetas(losetas: List<Loseta>, sufijo: String = "") {
    BoxWithConstraints(Modifier.fillMaxWidth().testTag("losetas$sufijo")) {
        val columnas = if (maxWidth >= 480.dp) 3 else 2
        val hueco = huecoContenido(8.dp)
        Column(verticalArrangement = Arrangement.spacedBy(hueco)) {
            for (fila in filasDeLosetas(losetas, columnas)) {
                Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(hueco)) {
                    for (l in fila) LosetaUi(l, Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
    }
}

/** Las filas de la rejilla de losetas: hasta [columnas] por fila, en orden; una loseta ancha va sola en la suya. */
internal fun filasDeLosetas(losetas: List<Loseta>, columnas: Int): List<List<Loseta>> {
    val filas = mutableListOf<List<Loseta>>()
    var actual = mutableListOf<Loseta>()
    for (l in losetas) {
        val ancha = l.esAncha()
        if (ancha || actual.size == columnas) { if (actual.isNotEmpty()) filas += actual; actual = mutableListOf() }
        if (ancha) filas += listOf(l) else actual += l
    }
    if (actual.isNotEmpty()) filas += actual
    return filas
}

/** A-014: con más caracteres que esto (o varias líneas, como una matriz), el valor no cabe en media fila y la loseta va a lo ancho. */
internal const val CARACTERES_LOSETA_ESTRECHA = 22

/** ¿Va la loseta sola en su fila? Si se pidió ([Loseta.ancha]) o si su valor es largo o tiene varias líneas (A-014: valores largos a lo ancho). */
internal fun Loseta.esAncha(): Boolean = ancha || '\n' in valor || (valor.length + (unidad?.length ?: 0)) > CARACTERES_LOSETA_ESTRECHA

/** Una loseta: nombre, valor (con «Ver la lista completa» si es larga) y nota, en un solo nodo para TalkBack. */
@Composable
private fun LosetaUi(l: Loseta, modifier: Modifier) {
    var entera by rememberSaveable(l.etiqueta, l.completo) { mutableStateOf(false) }
    // la loseta entera es un nodo (nombre, valor y nota juntos): TalkBack la lee de una vez y su etiqueta de prueba la abarca
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHighest, shape = formaContenido(10.dp),
        modifier = modifier.semantics(mergeDescendants = true) {}.then(if (l.etiqueta != null) Modifier.testTag(l.etiqueta) else Modifier),
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(l.nombre.conIndices(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.tituloDeCaja())
            val valor = if (entera && l.completo != null) l.completo else l.valor
            // fase 30A: Inter con cifras tabulares; A-014: una matriz (varias líneas), en monoespaciada para que sus columnas queden alineadas
            val estilo = if ('\n' in valor) MaterialTheme.typography.bodyMedium.merge(EstiloNumerico) else MaterialTheme.typography.titleMedium.merge(EstiloCifra)
            Text((valor + (l.unidad?.let { " $it" } ?: "")).conIndices(), style = estilo)
            if (l.completo != null) BotonListaCompleta(entera, l.cuantos, "${l.etiqueta ?: "loseta"}_completa") { entera = !entera }
            l.nota?.let { Text(it.conIndices(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

/**
 * El veredicto, después del resultado: una banda del color del estado (verde: correcto; ámbar: con avisos; terciario: sin confirmar; rojo: fallo)
 * con una línea de resumen (método, comprobación, error e iteraciones). Al tocarla se abre «¿Cuánto me fío?» con todos los datos de calidad.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BandaVeredicto(resultado: Resultado<ConSalidas>, duracionMs: Long?, sufijo: String, abierta: Boolean, sinMetricas: Boolean = false, onAbrir: (Boolean) -> Unit) {
    val estado = estadoDe(resultado)
    val app = MaterialTheme.coloresApp
    val colores = MaterialTheme.colorScheme
    val (fondo, texto) = when (estado) {
        EstadoResultado.CORRECTO -> app.contenedorExito to app.enContenedorExito
        EstadoResultado.CON_AVISOS -> app.contenedorAviso to app.enContenedorAviso
        EstadoResultado.SIN_CONFIRMAR -> colores.tertiaryContainer to colores.onTertiaryContainer
        EstadoResultado.FALLO -> colores.surface to colores.error
    }
    val exito = resultado as? Resultado.Exito
    val resumen = buildList {
        exito?.metodo?.let { add(stringResource(it.nombreRes())) }
        // fase 30C: cómo se comprobó, sin jerga, con el nombre técnico entre paréntesis
        exito?.comprobacion?.let { val forma = Comprobado.de(it.metodo); add(stringResource(if (it.superada) forma.si else forma.no, it.metodo.delMotor())) }
        // A-010: el error, las iteraciones y el tiempo ya están en la rejilla de métricas ([sinMetricas])
        if (!sinMetricas) exito?.errorEstimado?.absoluto?.let { add(stringResource(R.string.res_veredicto_error, it.aTextoCorto())) }
        if (resultado.avisos.isNotEmpty()) add(stringResource(R.string.res_veredicto_avisos, resultado.avisos.size))
        if (!sinMetricas) add(stringResource(R.string.res_veredicto_iteraciones, resultado.iteraciones))
        if (!sinMetricas) duracionMs?.let { add(stringResource(R.string.res_tiempo_valor, (it / 1000.0).conDecimales(2))) }
    }.joinToString(" · ")
    // toda la banda se toca para abrir o cerrar (sin fusionar sus textos en un botón: el estado y el resumen siguen siendo textos aparte),
    // y para TalkBack y las pruebas hay además un botón «Detalles» explícito
    Surface(color = fondo, contentColor = texto, shape = formaContenido(10.dp), modifier = Modifier.fillMaxWidth().testTag("banda_veredicto$sufijo")) {
        Column(
            Modifier.pointerInput(abierta) { detectTapGestures { onAbrir(!abierta) } }.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(stringResource(R.string.res_veredicto_titulo), style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp).tituloDeCaja())
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(estado.textoVeredicto()), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).testTag("estado_resultado$sufijo"))
                TextButton(onClick = { onAbrir(!abierta) }, modifier = Modifier.heightIn(min = 48.dp).testTag("veredicto$sufijo")) {
                    Text(stringResource(if (abierta) R.string.res_calidad_cerrar else R.string.res_calidad_abrir), style = MaterialTheme.typography.labelLarge, color = texto)
                }
            }
            Text(resumen.conIndices(), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(end = 8.dp).testTag("veredicto_resumen$sufijo"))
            // fase 30E: «¿Cuánto me fío?» se despliega con una animación breve
            AnimatedVisibility(abierta, enter = expandVertically(tween(200)) + fadeIn(tween(200)), exit = shrinkVertically(tween(160)) + fadeOut(tween(160))) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    HorizontalDivider(Modifier.padding(vertical = 4.dp), color = texto.copy(alpha = 0.3f))
                    CalidadResultado(resultado, duracionMs, sufijo)
                }
            }
        }
    }
}

/** «¿Cuánto me fío?»: los datos de calidad de [ResultadoCard], los mismos, en su rejilla. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CalidadResultado(resultado: Resultado<ConSalidas>, duracionMs: Long?, sufijo: String) {
    val sinDato = stringResource(R.string.res_sin_dato)
    Text(stringResource(R.string.res_calidad_titulo), style = MaterialTheme.typography.labelLarge)
    FlowRow(Modifier.fillMaxWidth().testTag("calidad_resultado$sufijo"), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (resultado is Resultado.Exito) {
            resultado.errorEstimado?.let { e ->
                Dato(stringResource(R.string.res_dato_error), stringResource(R.string.res_error_valor, e.absoluto?.aTextoCorto() ?: sinDato, e.relativo?.aTextoCorto() ?: sinDato), stringResource(e.origen.textoRes()))
            }
            resultado.residuo?.let { r -> Dato(stringResource(R.string.res_dato_residuo), r.norma.aTextoCorto(), r.definicion.delMotor()) }
            resultado.comprobacion?.let { c ->
                Dato(stringResource(R.string.res_dato_comprobacion), stringResource(if (c.superada) R.string.res_comprobacion_si else R.string.res_comprobacion_no), c.metodo.delMotor(), etiqueta = "dato_comprobacion$sufijo")
            }
        }
        Dato(stringResource(R.string.res_dato_iteraciones), stringResource(R.string.res_iteraciones_valor, resultado.iteraciones.toString(), resultado.evaluaciones.toString()))
        if (resultado is Resultado.Exito) Dato(stringResource(R.string.res_dato_criterio), resultado.criterioParada.descripcion.delMotor(), ancho = true, numerico = false)
        duracionMs?.let { Dato(stringResource(R.string.res_dato_tiempo), stringResource(R.string.res_tiempo_valor, (it / 1000.0).conDecimales(2))) }
    }
    if (resultado is Resultado.Exito) CompararConExacto(resultado, sufijo)
}

/** Los avisos, en un recuadro ámbar con su título («Avisos»): desde 2026-12-06 todos en uno (antes, un recuadro sin título por aviso). */
@Composable
private fun AvisosResultado(resultado: Resultado<ConSalidas>, sufijo: String) {
    if (resultado.avisos.isEmpty()) return
    val app = MaterialTheme.coloresApp
    Surface(color = app.contenedorAviso, contentColor = app.enContenedorAviso, shape = formaContenido(8.dp), modifier = Modifier.fillMaxWidth().testTag("avisos$sufijo")) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(pluralStringResource(R.plurals.res_avisos_titulo, resultado.avisos.size, resultado.avisos.size), style = MaterialTheme.typography.labelLarge, modifier = Modifier.tituloDeCaja())
            for ((k, aviso) in resultado.avisos.withIndex()) {
                Text(stringResource(R.string.res_aviso, aviso.mensaje.delMotor()).conIndices(), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth().testTag("aviso${sufijo}_$k"))
            }
        }
    }
}

/**
 * La barra de acciones, en una sola fila que se parte si no cabe: «Guardar» (con varias salidas, un menú con cada una), «CSV» de cada tabla,
 * «Informe PDF», «Copiar» y las del módulo.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BarraAcciones(resultado: Resultado<ConSalidas>, duracionMs: Long?, sufijo: String, guardar: AccionGuardar?, informe: DatosInforme?, acciones: @Composable RowScope.() -> Unit) {
    var guardando by remember { mutableStateOf<Valor?>(null) }
    val salidas = (resultado as? Resultado.Exito)?.valor?.salidas().orEmpty()
    val guardables = salidas.withIndex().filter { it.value.valor !is Valor.FuncionDefinida }
    val recursos = LocalResources.current
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = formaContenido(10.dp), modifier = Modifier.fillMaxWidth().testTag("acciones_resultado$sufijo")) {
        Column {
        Text(stringResource(R.string.res_acciones_titulo), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 12.dp, top = 8.dp).tituloDeCaja())
        FlowRow(Modifier.padding(horizontal = 4.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(0.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (guardar != null && guardables.size == 1) {
                val (k, s) = guardables[0]
                BotonAccion(stringResource(R.string.res_accion_guardar), androidx.compose.material.icons.Icons.Outlined.Save, "boton_guardar${sufijo}_$k") { guardando = s.valor } // fase 30E
            } else if (guardar != null && guardables.size > 1) {
                var abierto by remember { mutableStateOf(false) }
                Box {
                    BotonAccion(stringResource(R.string.res_accion_guardar) + " ▾", androidx.compose.material.icons.Icons.Outlined.Save, "boton_guardar$sufijo") { abierto = true }
                    DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
                        for ((k, s) in guardables) {
                            DropdownMenuItem(
                                text = { Text(s.nombre.conIndices()) },
                                onClick = { abierto = false; guardando = s.valor },
                                modifier = Modifier.testTag("boton_guardar${sufijo}_$k"),
                            )
                        }
                    }
                }
            }
            // corrección tras la 30E: cada tabla con su nombre; con varias, un solo «Exportar CSV ▾» con un menú
            val tablas = salidas.withIndex().filter { (_, s) -> s.valor.esTabular() }.map { (k, s) ->
                TablaCsv(s.nombre, nombreArchivoCsv(s.nombre), "boton_csv${sufijo}_$k") { op, bom -> CsvEscritor.deValor(s.valor, op, bom) }
            }
            // A-012: Guardar, Copiar, Informe PDF, las del módulo («Abrir en…») y Exportar CSV
            if (resultado is Resultado.Exito) BotonCopiar(resultado.valor, sufijo)
            BotonInformePdf("boton_pdf$sufijo") { ConstructorInforme.construir(resultado, duracionMs, informe, TextosInforme.deRecursos(recursos), fechaInforme()) }
            acciones()
            ExportarCsv(tablas, "boton_csv$sufijo")
        }
        }
    }
    val valor = guardando
    if (guardar != null && valor != null) {
        DialogoGuardarVariable(sugerencia = guardar.nombreSugerido(), onGuardar = { nombre, alTerminar -> guardar.onGuardar(nombre, valor, alTerminar) }, onCerrar = { guardando = null })
    }
}

/** El veredicto en la banda (va después del resultado: «✓ Correcto», no «✓ Resultado»). */
private fun EstadoResultado.textoVeredicto(): Int = when (this) {
    EstadoResultado.CORRECTO -> R.string.res_veredicto_ok
    EstadoResultado.CON_AVISOS -> R.string.res_veredicto_con_avisos
    EstadoResultado.SIN_CONFIRMAR -> R.string.res_veredicto_dudoso
    EstadoResultado.FALLO -> R.string.res_veredicto_fallo
}

/**
 * Fase 30C: la frase de precisión de un resultado cuyo módulo no da su propia interpretación: «Precisión: ± 1,2e-10 (error estimado), con
 * tolerancia 1e-12. Es fiable: unas 10 cifras correctas según el error estimado.» Toma el error estimado del resultado, la tolerancia de su
 * criterio de parada ([Tolerancias]) y, si la cifra [principal] es un número, cuántas de sus cifras son fiables ([CifrasFiables]). `null` si no
 * hay ni error estimado ni tolerancia (métodos directos o exactos): entonces no hay nada que añadir.
 */
@Composable
private fun fraseDePrecision(resultado: Resultado.Exito<ConSalidas>, principal: Valor?): String? {
    val error = resultado.errorEstimado?.absoluto?.takeIf { it.isFinite() }
    fun Double.texto() = toleranciaCompacta(aTextoCorto())
    val tol = Tolerancias.de(resultado.criterioParada)?.let { t ->
        when {
            t.absoluta != null && t.relativa != null && t.absoluta == t.relativa -> t.absoluta.texto()
            t.absoluta != null && t.relativa != null -> stringResource(R.string.rz_interp_tol_ambas, t.absoluta.texto(), t.relativa.texto())
            t.absoluta != null -> stringResource(R.string.res_interp_tol_abs, t.absoluta.texto())
            else -> stringResource(R.string.res_interp_tol_rel, t.relativa!!.texto())
        }
    }
    val precision = when {
        error != null && tol != null -> stringResource(R.string.rz_interp_precision, error.aTextoCorto(), tol)
        error != null -> stringResource(R.string.rz_interp_precision_sin_tol, error.aTextoCorto())
        tol != null -> stringResource(R.string.rz_interp_tolerancia, tol)
        else -> return null
    }
    val cifras = (principal as? Valor.Escalar)?.let { CifrasFiables.cuantas(it.valor, error) }
    return listOfNotNull(precision, cifras?.let { stringResource(R.string.rz_interp_cifras, it.toString()) }).joinToString(" ")
}

/** Corrección tras la 30E: «Ver la lista completa (N números)» o «Ver menos» de una lista larga mostrada compacta. */
@Composable
private fun BotonListaCompleta(entera: Boolean, cuantos: Int, etiqueta: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.heightIn(min = 48.dp).testTag(etiqueta)) {
        Text(if (entera) stringResource(R.string.res_lista_compacta) else pluralStringResource(R.plurals.res_lista_completa, cuantos, cuantos))
    }
}
