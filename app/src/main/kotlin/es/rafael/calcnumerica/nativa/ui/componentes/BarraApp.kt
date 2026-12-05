package es.rafael.calcnumerica.nativa.ui.componentes

import es.rafael.calcnumerica.nativa.ui.recorrido.objetivoRecorrido
import androidx.compose.material.icons.outlined.FolderOpen
import es.rafael.calcnumerica.nativa.ui.LocalAjustesApp
import es.rafael.calcnumerica.nativa.ui.LocalEscalaAplicada
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Functions
import androidx.compose.material.icons.outlined.Science
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.common.Nivel
import es.rafael.calcnumerica.core.expr.ModoAngulo
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.dominio.nombreRes
import es.rafael.calcnumerica.nativa.ui.LocalNivel
import es.rafael.calcnumerica.nativa.ui.conIndices
import es.rafael.calcnumerica.nativa.ui.iconos.Iconos
import es.rafael.calcnumerica.nativa.ui.teclado.PerfilTeclado
import androidx.compose.ui.platform.LocalDensity

/** Las secciones a las que lleva la barra (la actual se marca). */
enum class SeccionApp { INICIO, CALCULADORA, VARIABLES, FUNCIONES, MODULOS, BUSCAR, MIS_DATOS, PROYECTOS, OTRA }

/** Adónde llevan los botones de la barra: los da la navegación de la app; en una pantalla suelta (pruebas) no hacen nada. */
class Navegacion(
    /** Fase 30A: la pantalla de Inicio (primera pestaña de la barra). */
    val inicio: () -> Unit = {},
    val calculadora: () -> Unit = {},
    val variables: () -> Unit = {},
    val funciones: () -> Unit = {},
    val modulos: () -> Unit = {},
    val buscar: () -> Unit = {},
    /** Fase 30B: «Mis datos» (en la barra compacta). */
    val misDatos: () -> Unit = {},
    val nivel: (Nivel) -> Unit = {},
    val ajustes: () -> Unit = {},
    /** Pasa el proyecto a radianes (aviso de grados de la cabecera de los módulos). */
    val radianes: () -> Unit = {},
    /** Fase 20A: el menú ⋮, el mismo en todas las pantallas. */
    val recientes: () -> Unit = {},
    val ayuda: () -> Unit = {},
    val perfil: (PerfilTeclado) -> Unit = {},
    /** Fase 21L: abre la ficha docente de un método (el enlace «Ficha del método» de cada módulo). */
    val ficha: (es.rafael.calcnumerica.core.common.MetodoId) -> Unit = {},
    /** Fase 28G: «Abrir en…»: deja el dato en la sesión y abre el módulo de destino. */
    val abrirEn: (es.rafael.calcnumerica.nativa.sesion.DestinoApertura, es.rafael.calcnumerica.nativa.sesion.Apertura) -> Unit = { _, _ -> },
)

/** Lo que hace el menú ⋮ de la barra; por omisión, lo de [Navegacion] (la calculadora pone lo suyo: sus recientes se abren ahí mismo). */
class MenuBarra(
    val onRecientes: () -> Unit,
    val onAjustes: () -> Unit,
    val onAyuda: () -> Unit,
    val onPerfil: (PerfilTeclado) -> Unit,
)

val LocalNavegacion = staticCompositionLocalOf { Navegacion() }

/** La unidad de ángulo del proyecto abierto (la de la calculadora: la usan todos los módulos al compilar sin, cos…). */
val LocalModoAngulo = compositionLocalOf { ModoAngulo.RADIANES }

/** La sección en la que se está (para marcarla en la barra). */
val LocalSeccion = compositionLocalOf { SeccionApp.OTRA }

/**
 * La barra fija de la app (fase 16A, pedida por ti), la MISMA en todas las pantallas (fase 20A): Calculadora · Variables · Funciones · Módulos ·
 * Buscar · nivel de uso · ⋮ (recientes, Ajustes, Ayuda y perfiles de teclado). Iconos propios con su nombre debajo si caben (en 320 dp, solo
 * iconos). Etiquetas de prueba: `barra_calculadora`, `barra_variables`, `barra_funciones`, `boton_modulos`, `barra_buscar`, `barra_nivel` y
 * `boton_perfil` (el ⋮, con `menu_recientes`, `menu_ajustes`, `menu_ayuda` y `perfil_…`).
 */
