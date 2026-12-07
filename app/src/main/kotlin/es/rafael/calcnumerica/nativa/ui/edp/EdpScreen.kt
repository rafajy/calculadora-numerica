package es.rafael.calcnumerica.nativa.ui.edp

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.plataforma.toDoubleOrNull
import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
import es.rafael.calcnumerica.nativa.ui.componentes.siUsa
import es.rafael.calcnumerica.nativa.ui.componentes.GraficaResultado
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoModulo
import es.rafael.calcnumerica.nativa.ui.componentes.EjemploUi
import es.rafael.calcnumerica.nativa.ui.componentes.PantallaModulo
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.pde.EsquemaCalor
import es.rafael.calcnumerica.core.pde.Frontera
import es.rafael.calcnumerica.core.pde.factorEstabilidadRobin
import es.rafael.calcnumerica.core.pde.SolucionEvolucion
import es.rafael.calcnumerica.core.pde.SolucionPoisson
import es.rafael.calcnumerica.core.plot.GraficosEdp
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
import es.rafael.calcnumerica.nativa.ui.componentes.Reproductor
import es.rafael.calcnumerica.nativa.ui.componentes.SeccionResultado
import es.rafael.calcnumerica.nativa.ui.componentes.TituloParte
import es.rafael.calcnumerica.nativa.ui.componentes.textosRecursos
import es.rafael.calcnumerica.nativa.ui.conIndices
import es.rafael.calcnumerica.nativa.ui.graficos.LinePlot
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion

/** Módulo Ecuaciones en derivadas parciales (fase 17G). */
@Composable
fun EdpScreen(onVolver: () -> Unit, viewModel: EdpViewModel = viewModelConSesion { EdpViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.EDP, viewModel, viewModel::cambiar) // vuelve tras un cierre de la app en segundo plano
    EdpContenido(
        estado, viewModel::cambiar, viewModel::calcular, viewModel::cancelar, viewModel::ejemploActual, onVolver,
        guardar = AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable),
        onEjemploDe = { viewModel.ejemplo(it) },
    )
}

/** Coeficientes de Robin de un lado (fase 18C): los textos, sus campos para los errores y cómo cambiarlos. */
private class CoefRobin(val cu: String, val cd: String, val campoCu: CampoEdp, val campoCd: CampoEdp, val alCu: (String) -> Unit, val alCd: (String) -> Unit)

internal fun TipoFrontera.nombreRes(): Int = when (this) {
    TipoFrontera.DIRICHLET -> R.string.pd_dirichlet
    TipoFrontera.NEUMANN -> R.string.pd_neumann
    TipoFrontera.ROBIN -> R.string.pd_robin
}

internal fun TipoEdp.nombreRes(): Int = when (this) {
    TipoEdp.CALOR -> R.string.pd_tipo_calor
    TipoEdp.ONDA -> R.string.pd_tipo_onda
    TipoEdp.POISSON -> R.string.pd_tipo_poisson
}

private fun TipoEdp.ecuacionRes(): Int = when (this) {
    TipoEdp.CALOR -> R.string.pd_ecuacion_calor
    TipoEdp.ONDA -> R.string.pd_ecuacion_onda
    TipoEdp.POISSON -> R.string.pd_ecuacion_poisson
}

internal fun EsquemaCalor.nombreRes(): Int = when (this) {
    EsquemaCalor.EXPLICITO -> R.string.pd_esquema_explicito
    EsquemaCalor.IMPLICITO -> R.string.pd_esquema_implicito
    EsquemaCalor.CRANK_NICOLSON -> R.string.pd_esquema_cn
}

