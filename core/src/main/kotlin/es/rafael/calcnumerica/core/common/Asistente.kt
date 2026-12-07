package es.rafael.calcnumerica.core.common

import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.deriv.FuncionMultivariable
import es.rafael.calcnumerica.core.linalg.ValoresPropios
import es.rafael.calcnumerica.core.ode.SistemaEdo
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/** Las cuatro áreas con asistente «¿qué método uso?» (fase 21L). */
enum class AreaAsistente { RAICES, INTEGRALES, EDO, OPTIMIZACION }

/** Las preguntas del asistente; su texto está en la app (strings.xml), aquí solo el árbol. */
enum class PreguntaAsistente(val area: AreaAsistente) {
    RZ_TODAS(AreaAsistente.RAICES), RZ_CAMBIO_SIGNO(AreaAsistente.RAICES), RZ_DERIVADA(AreaAsistente.RAICES), RZ_MULTIPLE(AreaAsistente.RAICES),
    QD_INFINITO(AreaAsistente.INTEGRALES), QD_SINGULAR_EXTREMO(AreaAsistente.INTEGRALES), QD_POLO_INTERIOR(AreaAsistente.INTEGRALES),
    QD_OSCILA(AreaAsistente.INTEGRALES), QD_SALTOS(AreaAsistente.INTEGRALES),
    EDO_RIGIDA(AreaAsistente.EDO), EDO_PASO_FIJO(AreaAsistente.EDO), EDO_PRECISION(AreaAsistente.EDO),
    OPT_UNA_VARIABLE(AreaAsistente.OPTIMIZACION), OPT_RESTRICCIONES(AreaAsistente.OPTIMIZACION), OPT_COTAS(AreaAsistente.OPTIMIZACION),
    OPT_DERIVABLE(AreaAsistente.OPTIMIZACION), OPT_VARIOS_MINIMOS(AreaAsistente.OPTIMIZACION),
}

enum class Respuesta { SI, NO, NO_SE }

/** Lo que un sondeo ha visto en el problema escrito: una respuesta automática y su explicación (en español). */
class Hallazgo(val pregunta: PreguntaAsistente, val respuesta: Respuesta, val detalle: String)

/** El resultado de un sondeo: las preguntas que ha podido contestar solo. */
class Sondeo(val hallazgos: List<Hallazgo>) {
    fun respuesta(p: PreguntaAsistente): Respuesta = hallazgos.lastOrNull { it.pregunta == p }?.respuesta ?: Respuesta.NO_SE
    fun respuestas(): Map<PreguntaAsistente, Respuesta> = hallazgos.associate { it.pregunta to it.respuesta }
}

/** Por qué se recomienda (o se propone) un método; el texto está en la app. */
enum class MotivoMetodo {
    TODAS, ENCIERRO, ENCIERRO_OPTIMO, ROBUSTO, MULTIPLE, DERIVADA, SIN_DERIVADA, AUTOMATICO, NEWTON_NUMERICO,
    INFINITO, SINGULAR_EXTREMO, GLOBAL, POLO_INTERIOR, OSCILA, SALTOS, SUAVE, ALTERNATIVA_SUAVE,
    RIGIDA, RIGIDA_PASO_FIJO, PASO_FIJO, REFINAMIENTO, GENERAL, PRECISION,
    UNA_VARIABLE, RESTRICCIONES, COTAS, VARIOS_MINIMOS, NO_DERIVABLE, BFGS, NEWTON_HESSIANA,
}

/** Un método propuesto con su motivo; [nivelSuperior]: no se ve con el nivel actual (se dice cómo activarlo). */
class Opcion(val metodo: MetodoId, val motivo: MotivoMetodo, val nivelSuperior: Boolean)

/** El método recomendado (siempre del nivel actual) con su motivo y las alternativas, primero las mejores. */
class Recomendacion(val metodo: MetodoId, val motivo: MotivoMetodo, val alternativas: List<Opcion>)

