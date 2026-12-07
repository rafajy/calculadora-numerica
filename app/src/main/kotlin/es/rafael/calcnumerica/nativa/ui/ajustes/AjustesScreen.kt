package es.rafael.calcnumerica.nativa.ui.ajustes

import java.lang.Math
import es.rafael.calcnumerica.nativa.ui.theme.huecoContenido
import es.rafael.calcnumerica.nativa.ui.theme.margenContenido
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Box
import es.rafael.calcnumerica.nativa.ui.theme.formaContenido
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.School
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.size
import kotlinx.coroutines.launch
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.relocation.BringIntoViewRequester
import es.rafael.calcnumerica.nativa.dominio.FormatoNumeros
import es.rafael.calcnumerica.nativa.dominio.Notacion
import es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico

import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.core.common.Nivel
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.datos.AjustesApp
import es.rafael.calcnumerica.nativa.datos.Tema
import es.rafael.calcnumerica.nativa.datos.Paleta
import es.rafael.calcnumerica.nativa.dominio.Exponente
import es.rafael.calcnumerica.nativa.ui.conIndices
import android.os.Build
import es.rafael.calcnumerica.nativa.datos.TamanoAlternativas
import es.rafael.calcnumerica.nativa.dominio.Niveles
import es.rafael.calcnumerica.nativa.dominio.nombreRes
import es.rafael.calcnumerica.nativa.ui.LocalEscalaAplicada
import es.rafael.calcnumerica.nativa.ui.LocalLetraSistema
import es.rafael.calcnumerica.nativa.ui.SelectorNivel
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import es.rafael.calcnumerica.nativa.dominio.Modulo
import es.rafael.calcnumerica.nativa.dominio.desactivable
import kotlin.math.roundToInt