@Composable
fun BarraApp(modifier: Modifier = Modifier, menu: MenuBarra? = null, soloIconos: Boolean = false) {
    val nav = LocalNavegacion.current
    val seccion = LocalSeccion.current
    val acciones = menu ?: MenuBarra(nav.recientes, nav.ajustes, nav.ayuda, nav.perfil)
    // fase 30B (decisión 5): la barra compacta, si se eligió en Ajustes
    val compacta = LocalAjustesApp.current.barraCompacta
    BoxWithConstraints(modifier.fillMaxWidth().testTag("barra_app")) {
        val botones = if (compacta) BOTONES_COMPACTA else BOTONES_BARRA
        // corrección tras la 30F: el nombre bajo cada icono sale en todos los tamaños (antes, solo si cabía a 10 sp: en un móvil de 375 dp, solo
        // con la interfaz al 85 %); la letra se encoge lo justo para que quepa ([NombreBoton]); solo sin nombres en la fila del título en horizontal
        val conNombres = !soloIconos
        val escala = LocalEscalaAplicada.current
        // A-003 (propuestas de A): si los 8 botones no caben en una fila con 48 dp de verdad, van en dos filas de cuatro, en el mismo orden y sin
        // sacar ninguno de la barra. Solo sin alto para dos filas (menos de [MedidasBarra.ALTO_MINIMO_DOS_FILAS]: pantalla dividida, móviles de 640 dp,
        // o la calculadora que entonces se desplaza) sigue como antes: una fila e Inicio, si no cabe, en el ⋮
        val unaFila = compacta || soloIconos || maxWidth.value * escala / BOTONES_BARRA >= MedidasBarra.ANCHO_BOTON_UNA_FILA_DP
        val dosFilas = !unaFila && maxHeight != androidx.compose.ui.unit.Dp.Infinity && maxHeight >= MedidasBarra.ALTO_MINIMO_DOS_FILAS
        val inicioEnBarra = compacta || dosFilas || MedidasBarra.inicioCabe(maxWidth.value, escala)
        val altoFila = if (conNombres) 54.dp else if (soloIconos) 48.dp else 46.dp
        val nivel = LocalNivel.current
        if (dosFilas) {
            Column(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().height(altoFila), verticalAlignment = Alignment.CenterVertically) {
                    BotonBarra(androidx.compose.material.icons.Icons.Outlined.Home, R.string.barra_inicio, "barra_inicio", seccion == SeccionApp.INICIO, conNombres, onClick = nav.inicio)
                    BotonBarra(Iconos.Calculadora, R.string.barra_calculadora, "barra_calculadora", seccion == SeccionApp.CALCULADORA, conNombres, corto = R.string.barra_calculadora_corto, onClick = nav.calculadora)
                    BotonBarra(Iconos.Variables, R.string.barra_variables, "barra_variables", seccion == SeccionApp.VARIABLES, conNombres, onClick = nav.variables)
                    BotonBarra(Iconos.Funciones, R.string.barra_funciones, "barra_funciones", seccion == SeccionApp.FUNCIONES, conNombres, corto = R.string.barra_funciones_corto, onClick = nav.funciones)
                }
                Row(Modifier.fillMaxWidth().height(altoFila), verticalAlignment = Alignment.CenterVertically) {
                    BotonBarra(Iconos.Modulos, R.string.barra_modulos, "boton_modulos", seccion == SeccionApp.MODULOS, conNombres, onClick = nav.modulos)
                    BotonBarra(Iconos.Buscar, R.string.barra_buscar, "barra_buscar", seccion == SeccionApp.BUSCAR, conNombres, onClick = nav.buscar)
                    BotonNivel(nivel, conNombres, nav.nivel, nav.ajustes)
                    MenuMas(acciones, conNombres)
                }
            }
            return@BoxWithConstraints
        }
        Row(Modifier.fillMaxWidth().height(altoFila), verticalAlignment = Alignment.CenterVertically) {
            if (inicioEnBarra) BotonBarra(androidx.compose.material.icons.Icons.Outlined.Home, R.string.barra_inicio, "barra_inicio", seccion == SeccionApp.INICIO, conNombres, onClick = nav.inicio)
            BotonBarra(Iconos.Calculadora, R.string.barra_calculadora, "barra_calculadora", seccion == SeccionApp.CALCULADORA, conNombres, corto = R.string.barra_calculadora_corto, onClick = nav.calculadora)
            if (compacta) {
                BotonBarra(Iconos.Modulos, R.string.barra_modulos, "boton_modulos", seccion == SeccionApp.MODULOS, conNombres, onClick = nav.modulos)
                BotonBarra(
                    androidx.compose.material.icons.Icons.Outlined.FolderOpen, R.string.barra_mis_datos, "barra_mis_datos",
                    seccion in setOf(SeccionApp.MIS_DATOS, SeccionApp.VARIABLES, SeccionApp.FUNCIONES, SeccionApp.PROYECTOS), conNombres, corto = R.string.barra_mis_datos_corto, onClick = nav.misDatos,
                )
                MenuMas(acciones, conNombres, extras = MenuCompacta(nav.buscar, nivel, nav.nivel))
            } else {
                BotonBarra(Iconos.Variables, R.string.barra_variables, "barra_variables", seccion == SeccionApp.VARIABLES, conNombres, onClick = nav.variables)
                BotonBarra(Iconos.Funciones, R.string.barra_funciones, "barra_funciones", seccion == SeccionApp.FUNCIONES, conNombres, corto = R.string.barra_funciones_corto, onClick = nav.funciones)
                BotonBarra(Iconos.Modulos, R.string.barra_modulos, "boton_modulos", seccion == SeccionApp.MODULOS, conNombres, onClick = nav.modulos)
                BotonBarra(Iconos.Buscar, R.string.barra_buscar, "barra_buscar", seccion == SeccionApp.BUSCAR, conNombres, onClick = nav.buscar)
                BotonNivel(nivel, conNombres, nav.nivel, nav.ajustes)
                MenuMas(acciones, conNombres, onInicio = if (inicioEnBarra) null else nav.inicio)
            }
        }
    }
}

