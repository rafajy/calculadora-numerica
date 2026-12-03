package es.rafael.calcnumerica.nativa.ui

import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.ParametroId
import es.rafael.calcnumerica.core.quad.PesoGauss
import es.rafael.calcnumerica.core.deriv.Esquema
import es.rafael.calcnumerica.core.interp.Perdida
import es.rafael.calcnumerica.core.linalg.TipoNorma
import es.rafael.calcnumerica.core.sparse.TipoPrecondicionador
import es.rafael.calcnumerica.core.ode.Integrador
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.comparaciones.AreaCmp
import es.rafael.calcnumerica.nativa.ui.comparaciones.CampoCmp
import es.rafael.calcnumerica.nativa.ui.comparaciones.EntradaCmp
import es.rafael.calcnumerica.nativa.ui.comparaciones.Herramienta
import es.rafael.calcnumerica.nativa.ui.contorno.CampoContorno
import es.rafael.calcnumerica.nativa.ui.contorno.EntradaCondicion
import es.rafael.calcnumerica.nativa.ui.contorno.EntradaContorno
import es.rafael.calcnumerica.nativa.ui.contorno.TipoCondicion
import es.rafael.calcnumerica.nativa.ui.derivadas.CampoDeriv
import es.rafael.calcnumerica.nativa.ui.derivadas.EntradaDeriv
import es.rafael.calcnumerica.nativa.ui.dispersos.CampoDisperso
import es.rafael.calcnumerica.nativa.ui.dispersos.EntradaDispersa
import es.rafael.calcnumerica.nativa.ui.dispersos.OrigenB
import es.rafael.calcnumerica.nativa.ui.dispersos.TipoEntradaDispersa
import es.rafael.calcnumerica.nativa.ui.dispersos.TipoGeneradorDisperso
import es.rafael.calcnumerica.nativa.ui.edo.CampoEdo
import es.rafael.calcnumerica.nativa.ui.edo.EntradaEdo
import es.rafael.calcnumerica.nativa.ui.edo.esCampo
import es.rafael.calcnumerica.nativa.ui.edo.esIntegrador
import es.rafael.calcnumerica.nativa.ui.edo.pideH
import es.rafael.calcnumerica.nativa.ui.edo.pideTolerancia
import es.rafael.calcnumerica.nativa.ui.graficos3d.CampoTresD
import es.rafael.calcnumerica.nativa.ui.graficos3d.EntradaTresD
import es.rafael.calcnumerica.nativa.ui.graficos3d.TipoTresD
import es.rafael.calcnumerica.nativa.ui.integrales.CampoInteg
import es.rafael.calcnumerica.nativa.ui.integrales.EntradaInteg
import es.rafael.calcnumerica.nativa.ui.interpolacion.CampoInterp
import es.rafael.calcnumerica.nativa.ui.interpolacion.EntradaInterp
import es.rafael.calcnumerica.nativa.ui.interpolacion.FuenteDatos
import es.rafael.calcnumerica.nativa.ui.interpolacion.esAjuste
import es.rafael.calcnumerica.nativa.ui.interpolacion.iterativo
import es.rafael.calcnumerica.nativa.ui.matrices.EntradaMatrices
import es.rafael.calcnumerica.nativa.ui.matrices.GrillaMatriz
import es.rafael.calcnumerica.nativa.ui.multiples.EntradaMultiple
import es.rafael.calcnumerica.nativa.ui.nolineales.CampoNoLineal
import es.rafael.calcnumerica.nativa.ui.nolineales.EntradaNoLineal
import es.rafael.calcnumerica.nativa.ui.optimizacion.CampoOptimizacion
import es.rafael.calcnumerica.nativa.ui.optimizacion.EntradaOptimizacion
import es.rafael.calcnumerica.nativa.ui.optimizacion.conCotas
import es.rafael.calcnumerica.nativa.ui.optimizacion.conRestricciones
import es.rafael.calcnumerica.nativa.ui.optimizacion.esLineal
import es.rafael.calcnumerica.nativa.ui.optimizacion.esPareto
import es.rafael.calcnumerica.nativa.ui.optimizacion.esUnaVariable
import es.rafael.calcnumerica.nativa.ui.raices.CampoLab
import es.rafael.calcnumerica.nativa.ui.raices.CampoRaices
import es.rafael.calcnumerica.nativa.ui.raices.EntradaLab
import es.rafael.calcnumerica.nativa.ui.raices.EntradaRaices
import es.rafael.calcnumerica.nativa.ui.raices.usa
import es.rafael.calcnumerica.nativa.ui.raices.ModoLab

/*
 * Los datos de cada formulario que van al informe PDF («Datos del problema»): el nombre del campo (el mismo que usan los mensajes de error)
 * y lo escrito ([t] da los textos de las opciones: métodos, esquemas…), SOLO de los campos que usa el método elegido (los deshabilitados en pantalla no salen). Los vacíos los quita el constructor.
 */

private fun si(condicion: Boolean, etiqueta: Int, valor: String): Pair<Int, String>? = if (condicion) etiqueta to valor else null

internal fun EntradaRaices.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    val usa = usa()
    return listOfNotNull(
        CampoRaices.FUNCION.nombre to funcion,
        si(ParametroId.INTERVALO in usa, CampoRaices.A.nombre, a), si(ParametroId.INTERVALO in usa, CampoRaices.B.nombre, b),
        si(ParametroId.PUNTO_INICIAL in usa, CampoRaices.X0.nombre, x0), si(ParametroId.SEGUNDO_PUNTO in usa, CampoRaices.X1.nombre, x1),
        si(ParametroId.DERIVADA in usa, CampoRaices.DERIVADA.nombre, derivada), si(ParametroId.SEGUNDA_DERIVADA in usa, CampoRaices.SEGUNDA.nombre, segunda),
        si(ParametroId.MULTIPLICIDAD in usa, CampoRaices.MULTIPLICIDAD.nombre, multiplicidad),
        CampoRaices.TOL_ABS.nombre to tolAbs, CampoRaices.TOL_REL.nombre to tolRel, CampoRaices.MAX_ITER.nombre to maxIter,
    )
}

internal fun EntradaLab.paraInforme(t: (Int) -> String): List<Pair<Int, String>> = listOfNotNull(
    CampoLab.FUNCION.nombre to funcion,
    CampoLab.A.nombre to a, CampoLab.B.nombre to b,
    si(modo != ModoLab.SENSIBILIDAD, CampoLab.X0.nombre, x0),
    si(modo == ModoLab.REGIONES, CampoLab.DERIVADA.nombre, derivada), si(modo == ModoLab.REGIONES, CampoLab.PUNTOS.nombre, puntos),
    si(modo == ModoLab.SENSIBILIDAD, CampoLab.PARAMETRO.nombre, parametro), si(modo == ModoLab.SENSIBILIDAD, CampoLab.DESDE.nombre, desde),
    si(modo == ModoLab.SENSIBILIDAD, CampoLab.HASTA.nombre, hasta), si(modo == ModoLab.SENSIBILIDAD, CampoLab.PASOS.nombre, pasos),
    CampoLab.TOL_ABS.nombre to tolAbs, CampoLab.TOL_REL.nombre to tolRel, CampoLab.MAX_ITER.nombre to maxIter,
)

internal fun EntradaDeriv.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    val usa = metodo.parametros
    val datos = metodo == MetodoId.DERIV_DATOS
    return listOfNotNull(
        si(!datos, CampoDeriv.FUNCION.nombre, funcion), si(!datos, CampoDeriv.VARIABLES.nombre, variables), CampoDeriv.PUNTO.nombre to punto,
        si(ParametroId.VARIABLE_PARCIAL in usa, CampoDeriv.RESPECTO.nombre, respecto), si(ParametroId.ORDEN_DERIVADA in usa, CampoDeriv.ORDEN.nombre, orden),
        si(ParametroId.ESQUEMA_DIFERENCIAS in usa, R.string.inf_esquema, t(when (esquema) { Esquema.PROGRESIVA -> R.string.dv_esquema_progresiva; Esquema.REGRESIVA -> R.string.dv_esquema_regresiva; Esquema.CENTRADA -> R.string.dv_esquema_centrada })),
        si(ParametroId.ORDEN_PRECISION in usa, CampoDeriv.PRECISION.nombre, precision), si(ParametroId.PASO_H in usa, CampoDeriv.H.nombre, h),
        si(ParametroId.NIVELES_RICHARDSON in usa, CampoDeriv.NIVELES.nombre, niveles),
        si(datos, CampoDeriv.TABLA.nombre, tabla), si(datos, CampoDeriv.GRADO.nombre, grado), si(datos, CampoDeriv.VENTANA.nombre, ventana),
    )
}

internal fun EntradaInteg.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    val usa = metodo.parametros
    return listOfNotNull(
        CampoInteg.FUNCION.nombre to funcion, si(ParametroId.INTERVALO in usa, CampoInteg.A.nombre, a), si(ParametroId.INTERVALO in usa, CampoInteg.B.nombre, b),
        si(ParametroId.PESO_GAUSS in usa, R.string.ig_peso, t(when (peso) { PesoGauss.LAGUERRE -> R.string.ig_peso_formula_laguerre; PesoGauss.HERMITE -> R.string.ig_peso_formula_hermite; PesoGauss.JACOBI -> R.string.ig_peso_formula_jacobi })),
        si(ParametroId.PESO_GAUSS in usa && peso != PesoGauss.HERMITE, CampoInteg.ALFA.nombre, alfa),
        si(ParametroId.PESO_GAUSS in usa && peso == PesoGauss.JACOBI, CampoInteg.BETA.nombre, beta),
        si(ParametroId.NUM_NODOS in usa, CampoInteg.NODOS.nombre, nodos),
        si(ParametroId.NUM_SUBINTERVALOS in usa, CampoInteg.N.nombre, n),
        si(ParametroId.FRECUENCIA in usa, CampoInteg.OMEGA.nombre, omega),
        si(ParametroId.TIPO_OSCILACION in usa, R.string.inf_oscilacion, if (seno) "sin(ωx)" else "cos(ωx)"),
        si(ParametroId.PUNTO_SINGULAR in usa, CampoInteg.SINGULAR.nombre, singular),
        si(ParametroId.PUNTOS_ESPECIALES in usa, CampoInteg.PUNTOS_ESPECIALES.nombre, puntosEspeciales),
        si(ParametroId.NUM_PUNTOS_SALIDA in usa, CampoInteg.PUNTOS_SALIDA.nombre, puntosSalida),
        si(ParametroId.TOLERANCIA_RELATIVA in usa, CampoInteg.TOL_ABS.nombre, tolAbs), si(ParametroId.TOLERANCIA_RELATIVA in usa, CampoInteg.TOL_REL.nombre, tolRel),
        si(ParametroId.MAX_SUBDIVISIONES in usa, CampoInteg.MAX_SUB.nombre, maxSubdivisiones),
        si(ParametroId.NIVELES_RICHARDSON in usa, CampoInteg.NIVELES.nombre, niveles),
        si(ParametroId.NUM_MUESTRAS in usa, CampoInteg.MUESTRAS.nombre, muestras),
        si(ParametroId.TIPO_MUESTREO in usa, R.string.inf_muestreo, t(if (halton) R.string.mc_halton else R.string.mc_aleatorio)),
        si(ParametroId.SEMILLA in usa && !halton, CampoInteg.SEMILLA.nombre, semilla),
    )
}