@Composable
fun AjustesScreen(onVolver: () -> Unit, onComprobarMovil: (() -> Unit)? = null, viewModel: AjustesViewModel = viewModelConSesion { AjustesViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    AjustesContenido(
        estado = estado,
        acciones = AccionesAjustes(viewModel::nivel, viewModel::tema, viewModel::escala, viewModel::tiempo, viewModel::evaluaciones, viewModel::restablecer, viewModel::formato, viewModel::tecladoAlternativo, viewModel::tamanoAlternativas, viewModel::tecladoAppEnModulos, viewModel::moduloActivo, viewModel::catalogoCompacto, viewModel::paleta, viewModel::ejemploCalcula, viewModel::graficasEnCarrusel, viewModel::catalogoPorCampo,
            onCifrasResultado = viewModel::cifrasResultado, onMinigrafica = viewModel::minigrafica, onVistaPrevia = viewModel::vistaPrevia, onFormulaBonita = viewModel::formulaBonita,
            onVibracion = viewModel::vibracion, onVerBienvenida = viewModel::verBienvenida, onBarraCompacta = viewModel::barraCompacta, onLecturaFacil = viewModel::lecturaFacil, onEstilo = viewModel::estilo, onDensidad = viewModel::densidad),
        onVolver = onVolver,
        onComprobarMovil = onComprobarMovil,
    )
}

class AccionesAjustes(
    val onNivel: (Nivel) -> Unit = {},
    val onTema: (Tema) -> Unit = {},
    val onEscala: (Float) -> Unit = {},
    val onTiempo: (Int) -> Unit = {},
    val onEvaluaciones: (Long) -> Unit = {},
    val onRestablecer: () -> Unit = {},
    val onFormato: (FormatoNumeros) -> Unit = {},
    val onTecladoAlternativo: (Boolean) -> Unit = {},
    val onTamanoAlternativas: (TamanoAlternativas) -> Unit = {},
    val onTecladoAppEnModulos: (Boolean) -> Unit = {},
    /** Fase 20B: activa (true) o desactiva un módulo. */
    val onModuloActivo: (Modulo, Boolean) -> Unit = { _, _ -> },
    /** Fase 20B: lista de módulos compacta (true) o detallada. */
    val onCatalogoCompacto: (Boolean) -> Unit = {},
    /** Fase 29A: la paleta de colores. */
    val onPaleta: (Paleta) -> Unit = {},
    /** Fase 29A: tocar un ejemplo también calcula (true) o solo rellena. */
    val onEjemploCalcula: (Boolean) -> Unit = {},
    /** Fase 29A: las gráficas en carrusel (true) o una debajo de otra. */
    val onGraficasEnCarrusel: (Boolean) -> Unit = {},
    /** Fase 29B: el catálogo por campos (true) o por niveles. */
    val onCatalogoPorCampo: (Boolean) -> Unit = {},
    /** Fase 30A: las ayudas para entender y volver a ver la bienvenida. */
    val onCifrasResultado: (es.rafael.calcnumerica.nativa.datos.CifrasResultado) -> Unit = {},
    val onMinigrafica: (Boolean) -> Unit = {},
    val onVistaPrevia: (Boolean) -> Unit = {},
    val onFormulaBonita: (Boolean) -> Unit = {},
    val onVibracion: (Boolean) -> Unit = {},
    val onVerBienvenida: () -> Unit = {},
    val onBarraCompacta: (Boolean) -> Unit = {},
    /** Fase 30G: «Lectura fácil». */
    val onLecturaFacil: (Boolean) -> Unit = {},
    /** A-001: el estilo de la interfaz. */
    val onEstilo: (es.rafael.calcnumerica.nativa.datos.EstiloInterfaz) -> Unit = {},
    /** A-002: la densidad de la interfaz. */
    val onDensidad: (es.rafael.calcnumerica.nativa.datos.Densidad) -> Unit = {},
)

/** Ajustes (SPEC §2): nivel de uso del proyecto, tema, escala de la interfaz, formato de los números y límites de cada cálculo. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AjustesContenido(estado: EstadoAjustes, acciones: AccionesAjustes, onVolver: () -> Unit, modifier: Modifier = Modifier, onComprobarMovil: (() -> Unit)? = null) {
    val a = estado.ajustes
    val contexto = androidx.compose.ui.platform.LocalContext.current
    Scaffold(
        modifier = modifier.testTag("pantalla_ajustes"),
        topBar = {
            CabeceraModulo(stringResource(R.string.aj_titulo), onVolver = onVolver)
        },
    ) { relleno ->
        Column(
            Modifier.fillMaxSize().padding(relleno).verticalScroll(rememberScrollState()).padding(horizontal = margenContenido(16.dp), vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(huecoContenido(8.dp)),
        ) {
            // fase 30G (usabilidad, U12): por secciones con icono, con un índice arriba que lleva a cada una
            val secciones = SeccionAjustes.entries
            val ir = remember { secciones.associateWith { BringIntoViewRequester() } }
            IndiceAjustes(secciones) { ir.getValue(it) }
            Seccion(SeccionAjustes.USO, ir) {
                // nivel de uso (del proyecto abierto)
                Titulo(stringResource(R.string.aj_nivel_de, estado.proyecto.nombre))
                SelectorNivel(estado.proyecto.nivel, acciones.onNivel, Modifier.fillMaxWidth())
                val siguientes = Niveles.anade(estado.proyecto.nivel)
                // fase 30G (U12): cuántos módulos añade el nivel siguiente; cuáles, a un toque (antes, un párrafo con unos 40 nombres)
                Nota(
                    stringResource(R.string.aj_nivel_explicacion) + " " +
                        if (siguientes.isEmpty()) stringResource(R.string.aj_nivel_todo)
                        else pluralStringResource(R.plurals.aj_nivel_anade, siguientes.size, stringResource(Nivel.entries[estado.proyecto.nivel.ordinal + 1].nombreRes()), siguientes.size),
                    "aj_nivel_nota",
                )
                if (siguientes.isNotEmpty()) {
                    var verCuales by rememberSaveable { mutableStateOf(false) }
                    androidx.compose.material3.TextButton(onClick = { verCuales = !verCuales }, modifier = Modifier.heightIn(min = 48.dp).testTag("aj_nivel_cuales")) {
                        Text(stringResource(if (verCuales) R.string.aj_nivel_ocultar else R.string.aj_nivel_ver_cuales))
                    }
                    if (verCuales) Nota(siguientes.map { stringResource(it.nombre) }.joinToString(", "), "aj_nivel_lista")
                }
                // módulos (fase 20B): cómo se ve la lista y cuáles salen
                Text(stringResource(R.string.aj_lista_modulos), style = MaterialTheme.typography.labelLarge)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().testTag("aj_lista_modulos")) {
                    for ((i, compacta) in listOf(false, true).withIndex()) {
                        SegmentedButton(
                            selected = a.catalogoCompacto == compacta, onClick = { acciones.onCatalogoCompacto(compacta) },
                            shape = SegmentedButtonDefaults.itemShape(i, 2), icon = {}, modifier = Modifier.testTag(if (compacta) "aj_lista_compacta" else "aj_lista_detallada"),
                        ) { Text(stringResource(if (compacta) R.string.aj_lista_compacta else R.string.aj_lista_detallada), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }
                Text(stringResource(R.string.aj_orden_catalogo), style = MaterialTheme.typography.labelLarge)
                es.rafael.calcnumerica.nativa.ui.modulos.SelectorOrden(a.catalogoPorCampo, acciones.onCatalogoPorCampo, Modifier.fillMaxWidth())
                ModulosActivos(a, acciones.onModuloActivo)
            }
            Seccion(SeccionAjustes.ASPECTO, ir) {
                // fase 30G: «Lectura fácil»
                FilaInterruptor(stringResource(R.string.aj_lectura_facil), stringResource(R.string.aj_lectura_facil_nota), a.lecturaFacil, "aj_lectura_facil", acciones.onLecturaFacil)
                Text(stringResource(R.string.aj_tema), style = MaterialTheme.typography.labelLarge)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().testTag("aj_tema")) {
                    for ((i, t) in Tema.entries.withIndex()) {
                        SegmentedButton(
                            selected = a.tema == t,
                            onClick = { acciones.onTema(t) },
                            shape = SegmentedButtonDefaults.itemShape(i, Tema.entries.size),
                            icon = {},
                            modifier = Modifier.testTag("aj_tema_${t.name.lowercase()}"),
                        ) {
                            Text(stringResource(when (t) { Tema.SISTEMA -> R.string.aj_tema_sistema; Tema.CLARO -> R.string.aj_tema_claro; Tema.OSCURO -> R.string.aj_tema_oscuro }), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                // A-001 (agente A): el estilo, Actual o Atlas
                Text(stringResource(R.string.aj_estilo), style = MaterialTheme.typography.labelLarge)
                val estilos = es.rafael.calcnumerica.nativa.datos.EstiloInterfaz.entries
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().testTag("aj_estilo")) {
                    for ((i, e) in estilos.withIndex()) {
                        SegmentedButton(
                            selected = a.estilo == e, onClick = { acciones.onEstilo(e) }, shape = SegmentedButtonDefaults.itemShape(i, estilos.size), icon = {},
                            modifier = Modifier.testTag("aj_estilo_${e.name.lowercase()}"),
                        ) { Text(stringResource(if (e == es.rafael.calcnumerica.nativa.datos.EstiloInterfaz.ATLAS) R.string.aj_estilo_atlas else R.string.aj_estilo_actual), maxLines = 1) }
                    }
                }
                Nota(stringResource(R.string.aj_estilo_nota), "aj_estilo_nota")
                // A-002: la densidad (sin elegir, la del estilo)
                Text(stringResource(R.string.aj_densidad_titulo), style = MaterialTheme.typography.labelLarge)
                val densidades = es.rafael.calcnumerica.nativa.datos.Densidad.entries
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().testTag("aj_densidad")) {
                    for ((i, d) in densidades.withIndex()) {
                        SegmentedButton(
                            selected = a.densidadEfectiva == d, onClick = { acciones.onDensidad(d) }, shape = SegmentedButtonDefaults.itemShape(i, densidades.size), icon = {},
                            modifier = Modifier.testTag("aj_densidad_${d.name.lowercase()}"),
                        ) { Text(stringResource(if (d == es.rafael.calcnumerica.nativa.datos.Densidad.COMPACTA) R.string.aj_densidad_compacta else R.string.aj_densidad_normal), maxLines = 1) }
                    }
                }
                Nota(stringResource(R.string.aj_densidad_nota), "aj_densidad_nota")
                // fase 29A: la paleta de colores
                Text(stringResource(R.string.aj_paleta), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("aj_paleta")) {
                    for (p in Paleta.entries) {
                        FilterChip(
                            selected = a.paleta == p, onClick = { acciones.onPaleta(p) },
                            label = { Text(stringResource(p.nombreRes())) }, modifier = Modifier.testTag("aj_paleta_${p.name.lowercase()}"),
                        )
                    }
                }
                if (a.paleta == Paleta.SISTEMA && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) Nota(stringResource(R.string.aj_paleta_sistema_no), "aj_paleta_nota")
                Text(stringResource(R.string.aj_escala), style = MaterialTheme.typography.labelLarge)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().testTag("aj_escala")) {
                    for ((i, e) in AjustesApp.ESCALAS.withIndex()) {
                        SegmentedButton(
                            selected = a.escala == e,
                            onClick = { acciones.onEscala(e) },
                            shape = SegmentedButtonDefaults.itemShape(i, AjustesApp.ESCALAS.size),
                            icon = {},
                            modifier = Modifier.testTag("aj_escala_${(e * 100).roundToInt()}"),
                        ) { Text(stringResource(R.string.aj_porcentaje, (e * 100).roundToInt()), maxLines = 1) }
                    }
                }
                val aplicada = LocalEscalaAplicada.current
                if (aplicada < a.escala) Nota(stringResource(R.string.aj_escala_limitada, (aplicada * 100).roundToInt()), "aj_escala_nota")
                val (letraSistema, letraAplicada) = LocalLetraSistema.current
                if (letraAplicada < letraSistema) Nota(stringResource(R.string.aj_letra_limitada, (letraSistema * 100).roundToInt(), (letraAplicada * 100).roundToInt()), "aj_letra_nota")
                FilaInterruptor(stringResource(R.string.aj_barra_compacta), stringResource(R.string.aj_barra_compacta_nota), a.barraCompacta, "aj_barra_compacta", acciones.onBarraCompacta)
            }
            Seccion(SeccionAjustes.RESULTADOS, ir) {
                Text(stringResource(R.string.aj_cifras_resultado), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.testTag("aj_cifras_resultado")) {
                    for (c in es.rafael.calcnumerica.nativa.datos.CifrasResultado.entries) {
                        androidx.compose.material3.FilterChip(
                            selected = a.cifrasResultado == c, onClick = { acciones.onCifrasResultado(c) },
                            label = { Text(stringResource(c.nombreRes()), maxLines = 1) }, modifier = Modifier.heightIn(min = 48.dp).testTag("aj_cifras_${c.name.lowercase()}"),
                        )
                    }
                }
                Text(stringResource(R.string.aj_graficas), style = MaterialTheme.typography.labelLarge)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().testTag("aj_graficas")) {
                    for ((i, carrusel) in listOf(true, false).withIndex()) {
                        SegmentedButton(
                            selected = a.graficasEnCarrusel == carrusel, onClick = { acciones.onGraficasEnCarrusel(carrusel) },
                            shape = SegmentedButtonDefaults.itemShape(i, 2), icon = {}, modifier = Modifier.testTag(if (carrusel) "aj_graficas_carrusel" else "aj_graficas_apiladas"),
                        ) { Text(stringResource(if (carrusel) R.string.aj_graficas_carrusel else R.string.aj_graficas_apiladas), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }
                Text(stringResource(R.string.aj_numeros), style = MaterialTheme.typography.labelLarge)
                Nota(stringResource(R.string.aj_numeros_explicacion), "aj_numeros_nota")
                val f = a.formato
                Text(stringResource(R.string.aj_cifras), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (c in FormatoNumeros.CIFRAS) {
                        FilterChip(
                            selected = f.cifras == c, onClick = { acciones.onFormato(f.copy(cifras = c)) },
                            label = { Text(if (c == 0) stringResource(R.string.aj_cifras_todas) else c.toString()) }, modifier = Modifier.testTag("aj_cifras_$c"),
                        )
                    }
                }
                Text(stringResource(R.string.aj_notacion), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (n in Notacion.entries) {
                        FilterChip(
                            selected = f.notacion == n, onClick = { acciones.onFormato(f.copy(notacion = n)) },
                            label = { Text(stringResource(when (n) { Notacion.AUTOMATICA -> R.string.aj_notacion_auto; Notacion.NORMAL -> R.string.aj_notacion_normal; Notacion.CIENTIFICA -> R.string.aj_notacion_cientifica; Notacion.INGENIERIA -> R.string.aj_notacion_ingenieria })) },
                            modifier = Modifier.testTag("aj_notacion_${n.name.lowercase()}"),
                        )
                    }
                }
                Text(stringResource(R.string.aj_separador), style = MaterialTheme.typography.labelLarge)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().testTag("aj_separador")) {
                    for ((i, coma) in listOf(true, false).withIndex()) {
                        SegmentedButton(
                            selected = f.comaDecimal == coma, onClick = { acciones.onFormato(f.copy(comaDecimal = coma)) },
                            shape = SegmentedButtonDefaults.itemShape(i, 2), icon = {}, modifier = Modifier.testTag(if (coma) "aj_separador_coma" else "aj_separador_punto"),
                        ) { Text(stringResource(if (coma) R.string.aj_separador_coma else R.string.aj_separador_punto), maxLines = 1) }
                    }
                }
                // fase 29A: el exponente, E o potencia de 10
                Text(stringResource(R.string.aj_exponente), style = MaterialTheme.typography.labelLarge)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().testTag("aj_exponente")) {
                    for ((i, x) in Exponente.entries.withIndex()) {
                        SegmentedButton(
                            selected = f.exponente == x, onClick = { acciones.onFormato(f.copy(exponente = x)) },
                            shape = SegmentedButtonDefaults.itemShape(i, Exponente.entries.size), icon = {}, modifier = Modifier.testTag("aj_exponente_${x.name.lowercase()}"),
                        ) { Text(stringResource(if (x == Exponente.E) R.string.aj_exponente_e else R.string.aj_exponente_potencia).conIndices(potencias = false), maxLines = 1) }
                    }
                }
                Text(
                    stringResource(R.string.aj_numeros_ejemplo, f.formatear(Math.PI), f.formatear(1234567.891), f.formatear(0.000047), f.formatear(1.5e-8)).conIndices(),
                    style = EstiloNumerico, modifier = Modifier.testTag("aj_numeros_ejemplo"),
                )
            }
            Seccion(SeccionAjustes.AYUDAS, ir) {
                Text(stringResource(R.string.aj_ejemplos), style = MaterialTheme.typography.labelLarge)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().testTag("aj_ejemplo")) {
                    for ((i, calcula) in listOf(false, true).withIndex()) {
                        SegmentedButton(
                            selected = a.ejemploCalcula == calcula, onClick = { acciones.onEjemploCalcula(calcula) },
                            shape = SegmentedButtonDefaults.itemShape(i, 2), icon = {}, modifier = Modifier.testTag(if (calcula) "aj_ejemplo_calcula" else "aj_ejemplo_rellena"),
                        ) { Text(stringResource(if (calcula) R.string.aj_ejemplo_calcula else R.string.aj_ejemplo_rellena), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }
                FilaInterruptor(stringResource(R.string.aj_minigrafica), stringResource(R.string.aj_minigrafica_nota), a.minigrafica, "aj_minigrafica", acciones.onMinigrafica)
                FilaInterruptor(stringResource(R.string.aj_vista_previa), stringResource(R.string.aj_vista_previa_nota), a.vistaPrevia, "aj_vista_previa", acciones.onVistaPrevia)
                FilaInterruptor(stringResource(R.string.aj_formula), stringResource(R.string.aj_formula_nota), a.formulaBonita, "aj_formula", acciones.onFormulaBonita)
                // fase 30B: el recorrido con globos
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.material3.OutlinedButton(onClick = acciones.onVerBienvenida, modifier = Modifier.heightIn(min = 48.dp).testTag("aj_ver_bienvenida")) { Text(stringResource(R.string.bv_ver)) }
                    val recorrido = es.rafael.calcnumerica.nativa.ui.recorrido.LocalRecorrido.current
                    androidx.compose.material3.OutlinedButton(onClick = recorrido::empezar, modifier = Modifier.heightIn(min = 48.dp).testTag("aj_recorrido")) { Text(stringResource(R.string.aj_recorrido)) }
                }
            }
            Seccion(SeccionAjustes.TECLADO, ir) {
                // teclado (fase 18A)
                Row(
                    Modifier.fillMaxWidth().toggleable(value = a.tecladoAlternativo, role = Role.Switch, onValueChange = acciones.onTecladoAlternativo).testTag("aj_teclado_alternativo"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.aj_teclado_alternativo), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = a.tecladoAlternativo, onCheckedChange = null)
                }
                Nota(stringResource(R.string.aj_teclado_alternativo_nota), "aj_teclado_alternativo_nota")
                // fase 18B: el tamaño de las alternativas (solo con el teclado alternativo)
                Text(stringResource(R.string.aj_tamano_alternativas), style = MaterialTheme.typography.labelLarge)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().testTag("aj_tamano_alternativas")) {
                    for ((i, t) in TamanoAlternativas.entries.withIndex()) {
                        SegmentedButton(
                            selected = a.tamanoAlternativas == t,
                            onClick = { acciones.onTamanoAlternativas(t) },
                            enabled = a.tecladoAlternativo,
                            shape = SegmentedButtonDefaults.itemShape(i, TamanoAlternativas.entries.size),
                            icon = {},
                            modifier = Modifier.testTag("aj_tamano_${t.name.lowercase()}"),
                        ) {
                            Text(
                                stringResource(when (t) { TamanoAlternativas.PEQUENO -> R.string.aj_tamano_pequeno; TamanoAlternativas.MEDIANO -> R.string.aj_tamano_mediano; TamanoAlternativas.GRANDE -> R.string.aj_tamano_grande }),
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                // fase 18B: con qué teclado se escriben los campos de los módulos
                Text(stringResource(R.string.aj_teclado_modulos), style = MaterialTheme.typography.labelLarge)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().testTag("aj_teclado_modulos")) {
                    for ((i, app) in listOf(true, false).withIndex()) {
                        SegmentedButton(
                            selected = a.tecladoAppEnModulos == app, onClick = { acciones.onTecladoAppEnModulos(app) },
                            shape = SegmentedButtonDefaults.itemShape(i, 2), icon = {}, modifier = Modifier.testTag(if (app) "aj_teclado_modulos_app" else "aj_teclado_modulos_android"),
                        ) { Text(stringResource(if (app) R.string.aj_teclado_modulos_app else R.string.aj_teclado_modulos_android), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }
                Nota(stringResource(R.string.aj_teclado_modulos_nota), "aj_teclado_modulos_nota")
                FilaInterruptor(stringResource(R.string.aj_vibracion), stringResource(R.string.aj_vibracion_nota), a.vibracion, "aj_vibracion", acciones.onVibracion)
            }
            Seccion(SeccionAjustes.LIMITES, ir) {
                // límites
                Nota(stringResource(R.string.aj_limites_explicacion), "aj_limites_nota")
                Text(stringResource(R.string.aj_tiempo), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (s in AjustesApp.TIEMPOS) {
                        FilterChip(
                            selected = a.tiempoMaximoS == s,
                            onClick = { acciones.onTiempo(s) },
                            label = { Text(if (s < 60) stringResource(R.string.aj_segundos, s.toString()) else stringResource(R.string.aj_minutos, (s / 60).toString())) },
                            modifier = Modifier.testTag("aj_tiempo_$s"),
                        )
                    }
                }
                Text(stringResource(R.string.aj_evaluaciones), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (n in AjustesApp.EVALUACIONES) {
                        FilterChip(
                            selected = a.evaluacionesMaximas == n,
                            onClick = { acciones.onEvaluaciones(n) },
                            label = { Text(textoEvaluaciones(n)) },
                            modifier = Modifier.testTag("aj_evaluaciones_$n"),
                        )
                    }
                }
            }
            Seccion(SeccionAjustes.APP, ir) {
                // dónde se guardan los datos: en Android y en ordenador no añade nada; en la web, las copias en archivo
                es.rafael.calcnumerica.nativa.plataforma.DatosDeLaPlataforma()
                // corrección tras la 30E: la versión instalada
                val version = remember { runCatching { leerVersion(contexto) }.getOrNull() }
                version?.let { (nombre, codigo) -> Text(stringResource(R.string.aj_version, nombre, codigo), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.testTag("aj_version")) }
                // autoverificación (21E)
                onComprobarMovil?.let { comprobar ->
                    Nota(stringResource(R.string.aj_comprobar_movil_nota), "aj_comprobar_movil_nota")
                    OutlinedButton(onClick = comprobar, modifier = Modifier.fillMaxWidth().testTag("aj_comprobar_movil")) { Text(stringResource(R.string.aj_comprobar_movil)) }
                }
                OutlinedButton(onClick = acciones.onRestablecer, modifier = Modifier.fillMaxWidth().testTag("aj_restablecer")) { Text(stringResource(R.string.aj_restablecer)) }
                Nota(stringResource(R.string.aj_restablecer_nota), "aj_restablecer_nota")
            }
        }
    }
}

/** Fase 20B: un interruptor por módulo (la calculadora no tiene: no se puede desactivar), en una parte plegable cerrada al empezar. */
@Composable
private fun ModulosActivos(a: AjustesApp, onModuloActivo: (Modulo, Boolean) -> Unit) {
    var abierta by rememberSaveable { mutableStateOf(false) }
    val desactivables = Modulo.entries.filter { it.desactivable }
    val ocultos = a.ocultos.size
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button) { abierta = !abierta }.padding(vertical = 8.dp).testTag("aj_modulos_abrir"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.aj_modulos_activos), style = MaterialTheme.typography.bodyLarge)
            Text(
                if (ocultos == 0) stringResource(R.string.aj_modulos_todos) else stringResource(R.string.aj_modulos_desactivados, ocultos),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("aj_modulos_resumen"),
            )
        }
        Text(stringResource(if (abierta) R.string.ay_cerrar else R.string.ay_abrir), style = MaterialTheme.typography.titleMedium)
    }
    if (!abierta) return
    Nota(stringResource(R.string.aj_modulos_nota), "aj_modulos_nota")
    for (n in Nivel.entries) {
        Text(stringResource(n.nombreRes()), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 6.dp))
        for (m in desactivables.filter { it.nivel == n }) {
            val activo = m.name !in a.modulosOcultos
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(value = activo, role = Role.Switch) { onModuloActivo(m, it) }.testTag("aj_modulo_${m.name.lowercase()}"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(m.nombre), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Switch(checked = activo, onCheckedChange = null)
            }
        }
    }
}