private fun EsquemaCalor.ayudaRes(): Int = when (this) {
    EsquemaCalor.EXPLICITO -> R.string.pd_ayuda_explicito
    EsquemaCalor.IMPLICITO -> R.string.pd_ayuda_implicito
    EsquemaCalor.CRANK_NICOLSON -> R.string.pd_ayuda_cn
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EdpContenido(
    estado: EstadoEdp,
    onEntrada: (EntradaEdp) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: () -> Unit,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
    guardar: AccionGuardar? = null,
    /** Fase 29D: los ejemplos con nombre. */
    onEjemploDe: (EjemploEdpNombrado) -> Unit = {},
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaEdp.ErrorEntrada
    val es2d = e.tipo == TipoEdp.POISSON
    @Composable
    fun campo(etiqueta: Int, valor: String, tag: String, culpable: CampoEdp, mod: Modifier = Modifier, ayuda: String? = null, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(etiqueta), valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "pd_error_entrada", ayuda = ayuda,
            alCambiar = alCambiar,
        )
    }
    @Composable
    fun <T> chips(opciones: List<T>, elegido: T, tag: String, nombre: (T) -> Int, alElegir: (T) -> Unit) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag(tag)) {
            for (o in opciones) FilterChip(selected = o == elegido, onClick = { alElegir(o) }, label = { Text(stringResource(nombre(o))) }, modifier = Modifier.testTag("${tag}_${o.toString().lowercase()}"))
        }
    }
    /**
     * Una condición de contorno: Dirichlet, Neumann o Robin y su valor; con Robin, también c_u y c_d. [inicial]: el lado x = a o y = c (cambia
     * el signo de c_u/c_d que disipa); [ayudaRobin], la explicación de c_u·u + c_d·u′ = g para ese lado.
     */
    @Composable
    fun frontera(titulo: Int, tag: String, tipo: TipoFrontera, valor: String, culpable: CampoEdp, ayuda: String, ayudaRobin: Int, coef: CoefRobin, alTipo: (TipoFrontera) -> Unit, alValor: (String) -> Unit) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(titulo), style = MaterialTheme.typography.titleSmall)
            chips(TipoFrontera.entries, tipo, "${tag}_tipo", { it.nombreRes() }, alTipo)
            if (tipo == TipoFrontera.ROBIN) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.pd_cu, coef.cu, "${tag}_cu", coef.campoCu, Modifier.weight(1f), alCambiar = coef.alCu)
                    campo(R.string.pd_cd, coef.cd, "${tag}_cd", coef.campoCd, Modifier.weight(1f), alCambiar = coef.alCd)
                }
            }
            val etiqueta = when (tipo) {
                TipoFrontera.DIRICHLET -> R.string.pd_valor_u
                TipoFrontera.NEUMANN -> R.string.pd_valor_derivada
                TipoFrontera.ROBIN -> R.string.pd_valor_robin
            }
            campo(etiqueta, valor, tag, culpable, ayuda = if (tipo == TipoFrontera.ROBIN) stringResource(ayudaRobin) + " " + ayuda else ayuda, alCambiar = alValor)
        }
    }
    PantallaModulo(
        titulo = stringResource(R.string.pd_titulo), etiquetaPantalla = "pantalla_edp", prefijo = "pd", textoCalcular = stringResource(R.string.cabecera_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(e.inicial.siUsa(!es2d), e.fPoisson.siUsa(es2d), e.fuente.siUsa(e.tipo == TipoEdp.CALOR)), claveResultado = (estado.salida as? SalidaEdp.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null,
        ejemplos = listOf(EjemploUi(stringResource(R.string.pm_ej_actual), "pd_ejemplo", stringResource(R.string.pm_ej_actual_qm)) { onEjemplo() }) + EjemploEdpNombrado.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "pd_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemploDe(ej) } },
        formulario = {
            TituloParte(ParteFormulario.PROBLEMA)
            chips(TipoEdp.entries, e.tipo, "pd_tipo", { it.nombreRes() }) { onEntrada(e.copy(tipo = it)) }
            Text(stringResource(e.tipo.ecuacionRes()).conIndices(), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("pd_ecuacion"))
            if (es2d) {
                campo(R.string.pd_f_poisson, e.fPoisson, "pd_f_poisson", CampoEdp.F_POISSON) { onEntrada(e.copy(fPoisson = it)) }
            } else {
                campo(if (e.tipo == TipoEdp.CALOR) R.string.pd_alfa else R.string.pd_c, e.coeficiente, "pd_coeficiente", CampoEdp.COEFICIENTE) { onEntrada(e.copy(coeficiente = it)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(R.string.pd_a, e.a, "pd_a", CampoEdp.A, Modifier.weight(1f)) { onEntrada(e.copy(a = it)) }
                campo(R.string.pd_b, e.b, "pd_b", CampoEdp.B, Modifier.weight(1f)) { onEntrada(e.copy(b = it)) }
                if (!es2d) campo(R.string.pd_t, e.t, "pd_t", CampoEdp.T, Modifier.weight(1f)) { onEntrada(e.copy(t = it)) }
            }
            if (es2d) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.pd_c_y, e.c, "pd_c", CampoEdp.C, Modifier.weight(1f)) { onEntrada(e.copy(c = it)) }
                    campo(R.string.pd_d_y, e.d, "pd_d", CampoEdp.D, Modifier.weight(1f)) { onEntrada(e.copy(d = it)) }
                }
            } else {
                campo(if (e.tipo == TipoEdp.ONDA) R.string.pd_posicion_inicial else R.string.pd_inicial, e.inicial, "pd_inicial", CampoEdp.INICIAL) { onEntrada(e.copy(inicial = it)) }
                if (e.tipo == TipoEdp.ONDA) campo(R.string.pd_velocidad, e.velocidad, "pd_velocidad", CampoEdp.VELOCIDAD) { onEntrada(e.copy(velocidad = it)) }
                if (e.tipo == TipoEdp.CALOR) campo(R.string.pd_fuente, e.fuente, "pd_fuente", CampoEdp.FUENTE, ayuda = stringResource(R.string.pd_fuente_ayuda)) { onEntrada(e.copy(fuente = it)) }
            }
            val ayudaLado = stringResource(if (es2d) R.string.pd_ayuda_lado_y else R.string.pd_ayuda_extremo)
            frontera(
                if (es2d) R.string.pd_lado_izq else R.string.pd_extremo_izq, "pd_izq", e.tipoIzq, e.valorIzq, CampoEdp.VALOR_IZQ, ayudaLado, R.string.pd_robin_ayuda_x_inicial,
                CoefRobin(e.cuIzq, e.cdIzq, CampoEdp.CU_IZQ, CampoEdp.CD_IZQ, { onEntrada(e.copy(cuIzq = it)) }, { onEntrada(e.copy(cdIzq = it)) }), { onEntrada(e.copy(tipoIzq = it)) },
            ) { onEntrada(e.copy(valorIzq = it)) }
            frontera(
                if (es2d) R.string.pd_lado_der else R.string.pd_extremo_der, "pd_der", e.tipoDer, e.valorDer, CampoEdp.VALOR_DER, ayudaLado, R.string.pd_robin_ayuda_x_final,
                CoefRobin(e.cuDer, e.cdDer, CampoEdp.CU_DER, CampoEdp.CD_DER, { onEntrada(e.copy(cuDer = it)) }, { onEntrada(e.copy(cdDer = it)) }), { onEntrada(e.copy(tipoDer = it)) },
            ) { onEntrada(e.copy(valorDer = it)) }
            if (es2d) {
                val ayudaX = stringResource(R.string.pd_ayuda_lado_x)
                frontera(
                    R.string.pd_lado_abajo, "pd_abajo", e.tipoAbajo, e.valorAbajo, CampoEdp.VALOR_ABAJO, ayudaX, R.string.pd_robin_ayuda_y_inicial,
                    CoefRobin(e.cuAbajo, e.cdAbajo, CampoEdp.CU_ABAJO, CampoEdp.CD_ABAJO, { onEntrada(e.copy(cuAbajo = it)) }, { onEntrada(e.copy(cdAbajo = it)) }), { onEntrada(e.copy(tipoAbajo = it)) },
                ) { onEntrada(e.copy(valorAbajo = it)) }
                frontera(
                    R.string.pd_lado_arriba, "pd_arriba", e.tipoArriba, e.valorArriba, CampoEdp.VALOR_ARRIBA, ayudaX, R.string.pd_robin_ayuda_y_final,
                    CoefRobin(e.cuArriba, e.cdArriba, CampoEdp.CU_ARRIBA, CampoEdp.CD_ARRIBA, { onEntrada(e.copy(cuArriba = it)) }, { onEntrada(e.copy(cdArriba = it)) }), { onEntrada(e.copy(tipoArriba = it)) },
                ) { onEntrada(e.copy(valorArriba = it)) }
            }

            TituloParte(ParteFormulario.METODO)
            if (e.tipo == TipoEdp.CALOR) {
                chips(EsquemaCalor.entries, e.esquema, "pd_esquema", { it.nombreRes() }) { onEntrada(e.copy(esquema = it)) }
                Text(stringResource(e.esquema.ayudaRes()).conIndices(), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("pd_ayuda"))
            } else {
                Text(stringResource(if (es2d) R.string.pd_ayuda_poisson else R.string.pd_ayuda_onda).conIndices(), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("pd_ayuda"))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(R.string.pd_nx, e.nx, "pd_nx", CampoEdp.NX, Modifier.weight(1f)) { onEntrada(e.copy(nx = it)) }
                if (es2d) {
                    campo(R.string.pd_ny, e.ny, "pd_ny", CampoEdp.NY, Modifier.weight(1f)) { onEntrada(e.copy(ny = it)) }
                } else {
                    campo(R.string.pd_nt, e.nt, "pd_nt", CampoEdp.NT, Modifier.weight(1f)) { onEntrada(e.copy(nt = it)) }
                }
            }
            if (!es2d) {
                textoEstabilidad(e)?.let { Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("pd_estabilidad")) }
            }
        },
        resultado = {
            (estado.salida as? SalidaEdp.Terminada)?.let { Resultados(it, guardar) }

        },
    )
}