internal fun EntradaEdo.paraInforme(t: (Int) -> String): List<Pair<Int, String>> = if (metodo.esCampo()) listOf(
    CampoEdo.ECUACIONES.nombre to ecuaciones, CampoEdo.X_DESDE.nombre to xDesde, CampoEdo.X_HASTA.nombre to xHasta, CampoEdo.Y_DESDE.nombre to yDesde,
    CampoEdo.Y_HASTA.nombre to yHasta, CampoEdo.MALLA.nombre to malla, CampoEdo.ISOCLINAS.nombre to isoclinas, CampoEdo.TIEMPO.nombre to tiempo,
) else listOfNotNull(
    CampoEdo.ECUACIONES.nombre to ecuaciones, CampoEdo.INICIALES.nombre to iniciales, CampoEdo.T0.nombre to t0, CampoEdo.T1.nombre to t1,
    si(metodo.pideH(), CampoEdo.PASO.nombre, paso),
    si(metodo.pideTolerancia(), CampoEdo.RTOL.nombre, rtol), si(metodo.pideTolerancia(), CampoEdo.ATOL.nombre, atol),
    si(Integrador.esAdaptativo(metodo), CampoEdo.PUNTOS.nombre, puntos),
    si(metodo.esIntegrador(), CampoEdo.EVENTO.nombre, evento), si(metodo.esIntegrador() && conservada.isNotBlank(), CampoEdo.CONSERVADA.nombre, conservada),
    si(metodo == MetodoId.EDO_REFINAMIENTO, R.string.inf_metodo_base, t(base.nombreRes())), si(metodo == MetodoId.EDO_REFINAMIENTO, CampoEdo.NIVELES.nombre, niveles),
    si(metodo == MetodoId.EDO_COMPARATIVA, CampoEdo.ESQUEMAS.nombre, esquemas.joinToString(", ") { t(it.nombreRes()) }),
)

/** Una condición de contorno en notación matemática: y(a) = 0, y′(b) = 1 o 1·y(a) + 2·y′(a) = 3. */
private fun EntradaCondicion.texto(extremo: String): String = when (tipo) {
    TipoCondicion.DIRICHLET -> "y($extremo) = $valor"
    TipoCondicion.NEUMANN -> "y′($extremo) = $valor"
    TipoCondicion.ROBIN -> "$cy·y($extremo) + $cd·y′($extremo) = $gamma"
}

internal fun EntradaContorno.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    val disparo = metodo == MetodoId.BVP_DISPARO
    return listOfNotNull(
        si(disparo, CampoContorno.G.nombre, g), si(!disparo, CampoContorno.P.nombre, p), si(!disparo, CampoContorno.Q.nombre, q), si(!disparo, CampoContorno.R_.nombre, r),
        CampoContorno.A.nombre to a, CampoContorno.B.nombre to b,
        CampoContorno.IZQUIERDA.nombre to izquierda.texto("a"), CampoContorno.DERECHA.nombre to derecha.texto("b"),
        CampoContorno.N.nombre to n, si(disparo, CampoContorno.RTOL.nombre, rtol), si(disparo, CampoContorno.ESTIMACION.nombre, estimacion),
        CampoContorno.EVALUAR.nombre to evaluar,
    )
}

private fun es.rafael.calcnumerica.nativa.ui.espectral.CondicionHomogenea.texto(extremo: String): String = when (tipo) {
    TipoCondicion.DIRICHLET -> "y($extremo) = 0"
    TipoCondicion.NEUMANN -> "y′($extremo) = 0"
    TipoCondicion.ROBIN -> "$cy·y($extremo) + $cd·y′($extremo) = 0"
}

/** Fase 23B. */
internal fun es.rafael.calcnumerica.nativa.ui.espectral.EntradaSturmLiouville.paraInforme(@Suppress("UNUSED_PARAMETER") t: (Int) -> String): List<Pair<Int, String>> {
    val c = es.rafael.calcnumerica.nativa.ui.espectral.CampoSturmLiouville.entries
    return listOf(c[0].nombre to p, c[1].nombre to q, c[2].nombre to w, c[3].nombre to a, c[4].nombre to b, c[5].nombre to izquierda.texto("a"), c[6].nombre to derecha.texto("b"), c[7].nombre to n, c[8].nombre to k)
}

/** Fase 23C. */
internal fun es.rafael.calcnumerica.nativa.ui.espectral.EntradaSchrodinger.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    val c = es.rafael.calcnumerica.nativa.ui.espectral.CampoSchrodinger.entries
    val paredes = listOfNotNull(if (paredA) "a" else null, if (paredB) "b" else null).joinToString(", ").ifEmpty { "—" }
    return listOf(
        R.string.sch_inf_unidades to t(if (unidades == es.rafael.calcnumerica.core.physics.UnidadesSchrodinger.ADIMENSIONALES) R.string.sch_adimensionales else R.string.sch_electron),
        c[0].nombre to v, c[1].nombre to masa, c[2].nombre to a, c[3].nombre to b, R.string.sch_inf_paredes to paredes, c[4].nombre to n, c[5].nombre to k,
    )
}

/** Fase 23E. */
internal fun es.rafael.calcnumerica.nativa.ui.fisica.EntradaOsciladores.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    val cadena = tipo == es.rafael.calcnumerica.nativa.ui.fisica.TipoSistemaOsc.CADENA
    val temporal = operacion == MetodoId.FIS_RESPUESTA_OSCILADORES
    val frec = operacion == MetodoId.FIS_RESPUESTA_FRECUENCIA
    val extremos = listOfNotNull(if (izquierdaFija) t(R.string.os_izquierda_fija) else null, if (derechaFija) t(R.string.os_derecha_fija) else null).joinToString(", ").ifEmpty { "—" }
    return listOfNotNull(
        si(cadena, es.rafael.calcnumerica.nativa.ui.fisica.CampoOsc.MASAS.nombre, masas), si(cadena, es.rafael.calcnumerica.nativa.ui.fisica.CampoOsc.RESORTES.nombre, resortes), si(cadena, es.rafael.calcnumerica.nativa.ui.fisica.CampoOsc.AMORTIGUADORES.nombre, amortiguadores), si(cadena, R.string.os_inf_extremos, extremos),
        si(!cadena, es.rafael.calcnumerica.nativa.ui.fisica.CampoOsc.M.nombre, matrizM), si(!cadena, es.rafael.calcnumerica.nativa.ui.fisica.CampoOsc.K.nombre, matrizK), si(!cadena, es.rafael.calcnumerica.nativa.ui.fisica.CampoOsc.C.nombre, matrizC),
        si(temporal, es.rafael.calcnumerica.nativa.ui.fisica.CampoOsc.Q0.nombre, q0), si(temporal, es.rafael.calcnumerica.nativa.ui.fisica.CampoOsc.V0.nombre, v0), si(temporal, es.rafael.calcnumerica.nativa.ui.fisica.CampoOsc.FUERZAS.nombre, fuerzas), si(temporal, es.rafael.calcnumerica.nativa.ui.fisica.CampoOsc.T1.nombre, t1), si(temporal, es.rafael.calcnumerica.nativa.ui.fisica.CampoOsc.PASO.nombre, paso),
        si(frec, es.rafael.calcnumerica.nativa.ui.fisica.CampoOsc.F0.nombre, f0), si(frec, es.rafael.calcnumerica.nativa.ui.fisica.CampoOsc.W_DESDE.nombre, wDesde), si(frec, es.rafael.calcnumerica.nativa.ui.fisica.CampoOsc.W_HASTA.nombre, wHasta), si(frec, es.rafael.calcnumerica.nativa.ui.fisica.CampoOsc.PUNTOS.nombre, puntos),
    )
}

/** Fase 24A. */
internal fun es.rafael.calcnumerica.nativa.ui.fisica.EntradaCircuitos.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    val c = { x: es.rafael.calcnumerica.nativa.ui.fisica.CampoCirc -> x.nombre }
    val ac = operacion == MetodoId.CIRC_ALTERNA
    val bode = operacion == MetodoId.CIRC_BODE
    val tr = operacion == MetodoId.CIRC_TRANSITORIO
    return listOfNotNull(
        R.string.inf_metodo to t(operacion.nombreRes()), c(es.rafael.calcnumerica.nativa.ui.fisica.CampoCirc.NETLIST) to netlist.lines().filter { it.isNotBlank() }.joinToString("; "),
        si(ac, c(es.rafael.calcnumerica.nativa.ui.fisica.CampoCirc.FRECUENCIA), frecuencia.ifBlank { "SIN" }),
        si(bode, c(es.rafael.calcnumerica.nativa.ui.fisica.CampoCirc.ENTRADA), entrada.ifBlank { "—" }), si(bode, c(es.rafael.calcnumerica.nativa.ui.fisica.CampoCirc.SALIDA), salida),
        si(bode, c(es.rafael.calcnumerica.nativa.ui.fisica.CampoCirc.F_MIN), fMin), si(bode, c(es.rafael.calcnumerica.nativa.ui.fisica.CampoCirc.F_MAX), fMax), si(bode, c(es.rafael.calcnumerica.nativa.ui.fisica.CampoCirc.PUNTOS), puntos),
        si(tr, c(es.rafael.calcnumerica.nativa.ui.fisica.CampoCirc.T_FINAL), tFinal), si(tr, c(es.rafael.calcnumerica.nativa.ui.fisica.CampoCirc.PASO), paso),
        si(tr, R.string.ci_inf_inicio, t(if (desdeContinua) R.string.ci_desde_continua else R.string.ci_inf_reposo)),
    )
}