/** Fase 30B: lo que la barra compacta deja en el ⋮: Buscar y el nivel de uso. */
private class MenuCompacta(val onBuscar: () -> Unit, val nivel: Nivel, val onNivel: (Nivel) -> Unit)

/** Fase 30B: los botones de la barra compacta (Inicio, Calculadora, Módulos, Mis datos y el ⋮). */
private const val BOTONES_COMPACTA = 5

/** Fase 29A: por debajo de este alto y desde este ancho (horizontal), la cabecera de un módulo va en una sola fila con la barra de la app. */
private val ALTO_CABECERA_COMPACTA = 480.dp
private val ANCHO_CABECERA_COMPACTA = 600.dp

/** Los botones de la barra: siete secciones (Inicio, fase 30A) y el ⋮. */
private const val BOTONES_BARRA = 8

/** Cuándo cabe Inicio en la barra (fase 30A; corregido tras probar la 30E con la interfaz al 115 % y al 130 %). */
object MedidasBarra {
    /**
     * Con menos de esto por botón, medido en la pantalla de verdad (8 botones: móviles de 320 dp), Inicio sale de la barra y pasa al ⋮, para que
     * los otros siete sigan siendo fáciles de pulsar.
     */
    const val ANCHO_MINIMO_BOTON_DP = 44f

    /** A-003: con menos de esto por botón (dp de verdad), la barra de 8 botones va en dos filas de cuatro (si hay alto: [ALTO_MINIMO_DOS_FILAS]). */
    const val ANCHO_BOTON_UNA_FILA_DP = 48f

    /**
     * A-003: por debajo de este alto disponible la barra sigue en una fila (pantalla dividida, móviles de 640 dp): la segunda fila quitaría 54 dp
     * a las teclas de la calculadora, al lienzo de Gráficos y a la lista de módulos, que en 320×640 ya van justos. En 360×780 y 375×812, dos filas.
     */
    val ALTO_MINIMO_DOS_FILAS = 700.dp

    /**
     * ¿Cabe Inicio en una barra de [anchoDp] dp (escalados) con la escala de la interfaz [escala]? Con la escala, cada dp ocupa [escala] dp de la
     * pantalla: un botón de 39 dp al 115 % mide 45 dp de verdad y se pulsa igual de bien. Antes se medía sin la escala y, en un móvil de 375 dp al
     * 115 % o al 130 %, Inicio salía de la barra.
     */
    fun inicioCabe(anchoDp: Float, escala: Float): Boolean = anchoDp * escala / BOTONES_BARRA >= ANCHO_MINIMO_BOTON_DP
}

/**
 * El ⋮ de la barra: resultados recientes, Ajustes, Ayuda y los perfiles de teclado; con [onInicio], también Inicio (cuando no cabe en la barra) y,
 * en la barra compacta ([extras]), Buscar y el nivel de uso (`menu_buscar`, `menu_nivel_<nivel>`).
 */