/** r o el número de Courant con 4 cifras significativas: lo que importa para la estabilidad (4, no 3,9999999999999999). */
private fun corto(v: Double): String = if (v.isFinite() && v != 0.0) java.math.BigDecimal(v).round(java.math.MathContext(4)).toDouble().aTexto() else v.aTexto()

/** r = α·Δt/Δx² o C = c·Δt/Δx con lo escrito (si se puede leer), para ver la estabilidad ANTES de calcular. */
@Composable
private fun textoEstabilidad(e: EntradaEdp): String? {
    val coef = e.coeficiente.toDoubleOrNull() ?: return null
    val a = e.a.toDoubleOrNull() ?: return null
    val b = e.b.toDoubleOrNull() ?: return null
    val t = e.t.toDoubleOrNull() ?: return null
    val nx = e.nx.toIntOrNull() ?: return null
    val nt = e.nt.toIntOrNull() ?: return null
    if (nx < 1 || nt < 1 || b <= a) return null
    val h = (b - a) / nx
    val dt = t / nt
    // con Robin que disipa, el límite baja (fase 18C); unos coeficientes que aún no son números no cuentan
    fun lado(tipo: TipoFrontera, cu: String, cd: String): Frontera {
        val u = cu.toDoubleOrNull()
        val d = cd.toDoubleOrNull()
        return if (tipo == TipoFrontera.ROBIN && u != null && d != null && d != 0.0 && u.isFinite() && d.isFinite()) Frontera.Robin(u, d) { 0.0 } else Frontera.Neumann { 0.0 }
    }
    val factor = factorEstabilidadRobin(h, lado(e.tipoIzq, e.cuIzq, e.cdIzq), lado(e.tipoDer, e.cuDer, e.cdDer))
    return if (e.tipo == TipoEdp.CALOR) {
        val r = coef * dt / (h * h)
        when {
            e.esquema != EsquemaCalor.EXPLICITO || r * factor <= 0.5 -> stringResource(R.string.pd_r, corto(r))
            factor > 1 -> stringResource(R.string.pd_r_inestable_robin, corto(r), corto(0.5 / factor))
            else -> stringResource(R.string.pd_r_inestable, corto(r))
        }
    } else {
        val c = coef * dt / h
        when {
            c * c * factor <= 1 -> stringResource(R.string.pd_courant, corto(c))
            factor > 1 -> stringResource(R.string.pd_courant_inestable_robin, corto(c), corto(1 / kotlin.math.sqrt(factor)))
            else -> stringResource(R.string.pd_courant_inestable, corto(c))
        }
    }
}

