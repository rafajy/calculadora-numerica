package es.rafael.calcnumerica.nativa.ui.matrices

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.nativa.ui.conSeparador
import es.rafael.calcnumerica.nativa.ui.conIndices
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.linalg.EstadisticasMatriz
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.conCifras
import es.rafael.calcnumerica.nativa.ui.nombreRes
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Lado máximo, en bloques, de lo que se dibuja: una matriz mayor se resume en bloques (cada uno guarda el mayor |a| de sus celdas). */
const val MAX_BLOQUES = 120

/** Una matriz reducida a bloques: [valores] por filas (columnas × filas) y cuántas celdas originales resume cada bloque por lado. */
class Reducida(val filas: Int, val columnas: Int, val valores: DoubleArray, val porBloqueFilas: Int, val porBloqueColumnas: Int) {
    operator fun get(i: Int, j: Int): Double = valores[i * columnas + j]
    val reducida: Boolean get() = porBloqueFilas > 1 || porBloqueColumnas > 1
}

/**
 * Reduce [m] a como mucho [maximo]×[maximo] bloques conservando los PICOS: el valor de un bloque es el elemento de mayor |a| de las celdas que resume
 * (el mapa de calor y el patrón de dispersión de una matriz de 500×500 no se vuelven un borrón gris, y un solo elemento no nulo sigue viéndose).
 */
fun reducir(m: Valor.Matriz, maximo: Int = MAX_BLOQUES): Reducida {
    val pf = (m.filas + maximo - 1) / maximo
    val pc = (m.columnas + maximo - 1) / maximo
    val f = (m.filas + pf - 1) / pf
    val c = (m.columnas + pc - 1) / pc
    val v = DoubleArray(f * c)
    for (bi in 0 until f) for (bj in 0 until c) {
        var mejor = 0.0
        for (i in bi * pf until min((bi + 1) * pf, m.filas)) for (j in bj * pc until min((bj + 1) * pc, m.columnas)) {
            if (abs(m[i, j]) > abs(mejor)) mejor = m[i, j]
        }
        v[bi * c + bj] = mejor
    }
    return Reducida(f, c, v, pf, pc)
}

/**
 * El color de un valor en el mapa de calor: con valores de los dos signos, una escala DIVERGENTE (azul negativo, blanco 0, rojo positivo) simétrica
 * respecto a 0; si todos son ≥ 0 (o todos ≤ 0), una escala de blanco a un solo color. [tope] es el máx |a|.
 */
fun colorMapaCalor(v: Double, tope: Double, hayNegativos: Boolean, hayPositivos: Boolean): Color {
    if (tope == 0.0 || v == 0.0) return Color.White
    val t = (abs(v) / tope).coerceIn(0.0, 1.0).toFloat()
    val rojo = Color(0xFFC62828)
    val azul = Color(0xFF1565C0)
    val base = if (v > 0.0) rojo else azul
    // del blanco al color: la intensidad crece con |v| (raíz para que los valores pequeños se vean)
    val u = Math.sqrt(t.toDouble()).toFloat()
    return Color(1f + (base.red - 1f) * u, 1f + (base.green - 1f) * u, 1f + (base.blue - 1f) * u)
}


/** El mapa de calor de una matriz (SPEC §9): una celda por elemento (o por bloque si es grande) con la escala de colores y su leyenda. */
@Composable
fun MapaCalor(m: Valor.Matriz, stats: EstadisticasMatriz, modifier: Modifier = Modifier) {
    val r = remember(m) { reducir(m) }
    val tope = max(abs(stats.minimo), abs(stats.maximo))
    val negativos = stats.minimo < 0.0
    val positivos = stats.maximo > 0.0
    val contorno = MaterialTheme.colorScheme.outline
    val descripcion = stringResource(R.string.metodo_matrices_mapa_calor) + " ${m.filas}×${m.columnas}"
    Column(modifier.testTag("mt_mapa_calor")) {
        Canvas(
            Modifier.fillMaxWidth().height((220.dp * r.filas / max(r.columnas, 1)).coerceIn(60.dp, 320.dp)).semantics { contentDescription = descripcion }.testTag("mt_mapa_lienzo"),
        ) {
            val celda = min(size.width / r.columnas, size.height / r.filas)
            val ancho = celda * r.columnas
            val alto = celda * r.filas
            val x0 = 0f
            for (i in 0 until r.filas) for (j in 0 until r.columnas) {
                drawRect(colorMapaCalor(r[i, j], tope, negativos, positivos), Offset(x0 + j * celda, i * celda), Size(celda + 0.5f, celda + 0.5f))
            }
            drawRect(contorno, Offset(x0, 0f), Size(ancho, alto), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5f))
        }
        Text(
            if (negativos && positivos) stringResource(R.string.mt_mapa_leyenda, stats.minimo.conCifras(4), stats.maximo.conCifras(4))
            else stringResource(R.string.mt_mapa_leyenda_positivo, (if (positivos) 0.0 else stats.minimo).conCifras(4), (if (positivos) stats.maximo else 0.0).conCifras(4)),
            style = MaterialTheme.typography.bodySmall, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp).testTag("mt_mapa_leyenda"),
        )
        if (r.reducida) Text(stringResource(R.string.mt_visual_reducido, r.filas, r.columnas), style = MaterialTheme.typography.bodySmall, fontSize = 12.sp)
    }
}