@Composable
private fun textoEvaluaciones(n: Long): String = when (n) {
    1_000_000L -> stringResource(R.string.aj_un_millon)
    else -> stringResource(R.string.aj_millones, (n / 1_000_000L).toString())
}

/** Fase 30A: un ajuste de sí o no, con su explicación debajo; toda la fila cambia el interruptor. */
@Composable
private fun FilaInterruptor(texto: String, nota: String, valor: Boolean, etiqueta: String, onCambio: (Boolean) -> Unit) {
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(valor, role = androidx.compose.ui.semantics.Role.Switch, onValueChange = onCambio).testTag(etiqueta),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
            Text(texto, style = MaterialTheme.typography.bodyLarge)
            Text(nota, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        androidx.compose.material3.Switch(checked = valor, onCheckedChange = null)
    }
}

private fun es.rafael.calcnumerica.nativa.datos.CifrasResultado.nombreRes(): Int = when (this) {
    es.rafael.calcnumerica.nativa.datos.CifrasResultado.DUDOSAS_EN_GRIS -> R.string.aj_cres_gris
    es.rafael.calcnumerica.nativa.datos.CifrasResultado.SOLO_FIABLES -> R.string.aj_cres_fiables
    es.rafael.calcnumerica.nativa.datos.CifrasResultado.TODAS_IGUALES -> R.string.aj_cres_todas
}