/**
 * El asistente «¿qué método uso?» (fase 21L): un árbol de decisión de 3 a 5 preguntas por área y unos sondeos BARATOS del problema ya escrito
 * (signo en una malla, crecimiento en los extremos, oscilaciones y saltos, radio espectral del jacobiano, coherencia del gradiente), todos
 * cancelables. Respeta el nivel de uso: recomienda el mejor método que se VE con el nivel actual y nombra los mejores de un nivel superior como
 * alternativas. Las reglas son las de la bibliografía de cada área (Press et al., *Numerical Recipes*, 3.ª ed., §9.1, §4.5, §17.5 y §10.1;
 * Hairer y Wanner, *Solving ODEs II*, §IV.1 para la rigidez).
 */
object Asistente {
    fun preguntas(area: AreaAsistente): List<PreguntaAsistente> = PreguntaAsistente.entries.filter { it.area == area }

    /** Los métodos que el asistente puede proponer en cada área. */
    fun metodos(area: AreaAsistente): Set<MetodoId> = when (area) {
        AreaAsistente.RAICES -> setOf(
            MetodoId.TODAS_LAS_RAICES, MetodoId.BRENT, MetodoId.TOMS748, MetodoId.ILLINOIS, MetodoId.BISECCION, MetodoId.NEWTON_MODIFICADO,
            MetodoId.NEWTON, MetodoId.HALLEY, MetodoId.SECANTE, MetodoId.NEWTON_NUMERICO, MetodoId.RAICES_AUTOMATICO,
        )
        AreaAsistente.INTEGRALES -> setOf(
            MetodoId.INTEG_INFINITOS, MetodoId.INTEG_VALOR_PRINCIPAL, MetodoId.INTEG_TANH_SINH, MetodoId.INTEG_GK_GLOBAL, MetodoId.INTEG_FILON,
            MetodoId.INTEG_GK_ADAPTATIVO, MetodoId.INTEG_ROMBERG, MetodoId.INTEG_SIMPSON_ADAPTATIVO,
        )
        AreaAsistente.EDO -> setOf(
            MetodoId.EDO_BDF2_ADAPTATIVO, MetodoId.EDO_TRAPECIO_ADAPTATIVO, MetodoId.EDO_BDF2, MetodoId.EDO_EULER_IMPLICITO, MetodoId.EDO_RK45,
            MetodoId.EDO_RK4, MetodoId.EDO_REFINAMIENTO,
        )
        AreaAsistente.OPTIMIZACION -> setOf(
            MetodoId.OPT_BRENT_1D, MetodoId.OPT_SECCION_AUREA, MetodoId.OPT_SQP, MetodoId.OPT_LAGRANGIANO, MetodoId.OPT_PENALIZACION, MetodoId.OPT_LBFGSB,
            MetodoId.OPT_REGION_CONFIANZA, MetodoId.OPT_MULTINICIO, MetodoId.OPT_NELDER_MEAD, MetodoId.OPT_COORDENADAS, MetodoId.OPT_BFGS, MetodoId.OPT_NEWTON,
        )
    }

    /**
     * La recomendación para unas [respuestas] (lo que falta es «no sé») con el [nivel] actual: la lista de candidatos del árbol, de mejor a peor; se
     * recomienda el primero que se ve y las demás son alternativas (las mejores de un nivel superior, marcadas).
     */
    fun recomendar(area: AreaAsistente, respuestas: Map<PreguntaAsistente, Respuesta>, nivel: Nivel): Recomendacion {
        fun r(p: PreguntaAsistente) = respuestas[p] ?: Respuesta.NO_SE
        val candidatos: List<Pair<MetodoId, MotivoMetodo>> = when (area) {
            AreaAsistente.RAICES -> candidatosRaices(::r)
            AreaAsistente.INTEGRALES -> candidatosIntegrales(::r)
            AreaAsistente.EDO -> candidatosEdo(::r)
            AreaAsistente.OPTIMIZACION -> candidatosOptimizacion(::r)
        }.distinctBy { it.first }
        val i = candidatos.indexOfFirst { it.first.nivelMinimo <= nivel }
        val (metodo, motivo) = if (i >= 0) candidatos[i] else respaldo(area)
        val alternativas = candidatos.filterIndexed { k, c -> c.first != metodo && (k > i || c.first.nivelMinimo > nivel) }
            .map { Opcion(it.first, it.second, it.first.nivelMinimo > nivel) }
            .sortedBy { o -> candidatos.indexOfFirst { it.first == o.metodo } }
        return Recomendacion(metodo, motivo, alternativas)
    }