@Composable
private fun RowScope.MenuMas(acciones: MenuBarra, conNombres: Boolean, onInicio: (() -> Unit)? = null, extras: MenuCompacta? = null) {
    var abierto by remember { mutableStateOf(false) }
    var queHago by remember { mutableStateOf(false) }
    Box(Modifier.weight(1f).fillMaxHeight()) {
        Row(Modifier.fillMaxHeight()) { BotonBarra(Iconos.Menu, R.string.calc_mas_opciones, "boton_perfil", false, conNombres, R.string.barra_mas) { abierto = true } }
        if (queHago) DialogoQueHagoAqui(onCerrar = { queHago = false }, onAyuda = acciones.onAyuda)
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            // A-004 (propuestas de A): cada entrada con su icono de 24 dp; destinos, ayuda y ajustes arriba, y los perfiles de teclado aparte, con el
            // que está en uso marcado (también para TalkBack)
            @Composable
            fun Icono(i: ImageVector) = Icon(i, contentDescription = null, modifier = Modifier.size(24.dp))
            // fase 30G: «¿Qué hago aquí?» de la pantalla actual, lo primero del menú en todas las pantallas
            DropdownMenuItem(text = { Text(stringResource(R.string.qh_titulo)) }, onClick = { abierto = false; queHago = true }, leadingIcon = { Icono(Iconos.Ayuda) }, modifier = Modifier.testTag("menu_que_hago"))
            onInicio?.let { ir ->
                DropdownMenuItem(text = { Text(stringResource(R.string.barra_inicio)) }, onClick = { abierto = false; ir() }, leadingIcon = { Icono(androidx.compose.material.icons.Icons.Outlined.Home) }, modifier = Modifier.testTag("menu_inicio"))
            }
            extras?.let { e ->
                DropdownMenuItem(text = { Text(stringResource(R.string.menu_buscar)) }, onClick = { abierto = false; e.onBuscar() }, leadingIcon = { Icono(Iconos.Buscar) }, modifier = Modifier.testTag("menu_buscar"))
                for (n in Nivel.entries) {
                    DropdownMenuItem(
                        text = { Text((if (n == e.nivel) "✓ " else "    ") + stringResource(R.string.menu_nivel, stringResource(n.nombreRes()))) },
                        onClick = { abierto = false; e.onNivel(n) },
                        modifier = Modifier.semantics { selected = n == e.nivel }.testTag("menu_nivel_${n.name.lowercase()}"),
                    )
                }
                HorizontalDivider()
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.calc_recientes)) }, onClick = { abierto = false; acciones.onRecientes() },
                leadingIcon = { Icono(androidx.compose.material.icons.Icons.Outlined.History) }, modifier = Modifier.testTag("menu_recientes"),
            )
            DropdownMenuItem(text = { Text(stringResource(R.string.cat_ajustes)) }, onClick = { abierto = false; acciones.onAjustes() }, leadingIcon = { Icono(Iconos.Ajustes) }, modifier = Modifier.testTag("menu_ajustes"))
            DropdownMenuItem(text = { Text(stringResource(R.string.cat_ayuda)) }, onClick = { abierto = false; acciones.onAyuda() }, leadingIcon = { Icono(Iconos.Info) }, modifier = Modifier.testTag("menu_ayuda"))
            HorizontalDivider()
            val enUso = PerfilTeclado.entries.firstOrNull { it.name == LocalAjustesApp.current.perfilTeclado } ?: PerfilTeclado.GENERAL
            for (p in PerfilTeclado.entries) {
                DropdownMenuItem(
                    text = { Text(stringResource(p.nombre), fontWeight = if (p == enUso) FontWeight.Bold else null) },
                    onClick = { abierto = false; acciones.onPerfil(p) },
                    leadingIcon = { Icono(p.icono()) },
                    trailingIcon = if (p == enUso) ({ Text(stringResource(R.string.menu_marca_en_uso), fontWeight = FontWeight.Bold) }) else null,
                    modifier = Modifier.semantics { selected = p == enUso }.testTag("perfil_${p.name.lowercase()}"),
                )
            }
        }
    }
}

/** A-004: el icono de cada perfil de teclado en el menú «Más». */
private fun PerfilTeclado.icono(): ImageVector = when (this) {
    PerfilTeclado.GENERAL -> Iconos.Calculadora
    PerfilTeclado.ALGEBRA -> Iconos.Variables
    PerfilTeclado.COMPLEJOS -> androidx.compose.material.icons.Icons.Outlined.Functions
    PerfilTeclado.CIENCIAS -> androidx.compose.material.icons.Icons.Outlined.Science
}