@Composable
private fun Titulo(texto: String) = Text(texto, style = MaterialTheme.typography.titleMedium)

@Composable
private fun Nota(texto: String, etiqueta: String) =
    Text(texto, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag(etiqueta))

/** Fase 29A: el nombre de cada paleta. */
private fun Paleta.nombreRes(): Int = when (this) {
    Paleta.AZUL_PIZARRA -> R.string.aj_paleta_azul
    Paleta.VERDE_PETROLEO -> R.string.aj_paleta_verde
    Paleta.TINTA_AMBAR -> R.string.aj_paleta_tinta
    Paleta.GRANATE -> R.string.aj_paleta_granate
    Paleta.VIOLETA -> R.string.aj_paleta_violeta
    Paleta.GRAFITO -> R.string.aj_paleta_grafito
    Paleta.AZUL_MINERAL -> R.string.aj_paleta_azul_mineral
    Paleta.SISTEMA -> R.string.aj_paleta_sistema
}

/** Fase 30G (usabilidad, U12): las secciones de Ajustes, con su icono (`aj_seccion_<nombre>`; en el índice, `aj_ir_<nombre>`). */
enum class SeccionAjustes(val titulo: Int, val icono: androidx.compose.ui.graphics.vector.ImageVector) {
    USO(R.string.aj_sec_uso, androidx.compose.material.icons.Icons.Outlined.School),
    ASPECTO(R.string.aj_sec_aspecto, androidx.compose.material.icons.Icons.Outlined.Palette),
    RESULTADOS(R.string.aj_sec_resultados, androidx.compose.material.icons.Icons.Outlined.Insights),
    AYUDAS(R.string.aj_sec_ayudas, androidx.compose.material.icons.Icons.Outlined.Lightbulb),
    TECLADO(R.string.aj_sec_teclado, androidx.compose.material.icons.Icons.Outlined.Keyboard),
    LIMITES(R.string.aj_sec_limites, androidx.compose.material.icons.Icons.Outlined.Timer),
    APP(R.string.aj_sec_app, androidx.compose.material.icons.Icons.Outlined.Info),
}