    /** Si ningún candidato se ve (no pasa con los árboles de hoy): el método general del área, de nivel Simple o Intermedio. */
    private fun respaldo(area: AreaAsistente): Pair<MetodoId, MotivoMetodo> = when (area) {
        AreaAsistente.RAICES -> MetodoId.RAICES_AUTOMATICO to MotivoMetodo.AUTOMATICO
        AreaAsistente.INTEGRALES -> MetodoId.INTEG_GK_ADAPTATIVO to MotivoMetodo.SUAVE
        AreaAsistente.EDO -> MetodoId.EDO_RK45 to MotivoMetodo.GENERAL
        AreaAsistente.OPTIMIZACION -> MetodoId.OPT_NELDER_MEAD to MotivoMetodo.NO_DERIVABLE
    }

    private fun candidatosRaices(r: (PreguntaAsistente) -> Respuesta): List<Pair<MetodoId, MotivoMetodo>> {
        if (r(PreguntaAsistente.RZ_TODAS) == Respuesta.SI) return listOf(MetodoId.TODAS_LAS_RAICES to MotivoMetodo.TODAS)
        val multiple = r(PreguntaAsistente.RZ_MULTIPLE) == Respuesta.SI
        val derivada = r(PreguntaAsistente.RZ_DERIVADA) == Respuesta.SI
        val abiertos = buildList {
            if (multiple) add(MetodoId.NEWTON_MODIFICADO to MotivoMetodo.MULTIPLE)
            if (derivada) { add(MetodoId.NEWTON to MotivoMetodo.DERIVADA); add(MetodoId.HALLEY to MotivoMetodo.DERIVADA) }
            add(MetodoId.SECANTE to MotivoMetodo.SIN_DERIVADA)
            add(MetodoId.NEWTON_NUMERICO to MotivoMetodo.NEWTON_NUMERICO)
        }
        return when (r(PreguntaAsistente.RZ_CAMBIO_SIGNO)) {
            Respuesta.SI -> (if (multiple) listOf(MetodoId.NEWTON_MODIFICADO to MotivoMetodo.MULTIPLE) else emptyList()) +
                listOf(MetodoId.BRENT to MotivoMetodo.ENCIERRO, MetodoId.TOMS748 to MotivoMetodo.ENCIERRO_OPTIMO, MetodoId.ILLINOIS to MotivoMetodo.ENCIERRO, MetodoId.BISECCION to MotivoMetodo.ROBUSTO)
            Respuesta.NO -> abiertos + listOf(MetodoId.TODAS_LAS_RAICES to MotivoMetodo.TODAS)
            Respuesta.NO_SE -> listOf(MetodoId.RAICES_AUTOMATICO to MotivoMetodo.AUTOMATICO) + abiertos + listOf(MetodoId.BRENT to MotivoMetodo.ENCIERRO)
        }
    }

    private fun candidatosIntegrales(r: (PreguntaAsistente) -> Respuesta): List<Pair<MetodoId, MotivoMetodo>> {
        val suaves = listOf(
            MetodoId.INTEG_GK_ADAPTATIVO to MotivoMetodo.SUAVE, MetodoId.INTEG_ROMBERG to MotivoMetodo.ALTERNATIVA_SUAVE,
            MetodoId.INTEG_SIMPSON_ADAPTATIVO to MotivoMetodo.ALTERNATIVA_SUAVE,
        )
        return when {
            r(PreguntaAsistente.QD_INFINITO) == Respuesta.SI -> listOf(MetodoId.INTEG_INFINITOS to MotivoMetodo.INFINITO)
            r(PreguntaAsistente.QD_POLO_INTERIOR) == Respuesta.SI -> listOf(MetodoId.INTEG_VALOR_PRINCIPAL to MotivoMetodo.POLO_INTERIOR) + suaves
            r(PreguntaAsistente.QD_SINGULAR_EXTREMO) == Respuesta.SI ->
                listOf(MetodoId.INTEG_TANH_SINH to MotivoMetodo.SINGULAR_EXTREMO, MetodoId.INTEG_GK_GLOBAL to MotivoMetodo.GLOBAL) + suaves
            r(PreguntaAsistente.QD_OSCILA) == Respuesta.SI -> listOf(MetodoId.INTEG_FILON to MotivoMetodo.OSCILA, MetodoId.INTEG_GK_GLOBAL to MotivoMetodo.GLOBAL) + suaves
            r(PreguntaAsistente.QD_SALTOS) == Respuesta.SI -> listOf(MetodoId.INTEG_GK_ADAPTATIVO to MotivoMetodo.SALTOS, MetodoId.INTEG_GK_GLOBAL to MotivoMetodo.GLOBAL) + suaves
            else -> suaves + listOf(MetodoId.INTEG_GK_GLOBAL to MotivoMetodo.GLOBAL)
        }
    }