/** Un botón de la barra: icono y, si cabe, su nombre; el de la sección actual va resaltado. */
@Composable
fun RowScope.BotonBarra(icono: ImageVector, nombre: Int, etiqueta: String, seleccionado: Boolean, conNombre: Boolean, corto: Int? = null, onClick: () -> Unit) {
    val texto = stringResource(nombre)
    ElementoBarra(texto, etiqueta, seleccionado, conNombre, onClick, visible = corto?.let { stringResource(it) } ?: texto) {
        Icon(icono, contentDescription = null, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun RowScope.ElementoBarra(
    texto: String,
    etiqueta: String,
    seleccionado: Boolean,
    conNombre: Boolean,
    onClick: () -> Unit,
    visible: String = texto,
    dibujo: @Composable () -> Unit,
) {
    val color = if (seleccionado) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        Modifier
            .weight(1f)
            .fillMaxHeight()
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {
                contentDescription = texto
                selected = seleccionado
            }
            .objetivoRecorrido(etiqueta) // fase 30B: el recorrido con globos los señala
            .testTag(etiqueta),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier
                .background(if (seleccionado) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface.copy(alpha = 0f), RoundedCornerShape(12.dp))
                .padding(horizontal = 8.dp, vertical = 2.dp),
            contentAlignment = Alignment.Center,
        ) {
            CompositionLocalProvider(LocalContentColor provides color) { dibujo() }
        }
        if (conNombre) NombreBoton(visible, color, seleccionado, etiqueta)
    }
}

/** El nivel de uso del proyecto (S, I o A en un círculo): al pulsarlo, un menú para cambiarlo (o ir a Ajustes). */
@Composable
private fun RowScope.BotonNivel(nivel: Nivel, conNombre: Boolean, onNivel: (Nivel) -> Unit, onAjustes: () -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    val nombre = stringResource(nivel.nombreRes())
    Box(Modifier.weight(1f).fillMaxHeight()) {
        Row(Modifier.fillMaxHeight()) {
            ElementoBarra(stringResource(R.string.barra_nivel_de, nombre), "barra_nivel", false, conNombre, { abierto = true }, visible = nombre) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp)) {
                    // auditoría 2026-11-29 (BUG-002): la letra va en un círculo de 22 dp; en dp, para que la letra grande del sistema no la corte
                    val letra = with(LocalDensity.current) { 12.dp.toSp() }
                    Box(contentAlignment = Alignment.Center) { Text(nombre.take(1), color = MaterialTheme.colorScheme.onPrimary, fontSize = letra, lineHeight = letra, fontWeight = FontWeight.Bold) }
                }
            }
        }
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            Text(stringResource(R.string.cat_nivel), style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
            for (n in Nivel.entries) {
                DropdownMenuItem(
                    text = { Text((if (n == nivel) "✓ " else "    ") + stringResource(n.nombreRes())) },
                    onClick = {
                        abierto = false
                        onNivel(n)
                    },
                    modifier = Modifier.testTag("barra_nivel_${n.name.lowercase()}"),
                )
            }
            HorizontalDivider()
            DropdownMenuItem(text = { Text(stringResource(R.string.cat_ajustes)) }, onClick = { abierto = false; onAjustes() }, modifier = Modifier.testTag("barra_ajustes"))
        }
    }
}

/**
 * La cabecera de un módulo (fase 16A): la [BarraApp] con «Volver» y, debajo, el [titulo] del módulo con sus [acciones] a la derecha. Sustituye a la
 * `TopAppBar` de cada pantalla y deja el hueco de la barra de estado. Con [onCalcular] (fase 16D) lleva además un «Calcular» que siempre está a mano,
 * por largo que sea el formulario; [calculando] lo desactiva mientras hay un cálculo en marcha.
 */
