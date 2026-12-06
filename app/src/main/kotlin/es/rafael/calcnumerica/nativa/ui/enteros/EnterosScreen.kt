package es.rafael.calcnumerica.nativa.ui.enteros

import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
import es.rafael.calcnumerica.nativa.ui.componentes.siUsa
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.core.numtheory.Factorizacion
import es.rafael.calcnumerica.core.numtheory.MetodoFactor
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.Formularios
import es.rafael.calcnumerica.nativa.ui.RecordarFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.AccionesResultado
import es.rafael.calcnumerica.nativa.informes.ResumenResultado
import es.rafael.calcnumerica.nativa.informes.TablaResumen
import es.rafael.calcnumerica.nativa.ui.componentes.ParteFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.SeccionResultado
import es.rafael.calcnumerica.nativa.ui.componentes.TituloParte
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion
import java.math.BigInteger
import es.rafael.calcnumerica.nativa.ui.aTexto

/** Módulo «Números enteros» (fase 21C). */
@Composable
fun EnterosScreen(onVolver: () -> Unit, viewModel: EnterosViewModel = viewModelConSesion { EnterosViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.ENTEROS, viewModel, viewModel::cambiar)
    EnterosContenido(estado, viewModel::cambiar, viewModel::calcular, viewModel::cancelar, viewModel::ejemploActual, AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable), onVolver, onEjemploDe = { viewModel.ejemplo(it) })
}

internal fun OperacionEnteros.nombreRes(): Int = when (this) {
    OperacionEnteros.FACTORIZAR -> R.string.ne_op_factorizar
    OperacionEnteros.EUCLIDES -> R.string.ne_op_euclides
    OperacionEnteros.FRACCION -> R.string.ne_op_fraccion
    OperacionEnteros.BASES -> R.string.ne_op_bases
}

private fun OperacionEnteros.ayudaRes(): Int = when (this) {
    OperacionEnteros.FACTORIZAR -> R.string.ne_ayuda_factorizar
    OperacionEnteros.EUCLIDES -> R.string.ne_ayuda_euclides
    OperacionEnteros.FRACCION -> R.string.ne_ayuda_fraccion
    OperacionEnteros.BASES -> R.string.ne_ayuda_bases
}