/** Fase 24B. */
internal fun es.rafael.calcnumerica.nativa.ui.fisica.EntradaCalor.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    fun extremo(tipo: es.rafael.calcnumerica.core.physics.TipoFronteraTermica, valor: String, h: String, tInf: String, eps: String): String = when (tipo) {
        es.rafael.calcnumerica.core.physics.TipoFronteraTermica.TEMPERATURA -> "T = $valor"
        es.rafael.calcnumerica.core.physics.TipoFronteraTermica.FLUJO -> "q = $valor"
        es.rafael.calcnumerica.core.physics.TipoFronteraTermica.AISLADO -> t(R.string.ca_tipo_aislado)
        es.rafael.calcnumerica.core.physics.TipoFronteraTermica.CONVECCION -> "h = $h, T∞ = $tInf"
        es.rafael.calcnumerica.core.physics.TipoFronteraTermica.RADIACION -> "ε = $eps, T∞ = $tInf"
        es.rafael.calcnumerica.core.physics.TipoFronteraTermica.CONVECCION_RADIACION -> "h = $h, ε = $eps, T∞ = $tInf"
    }
    val c = { x: es.rafael.calcnumerica.nativa.ui.fisica.CampoCalor -> x.nombre }
    return listOfNotNull(
        c(es.rafael.calcnumerica.nativa.ui.fisica.CampoCalor.L) to l, R.string.ca_inf_material to "$k; $rho; $c",
        c(es.rafael.calcnumerica.nativa.ui.fisica.CampoCalor.INICIAL) to inicial + " " + t(if (kelvin) R.string.ca_unidad_k else R.string.ca_unidad_c),
        si(fuente.isNotBlank(), c(es.rafael.calcnumerica.nativa.ui.fisica.CampoCalor.FUENTE), fuente),
        R.string.ca_inf_extremos to extremo(izqTipo, izqValor, izqH, izqTInf, izqEps) + " | " + extremo(derTipo, derValor, derH, derTInf, derEps),
        R.string.ca_inf_esquema to t(if (crankNicolson) R.string.ca_crank_nicolson else R.string.ca_implicito),
        c(es.rafael.calcnumerica.nativa.ui.fisica.CampoCalor.T_FINAL) to tFinal, c(es.rafael.calcnumerica.nativa.ui.fisica.CampoCalor.NX) to nx, c(es.rafael.calcnumerica.nativa.ui.fisica.CampoCalor.NT) to nt,
    )
}

/** Fase 26N. */
internal fun es.rafael.calcnumerica.nativa.ui.fisica.EntradaTuberias.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    val c = { x: es.rafael.calcnumerica.nativa.ui.fisica.CampoTub -> x.nombre }
    return listOf(R.string.inf_metodo to t(operacion.nombreRes())) + if (operacion == MetodoId.FIS_TUBERIA) listOf(
        c(es.rafael.calcnumerica.nativa.ui.fisica.CampoTub.DIAMETRO) to diametro, c(es.rafael.calcnumerica.nativa.ui.fisica.CampoTub.RUGOSIDAD) to rugosidad,
        c(es.rafael.calcnumerica.nativa.ui.fisica.CampoTub.CAUDAL) to caudal, c(es.rafael.calcnumerica.nativa.ui.fisica.CampoTub.LONGITUD) to longitud,
        c(es.rafael.calcnumerica.nativa.ui.fisica.CampoTub.VISCOSIDAD) to viscosidad, c(es.rafael.calcnumerica.nativa.ui.fisica.CampoTub.DENSIDAD) to densidad,
    ) else listOf(
        c(es.rafael.calcnumerica.nativa.ui.fisica.CampoTub.NUDOS) to nudos.lines().filter { it.isNotBlank() }.joinToString("; "),
        c(es.rafael.calcnumerica.nativa.ui.fisica.CampoTub.TRAMOS) to tramos.lines().filter { it.isNotBlank() }.joinToString("; "),
        c(es.rafael.calcnumerica.nativa.ui.fisica.CampoTub.VISCOSIDAD) to viscosidad,
    )
}

/** Fase 26J. */
internal fun es.rafael.calcnumerica.nativa.ui.fisica.EntradaSchrodingerTiempo.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    val c = { x: es.rafael.calcnumerica.nativa.ui.fisica.CampoSchT -> x.nombre }
    return listOf(
        R.string.inf_metodo to t(MetodoId.FIS_SCHRODINGER_TIEMPO.nombreRes()), c(es.rafael.calcnumerica.nativa.ui.fisica.CampoSchT.POTENCIAL) to potencial,
        R.string.sq_inf_dominio to "[$a, $b], N = $n, m = $masa", R.string.sq_inf_paquete to "x₀ = $x0, σ₀ = $sigma0, k₀ = $k0",
        R.string.sq_inf_tiempo to "Δt = $dt, t = $tFinal", R.string.sq_absorbente to t(if (absorbente) R.string.sq_si else R.string.sq_no),
        c(es.rafael.calcnumerica.nativa.ui.fisica.CampoSchT.UMBRAL) to umbral,
    )
}

/** Fase 26H. */
internal fun es.rafael.calcnumerica.nativa.ui.bio.EntradaNeuronas.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    val c = { x: es.rafael.calcnumerica.nativa.ui.bio.CampoNeu -> x.nombre }
    val simular = modo == es.rafael.calcnumerica.nativa.ui.bio.ModoNeurona.SIMULAR
    return listOfNotNull(
        R.string.inf_metodo to t(operacion.nombreRes()), R.string.ne_inf_modo to t(modo.nombre),
        si(simular, c(es.rafael.calcnumerica.nativa.ui.bio.CampoNeu.CORRIENTE), corriente),
        si(!simular, R.string.ne_inf_intervalo, "$iMin … $iMax ($puntos)"),
        c(es.rafael.calcnumerica.nativa.ui.bio.CampoNeu.T_FINAL) to tFinal,
    )
}

/** Fase 26C. */
internal fun es.rafael.calcnumerica.nativa.ui.bio.EntradaEnzimas.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    val lineas = { x: String -> x.lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString("; ") }
    return listOf(R.string.inf_metodo to t(operacion.nombreRes())) + if (operacion == MetodoId.BIO_DOSIS_RESPUESTA) {
        listOf(R.string.en_campo_dosis to lineas(dosis))
    } else {
        listOf(R.string.en_inf_modelo to t(es.rafael.calcnumerica.nativa.ui.bio.nombreModeloEnzima(modelo)), R.string.en_campo_datos to lineas(datos))
    } + listOf(R.string.en_campo_nivel to "$nivel %")
}

/** Fase 26F. */
internal fun es.rafael.calcnumerica.nativa.ui.quimica.EntradaAcidoBase.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    val lineas = componentes.lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString("; ")
    val c = { x: es.rafael.calcnumerica.nativa.ui.quimica.CampoAB -> x.nombre }
    return listOf(R.string.inf_metodo to t(operacion.nombreRes()), c(es.rafael.calcnumerica.nativa.ui.quimica.CampoAB.COMPONENTES) to lineas) + if (operacion == MetodoId.QUIM_VALORACION) listOf(
        R.string.ab_inf_titulante to titulante, c(es.rafael.calcnumerica.nativa.ui.quimica.CampoAB.V0) to "$v0 mL", c(es.rafael.calcnumerica.nativa.ui.quimica.CampoAB.V_FINAL) to "$vFinal mL",
        c(es.rafael.calcnumerica.nativa.ui.quimica.CampoAB.PUNTOS) to puntos, c(es.rafael.calcnumerica.nativa.ui.quimica.CampoAB.PKW) to pKw,
    ) else listOf(c(es.rafael.calcnumerica.nativa.ui.quimica.CampoAB.PKW) to pKw)
}

/** Fase 26A. */
internal fun es.rafael.calcnumerica.nativa.ui.bio.EntradaFarmaco.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    val dos = modelo == es.rafael.calcnumerica.core.bio.ModeloPK.DOS_COMPARTIMENTOS
    val oral = via == es.rafael.calcnumerica.core.bio.ViaPK.ORAL
    val base = listOf(
        R.string.pk_inf_aviso to t(R.string.pk_aviso),
        R.string.inf_metodo to t(operacion.nombreRes()),
        R.string.pk_inf_modelo to t(es.rafael.calcnumerica.nativa.ui.bio.nombreModeloPK(modelo)) + " · " + t(es.rafael.calcnumerica.nativa.ui.bio.nombreViaPK(via)),
    )
    return base + if (operacion == MetodoId.BIO_FARMACO_AJUSTE) listOfNotNull(
        R.string.pk_inf_pauta to "$cantidad mg" + if (via == es.rafael.calcnumerica.core.bio.ViaPK.INFUSION) " en $duracion h" else "",
        si(oral, R.string.pk_campo_f, f),
        R.string.pk_campo_datos to datos.lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString("; "),
        R.string.pk_campo_nivel to "$nivel %",
    ) else listOfNotNull(
        R.string.pk_inf_pauta to "$nDosis × $cantidad mg cada $intervalo h" + if (via == es.rafael.calcnumerica.core.bio.ViaPK.INFUSION) " (infusión de $duracion h)" else "",
        R.string.pk_inf_parametros to "k₁₀ = $k10, V = $v" + (if (dos) ", k₁₂ = $k12, k₂₁ = $k21" else "") + if (oral) ", ka = $ka, F = $f" else "",
        R.string.pk_campo_t_final to tFinal,
    )
}