@Composable
fun CabeceraModulo(
    titulo: String,
    onVolver: (() -> Unit)?,
    onCalcular: (() -> Unit)? = null,
    calculando: Boolean = false,
    /** El texto del botón si «Calcular» no es el verbo de la pantalla («Graficar», «Dibujar»). */
    textoCalcular: String? = null,
    /** Si la pantalla calcula con funciones de x que pueden llevar ángulos (sin, cos…): avisa cuando el proyecto está en grados. */
    usaAngulos: Boolean = true,
    acciones: @Composable RowScope.() -> Unit = {},
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // fase 29A, tras el piloto: en horizontal (poca altura y mucho ancho) la barra de la app y el título van en UNA fila, para dejar más pantalla
        val enUnaFila = maxHeight < ALTO_CABECERA_COMPACTA && maxWidth >= ANCHO_CABECERA_COMPACTA
        val anchoBarra = minOf(maxWidth * 0.5f, 48.dp * BOTONES_BARRA)
        Surface(tonalElevation = 2.dp) {
            Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
                // con el mismo margen que en la calculadora (8 dp a los lados y 4 dp arriba): la barra no se mueve al cambiar de pantalla
                if (!enUnaFila) BarraApp(Modifier.padding(start = 8.dp, end = 8.dp, top = 4.dp))
                // fase 20A: «Volver» no está en la barra (que es la de la calculadora), sino delante del título
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = if (onVolver != null) 0.dp else 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (onVolver != null) {
                        val volver = stringResource(R.string.barra_volver)
                        IconButton(onClick = onVolver, modifier = Modifier.size(48.dp).semantics { contentDescription = volver }.testTag("boton_volver")) {
                            Icon(Iconos.Volver, contentDescription = null, modifier = Modifier.size(22.dp))
                        }
                    }
                    Text(titulo.conIndices(), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).testTag("titulo_pantalla"))
                    acciones()
                    if (onCalcular != null) {
                        // fase 29A, tras el piloto: relleno (el color principal) y con el triángulo de «ejecutar», para que se vea dónde se calcula
                        Button(
                            onClick = onCalcular, enabled = !calculando, contentPadding = PaddingValues(start = 10.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
                            modifier = Modifier.padding(start = 4.dp, end = 4.dp).heightIn(min = 48.dp).testTag("cabecera_calcular"),
                        ) {
                            Icon(Iconos.Ejecutar, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (calculando) stringResource(R.string.cabecera_calculando) else textoCalcular ?: stringResource(R.string.cabecera_calcular), maxLines = 1)
                        }
                    }
                    if (enUnaFila) BarraApp(Modifier.width(anchoBarra), soloIconos = true)
                }
                // fase 29E: el color del campo del módulo, en una franja bajo el título
                LocalCampo.current?.let { campo ->
                    Box(Modifier.fillMaxWidth().height(3.dp).background(es.rafael.calcnumerica.nativa.ui.modulos.colorDe(campo)).testTag("franja_campo"))
                }
                // en grados, sin(x) toma x en grados en TODOS los módulos (lim sin(x)/x en 0 sale π/180): se dice, con un botón para cambiarlo
                if (onCalcular != null && usaAngulos && LocalModoAngulo.current == ModoAngulo.GRADOS) {
                    val navegacion = LocalNavegacion.current
                    Row(
                        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.tertiaryContainer).padding(start = 16.dp, end = 4.dp).testTag("aviso_grados"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.cab_aviso_grados), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer, modifier = Modifier.weight(1f).padding(vertical = 6.dp))
                        TextButton(onClick = navegacion.radianes, modifier = Modifier.heightIn(min = 48.dp).testTag("aviso_grados_radianes")) { Text(stringResource(R.string.cab_usar_radianes)) }
                    }
                }
                HorizontalDivider()
            }
        }
    }
}

/** Fase 29E: el campo del módulo abierto (lo da la navegación según la pantalla); su color va en la cabecera. `null` fuera de un módulo. */
val LocalCampo = androidx.compose.runtime.staticCompositionLocalOf<es.rafael.calcnumerica.nativa.dominio.Campo?> { null }

/**
 * Corrección tras la 30F: el nombre bajo un icono de la barra, a 10 sp si cabe y, si no, con la letra encogida lo justo (hasta 7 sp) para que
 * quepa entero en el ancho del botón, en vez de desaparecer (`barra_nombre_<etiqueta>`).
 */
@Composable
private fun NombreBoton(texto: String, color: androidx.compose.ui.graphics.Color, seleccionado: Boolean, etiqueta: String) {
    androidx.compose.foundation.text.BasicText(
        texto,
        style = MaterialTheme.typography.labelSmall.copy(color = color, fontWeight = if (seleccionado) FontWeight.Bold else null, fontSize = 10.sp, lineHeight = 12.sp),
        maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
        autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 7.sp, maxFontSize = 10.sp, stepSize = 0.5.sp),
        modifier = Modifier.padding(horizontal = 1.dp).testTag("barra_nombre_$etiqueta"),
    )
}