    private fun candidatosEdo(r: (PreguntaAsistente) -> Respuesta): List<Pair<MetodoId, MotivoMetodo>> {
        val fijo = r(PreguntaAsistente.EDO_PASO_FIJO) == Respuesta.SI
        return when (r(PreguntaAsistente.EDO_RIGIDA)) {
            Respuesta.SI -> if (fijo) listOf(MetodoId.EDO_BDF2 to MotivoMetodo.RIGIDA_PASO_FIJO, MetodoId.EDO_EULER_IMPLICITO to MotivoMetodo.RIGIDA_PASO_FIJO, MetodoId.EDO_BDF2_ADAPTATIVO to MotivoMetodo.RIGIDA)
            else listOf(MetodoId.EDO_BDF2_ADAPTATIVO to MotivoMetodo.RIGIDA, MetodoId.EDO_TRAPECIO_ADAPTATIVO to MotivoMetodo.RIGIDA, MetodoId.EDO_BDF2 to MotivoMetodo.RIGIDA_PASO_FIJO)
            else -> {
                val base = if (fijo) listOf(MetodoId.EDO_RK4 to MotivoMetodo.PASO_FIJO, MetodoId.EDO_REFINAMIENTO to MotivoMetodo.REFINAMIENTO, MetodoId.EDO_RK45 to MotivoMetodo.GENERAL)
                else listOf(MetodoId.EDO_RK45 to (if (r(PreguntaAsistente.EDO_PRECISION) == Respuesta.SI) MotivoMetodo.PRECISION else MotivoMetodo.GENERAL), MetodoId.EDO_RK4 to MotivoMetodo.PASO_FIJO)
                // sin saber si es rígida: el implícito, por si RK45 avisa de rigidez
                base + if (r(PreguntaAsistente.EDO_RIGIDA) == Respuesta.NO_SE) listOf(MetodoId.EDO_BDF2_ADAPTATIVO to MotivoMetodo.RIGIDA) else emptyList()
            }
        }
    }

    private fun candidatosOptimizacion(r: (PreguntaAsistente) -> Respuesta): List<Pair<MetodoId, MotivoMetodo>> = when {
        r(PreguntaAsistente.OPT_UNA_VARIABLE) == Respuesta.SI -> listOf(MetodoId.OPT_BRENT_1D to MotivoMetodo.UNA_VARIABLE, MetodoId.OPT_SECCION_AUREA to MotivoMetodo.UNA_VARIABLE)
        r(PreguntaAsistente.OPT_RESTRICCIONES) == Respuesta.SI ->
            listOf(MetodoId.OPT_SQP to MotivoMetodo.RESTRICCIONES, MetodoId.OPT_LAGRANGIANO to MotivoMetodo.RESTRICCIONES, MetodoId.OPT_PENALIZACION to MotivoMetodo.RESTRICCIONES)
        r(PreguntaAsistente.OPT_COTAS) == Respuesta.SI ->
            listOf(MetodoId.OPT_LBFGSB to MotivoMetodo.COTAS, MetodoId.OPT_REGION_CONFIANZA to MotivoMetodo.COTAS, MetodoId.OPT_LAGRANGIANO to MotivoMetodo.RESTRICCIONES)
        r(PreguntaAsistente.OPT_VARIOS_MINIMOS) == Respuesta.SI -> listOf(MetodoId.OPT_MULTINICIO to MotivoMetodo.VARIOS_MINIMOS, MetodoId.OPT_BFGS to MotivoMetodo.BFGS)
        r(PreguntaAsistente.OPT_DERIVABLE) == Respuesta.NO -> listOf(MetodoId.OPT_NELDER_MEAD to MotivoMetodo.NO_DERIVABLE, MetodoId.OPT_COORDENADAS to MotivoMetodo.NO_DERIVABLE)
        else -> listOf(MetodoId.OPT_BFGS to MotivoMetodo.BFGS, MetodoId.OPT_NEWTON to MotivoMetodo.NEWTON_HESSIANA, MetodoId.OPT_NELDER_MEAD to MotivoMetodo.NO_DERIVABLE)
    }