/** Fase 26O. */
internal fun es.rafael.calcnumerica.nativa.ui.quimica.EntradaCinetica.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    val c = { x: es.rafael.calcnumerica.nativa.ui.quimica.CampoCin -> x.nombre }
    val q = es.rafael.calcnumerica.nativa.ui.quimica.CampoCin.MECANISMO
    val base = listOf(R.string.inf_metodo to t(operacion.nombreRes()), c(q) to mecanismo.lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString("; "),
        c(es.rafael.calcnumerica.nativa.ui.quimica.CampoCin.PARAMETROS) to parametros, c(es.rafael.calcnumerica.nativa.ui.quimica.CampoCin.INICIALES) to iniciales)
    return base + when (operacion) {
        MetodoId.REAC_AJUSTE_K -> listOf(
            R.string.cq_inf_integrador to t(metodo.nombreRes()), c(es.rafael.calcnumerica.nativa.ui.quimica.CampoCin.AJUSTAR) to ajustar,
            c(es.rafael.calcnumerica.nativa.ui.quimica.CampoCin.OBSERVADAS) to observadas, c(es.rafael.calcnumerica.nativa.ui.quimica.CampoCin.DATOS) to datos.lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString("; "),
            c(es.rafael.calcnumerica.nativa.ui.quimica.CampoCin.NIVEL) to "$nivel %",
        )
        MetodoId.REAC_CINETICA_ESTOCASTICA -> listOf(
            c(es.rafael.calcnumerica.nativa.ui.quimica.CampoCin.T_FINAL) to tFinal, c(es.rafael.calcnumerica.nativa.ui.quimica.CampoCin.REALIZACIONES) to realizaciones,
            c(es.rafael.calcnumerica.nativa.ui.quimica.CampoCin.SEMILLA) to semilla,
        )
        else -> listOfNotNull(
            R.string.cq_inf_integrador to t(metodo.nombreRes()), c(es.rafael.calcnumerica.nativa.ui.quimica.CampoCin.T_FINAL) to tFinal,
            si(intermedias.isNotBlank(), c(es.rafael.calcnumerica.nativa.ui.quimica.CampoCin.INTERMEDIAS), intermedias),
        )
    }
}

/** Fase 26K. */
internal fun es.rafael.calcnumerica.nativa.ui.fisica.EntradaOptica.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    val c = { x: es.rafael.calcnumerica.nativa.ui.fisica.CampoOpt -> x.nombre }
    val o = es.rafael.calcnumerica.nativa.ui.fisica.CampoOpt.ELEMENTOS
    val base = listOf(R.string.inf_metodo to t(operacion.nombreRes()))
    return base + when (operacion) {
        MetodoId.FIS_OPTICA_SNELL -> listOf(c(es.rafael.calcnumerica.nativa.ui.fisica.CampoOpt.INDICES) to indices, c(es.rafael.calcnumerica.nativa.ui.fisica.CampoOpt.ANGULO) to "$angulo°")
        MetodoId.FIS_FRAUNHOFER -> listOf(
            R.string.op_inf_abertura to t(abertura.nombre) + if (abertura == es.rafael.calcnumerica.nativa.ui.fisica.ModoAbertura.ESCRITA) ": $tramos" else ": a = $a" + (if (abertura != es.rafael.calcnumerica.nativa.ui.fisica.ModoAbertura.RENDIJA) ", d = $d" else "") + if (abertura == es.rafael.calcnumerica.nativa.ui.fisica.ModoAbertura.RED) ", N = $n" else "",
            c(es.rafael.calcnumerica.nativa.ui.fisica.CampoOpt.LAMBDA) to lambda, c(es.rafael.calcnumerica.nativa.ui.fisica.CampoOpt.MAXIMO) to "$maximo°",
        )
        MetodoId.FIS_FRESNEL_BORDE -> listOf(c(es.rafael.calcnumerica.nativa.ui.fisica.CampoOpt.LAMBDA) to lambda, c(es.rafael.calcnumerica.nativa.ui.fisica.CampoOpt.Z) to z, R.string.op_x_min to "$xMin … $xMax")
        else -> listOf(c(o) to elementos.lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString("; "), c(es.rafael.calcnumerica.nativa.ui.fisica.CampoOpt.OBJETO) to objeto, c(es.rafael.calcnumerica.nativa.ui.fisica.CampoOpt.ALTURA) to altura)
    }
}

/** Fase 26L. */
internal fun es.rafael.calcnumerica.nativa.ui.fisica.EntradaTermo.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    val base = listOf(R.string.inf_metodo to t(operacion.nombreRes()))
    return base + if (operacion == MetodoId.FIS_TERMO_CICLO) {
        val detalle = when (ciclo) {
            es.rafael.calcnumerica.nativa.ui.fisica.TipoCiclo.CARNOT -> "T = $tc K y $tf K; V = $v1 → $v2 L"
            es.rafael.calcnumerica.nativa.ui.fisica.TipoCiclo.OTTO -> "T₁ = $t1 K, r = $r, T₃ = $t3 K"
            es.rafael.calcnumerica.nativa.ui.fisica.TipoCiclo.DIESEL -> "T₁ = $t1 K, r = $r, corte $rc"
            es.rafael.calcnumerica.nativa.ui.fisica.TipoCiclo.BRAYTON -> "T₁ = $t1 K, P₂/P₁ = $rp, T₃ = $t3 K"
            es.rafael.calcnumerica.nativa.ui.fisica.TipoCiclo.ESCRITO -> "P = $pInicial bar, V = $vInicial L; " + procesos.lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString("; ")
        }
        listOf(R.string.tm_inf_ciclo to t(ciclo.nombre) + ": " + detalle, R.string.tm_campo_gamma to gamma, R.string.tm_campo_n to n)
    } else {
        listOf(R.string.tm_inf_gas to t(es.rafael.calcnumerica.nativa.ui.fisica.nombreEcuacionEstado(ecuacion)) + if (ecuacion != es.rafael.calcnumerica.core.physics.EcuacionEstado.IDEAL) " (a = $a, b = $b)" else "",
            R.string.tm_campo_temperaturas to "$temperaturas K", R.string.tm_campo_v_min to "$vMin … $vMax L/mol")
    }
}

/** Fase 26I. */
internal fun es.rafael.calcnumerica.nativa.ui.bio.EntradaRD.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    val escrito = modelo == es.rafael.calcnumerica.core.bio.ModeloRD.ESCRITO
    val base = listOfNotNull(
        R.string.inf_metodo to t(operacion.nombreRes()), R.string.rd_inf_modelo to t(es.rafael.calcnumerica.nativa.ui.bio.nombreModeloRD(modelo)),
        R.string.rd_campo_parametros to parametros, si(escrito, R.string.rd_campo_f, f), si(escrito, R.string.rd_campo_g, g), R.string.rd_campo_du to du, R.string.rd_campo_dv to dv,
    )
    return base + if (operacion == MetodoId.BIO_REACCION_DIFUSION) listOf(
        R.string.rd_inf_dominio to (if (dosD) "2D" else "1D") + ", $celdas celdas, L = $longitud" + if (periodico) ", periódico" else ", flujo nulo",
        R.string.rd_campo_dt to dt, R.string.rd_campo_t_final to tFinal, R.string.rd_campo_semilla to semilla,
    ) else emptyList()
}

/** Fase 26M. */
internal fun es.rafael.calcnumerica.nativa.ui.fisica.EntradaMC.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    val base = listOf(R.string.inf_metodo to t(operacion.nombreRes()))
    val din = t(es.rafael.calcnumerica.nativa.ui.fisica.nombreDinamicaIsing(dinamica))
    return base + when (operacion) {
        MetodoId.FIS_ISING -> listOf(R.string.mc_inf_red to "$lado × $lado, $din", R.string.mc_campo_temperatura to temperatura, R.string.mc_campo_campo to campo, R.string.mc_campo_barridos to barridos, R.string.mc_campo_semilla to semilla)
        MetodoId.FIS_ISING_BARRIDO -> listOf(R.string.mc_inf_red to "$lado × $lado, $din", R.string.mc_campo_temperatura to "$tMin … $tMax ($nT)", R.string.mc_campo_campo to campo,
            R.string.mc_campo_termalizacion to termalizacion, R.string.mc_campo_medida to medida, R.string.mc_campo_semilla to semilla)
        MetodoId.FIS_CAMINATA -> listOf(R.string.mc_campo_dimension to dimension, R.string.mc_campo_pasos to pasos, R.string.mc_campo_caminantes to caminantes, R.string.mc_campo_semilla to semilla)
        else -> listOf(R.string.mc_inf_red to "$lado × $lado", R.string.mc_campo_p to p, R.string.mc_campo_replicas to replicas, R.string.mc_campo_p_min to "$pMin … $pMax ($puntos)", R.string.mc_campo_semilla to semilla)
    }
}

/** Fase 26G. */
internal fun es.rafael.calcnumerica.nativa.ui.bio.EntradaGenetica.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    val c = { x: es.rafael.calcnumerica.nativa.ui.bio.CampoGen -> x.nombre }
    val base = listOf(R.string.inf_metodo to t(operacion.nombreRes()))
    return base + when (operacion) {
        MetodoId.BIO_HARDY_WEINBERG -> listOf(R.string.ge_inf_recuentos to "$nAA; $nAa; $naa")
        else -> listOfNotNull(
            c(es.rafael.calcnumerica.nativa.ui.bio.CampoGen.P0) to p0, c(es.rafael.calcnumerica.nativa.ui.bio.CampoGen.EFICACIAS) to eficacias,
            R.string.ge_inf_mutacion to "$mu; $nu", c(es.rafael.calcnumerica.nativa.ui.bio.CampoGen.GENERACIONES) to generaciones,
            si(operacion == MetodoId.BIO_WRIGHT_FISHER, c(es.rafael.calcnumerica.nativa.ui.bio.CampoGen.N), n),
            si(operacion == MetodoId.BIO_WRIGHT_FISHER, c(es.rafael.calcnumerica.nativa.ui.bio.CampoGen.REPLICAS), replicas),
            si(operacion == MetodoId.BIO_WRIGHT_FISHER, c(es.rafael.calcnumerica.nativa.ui.bio.CampoGen.SEMILLA), semilla),
        )
    }
}