private fun CampoEnteros.ayudaRes(): Int? = when (this) {
    CampoEnteros.N, CampoEnteros.A, CampoEnteros.B -> R.string.ne_ayuda_entero
    CampoEnteros.X -> R.string.ne_ayuda_x
    CampoEnteros.NUMERO -> R.string.ne_ayuda_numero
    else -> null
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EnterosContenido(
    estado: EstadoEnteros,
    onEntrada: (EntradaEnteros) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: () -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
    /** Fase 29D: los ejemplos con nombre. */
    onEjemploDe: (EjemploEnterosNombrado) -> Unit = {},
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaEnteros.ErrorEntrada
    @Composable
    fun campo(c: CampoEnteros, mod: Modifier = Modifier) {
        CampoTexto(
            etiqueta = stringResource(c.nombre), valor = e.valor(c), etiquetaTest = "ne_${c.name.lowercase()}", modifier = mod,
            mensajeError = error?.takeIf { it.campo == c }?.let { textoDelError(it) }, etiquetaError = "ne_error_entrada", ayuda = c.ayudaRes()?.let { stringResource(it) },
            alCambiar = { onEntrada(e.con(c, it)) },
        )
    }
    PantallaModulo(
        titulo = stringResource(R.string.mod_enteros), etiquetaPantalla = "pantalla_enteros", prefijo = "ne", textoCalcular = stringResource(R.string.cabecera_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = e.campos().let { c -> resumenDe(*c.map { e.valor(it) }.toTypedArray()) }, claveResultado = estado.salida.takeIf { it !is SalidaEnteros.Nada && it !is SalidaEnteros.ErrorEntrada && it !is SalidaEnteros.Interrumpido },
        modifier = modifier, abrirFormulario = error != null, usaAngulos = false,
        ejemplos = listOf(EjemploUi(stringResource(R.string.pm_ej_actual), "ne_ejemplo", stringResource(R.string.pm_ej_actual_qm)) { onEjemplo() }) + EjemploEnterosNombrado.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "ent_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemploDe(ej) } },
        formulario = {
            TituloParte(ParteFormulario.METODO)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("ne_operaciones")) {
                for (op in OperacionEnteros.entries) {
                    FilterChip(selected = e.operacion == op, onClick = { onEntrada(e.copy(operacion = op)) }, label = { Text(stringResource(op.nombreRes())) }, modifier = Modifier.testTag("ne_op_${op.name.lowercase()}"))
                }
            }
            Text(stringResource(e.operacion.ayudaRes()), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ne_ayuda"))
            TituloParte(ParteFormulario.PROBLEMA)
            when (e.operacion) {
                OperacionEnteros.FACTORIZAR -> campo(CampoEnteros.N)
                OperacionEnteros.EUCLIDES -> { campo(CampoEnteros.A); campo(CampoEnteros.B) }
                OperacionEnteros.FRACCION -> { campo(CampoEnteros.X); campo(CampoEnteros.TERMINOS) }
                OperacionEnteros.BASES -> {
                    campo(CampoEnteros.NUMERO)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(CampoEnteros.DE_BASE, Modifier.weight(1f))
                        campo(CampoEnteros.A_BASE, Modifier.weight(1f))
                    }
                }
            }
        },
        resultado = {
            Resultado(estado.salida, guardar)

        },
    )
}

@Composable
private fun textoDelError(e: SalidaEnteros.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

/** Una línea de texto monoespaciado que se puede seleccionar y desplazar en horizontal (los enteros largos no se cortan). */
@Composable
private fun LineaNumero(texto: String, etiqueta: String, modifier: Modifier = Modifier) {
    SelectionContainer(modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        Text(texto, style = EstiloNumerico, softWrap = false, modifier = Modifier.testTag(etiqueta))
    }
}

/** Un entero largo con sus cifras en grupos de 3 y, si pasa de 30 cifras, cuántas tiene. */
@Composable
private fun cifras(n: BigInteger): String {
    val s = n.abs().toString()
    val grupos = s.reversed().chunked(3).joinToString(" ").reversed()
    val texto = (if (n.signum() < 0) "−" else "") + grupos
    return if (s.length > 30) stringResource(R.string.ne_cifras, texto, s.length) else texto
}

@Composable
private fun Resultado(s: SalidaEnteros, guardar: AccionGuardar?) {
    when (s) {
        SalidaEnteros.Nada, is SalidaEnteros.ErrorEntrada -> return
        is SalidaEnteros.Interrumpido -> SeccionResultado(stringResource(R.string.res_no_termino)) { Text(s.mensaje, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("ne_interrumpido")) }
        is SalidaEnteros.Factores -> Factores(s)
        is SalidaEnteros.Euclides -> Euclides(s)
        is SalidaEnteros.FraccionContinua -> Fraccion(s)
        is SalidaEnteros.EnBases -> EnBases(s)
    }
    // rft 3: las mismas acciones que los demás módulos (Guardar, Copiar, Informe PDF y CSV)
    if (s !is SalidaEnteros.Interrumpido) {
        val valor = InterpreteEnteros.comoValor(s)
        resumenDe(s)?.let { AccionesResultado(it, "_ne", guardar, valor) }
        // tras probar los ejemplos: el porqué de no poder guardar, en su recuadro con título (antes, una línea suelta)
        if (guardar != null && valor == null) SeccionResultado(stringResource(R.string.ne_seccion_no_cabe)) {
            Text(stringResource(R.string.ne_no_cabe), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("ne_no_cabe"))
        }
    }
}

/** rft 3: el resultado de Enteros como datos, para Copiar, el informe PDF y el CSV (las filas de Euclides y los convergentes, como tablas). */
@Composable
private fun resumenDe(s: SalidaEnteros): ResumenResultado? {
    val titulo = stringResource(R.string.mod_enteros)
    return when (s) {
        is SalidaEnteros.Factores -> {
            val pasos = s.factorizacion.pasos.mapIndexed { k, p -> listOf<Any?>(k + 1, textoPaso(p)) }
            ResumenResultado(
                titulo, lineas = listOf(stringResource(R.string.ne_resultado_factores) to "${s.n} = ${producto(s.factorizacion)}"),
                tablas = listOf(TablaResumen(stringResource(R.string.ne_pasos), listOf("k", stringResource(R.string.ne_pasos)), pasos)),
            )
        }
        is SalidaEnteros.Euclides -> ResumenResultado(
            titulo,
            lineas = listOf(
                stringResource(R.string.ne_resultado_euclides) to stringResource(R.string.ne_mcd, s.a.toString(), s.b.toString(), s.mcd.toString()),
                stringResource(R.string.ne_bezout_titulo) to stringResource(R.string.ne_bezout, s.a.toString(), s.s.toString(), s.b.toString(), s.t.toString(), s.mcd.toString()),
            ),
            tablas = listOf(
                TablaResumen(
                    stringResource(R.string.ne_filas), listOf("k", stringResource(R.string.ne_col_dividendo), stringResource(R.string.ne_col_cociente), stringResource(R.string.ne_col_divisor), stringResource(R.string.ne_col_resto), "s", "t"),
                    s.filas.map { f -> listOf<Any?>(f.k, f.dividendo.toString(), f.cociente.toString(), f.divisor.toString(), f.resto.toString(), f.s.toString(), f.t.toString()) },
                ),
            ),
        )
        is SalidaEnteros.FraccionContinua -> ResumenResultado(
            titulo, lineas = listOf(stringResource(R.string.ne_resultado_fraccion) to fraccionContinua(s)),
            tablas = listOf(
                TablaResumen(
                    stringResource(R.string.ne_convergentes), listOf("k", stringResource(R.string.ne_col_termino), "p", "q", stringResource(R.string.ne_col_valor)),
                    s.convergentes.map { c -> listOf<Any?>(c.k, c.termino.toString(), c.p.toString(), c.q.toString(), es.rafael.calcnumerica.core.numtheory.Fraccion.de(c.p, c.q).aDouble()) },
                ),
            ),
        )
        is SalidaEnteros.EnBases -> ResumenResultado(
            titulo, lineas = listOf(stringResource(R.string.ne_resultado_bases) to stringResource(R.string.ne_en_base, s.aBase, s.texto)) + s.otras.map { (b, t) -> stringResource(R.string.ne_base_titulo, b) to t },
        )
        else -> null
    }
}

/** El producto de factores primos: «2^3 · 3^2 · 5» (los probables con «*», los que no se factorizaron entre paréntesis). */
private fun producto(f: Factorizacion): String = buildList {
    if (f.signo < 0) add("−1")
    for (x in f.factores) add(x.primo.toString() + potencia(x.exponente) + if (x.probable) "*" else "")
    for (x in f.sinFactorizar) add("($x)")
}.joinToString(" · ")

/** La fracción continua [a0; a1, a2, …] («…» si no es completa). */
private fun fraccionContinua(s: SalidaEnteros.FraccionContinua): String {
    val terminos = s.convergentes.map { it.termino }
    return if (terminos.size <= 1) "[${terminos.firstOrNull() ?: 0}]" else "[${terminos[0]}; ${terminos.drop(1).joinToString(", ")}${if (s.completa) "" else ", …"}]"
}

/** Un paso de la factorización, en palabras. */
@Composable
private fun textoPaso(p: es.rafael.calcnumerica.core.numtheory.PasoFactor): String = when (p.metodo) {
    MetodoFactor.DIVISION -> stringResource(R.string.ne_paso_division, p.numero.toString(), p.factor.toString(), p.cofactor.toString())
    MetodoFactor.RHO -> stringResource(R.string.ne_paso_rho, p.numero.toString(), p.factor.toString(), p.cofactor.toString(), p.iteraciones)
    MetodoFactor.PRIMO -> stringResource(R.string.ne_paso_primo, p.numero.toString())
    MetodoFactor.PROBABLE_PRIMO -> stringResource(R.string.ne_paso_probable, p.numero.toString())
    MetodoFactor.SIN_FACTORIZAR -> stringResource(R.string.ne_paso_sin_factorizar, p.numero.toString(), p.iteraciones)
}

private fun potencia(e: Int): String = if (e == 1) "" else "^$e"

@Composable
private fun Factores(s: SalidaEnteros.Factores) {
    val f: Factorizacion = s.factorizacion
    val producto = producto(f)
    SeccionResultado(stringResource(R.string.ne_resultado_factores)) {
        LineaNumero("${s.n} = $producto", "ne_factores")
        Text(
            when {
                !f.completa -> stringResource(R.string.ne_sin_factorizar)
                f.factores.size == 1 && f.factores[0].exponente == 1 && f.signo > 0 ->
                    stringResource(if (f.factores[0].probable) R.string.ne_es_probable_primo else R.string.ne_es_primo)
                else -> stringResource(R.string.ne_factores_resumen, f.factores.sumOf { it.exponente }, f.factores.size)
            },
            style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("ne_resumen"),
        )
        if (f.factores.any { it.probable }) Text(stringResource(R.string.ne_nota_probable), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ne_nota_probable"))
        Text(stringResource(R.string.ne_duracion, s.duracionMs), style = MaterialTheme.typography.bodySmall)
    }
    SeccionResultado(stringResource(R.string.ne_pasos), abiertaAlEmpezar = f.pasos.size <= 30) {
        Column(Modifier.testTag("ne_pasos")) {
            for ((k, p) in f.pasos.take(200).withIndex()) {
                val texto = textoPaso(p)
                LineaNumero("${k + 1}. $texto", "ne_paso_$k")
            }
            if (f.pasos.size > 200) Text(stringResource(R.string.ne_mas_pasos, f.pasos.size - 200), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun Euclides(s: SalidaEnteros.Euclides) {
    SeccionResultado(stringResource(R.string.ne_resultado_euclides)) {
        LineaNumero(stringResource(R.string.ne_mcd, s.a.toString(), s.b.toString(), cifras(s.mcd)), "ne_mcd")
        LineaNumero(stringResource(R.string.ne_bezout, s.a.toString(), s.s.toString(), s.b.toString(), s.t.toString(), s.mcd.toString()), "ne_bezout")
    }
    SeccionResultado(stringResource(R.string.ne_filas), abiertaAlEmpezar = s.filas.size <= 30) {
        Column(Modifier.testTag("ne_filas")) {
            LineaNumero(stringResource(R.string.ne_cabecera_filas), "ne_cabecera_filas")
            for (f in s.filas.take(500)) {
                LineaNumero("${f.k}.  ${f.dividendo} = ${f.cociente}·${f.divisor} + ${f.resto}   (s = ${f.s}, t = ${f.t})", "ne_fila_${f.k}")
            }
        }
    }
}

@Composable
private fun Fraccion(s: SalidaEnteros.FraccionContinua) {
    val cf = fraccionContinua(s)
    SeccionResultado(stringResource(R.string.ne_resultado_fraccion)) {
        LineaNumero(cf, "ne_fraccion")
        if (s.desdeDouble) Text(stringResource(R.string.ne_nota_double, s.x.toString()), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ne_nota_double"))
        if (s.completa) Text(stringResource(R.string.ne_fraccion_completa), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ne_completa"))
    }
    SeccionResultado(stringResource(R.string.ne_convergentes)) {
        Column(Modifier.testTag("ne_convergentes")) {
            LineaNumero(stringResource(R.string.ne_cabecera_convergentes), "ne_cabecera_convergentes")
            for (c in s.convergentes) {
                val d = es.rafael.calcnumerica.core.numtheory.Fraccion.de(c.p, c.q)
                LineaNumero("${c.k}.  a = ${c.termino}   ${d}   ≈ ${d.aDouble().aTexto()}", "ne_convergente_${c.k}") // auditoría BUG-005: con coma
            }
        }
    }
}

@Composable
private fun EnBases(s: SalidaEnteros.EnBases) {
    SeccionResultado(stringResource(R.string.ne_resultado_bases)) {
        LineaNumero(stringResource(R.string.ne_en_base, s.aBase, s.texto), "ne_en_base")
        for ((b, t) in s.otras) LineaNumero(stringResource(R.string.ne_base_n, b, t), "ne_base_$b")
    }
}