/** El patrón de dispersión de una matriz (SPEC §9): un punto por cada elemento no nulo (|a| > 1e-14·máx|a|). */
@Composable
fun PatronDispersion(m: Valor.Matriz, stats: EstadisticasMatriz, modifier: Modifier = Modifier) {
    val r = remember(m) { reducir(m) }
    val tope = max(abs(stats.minimo), abs(stats.maximo))
    val umbral = stats.tolerancia * tope
    val color = MaterialTheme.colorScheme.primary
    val contorno = MaterialTheme.colorScheme.outline
    val descripcion = stringResource(R.string.metodo_matrices_patron) + " ${m.filas}×${m.columnas}"
    Column(modifier.testTag("mt_patron")) {
        Canvas(
            Modifier.fillMaxWidth().height((220.dp * r.filas / max(r.columnas, 1)).coerceIn(60.dp, 320.dp)).semantics { contentDescription = descripcion }.testTag("mt_patron_lienzo"),
        ) {
            val celda = min(size.width / r.columnas, size.height / r.filas)
            val radio = max(celda * 0.38f, 0.7f)
            for (i in 0 until r.filas) for (j in 0 until r.columnas) {
                if (abs(r[i, j]) > umbral && r[i, j] != 0.0) drawCircle(color, radio, Offset((j + 0.5f) * celda, (i + 0.5f) * celda))
            }
            drawRect(contorno, Offset.Zero, Size(celda * r.columnas, celda * r.filas), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5f))
        }
        Text(
            pluralStringResource(R.plurals.mt_patron_leyenda, stats.noNulos.toInt(), stats.noNulos.toInt(), stats.filas * stats.columnas, stats.densidad.conCifras(3), stats.bandaInferior, stats.bandaSuperior),
            style = MaterialTheme.typography.bodySmall, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp).testTag("mt_patron_leyenda"),
        )
        if (r.reducida) Text(stringResource(R.string.mt_visual_reducido, r.filas, r.columnas), style = MaterialTheme.typography.bodySmall, fontSize = 12.sp)
    }
}

/**
 * La tabla de «comparar descomposiciones» (SPEC §9): una fila por método con su residuo, el tiempo y si pasó la comprobación posterior; una
 * descomposición que no se aplica a la matriz (LU y Cholesky piden una cuadrada; Cholesky, además, definida positiva) lleva su motivo.
 */
@Composable
fun TablaDescomposiciones(c: es.rafael.calcnumerica.core.linalg.ComparacionDescomposiciones, modifier: Modifier = Modifier) {
    val comparacion = c.comparacion
    Column(modifier.fillMaxWidth().testTag("cmp_tabla")) {
        androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.dc_metodo), style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
            Text(stringResource(R.string.dc_residuo), style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(0.8f))
            Text(stringResource(R.string.dc_tiempo), style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(start = 4.dp))
        }
        for ((i, fila) in comparacion.filas.withIndex()) {
            val color = Color(es.rafael.calcnumerica.core.plot.GraficosRaiz.COLORES_RAICES[i % es.rafael.calcnumerica.core.plot.GraficosRaiz.COLORES_RAICES.size])
            Column(Modifier.padding(top = 4.dp).testTag("cmp_fila_${fila.metodo.name.lowercase()}")) {
                androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth()) {
                    Text(
                        ("■ " + stringResource(fila.metodo.nombreRes()) + if (fila === comparacion.referencia) " ◆" else "").conIndices(),
                        color = color, fontSize = 12.sp, modifier = Modifier.weight(1f),
                    )
                    Text(if (fila.exito) (fila.residuo ?: 0.0).let { "%.2e".formatearRaiz(it).conSeparador() } else "—", style = es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico.copy(fontSize = 12.sp), modifier = Modifier.weight(0.8f))
                    Text(fila.tiempoMs.toString(), style = es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico.copy(fontSize = 12.sp), modifier = Modifier.padding(start = 4.dp))
                }
                if (fila.exito) {
                    val ok = (fila.resultado as? es.rafael.calcnumerica.core.common.Resultado.Exito<*>)?.comprobacion?.superada != false
                    Text(stringResource(if (ok) R.string.dc_ok else R.string.dc_mal), fontSize = 11.sp, color = if (ok) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error)
                } else {
                    Text(stringResource(R.string.dc_no_aplica, fila.mensaje ?: ""), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Text(stringResource(R.string.dc_leyenda).conIndices(), style = MaterialTheme.typography.bodySmall, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
    }
}