/** Fase 26E. */
internal fun es.rafael.calcnumerica.nativa.ui.fisica.EntradaElectrostatica.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    val c = { x: es.rafael.calcnumerica.nativa.ui.fisica.CampoElec -> x.nombre }
    val fuentes = when (operacion) {
        MetodoId.FIS_ELECTROSTATICA -> listOfNotNull(
            si(cargas.isNotBlank(), c(es.rafael.calcnumerica.nativa.ui.fisica.CampoElec.CARGAS), cargas.lines().filter { it.isNotBlank() }.joinToString("; ")),
            si(hilos.isNotBlank(), c(es.rafael.calcnumerica.nativa.ui.fisica.CampoElec.HILOS), hilos.lines().filter { it.isNotBlank() }.joinToString("; ")),
        )
        MetodoId.FIS_MAGNETOSTATICA -> listOf(c(es.rafael.calcnumerica.nativa.ui.fisica.CampoElec.CORRIENTES) to corrientes.lines().filter { it.isNotBlank() }.joinToString("; "))
        else -> listOf(c(es.rafael.calcnumerica.nativa.ui.fisica.CampoElec.CONDUCTORES) to conductores.lines().filter { it.isNotBlank() }.joinToString("; "))
    }
    return listOf(R.string.inf_metodo to t(operacion.nombreRes())) + fuentes + listOfNotNull(
        c(es.rafael.calcnumerica.nativa.ui.fisica.CampoElec.VISTA) to vista, si(punto.isNotBlank(), c(es.rafael.calcnumerica.nativa.ui.fisica.CampoElec.PUNTO), punto),
        si(circulo.isNotBlank() && operacion != MetodoId.FIS_CONDUCTORES, c(es.rafael.calcnumerica.nativa.ui.fisica.CampoElec.CIRCULO), circulo),
        c(es.rafael.calcnumerica.nativa.ui.fisica.CampoElec.CELDAS) to celdas,
    )
}

/** Fase 26D. */
internal fun es.rafael.calcnumerica.nativa.ui.fisica.EntradaMecanica.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    val c = { x: es.rafael.calcnumerica.nativa.ui.fisica.CampoMec -> x.nombre }
    val base = listOf(R.string.inf_metodo to t(operacion.nombreRes()), c(es.rafael.calcnumerica.nativa.ui.fisica.CampoMec.GRAVEDAD) to gravedad)
    return base + when (operacion) {
        MetodoId.FIS_PENDULO -> listOf(c(es.rafael.calcnumerica.nativa.ui.fisica.CampoMec.LONGITUD) to longitud, c(es.rafael.calcnumerica.nativa.ui.fisica.CampoMec.AMPLITUD) to "$amplitud°")
        MetodoId.FIS_DOBLE_PENDULO -> listOf(
            R.string.me_inf_masas to "$m1; $m2", R.string.me_inf_longitudes to "$l1; $l2", R.string.me_inf_angulos to "$theta1°; $theta2°", R.string.me_inf_velocidades to "$omega1; $omega2",
            c(es.rafael.calcnumerica.nativa.ui.fisica.CampoMec.T_FINAL) to tFinal, c(es.rafael.calcnumerica.nativa.ui.fisica.CampoMec.PASO) to paso, c(es.rafael.calcnumerica.nativa.ui.fisica.CampoMec.DELTA) to delta,
        )
        else -> listOfNotNull(
            c(es.rafael.calcnumerica.nativa.ui.fisica.CampoMec.V0) to v0, c(es.rafael.calcnumerica.nativa.ui.fisica.CampoMec.ANGULO) to "$angulo°",
            R.string.me_rozamiento to t(es.rafael.calcnumerica.nativa.ui.fisica.nombreRozamiento(rozamiento)),
            si(rozamiento != es.rafael.calcnumerica.core.physics.Rozamiento.NINGUNO, c(es.rafael.calcnumerica.nativa.ui.fisica.CampoMec.K), k),
        )
    }
}

/** Fase 24C. */
internal fun es.rafael.calcnumerica.nativa.ui.bio.EntradaCrecimiento.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    val c = { x: es.rafael.calcnumerica.nativa.ui.bio.CampoCrec -> x.nombre }
    val ajuste = operacion == MetodoId.BIO_CRECIMIENTO_AJUSTE
    if (operacion == MetodoId.BIO_LESLIE) {
        // fase 26B
        return listOfNotNull(
            R.string.inf_metodo to t(operacion.nombreRes()),
            si(matrizLeslie.isBlank(), R.string.cr_inf_leslie, "$fecundidades; $supervivencias; $poblacion; $generaciones"),
            si(matrizLeslie.isNotBlank(), c(es.rafael.calcnumerica.nativa.ui.bio.CampoCrec.MATRIZ_L), matrizLeslie.lines().filter { it.isNotBlank() }.joinToString("; ")),
            si(matrizLeslie.isNotBlank(), c(es.rafael.calcnumerica.nativa.ui.bio.CampoCrec.POBLACION), poblacion),
            si(matrizLeslie.isNotBlank(), c(es.rafael.calcnumerica.nativa.ui.bio.CampoCrec.GENERACIONES), generaciones),
        )
    }
    val ms = es.rafael.calcnumerica.nativa.ui.bio.InterpreteCrec.modelos(this).joinToString(", ") { t(es.rafael.calcnumerica.nativa.ui.bio.nombreModelo(it)) }
    return listOfNotNull(
        R.string.inf_metodo to t(operacion.nombreRes()), R.string.cr_inf_modelos to ms,
        si(!ajuste, R.string.cr_inf_parametros, "$n0; $r; $k; $nu"), si(!ajuste, c(es.rafael.calcnumerica.nativa.ui.bio.CampoCrec.T_FINAL), tFinal),
        si(ajuste && variable.isBlank(), c(es.rafael.calcnumerica.nativa.ui.bio.CampoCrec.DATOS), datos.lines().filter { it.isNotBlank() }.joinToString("; ")),
        si(ajuste && variable.isNotBlank(), c(es.rafael.calcnumerica.nativa.ui.bio.CampoCrec.VARIABLE), variable), si(ajuste, c(es.rafael.calcnumerica.nativa.ui.bio.CampoCrec.NIVEL), nivel),
    )
}

/** Fase 24E. */
internal fun es.rafael.calcnumerica.nativa.ui.bio.EntradaEcologia.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    val c = { x: es.rafael.calcnumerica.nativa.ui.bio.CampoEco -> x.nombre }
    val barrido = operacion == MetodoId.BIO_ECOLOGIA_BARRIDO
    val escrito = tipo == es.rafael.calcnumerica.nativa.ui.bio.TipoModeloEco.ESCRITO
    return listOfNotNull(
        R.string.inf_metodo to t(operacion.nombreRes()), R.string.ec_inf_modelo to t(tipo.nombre),
        si(!escrito, c(es.rafael.calcnumerica.nativa.ui.bio.CampoEco.PARAMETROS), parametros), si(escrito, c(es.rafael.calcnumerica.nativa.ui.bio.CampoEco.ECUACIONES), ecuaciones.lines().filter { it.isNotBlank() }.joinToString("; ")),
        c(es.rafael.calcnumerica.nativa.ui.bio.CampoEco.X0) to x0.ifBlank { "—" }, c(es.rafael.calcnumerica.nativa.ui.bio.CampoEco.T1) to t1,
        si(barrido, c(es.rafael.calcnumerica.nativa.ui.bio.CampoEco.PARAMETRO_BARRIDO), "$parametroBarrido: $desde … $hasta ($puntos)"),
        si(barrido, R.string.ec_inf_medida, medida.name.lowercase()),
    )
}

/** Fase 24F. */
internal fun es.rafael.calcnumerica.nativa.ui.bio.EntradaEpidemia.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    val c = { x: es.rafael.calcnumerica.nativa.ui.bio.CampoEpi -> x.nombre }
    val escrito = tipo == es.rafael.calcnumerica.nativa.ui.bio.TipoModeloEpi.ESCRITO
    val est = operacion == MetodoId.REAC_GILLESPIE || operacion == MetodoId.REAC_TAU_LEAPING
    val barrido = operacion == MetodoId.BIO_EPIDEMIA_BARRIDO
    return listOfNotNull(
        R.string.inf_metodo to t(operacion.nombreRes()), R.string.ep_inf_modelo to t(tipo.nombre) + if (vital && !escrito) " + μ" else "",
        si(escrito, c(es.rafael.calcnumerica.nativa.ui.bio.CampoEpi.REACCIONES), reacciones.lines().filter { it.isNotBlank() }.joinToString("; ")),
        c(es.rafael.calcnumerica.nativa.ui.bio.CampoEpi.PARAMETROS) to parametros, c(es.rafael.calcnumerica.nativa.ui.bio.CampoEpi.N) to n, c(es.rafael.calcnumerica.nativa.ui.bio.CampoEpi.INICIALES) to iniciales,
        si(intervenciones.isNotBlank(), c(es.rafael.calcnumerica.nativa.ui.bio.CampoEpi.INTERVENCIONES), intervenciones.lines().filter { it.isNotBlank() }.joinToString("; ")),
        c(es.rafael.calcnumerica.nativa.ui.bio.CampoEpi.T1) to t1,
        si(est, c(es.rafael.calcnumerica.nativa.ui.bio.CampoEpi.REALIZACIONES), "$realizaciones (semilla $semilla)"),
        si(barrido, c(es.rafael.calcnumerica.nativa.ui.bio.CampoEpi.PARAMETRO_BARRIDO), "$parametroBarrido: $desde … $hasta ($puntos)"),
    )
}