/**
 * El índice de Ajustes (fase 30G): un solo desplegable «Ir a una sección» (`aj_indice`) con las secciones y su icono (`aj_ir_<nombre>`). Antes era
 * una ficha por sección, que ocupaba tres filas de pantalla (rft.txt, 2026-12-05).
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun IndiceAjustes(secciones: List<SeccionAjustes>, requeridor: (SeccionAjustes) -> BringIntoViewRequester) {
    val ambito = androidx.compose.runtime.rememberCoroutineScope()
    var abierto by remember { mutableStateOf(false) }
    Box {
        androidx.compose.material3.OutlinedButton(
            onClick = { abierto = true }, shape = formaContenido(12.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("aj_indice"),
        ) {
            Text(stringResource(R.string.aj_ir_a_seccion), modifier = Modifier.weight(1f))
            androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Filled.ArrowDropDown, contentDescription = null)
        }
        androidx.compose.material3.DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            for (sec in secciones) {
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(stringResource(sec.titulo)) },
                    leadingIcon = { androidx.compose.material3.Icon(sec.icono, contentDescription = null, modifier = Modifier.size(24.dp)) },
                    onClick = { abierto = false; ambito.launch { requeridor(sec).bringIntoView() } },
                    modifier = Modifier.testTag("aj_ir_${sec.name.lowercase()}"),
                )
            }
        }
    }
}

/** Fase 30G: una sección de Ajustes en su tarjeta, con su icono y su título delante. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun Seccion(sec: SeccionAjustes, requeridores: Map<SeccionAjustes, BringIntoViewRequester>, contenido: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    androidx.compose.material3.OutlinedCard(Modifier.fillMaxWidth().bringIntoViewRequester(requeridores.getValue(sec)).testTag("aj_seccion_${sec.name.lowercase()}")) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                androidx.compose.material3.Icon(sec.icono, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(stringResource(sec.titulo), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.semantics { heading() })
            }
            contenido()
        }
    }
}

/** La versión instalada (nombre y código), la de la variante que esté puesta (depuración, medición o publicación). */
private fun leerVersion(contexto: android.content.Context): Pair<String, Long> = es.rafael.calcnumerica.nativa.plataforma.leerInfoEntorno(contexto).let { it.versionName to it.versionCode }