    // ---------------------------------------------------------------- sondeos

    private const val MALLA = 400

    /** El signo de f en una malla de [a, b]: si cambia (o hay un cero exacto), hay encierro. Sin intervalo, no se sabe. */
    fun sondearRaices(f: FuncionEscalar, a: Double?, b: Double?, ctx: ContextoCalculo): Sondeo {
        ctx.punto()
        if (a == null || b == null || !a.isFinite() || !b.isFinite() || a == b) return Sondeo(emptyList())
        var anterior = Double.NaN
        var cambios = 0
        var ceros = 0
        var definidos = 0
        for (i in 0..MALLA) {
            if (i % 50 == 0) ctx.punto()
            val y = f.evaluar(a + (b - a) * i / MALLA)
            if (!y.isFinite()) continue
            definidos++
            if (y == 0.0) ceros++
            if (anterior.isFinite() && (anterior < 0 && y > 0 || anterior > 0 && y < 0)) cambios++
            anterior = y
        }
        if (definidos == 0) return Sondeo(listOf(Hallazgo(PreguntaAsistente.RZ_CAMBIO_SIGNO, Respuesta.NO_SE, "f no está definida en ningún punto de [a, b]")))
        val hay = cambios > 0 || ceros > 0
        val detalle = if (hay) "en ${MALLA + 1} puntos de [a, b], f cambia de signo $cambios veces" + (if (ceros > 0) " y vale 0 en $ceros" else "")
        else "en ${MALLA + 1} puntos de [a, b], f no cambia de signo"
        return Sondeo(listOf(Hallazgo(PreguntaAsistente.RZ_CAMBIO_SIGNO, if (hay) Respuesta.SI else Respuesta.NO, detalle)))
    }