/** Fases 24G y 24H. */
internal fun es.rafael.calcnumerica.nativa.ui.bio.EntradaTejido.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    val c = { x: es.rafael.calcnumerica.nativa.ui.bio.CampoTej -> x.nombre }
    val aut = operacion == MetodoId.REJILLA_AUTOMATA
    return listOfNotNull(
        R.string.inf_metodo to t(operacion.nombreRes()), c(es.rafael.calcnumerica.nativa.ui.bio.CampoTej.FILAS) to "$filas × $columnas" + if (periodico) " (" + t(R.string.te_periodico) + ")" else "",
        c(es.rafael.calcnumerica.nativa.ui.bio.CampoTej.PASOS) to pasos, c(es.rafael.calcnumerica.nativa.ui.bio.CampoTej.SEMILLA) to semilla,
        si(aut, c(es.rafael.calcnumerica.nativa.ui.bio.CampoTej.REGLA), regla), si(aut, R.string.te_patron_aleatorio, t(patron.nombre) + if (patron == es.rafael.calcnumerica.nativa.ui.bio.PatronVida.ALEATORIO) " ($densidad)" else ""),
        si(!aut, R.string.te_inf_tasas, "A: $divisionA, $muerteA; B: $divisionB, $muerteB; $migracion"),
        si(!aut, c(es.rafael.calcnumerica.nativa.ui.bio.CampoTej.FRACCION_B), fraccionB), si(!aut, c(es.rafael.calcnumerica.nativa.ui.bio.CampoTej.RADIO), radio),
        si(!aut, R.string.te_inf_energias, "$jAA, $jBB, $jAB, $jMedio; $temperatura"),
    )
}

/** Fase 23F. */
internal fun es.rafael.calcnumerica.nativa.ui.fisica.EntradaOrbital.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    val rk = metodo == MetodoId.EDO_RK45
    return listOfNotNull(
        R.string.ob_inf_dimension to dimension.toString(), es.rafael.calcnumerica.nativa.ui.fisica.CampoOrbital.CUERPOS.nombre to cuerpos.lines().filter { it.isNotBlank() }.joinToString("; "),
        es.rafael.calcnumerica.nativa.ui.fisica.CampoOrbital.G.nombre to g, es.rafael.calcnumerica.nativa.ui.fisica.CampoOrbital.SUAVIZADO.nombre to suavizado,
        R.string.inf_metodo to t(metodo.nombreRes()), es.rafael.calcnumerica.nativa.ui.fisica.CampoOrbital.T1.nombre to t1,
        si(!rk, es.rafael.calcnumerica.nativa.ui.fisica.CampoOrbital.PASO.nombre, paso), si(rk, es.rafael.calcnumerica.nativa.ui.fisica.CampoOrbital.RTOL.nombre, rtol), si(rk, es.rafael.calcnumerica.nativa.ui.fisica.CampoOrbital.PUNTOS.nombre, puntos),
    )
}

/** Fase 23H. */
internal fun es.rafael.calcnumerica.nativa.ui.fem.EntradaEF.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    val c = { x: es.rafael.calcnumerica.nativa.ui.fem.CampoEF -> x.nombre }
    val dos = dimension == 2
    val malla = operacion == MetodoId.MALLA_DELAUNAY
    val modal = operacion == MetodoId.FEM_MODAL
    return listOfNotNull(
        R.string.inf_metodo to t(operacion.nombreRes()),
        si(dos, c(es.rafael.calcnumerica.nativa.ui.fem.CampoEF.POLIGONO), poligono.lines().filter { it.isNotBlank() }.joinToString("; ")),
        si(dos && agujeros.isNotBlank(), c(es.rafael.calcnumerica.nativa.ui.fem.CampoEF.AGUJEROS), agujeros.lines().filter { it.isNotBlank() }.joinToString("; ")),
        si(dos, c(es.rafael.calcnumerica.nativa.ui.fem.CampoEF.AREA), areaMaxima), si(dos, c(es.rafael.calcnumerica.nativa.ui.fem.CampoEF.ANGULO), anguloMinimo),
        si(!dos, c(es.rafael.calcnumerica.nativa.ui.fem.CampoEF.A), a), si(!dos, c(es.rafael.calcnumerica.nativa.ui.fem.CampoEF.B), b), si(!dos, c(es.rafael.calcnumerica.nativa.ui.fem.CampoEF.ELEMENTOS), elementos),
        si(!malla, c(es.rafael.calcnumerica.nativa.ui.fem.CampoEF.K), k), si(!malla && !modal, c(es.rafael.calcnumerica.nativa.ui.fem.CampoEF.C), this.c), si(!malla && !modal, c(es.rafael.calcnumerica.nativa.ui.fem.CampoEF.F), f),
        si(dos && !malla, c(es.rafael.calcnumerica.nativa.ui.fem.CampoEF.DIRICHLET), dirichlet), si(dos && !malla && ladosNeumann.isNotBlank(), c(es.rafael.calcnumerica.nativa.ui.fem.CampoEF.NEUMANN), ladosNeumann),
        si(dos && !malla && ladosNeumann.isNotBlank(), c(es.rafael.calcnumerica.nativa.ui.fem.CampoEF.FLUJO), flujo),
        si(!dos, c(es.rafael.calcnumerica.nativa.ui.fem.CampoEF.IZQUIERDA), (if (izqNeumann) "u′(a) = " else "u(a) = ") + izqValor),
        si(!dos, c(es.rafael.calcnumerica.nativa.ui.fem.CampoEF.DERECHA), (if (derNeumann) "u′(b) = " else "u(b) = ") + derValor),
        si(!malla && !modal && exacta.isNotBlank(), c(es.rafael.calcnumerica.nativa.ui.fem.CampoEF.EXACTA), exacta),
        si(dos && !malla && !modal, c(es.rafael.calcnumerica.nativa.ui.fem.CampoEF.REFINAMIENTOS), refinamientos), si(modal, c(es.rafael.calcnumerica.nativa.ui.fem.CampoEF.MODOS), modos),
    )
}

internal fun EntradaMultiple.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    val nombres = coordenadas.variables(dimension)
    val limitesTexto = nombres.indices.joinToString("; ") { i -> "${nombres[i]} de ${limites[i].first} a ${limites[i].second}" }
    if (montecarlo) {
        return listOfNotNull(
            R.string.mu_integrando to integrando, R.string.mu_limites to limitesTexto, R.string.mc_muestras to muestras,
            R.string.inf_muestreo to t(if (halton) R.string.mc_halton else R.string.mc_aleatorio), si(!halton, R.string.mc_semilla, semilla),
        )
    }
    return listOf(R.string.mu_integrando to integrando, R.string.mu_limites to limitesTexto, R.string.inf_puntos_gauss to "$puntos", R.string.inf_tolerancia_relativa to tolRel)
}

internal fun EntradaInterp.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    val ajuste = metodo.esAjuste()
    return listOfNotNull(
        si(fuente == FuenteDatos.MANUAL, CampoInterp.PUNTOS.nombre, puntos), si(fuente != FuenteDatos.MANUAL, CampoInterp.VARIABLE.nombre, variable),
        si(metodo == MetodoId.AJUSTE_POLINOMICO || metodo == MetodoId.AJUSTE_ROBUSTO || metodo == MetodoId.SUAVIZADO_SAVITZKY_GOLAY, CampoInterp.GRADO.nombre, grado),
        si(metodo == MetodoId.SUAVIZADO_MEDIA_MOVIL || metodo == MetodoId.SUAVIZADO_SAVITZKY_GOLAY, CampoInterp.VENTANA.nombre, ventana),
        si(metodo == MetodoId.SUAVIZADO_SPLINE, R.string.inf_lambda, if (lambdaAuto) t(R.string.ip_lambda_gcv) else lambda),
        si(metodo == MetodoId.AJUSTE_BASES, CampoInterp.BASES.nombre, bases),
        si(metodo == MetodoId.AJUSTE_ROBUSTO || (metodo == MetodoId.AJUSTE_BASES && robusta), R.string.inf_perdida, t(if (perdida == Perdida.HUBER) R.string.ip_perdida_huber else R.string.ip_perdida_soft_l1)),
        si(metodo == MetodoId.AJUSTE_NO_LINEAL, CampoInterp.MODELO.nombre, modelo), si(metodo == MetodoId.AJUSTE_NO_LINEAL, CampoInterp.PARAMETROS.nombre, parametros),
        si(ajuste && iterativo(), CampoInterp.TOLERANCIA.nombre, tolerancia),
        si(ajuste && iterativo(), CampoInterp.ITERACIONES.nombre, maxIteraciones),
        si(metodo != MetodoId.SUAVIZADO_MEDIA_MOVIL && metodo != MetodoId.SUAVIZADO_SAVITZKY_GOLAY && metodo != MetodoId.SUAVIZADO_SPLINE, CampoInterp.EVALUAR.nombre, evaluar),
    )
}

internal fun EntradaOptimizacion.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    val op = operacion
    val una = esUnaVariable(op)
    return listOfNotNull(
        CampoOptimizacion.FUNCION.nombre to funcion, si(esPareto(op), CampoOptimizacion.FUNCION2.nombre, segundaFuncion),
        si(esLineal(op), R.string.inf_sentido, t(if (maximizar) R.string.ot_maximizar else R.string.ot_minimizar)),
        si(una, CampoOptimizacion.A.nombre, a), si(una, CampoOptimizacion.B.nombre, b),
        si(!una, CampoOptimizacion.VARIABLES.nombre, variables), si(!una && !es.rafael.calcnumerica.nativa.ui.optimizacion.enCaja(op) && !esLineal(op), CampoOptimizacion.PUNTO.nombre, punto),
        si(op == MetodoId.OPT_SENSIBILIDAD, CampoOptimizacion.PARAMETRO.nombre, parametro),
        si(op == MetodoId.OPT_SENSIBILIDAD, CampoOptimizacion.P0.nombre, p0), si(op == MetodoId.OPT_SENSIBILIDAD, CampoOptimizacion.P1.nombre, p1),
        si(conRestricciones(op) || esLineal(op), CampoOptimizacion.RESTRICCIONES.nombre, restricciones),
        si(esLineal(op) && libres.isNotBlank(), CampoOptimizacion.LIBRES.nombre, libres),
        si(op == MetodoId.OPT_PROGRAMACION_ENTERA, CampoOptimizacion.ENTERAS.nombre, enteras.ifBlank { t(R.string.inf_todas) }),
        si(op == MetodoId.OPT_PROGRAMACION_ENTERA, CampoOptimizacion.MAX_NODOS.nombre, maxNodos),
        si(conCotas(op), CampoOptimizacion.INFERIORES.nombre, inferiores), si(conCotas(op), CampoOptimizacion.SUPERIORES.nombre, superiores),
        si(op == MetodoId.OPT_MULTINICIO, CampoOptimizacion.ARRANQUES.nombre, arranques), si(es.rafael.calcnumerica.nativa.ui.optimizacion.enCaja(op), CampoOptimizacion.SEMILLA.nombre, semilla),
        si(esPareto(op) || op == MetodoId.OPT_SENSIBILIDAD, CampoOptimizacion.PUNTOS.nombre, puntos),
        si(op != MetodoId.OPT_CLASIFICAR && !esLineal(op), CampoOptimizacion.TOLERANCIA.nombre, tolerancia), si(op != MetodoId.OPT_CLASIFICAR && !esLineal(op), CampoOptimizacion.MAX_ITER.nombre, maxIteraciones),
    )
}