@Composable
private fun textoDelError(e: SalidaEdp.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

@Composable
private fun Resultados(s: SalidaEdp.Terminada, guardar: AccionGuardar?) {
    val t = textosRecursos()
    val entradas = s.entrada?.let { en ->
        listOfNotNull(
            R.string.pd_campo_problema to t(en.tipo.nombreRes()),
            if (en.tipo == TipoEdp.CALOR) R.string.pd_campo_esquema to t(en.esquema.nombreRes()) else null,
            if (en.tipo == TipoEdp.POISSON) CampoEdp.F_POISSON.nombre to en.fPoisson else CampoEdp.INICIAL.nombre to en.inicial,
            CampoEdp.NX.nombre to en.nx,
            if (en.tipo == TipoEdp.POISSON) CampoEdp.NY.nombre to en.ny else CampoEdp.NT.nombre to en.nt,
        )
    }.orEmpty()
    val valor = (s.resultado as? Resultado.Exito<*>)?.valor
    val escenasInforme = when (valor) {
        is SolucionEvolucion -> listOf(R.string.pd_grafica_perfil to GraficosEdp.perfil(valor, valor.perfiles.size - 1), R.string.pd_grafica_xt to GraficosEdp.espacioTiempo(valor).first)
        is SolucionPoisson -> listOf(R.string.pd_grafica_mapa to GraficosEdp.mapa(valor).first, R.string.pd_grafica_corte to GraficosEdp.corte(valor))
        else -> emptyList()
    }
    // corrección tras la 30E: las gráficas en el carrusel común (o una debajo de otra, según Ajustes), como en los demás módulos
    val graficas = when (valor) {
        is SolucionEvolucion -> graficasEvolucion(valor)
        is SolucionPoisson -> graficasMapa(valor)
        else -> emptyList()
    }
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_pd", guardar = guardar, resumirMatrices = true, resumirVectores = true, informe = DatosInforme(R.string.mod_edp, entradas, escenasInforme), graficas = graficas, hayDetalles = true) {
        when (valor) {
            is SolucionEvolucion -> SeccionResultado(stringResource(R.string.fo_seccion_resumen)) {
                Text(
                    stringResource(if (s.tipo == TipoEdp.CALOR) R.string.pd_resumen_calor else R.string.pd_resumen_onda, corto(valor.numeroEstabilidad), valor.pasos, valor.x.size - 1),
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("pd_resumen"),
                )
            }
            is SolucionPoisson -> SeccionResultado(stringResource(R.string.fo_seccion_resumen)) {
                Text(stringResource(R.string.pd_resumen_poisson, valor.x.size - 1, valor.y.size - 1, valor.iteraciones), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("pd_resumen"))
            }
            else -> Unit
        }
    }
}