    /**
     * Límites infinitos (del propio intervalo); singularidad en un extremo (f no definida en él, o |f| a 10⁻¹² del extremo más de 10⁴ veces mayor
     * que en el centro); polo interior (un salto de signo con |f| enorme); oscilaciones (más de 40 cambios de signo en 2001 puntos); saltos (un
     * salto entre puntos vecinos mayor que el 30 % del recorrido de f).
     */
    fun sondearIntegral(f: FuncionEscalar, a: Double, b: Double, ctx: ContextoCalculo): Sondeo {
        ctx.punto()
        val h = ArrayList<Hallazgo>()
        val infinito = !a.isFinite() || !b.isFinite()
        h.add(Hallazgo(PreguntaAsistente.QD_INFINITO, if (infinito) Respuesta.SI else Respuesta.NO, if (infinito) "algún límite es infinito" else "los dos límites son finitos"))
        if (infinito || a == b) return Sondeo(h)
        val centro = f.evaluar(0.5 * (a + b))
        val escala = max(abs(centro), 1e-300)
        fun singularEn(x: Double, haciaDentro: Double): Boolean {
            val fx = f.evaluar(x)
            if (!fx.isFinite()) return true
            val cerca = f.evaluar(x + haciaDentro * 1e-12 * abs(b - a))
            return !cerca.isFinite() || abs(cerca) > 1e4 * max(escala, abs(f.evaluar(x + haciaDentro * 0.25 * abs(b - a))))
        }
        val sa = singularEn(a, if (b > a) 1.0 else -1.0)
        val sb = singularEn(b, if (b > a) -1.0 else 1.0)
        h.add(
            Hallazgo(
                PreguntaAsistente.QD_SINGULAR_EXTREMO, if (sa || sb) Respuesta.SI else Respuesta.NO,
                when { sa && sb -> "f crece sin límite (o no está definida) en los dos extremos"; sa -> "f crece sin límite (o no está definida) en a"; sb -> "f crece sin límite (o no está definida) en b"; else -> "f está acotada cerca de los extremos" },
            ),
        )
        val n = 2000
        val ys = DoubleArray(n + 1)
        for (i in 0..n) {
            if (i % 100 == 0) ctx.punto()
            ys[i] = f.evaluar(a + (b - a) * (i.coerceIn(1, n - 1)) / n)
        }
        val finitos = ys.filter { it.isFinite() }
        if (finitos.size < n / 2) return Sondeo(h)
        val ordenados = finitos.map { abs(it) }.sorted()
        val mediana = max(ordenados[ordenados.size / 2], 1e-300)
        val rango = finitos.max() - finitos.min()
        var cambios = 0
        var polos = 0
        var saltos = 0
        for (i in 1 until n) {
            val y0 = ys[i]
            val y1 = ys[i + 1]
            if (!y0.isFinite() || !y1.isFinite()) { polos++; continue }
            val cambia = y0 < 0 && y1 > 0 || y0 > 0 && y1 < 0
            if (cambia) cambios++
            if (cambia && max(abs(y0), abs(y1)) > 1e3 * mediana) polos++
            else if (rango > 0 && abs(y1 - y0) > 0.3 * rango) saltos++
        }
        h.add(Hallazgo(PreguntaAsistente.QD_POLO_INTERIOR, if (polos > 0) Respuesta.SI else Respuesta.NO, if (polos > 0) "dentro de [a, b], f cambia de signo pasando por valores enormes (¿un polo?)" else "no se ve ningún polo dentro de [a, b]"))
        h.add(Hallazgo(PreguntaAsistente.QD_OSCILA, if (cambios > 40) Respuesta.SI else Respuesta.NO, "f cambia de signo $cambios veces en ${n + 1} puntos"))
        h.add(Hallazgo(PreguntaAsistente.QD_SALTOS, if (saltos > 0 && polos == 0) Respuesta.SI else Respuesta.NO, if (saltos > 0 && polos == 0) "f da saltos entre puntos vecinos de la malla" else "no se ven saltos en la malla"))
        return Sondeo(h)
    }

    /**
     * Rigidez: el jacobiano en (t₀, y₀) por diferencias centradas y sus valores propios; si alguno decae tan deprisa que (−Re λ)·|t₁ − t₀| > 100,
     * un método explícito necesitaría más de 100 pasos solo para ser estable (Hairer y Wanner, §IV.1). Es un indicio (en otro instante el jacobiano
     * puede ser otro), y así se dice.
     */
    fun sondearEdo(sistema: SistemaEdo, t0: Double, t1: Double, y0: DoubleArray, ctx: ContextoCalculo): Sondeo {
        ctx.punto()
        val n = sistema.dimension
        if (n == 0 || n > 50 || y0.size != n || !(t1 - t0).isFinite() || t1 == t0) return Sondeo(emptyList())
        val j = DoubleArray(n * n)
        val mas = DoubleArray(n)
        val menos = DoubleArray(n)
        for (k in 0 until n) {
            ctx.punto()
            val h = 1e-6 * max(abs(y0[k]), 1.0)
            val ya = y0.copyOf().also { it[k] += h }
            val yb = y0.copyOf().also { it[k] -= h }
            sistema.campo.evaluar(t0, ya, mas)
            sistema.campo.evaluar(t0, yb, menos)
            for (i in 0 until n) j[i * n + k] = (mas[i] - menos[i]) / (2 * h)
        }
        if (!j.all { it.isFinite() }) return Sondeo(listOf(Hallazgo(PreguntaAsistente.EDO_RIGIDA, Respuesta.NO_SE, "el campo no está definido alrededor de las condiciones iniciales")))
        val r = ValoresPropios.general(Valor.Matriz(n, n, j), ctx) as? Resultado.Exito ?: return Sondeo(emptyList())
        val v = r.valor.valores
        var decae = 0.0
        for (i in 0 until v.tamano) decae = max(decae, -v.re(i))
        val ritmo = decae * abs(t1 - t0)
        val rigida = ritmo > 100
        return Sondeo(
            listOf(
                Hallazgo(
                    PreguntaAsistente.EDO_RIGIDA, if (rigida) Respuesta.SI else Respuesta.NO,
                    "en t₀, el modo que más deprisa decae lo hace con −Re λ = ${"%.3g".formatearRaiz(decae)}; por el intervalo, " +
                        "${"%.3g".formatearRaiz(ritmo)} veces su escala de tiempo" + if (rigida) " (rígida: un explícito necesitaría pasos diminutos)" else "",
                ),
            ),
        )
    }