internal fun EntradaNoLineal.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    val continuacion = operacion == MetodoId.NOLINEAL_CONTINUACION
    return listOfNotNull(
        CampoNoLineal.ECUACIONES.nombre to ecuaciones, CampoNoLineal.VARIABLES.nombre to variables, CampoNoLineal.PUNTO.nombre to punto,
        si(continuacion, CampoNoLineal.PARAMETRO.nombre, parametro), si(continuacion, CampoNoLineal.LAMBDA0.nombre, lambda0),
        si(continuacion, CampoNoLineal.LAMBDA1.nombre, lambda1), si(continuacion, CampoNoLineal.PASOS.nombre, pasos),
        CampoNoLineal.TOLERANCIA.nombre to tolerancia, si(!continuacion, CampoNoLineal.MAX_ITER.nombre, maxIteraciones),
    )
}

internal fun EntradaDispersa.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    val comparaPrec = operacion == MetodoId.SPARSE_COMPARAR_PREC
    val efectivo = if (comparaPrec) metodoBase else operacion
    val gen = tipoEntrada == TipoEntradaDispersa.GENERADOR
    val tri = tipoEntrada == TipoEntradaDispersa.TRIDIAGONAL
    val coo = tipoEntrada == TipoEntradaDispersa.COO
    return listOfNotNull(
        si(gen, R.string.inf_matriz, t(when (generador) { TipoGeneradorDisperso.POISSON_1D -> R.string.dp_gen_poisson1d; TipoGeneradorDisperso.POISSON_2D -> R.string.dp_gen_poisson2d; TipoGeneradorDisperso.CONV_DIFUSION -> R.string.dp_gen_conv })), si(gen, CampoDisperso.TAMANO.nombre, tamano),
        si(gen && generador == TipoGeneradorDisperso.CONV_DIFUSION, CampoDisperso.PECLET.nombre, peclet),
        si(tri, CampoDisperso.N.nombre, n), si(tri, CampoDisperso.INFERIOR.nombre, inferior), si(tri, CampoDisperso.DIAGONAL.nombre, diagonal), si(tri, CampoDisperso.SUPERIOR.nombre, superior),
        si(coo, CampoDisperso.COO.nombre, this.coo.lines().filter { it.isNotBlank() }.joinToString("; ")),
        si(coo, CampoDisperso.COO_FILAS.nombre, cooFilas), si(coo, CampoDisperso.COO_COLUMNAS.nombre, cooColumnas),
        si(tipoEntrada == TipoEntradaDispersa.ARCHIVO, CampoDisperso.ARCHIVO.nombre, nombreArchivo),
        si(operacion == MetodoId.SPARSE_EIGS, CampoDisperso.NUM_AUTOVALORES.nombre, numeroAutovalores), si(operacion == MetodoId.SPARSE_EIGS, CampoDisperso.SIGMA.nombre, sigma),
        if (operacion == MetodoId.SPARSE_EIGS) null else R.string.inf_vector_b to t(when (origenB) { OrigenB.SOLUCION_UNOS -> R.string.dp_b_solucion; OrigenB.UNOS -> R.string.dp_b_unos; OrigenB.LISTA -> R.string.dp_b_lista }), si(origenB == OrigenB.LISTA, CampoDisperso.LISTA_B.nombre, listaB),
        si(!comparaPrec, R.string.inf_precondicionador, t(when (precondicionador) { TipoPrecondicionador.NINGUNO -> R.string.dp_prec_ninguno; TipoPrecondicionador.JACOBI -> R.string.dp_prec_jacobi; TipoPrecondicionador.ILU0 -> R.string.dp_prec_ilu0; TipoPrecondicionador.IC0 -> R.string.dp_prec_ic0 })), si(comparaPrec, R.string.inf_metodo_base, t(metodoBase.nombreRes())),
        si(operacion != MetodoId.SPARSE_EIGS, CampoDisperso.TOLERANCIA.nombre, tolerancia), si(operacion != MetodoId.SPARSE_EIGS, CampoDisperso.MAX_ITER.nombre, maxIteraciones),
        si(efectivo == MetodoId.SPARSE_GMRES || operacion == MetodoId.SPARSE_COMPARAR, CampoDisperso.REINICIO.nombre, reinicio),
    )
}

internal fun EntradaCmp.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    val edo = area == AreaCmp.EDO
    val deriv = area == AreaCmp.DERIVADAS
    val sens = herramienta == Herramienta.SENSIBILIDAD
    val conv = herramienta == Herramienta.CONVERGENCIA
    return listOfNotNull(
        si(edo, CampoCmp.ECUACION.nombre, ecuacion), si(edo, CampoCmp.Y0.nombre, y0), si(edo, CampoCmp.T0.nombre, t0), si(edo, CampoCmp.T1.nombre, t1),
        si(edo && herramienta == Herramienta.COMPARAR, CampoCmp.H.nombre, h),
        si(!edo, CampoCmp.FUNCION.nombre, funcion),
        si(!edo && !deriv, CampoCmp.A.nombre, a), si(!edo && !deriv, CampoCmp.B.nombre, b),
        si(deriv || (area == AreaCmp.RAICES && herramienta == Herramienta.COMPARAR), CampoCmp.PUNTO.nombre, punto),
        si(sens, CampoCmp.PARAMETRO.nombre, parametro), si(sens, CampoCmp.DESDE.nombre, desde), si(sens, CampoCmp.HASTA.nombre, hasta), si(sens, CampoCmp.PUNTOS.nombre, puntos),
        si(conv, R.string.inf_metodo, t(metodo.nombreRes())), si(conv && deriv, CampoCmp.PRECISION.nombre, precision),
        si(conv, CampoCmp.NIVELES.nombre, niveles), si(conv, CampoCmp.INICIAL.nombre, inicial), si(conv, CampoCmp.EXACTO.nombre, exacto),
    )
}

internal fun EntradaTresD.paraInforme(t: (Int) -> String): List<Pair<Int, String>> = if (tipo == TipoTresD.PARAMETRICA) listOf(
    CampoTresD.FX.nombre to fx, CampoTresD.FY.nombre to fy, CampoTresD.FZ.nombre to fz, CampoTresD.U0.nombre to u0, CampoTresD.U1.nombre to u1,
    CampoTresD.V0.nombre to v0, CampoTresD.V1.nombre to v1, CampoTresD.MALLA.nombre to malla,
) else if (tipo == TipoTresD.CAMPO) listOf(
    CampoTresD.FX.nombre to fx, CampoTresD.FY.nombre to fy, CampoTresD.FZ.nombre to fz, CampoTresD.X_MIN.nombre to xMin, CampoTresD.X_MAX.nombre to xMax,
    CampoTresD.Y_MIN.nombre to yMin, CampoTresD.Y_MAX.nombre to yMax, CampoTresD.Z_MIN.nombre to zMin, CampoTresD.Z_MAX.nombre to zMax, CampoTresD.MALLA.nombre to malla,
) else if (tipo == TipoTresD.IMPLICITA) listOf(
    CampoTresD.FUNCION.nombre to funcion, CampoTresD.X_MIN.nombre to xMin, CampoTresD.X_MAX.nombre to xMax, CampoTresD.Y_MIN.nombre to yMin, CampoTresD.Y_MAX.nombre to yMax,
    CampoTresD.Z_MIN.nombre to zMin, CampoTresD.Z_MAX.nombre to zMax, CampoTresD.MALLA.nombre to malla,
) else if (tipo == TipoTresD.SUPERFICIE || tipo == TipoTresD.REVOLUCION) listOf(
    CampoTresD.FUNCION.nombre to funcion, CampoTresD.X_MIN.nombre to xMin, CampoTresD.X_MAX.nombre to xMax,
    CampoTresD.Y_MIN.nombre to yMin, CampoTresD.Y_MAX.nombre to yMax, CampoTresD.MALLA.nombre to malla,
) else listOf(
    CampoTresD.FX.nombre to fx, CampoTresD.FY.nombre to fy, CampoTresD.FZ.nombre to fz,
    CampoTresD.T0.nombre to t0, CampoTresD.T1.nombre to t1, CampoTresD.PUNTOS.nombre to puntos,
)

/** Una matriz del editor tal como se escribió: [[1, 2], [3, 4]]. */
private fun GrillaMatriz.texto(): String =
    // una matriz importada grande no se escribe entera en el informe: su variable y su tamaño
    if (soloLectura || pendiente) "${variable?.let { "$it " } ?: ""}($filas×$columnas)"
    else (0 until filas).joinToString(", ", "[", "]") { i -> (0 until columnas).joinToString(", ", "[", "]") { j -> celda(i, j).ifBlank { "0" } } }