/** La animación del perfil (deslizador y reproducir) y el mapa x–t, para el carrusel. */
@Composable
private fun graficasEvolucion(s: SolucionEvolucion): List<GraficaResultado> {
    val ventana = remember(s) { GraficosEdp.ventana(s) }
    var k by remember(s) { mutableIntStateOf(s.perfiles.size - 1) }
    val (mapa, rango) = remember(s) { GraficosEdp.espacioTiempo(s) }
    return listOf(
        GraficaResultado(stringResource(R.string.pd_grafica_perfil), "pd_grafica_perfil") { alto ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val escena = remember(s, k) { GraficosEdp.perfil(s, k, ventana) }
                Text(stringResource(R.string.pd_instante, s.tiempos[k].aTexto()), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("pd_instante"))
                LinePlot(escena, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.pd_grafica_perfil)), Modifier.testTag("pd_grafica_perfil"), alto = alto)
                // fase 24G: el reproductor común (▶, pausa, paso, velocidad y deslizador)
                Reproductor(s.perfiles.size, k, { k = it }, "pd", clave = s)
            }
        },
        GraficaResultado(stringResource(R.string.pd_grafica_xt), "pd_grafica_xt") { alto ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                LinePlot(mapa, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.pd_grafica_xt)), Modifier.testTag("pd_grafica_xt"), alto = alto)
                Text(stringResource(R.string.pd_leyenda, rango.first.aTexto(), rango.second.aTexto()), style = MaterialTheme.typography.bodySmall)
            }
        },
    )
}

/** El mapa de u(x, y) y el corte por el centro, para el carrusel. */
@Composable
private fun graficasMapa(s: SolucionPoisson): List<GraficaResultado> {
    val (mapa, rango) = remember(s) { GraficosEdp.mapa(s) }
    val corte = remember(s) { GraficosEdp.corte(s) }
    return listOf(
        GraficaResultado(stringResource(R.string.pd_grafica_mapa), "pd_grafica_mapa") { alto ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                LinePlot(mapa, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.pd_grafica_mapa)), Modifier.testTag("pd_grafica_mapa"), alto = alto)
                Text(stringResource(R.string.pd_leyenda, rango.first.aTexto(), rango.second.aTexto()), style = MaterialTheme.typography.bodySmall)
            }
        },
        GraficaResultado(stringResource(R.string.pd_grafica_corte), "pd_grafica_corte") { alto ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.pd_corte_en, s.y[s.y.size / 2].aTexto()), style = MaterialTheme.typography.bodySmall)
                LinePlot(corte, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.pd_grafica_corte)), Modifier.testTag("pd_grafica_corte"), alto = alto)
            }
        },
    )
}
