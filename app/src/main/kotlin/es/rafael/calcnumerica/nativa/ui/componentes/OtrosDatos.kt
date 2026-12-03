package es.rafael.calcnumerica.nativa.ui.componentes

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.nativa.R

/**
 * Fase 30A (usabilidad, decisión 6): los [cuantos] datos del formulario que el método elegido no usa, plegados en una línea «Otros datos de otros
 * métodos (N) ▾». Al abrirla se ven como antes (desactivados, con su «no se usa» y su porqué). Sus valores se conservan por si se cambia de método.
 */
@Composable
fun OtrosDatos(cuantos: Int, contenido: @Composable ColumnScope.() -> Unit) {
    // lo de dentro se ve aquí, como siempre: no se vuelve a plegar en los «Otros datos» del armazón común
    CompositionLocalProvider(LocalRegistroFormulario provides null) { OtrosDatosPlegados(cuantos, contenido) }
}

@Composable
private fun OtrosDatosPlegados(cuantos: Int, contenido: @Composable ColumnScope.() -> Unit) {
    if (cuantos == 0) return
    var abierto by rememberSaveable { mutableStateOf(false) }
    val colores = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { abierto = !abierto }.testTag("otros_datos").padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(pluralStringResource(R.plurals.otros_datos, cuantos, cuantos), style = MaterialTheme.typography.labelLarge, color = colores.onSurfaceVariant, modifier = Modifier.weight(1f))
            Icon(if (abierto) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, contentDescription = null, tint = colores.onSurfaceVariant)
        }
        AnimatedVisibility(abierto) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.otros_datos_nota), style = MaterialTheme.typography.bodySmall, color = colores.onSurfaceVariant)
                contenido()
            }
        }
    }
}

/** Un dato que el método no usa, para dibujarlo en «Otros datos»: su [etiqueta] (y de prueba, [etiquetaTest]) y por qué no se usa. */
data class DatoSinUso(val etiquetaTest: String, val etiqueta: String, val motivo: String?)

/**
 * Fase 30D (usabilidad, «lo de Raíces en todos los módulos»): lo que el armazón común ([PantallaModulo]) sabe de los campos de su formulario sin
 * que cada módulo lo diga:
 * - los campos que el método elegido no usa ([CampoTexto] deshabilitado) no se dibujan en su sitio sino plegados, todos juntos, en «Otros datos de
 *   otros métodos (N)» al final del formulario;
 * - si el primer campo del formulario está vacío, el formulario está vacío: los ejemplos suben arriba («Empieza con un ejemplo»).
 * Cada campo se anota al entrar en la pantalla y se quita al salir (o al dejar de dibujarse).
 */
class RegistroFormulario {
    /** Los datos sin uso, en el orden del formulario. */
    val sinUso = mutableStateListOf<DatoSinUso>()

    /** Los campos activos, en el orden en que entraron (el primero es el del problema), y si están vacíos. */
    private val orden = mutableStateListOf<String>()
    private val vacios = mutableStateMapOf<String, Boolean>()

    fun anotarSinUso(d: DatoSinUso) {
        val i = sinUso.indexOfFirst { it.etiquetaTest == d.etiquetaTest }
        if (i >= 0) sinUso[i] = d else sinUso.add(d)
    }

    fun quitarSinUso(etiquetaTest: String) {
        sinUso.removeAll { it.etiquetaTest == etiquetaTest }
    }

    fun anotarCampo(etiquetaTest: String, vacio: Boolean) {
        if (etiquetaTest !in orden) orden.add(etiquetaTest)
        if (vacios[etiquetaTest] != vacio) vacios[etiquetaTest] = vacio
    }

    fun quitarCampo(etiquetaTest: String) {
        orden.remove(etiquetaTest)
        vacios.remove(etiquetaTest)
    }

    /** ¿Está vacío el primer campo del formulario? `false` si no hay ninguno. */
    val primeroVacio: Boolean get() = orden.firstOrNull()?.let { vacios[it] } == true
}

/** El registro del formulario que se está dibujando; `null` fuera del armazón común (los campos se dibujan como siempre). */
val LocalRegistroFormulario = staticCompositionLocalOf<RegistroFormulario?> { null }

/**
 * Fase 30D: un dato del formulario que el método no usa y que no es un campo de texto (un selector, unas fichas): en el armazón común va plegado en
 * «Otros datos»; fuera de él, en su sitio, como la línea «nombre: no se usa» con su porqué (`<etiquetaTest>_motivo`).
 */
@Composable
fun DatoSinUsoEnFormulario(etiqueta: String, etiquetaTest: String, motivo: String?) {
    val registro = LocalRegistroFormulario.current
    if (registro == null) {
        CampoSinUso(etiqueta, etiquetaTest, motivo, Modifier)
        return
    }
    DisposableEffect(registro, etiquetaTest, etiqueta, motivo) {
        registro.anotarSinUso(DatoSinUso(etiquetaTest, etiqueta, motivo))
        onDispose { registro.quitarSinUso(etiquetaTest) }
    }
}

/** Fase 30D: los datos sin uso de [registro], plegados en «Otros datos de otros métodos (N)», cada uno con su «no se usa» y su porqué. */
@Composable
fun OtrosDatosDelRegistro(registro: RegistroFormulario) {
    OtrosDatos(registro.sinUso.size) {
        for (d in registro.sinUso.toList()) CampoSinUso(d.etiqueta, d.etiquetaTest, d.motivo, Modifier)
    }
}