internal fun EntradaMatrices.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    val usa = operacion.parametros
    val fuente = ParametroId.VARIABLE_FUENTE in usa && variableFuente.isNotBlank()
    return listOfNotNull(
        if (fuente) R.string.mt_variable_fuente to variableFuente else R.string.mt_matriz_a to a.texto(),
        si(ParametroId.MATRIZ_B in usa, R.string.mt_matriz_b, b.texto()), si(ParametroId.VECTOR_B in usa, R.string.mt_vector_b, b.texto()),
        si(ParametroId.VECTOR_X in usa, if (operacion == MetodoId.SISTEMAS_DIAGNOSTICO) R.string.mt_x_diagnostico else R.string.mt_x0, c.texto()),
        si(ParametroId.OMEGA in usa, R.string.mt_omega, omega), si(ParametroId.TOLERANCIA_RELATIVA in usa, R.string.mt_tolerancia, tolerancia),
        si(ParametroId.MAX_ITERACIONES in usa, R.string.mt_max_iter, maxIteraciones), si(ParametroId.PERTURBACION in usa, R.string.mt_epsilon, epsilon),
        si(ParametroId.SEMILLA in usa, R.string.mt_semilla, semilla), si(ParametroId.EXPONENTE_MATRIZ in usa, R.string.mt_exponente, exponente),
        si(ParametroId.TIPO_NORMA in usa, R.string.mt_norma, t(when (norma) { TipoNorma.UNO -> R.string.mt_norma_1; TipoNorma.DOS -> R.string.mt_norma_2; TipoNorma.INFINITO -> R.string.mt_norma_inf; TipoNorma.FROBENIUS -> R.string.mt_norma_fro })),
    )
}

/** Fase 25B. */
internal fun es.rafael.calcnumerica.nativa.ui.vectorial.EntradaVectorial.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    val op = operacion
    val vars = coordenadas.variables(op.dimensionRegion)
    return listOfNotNull(
        R.string.cv_operacion to t(op.nombre),
        si(op.usaFuncion, R.string.cv_funcion, funcion), si(op.usaCampo, R.string.cv_campo, campo), si(op.usaPunto, R.string.cv_punto, punto),
        si(op.usaCurva, R.string.cv_curva, "$curva; t: $tA … $tB"), si(op.usaSuperficie, R.string.cv_superficie, "$superficie; u: $uA … $uB; v: $vA … $vB"),
        si(op.usaRegion, R.string.mu_limites, vars.indices.joinToString("; ") { "${vars[it]}: ${limites[it].first} … ${limites[it].second}" }),
        si(op.usaCaja, R.string.cv_caja_min, cajaMin), si(op.usaCaja, R.string.cv_caja_max, cajaMax),
    )
}

/** Fase 25C. */
internal fun es.rafael.calcnumerica.nativa.ui.compleja.EntradaCompleja.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    val op = operacion
    val contorno = when (tipo) {
        es.rafael.calcnumerica.nativa.ui.compleja.TipoContorno.CIRCULO -> "|z − ($centro)| = $radio"
        es.rafael.calcnumerica.nativa.ui.compleja.TipoContorno.RECTANGULO -> "[$x0, $x1] × [$y0, $y1]"
        es.rafael.calcnumerica.nativa.ui.compleja.TipoContorno.PARAMETRICO -> "$curva; t: $tA … $tB"
    }
    return listOfNotNull(
        R.string.cv_operacion to t(op.nombre), R.string.vc_funcion to funcion,
        si(op.usaContorno, R.string.vc_contorno, contorno), si(op == es.rafael.calcnumerica.nativa.ui.compleja.OperacionCompleja.RESIDUO, R.string.vc_punto, punto),
        si(op == es.rafael.calcnumerica.nativa.ui.compleja.OperacionCompleja.INTEGRAL_REAL, R.string.vc_r, r),
    )
}

/** Fase 25D. */
internal fun es.rafael.calcnumerica.nativa.ui.quenumero.EntradaQueNumero.paraInforme(@Suppress("UNUSED_PARAMETER") t: (Int) -> String): List<Pair<Int, String>> =
    listOfNotNull(R.string.qn_numero to numero, si(cifras.isNotBlank(), R.string.qn_cifras, cifras))

/** Fase 25E. */
internal fun es.rafael.calcnumerica.nativa.ui.grafos.EntradaGrafo.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    val op = operacion
    return if (op.esMarkov) listOfNotNull(
        R.string.cv_operacion to t(op.nombre), R.string.gr_matriz to matriz.lines().joinToString("; "),
        si(op == es.rafael.calcnumerica.nativa.ui.grafos.OperacionGrafo.MARKOV_PASOS, R.string.gr_inicial, inicial),
        si(op == es.rafael.calcnumerica.nativa.ui.grafos.OperacionGrafo.MARKOV_PASOS, R.string.gr_pasos, pasos),
    ) else listOfNotNull(
        R.string.cv_operacion to t(op.nombre), R.string.gr_aristas to aristas.lines().joinToString("; "),
        R.string.gr_tipo to t(if (dirigido) R.string.gr_dirigido else R.string.gr_no_dirigido),
        si(op.usaOrigen, R.string.gr_origen, origen), si(op.usaDestino, R.string.gr_destino, destino),
    )
}

/** Fase 25F. */
internal fun es.rafael.calcnumerica.nativa.ui.retardos.EntradaRetardo.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    val op = operacion
    return listOfNotNull(
        R.string.cv_operacion to t(op.nombre), R.string.re_estados to estados, R.string.re_deriva to deriva,
        si(op.estocastica, R.string.re_difusion, difusion), si(op.estocastica, R.string.re_x0, x0),
        si(!op.estocastica, R.string.re_retardos, retardos), si(!op.estocastica, R.string.re_historia, historia),
        R.string.re_t0 to t0, R.string.re_t1 to t1,
        si(op.estocastica && op != es.rafael.calcnumerica.nativa.ui.retardos.OperacionRetardo.ORDENES, R.string.re_pasos, pasos),
        si(op.estocastica, R.string.re_trayectorias, trayectorias), si(op.estocastica, R.string.re_semilla, semilla),
    )
}

/** Fase 25G. */
internal fun es.rafael.calcnumerica.nativa.ui.caos.EntradaCaos.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    val op = operacion
    return listOfNotNull(
        R.string.cv_operacion to t(op.nombre),
        si(op.usaEdo, R.string.ca2_estados, estados), si(op.usaEdo, R.string.ca2_ecuaciones, ecuaciones), si(op.usaEdo, R.string.ca2_inicial, inicial),
        si(op.usaEdo, R.string.ca2_paso, paso), si(op == es.rafael.calcnumerica.nativa.ui.caos.OperacionCaos.LYAPUNOV, R.string.ca2_transitorio, transitorio), si(op.usaEdo, R.string.ca2_tiempo, tiempo),
        si(op == es.rafael.calcnumerica.nativa.ui.caos.OperacionCaos.POINCARE, R.string.ca2_plano, "$plano = $valorPlano"),
        si(op == es.rafael.calcnumerica.nativa.ui.caos.OperacionCaos.HENON, R.string.ca2_a, a), si(op == es.rafael.calcnumerica.nativa.ui.caos.OperacionCaos.HENON, R.string.ca2_b, b), si(op == es.rafael.calcnumerica.nativa.ui.caos.OperacionCaos.HENON, R.string.ca2_iteraciones, iteraciones),
        si(op.usaVentana, R.string.ca2_ventana, "[$x0, $x1] × [$y0, $y1]"), si(op.usaVentana, R.string.ca2_resolucion, resolucion),
        si(op == es.rafael.calcnumerica.nativa.ui.caos.OperacionCaos.JULIA, R.string.ca2_c, c), si(op == es.rafael.calcnumerica.nativa.ui.caos.OperacionCaos.NEWTON, R.string.ca2_polinomio, polinomio),
    )
}

/** Fase 27A. */
internal fun es.rafael.calcnumerica.nativa.ui.algebrapoli.EntradaAlgebraPoli.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    return listOfNotNull(
        R.string.cv_operacion to t(operacion.nombre), R.string.ap_expresion to expresion, R.string.ap_variable to variable,
        if (operacion == es.rafael.calcnumerica.nativa.ui.algebrapoli.OperacionAlgebraPoli.MCD) R.string.ap_segunda to segunda else null,
    )
}

/** Fase 27B. */
internal fun es.rafael.calcnumerica.nativa.ui.primitivas.EntradaPrimitiva.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    return listOfNotNull(R.string.pri_funcion to funcion, R.string.pri_variable to variable + (if (positiva) " > 0" else ""), if (a.isNotBlank()) R.string.pri_limites to "[$a, $b]" else null)
}

/** Fase 27C. */
internal fun es.rafael.calcnumerica.nativa.ui.edoexacta.EntradaEdoExacta.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    return listOfNotNull(R.string.ee_ecuacion to ecuacion, if (t0.isNotBlank()) R.string.ee_valores to "$incognita($t0) = $valores" else null)
}

/** Fase 27D. */
internal fun es.rafael.calcnumerica.nativa.ui.integralesecuaciones.EntradaEcIntegral.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    return listOfNotNull(R.string.ei_nucleo to nucleo, if (operacion != es.rafael.calcnumerica.nativa.ui.integralesecuaciones.OperacionEcIntegral.VALORES) R.string.ei_f to f else null, if (operacion != es.rafael.calcnumerica.nativa.ui.integralesecuaciones.OperacionEcIntegral.VALORES) R.string.ei_lambda to lambda else null, R.string.ei_a to a, R.string.ei_b to b)
}

/** Fase 27E. */
internal fun es.rafael.calcnumerica.nativa.ui.multivariante.EntradaMultivariante.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    return listOf(R.string.mv_datos to datos.lines().count { it.isNotBlank() }.toString())
}

/** Fase 27F. */
internal fun es.rafael.calcnumerica.nativa.ui.combinatoria.EntradaCombinatoria.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    return listOfNotNull(R.string.cb_matriz to matriz.lines().joinToString("; "), if (vector1.isNotBlank()) R.string.cb_vector1 to vector1 else null, if (vector2.isNotBlank()) R.string.cb_demanda to vector2 else null)
}

/** Fase 27J. */
internal fun es.rafael.calcnumerica.nativa.ui.programas.EntradaProgramas.paraInforme(t: (Int) -> String): List<Pair<Int, String>> {
    return listOf(R.string.pg_fuente to fuente, R.string.pg_argumentos to argumentos)
}