    /**
     * Una variable o varias; restricciones y cotas (del formulario); derivable: las diferencias hacia delante y hacia atrás (paso 10⁻⁶ relativo)
     * deben coincidir; en una esquina o un salto no coinciden.
     */
    fun sondearOptimizacion(f: FuncionMultivariable, x0: DoubleArray, restricciones: Boolean, cotas: Boolean, ctx: ContextoCalculo): Sondeo {
        ctx.punto()
        val n = x0.size
        val h = ArrayList<Hallazgo>()
        h.add(Hallazgo(PreguntaAsistente.OPT_UNA_VARIABLE, if (n == 1) Respuesta.SI else Respuesta.NO, if (n == 1) "hay una sola variable" else "hay $n variables"))
        h.add(Hallazgo(PreguntaAsistente.OPT_RESTRICCIONES, if (restricciones) Respuesta.SI else Respuesta.NO, if (restricciones) "hay restricciones escritas" else "no hay restricciones escritas"))
        h.add(Hallazgo(PreguntaAsistente.OPT_COTAS, if (cotas) Respuesta.SI else Respuesta.NO, if (cotas) "hay cotas escritas" else "no hay cotas escritas"))
        if (n == 0 || !x0.all { it.isFinite() }) return Sondeo(h)
        // diferencias hacia delante y hacia atrás: en una función derivable difieren en h·f″ (poco); en una esquina, en el salto de la pendiente
        val fx = f.evaluar(x0)
        val delante = DoubleArray(n)
        val atras = DoubleArray(n)
        for (k in 0 until n) {
            ctx.punto()
            val paso = 1e-6 * max(abs(x0[k]), 1.0)
            delante[k] = (f.evaluar(x0.copyOf().also { it[k] += paso }) - fx) / paso
            atras[k] = (fx - f.evaluar(x0.copyOf().also { it[k] -= paso })) / paso
        }
        if (!fx.isFinite() || !delante.all { it.isFinite() } || !atras.all { it.isFinite() }) {
            h.add(Hallazgo(PreguntaAsistente.OPT_DERIVABLE, Respuesta.NO_SE, "f no está definida alrededor del punto inicial"))
            return Sondeo(h)
        }
        var dif = 0.0
        var norma = 0.0
        for (k in 0 until n) { dif = max(dif, abs(delante[k] - atras[k])); norma = max(norma, max(abs(delante[k]), abs(atras[k]))) }
        // el ruido de redondeo de una diferencia con paso 10⁻⁶: unos ε·|f|/h
        val ruido = 1e-9 * max(abs(fx), 1e-300) / max(sqrt(x0.sumOf { it * it }), 1.0)
        val derivable = dif <= 1e-2 * norma + 1e3 * ruido
        h.add(
            Hallazgo(
                PreguntaAsistente.OPT_DERIVABLE, if (derivable) Respuesta.SI else Respuesta.NO,
                if (derivable) "las derivadas hacia delante y hacia atrás coinciden: f parece derivable en el punto inicial" else "las derivadas hacia delante y hacia atrás no coinciden: f tiene una esquina o un salto en el punto inicial",
            ),
        )
        return Sondeo(h)
    }
}
