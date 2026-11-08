package es.rafael.calcnumerica.core.opt

import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.deriv.FuncionMultivariable
import es.rafael.calcnumerica.core.linalg.EspaciosFundamentales
import es.rafael.calcnumerica.core.linalg.JacobiSimetrica
import es.rafael.calcnumerica.core.linalg.contextoPorOmision
import kotlin.math.abs
import kotlin.math.max

/**
 * La clasificación de un punto: si es [estacionario] (gradiente ≈ 0, o KKT con restricciones), su [tipo] (null si no es estacionario), los [autovalores] de la hessiana
 * (o de la hessiana del Lagrangiano reducida al espacio tangente, si [reducida]) y el residuo de estacionariedad.
 */
class ResultadoClasificacion internal constructor(
    val tipo: TipoPunto?,
    val estacionario: Boolean,
    val autovalores: DoubleArray,
    val residuo: Double,
    val reducida: Boolean,
) : ConSalidas {
    override fun salidas(): List<Salida> = buildList {
        add(Salida(if (reducida) "autovalores de la hessiana reducida" else "autovalores de la hessiana", Valor.Vector(autovalores)))
        add(Salida(if (reducida) "residuo KKT" else "‖∇f‖∞", Valor.Escalar(residuo)))
    }

    override fun toString() = "ResultadoClasificacion($tipo, estacionario=$estacionario, λ=${autovalores.toList()})"
}

/**
 * **Clasificar un punto estacionario** (SPEC §11; Nocedal y Wright, teoremas 2.3-2.4 y 12.5-12.6):
 *
 * - [sinRestricciones]: x es estacionario si ‖∇f‖∞ ≤ 10⁻⁶·máx(1, ‖x‖∞)·|λ|máx (el error de posición que supone, relativo, es ≤ 10⁻⁶), y se clasifica por los
 *   autovalores de la hessiana ([Diagnostico]): mínimo, máximo, silla o indeterminado;
 * - [conRestricciones]: x debe cumplir KKT ([Kkt]) y se clasifica por la hessiana del LAGRANGIANO ∇²L = ∇²f + Σλᵢ∇²hᵢ + Σμⱼ∇²gⱼ reducida al espacio tangente de las
 *   restricciones activas (con multiplicador > 0): Zᵀ∇²L·Z con Z una base del núcleo de sus gradientes. Una restricción puede convertir una silla en un mínimo
 *   (x² − y² sobre la recta y = 0).
 */
object ClasificarEstacionario {
    fun sinRestricciones(f: FuncionMultivariable, x: DoubleArray, ctx: ContextoCalculo = contextoPorOmision()): Resultado<ResultadoClasificacion> {
        if (x.isEmpty() || x.any { !it.isFinite() }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("punto", "hace falta un número finito por variable"))
        val o = Objetivo(f, ctx)
        val fx = o.ev(x)
        if (!fx.isFinite()) return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(null, "f no está definida en el punto"))
        val cl = Diagnostico.clasificar(o, x, fx) ?: return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(null, "f no está definida alrededor del punto: no se pueden calcular sus derivadas"))
        val g = cl.gradiente
        val lam = cl.autovalores.maxOfOrNull { abs(it) } ?: 0.0
        val estacionario = normaInf(g) <= 1e-6 * max(1.0, normaInf(x)) * max(lam, 1e-300) || gradienteRelativo(g, x, fx, fx) <= 1e-6
        return cerrar(if (estacionario) cl.tipo else null, estacionario, cl.autovalores, normaInf(g), false, o.evaluaciones)
    }

    fun conRestricciones(p: ProblemaRestringido, x: DoubleArray, ctx: ContextoCalculo = contextoPorOmision()): Resultado<ResultadoClasificacion> {
        validarRestringido(p, x, OpcionesRestringidas(), "La clasificación", soloCotas = false)?.let { return Resultado.fallo(it) }
        if (p.soloCotas && p.inferior == null && p.superior == null) return sinRestricciones(p.f, x, ctx)
        val n = x.size
        val pi = ProblemaInterno(p, n, ctx)
        pi.escalar(x)?.let { return Resultado.fallo(it, evaluaciones = pi.evaluaciones) }
        val kkt = Kkt.evaluar(pi, x, ctx)
        val lam = kkt.multiplicadoresIgualdad
        val mu = kkt.multiplicadoresDesigualdad
        // filas del espacio tangente: igualdades, desigualdades fuertemente activas (μ > 0) y cotas activas con multiplicador > 0
        val filas = ArrayList<DoubleArray>()
        pi.jacH(x)?.let { filas.addAll(it) } ?: return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(null, "alguna igualdad no está definida alrededor del punto"))
        val jg = pi.jacG(x) ?: return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(null, "alguna desigualdad no está definida alrededor del punto"))
        val escalaMu = max(1e-300, (lam.map { abs(it) } + mu.map { abs(it) }).maxOrNull() ?: 0.0)
        for (j in mu.indices) if (mu[j] > 1e-8 * escalaMu) filas.add(jg[j])
        for (i in 0 until n) if (kkt.multiplicadoresCotas[i] > 1e-8 * max(escalaMu, 1.0)) filas.add(DoubleArray(n).also { it[i] = 1.0 })
        val h = pi.hessianaLagrangiana(x, lam, mu) ?: return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(null, "f o alguna restricción no está definida alrededor del punto"))
        val z: List<DoubleArray> = if (filas.isEmpty()) List(n) { j -> DoubleArray(n).also { it[j] = 1.0 } } else {
            val a = Valor.Matriz(filas.size, n, DoubleArray(filas.size * n) { filas[it / n][it % n] })
            val nul = (EspaciosFundamentales.de(a, ctx) as? Resultado.Exito)?.valor?.nulo
            if (nul == null) emptyList() else List(nul.columnas) { c -> DoubleArray(n) { nul[it, c] } }
        }
        val q = z.size
        val autovalores = if (q == 0) DoubleArray(0) else {
            val red = DoubleArray(q * q) { t -> val a = z[t / q]; val b = z[t % q]; (0 until n).sumOf { i -> a[i] * (0 until n).sumOf { j -> h[i * n + j] * b[j] } } }
            (JacobiSimetrica.de(Valor.Matriz(q, q, red), ctx) as? Resultado.Exito)?.valor?.valores?.aArray()?.sortedArray() ?: return Resultado.fallo(ErrorNumerico.ErrorInterno("no se pudieron calcular los autovalores de la hessiana reducida", null))
        }
        val escala = max(h.maxOfOrNull { abs(it) } ?: 0.0, 1e-300)
        val umbral = 1e-6 * escala
        val tipo = when {
            !kkt.cumple -> null
            q == 0 -> TipoPunto.MINIMO_LOCAL
            autovalores.any { abs(it) <= umbral } -> TipoPunto.INDETERMINADO
            autovalores.all { it > 0.0 } -> TipoPunto.MINIMO_LOCAL
            autovalores.all { it < 0.0 } -> TipoPunto.MAXIMO_LOCAL
            else -> TipoPunto.SILLA
        }
        return cerrar(tipo, kkt.cumple, autovalores, kkt.estacionariedad, true, pi.evaluaciones, kkt.motivo)
    }

    private fun cerrar(tipo: TipoPunto?, estacionario: Boolean, autovalores: DoubleArray, residuo: Double, reducida: Boolean, evaluaciones: Long, motivo: String? = null): Resultado<ResultadoClasificacion> {
        val avisos = ArrayList<Aviso>()
        val texto = if (reducida) "la hessiana del Lagrangiano reducida al espacio tangente" else "la hessiana"
        when {
            !estacionario -> avisos.add(Aviso(CodigoAviso.GENERAL, "x no es un punto estacionario" + (if (reducida) " (no cumple KKT: ${motivo ?: ""})" else " (‖∇f‖∞ = ${f3(residuo)})") + ": la clasificación por la hessiana no se aplica."))
            tipo == TipoPunto.MINIMO_LOCAL -> avisos.add(Aviso(CodigoAviso.MINIMO_LOCAL_CANDIDATO, "x es un mínimo local candidato: $texto es definida positiva" + if (autovalores.isEmpty()) " (el espacio tangente es {0}: las restricciones activas fijan x)." else "."))
            tipo == TipoPunto.MAXIMO_LOCAL -> avisos.add(Aviso(CodigoAviso.GENERAL, "x es un máximo local: $texto es definida negativa."))
            tipo == TipoPunto.SILLA -> avisos.add(Aviso(CodigoAviso.GENERAL, "x es un punto de silla: $texto tiene autovalores de los dos signos."))
            else -> avisos.add(Aviso(CodigoAviso.GENERAL, "No se puede decidir: $texto tiene algún autovalor ≈ 0 (hacen falta derivadas de orden superior)."))
        }
        return Resultado.exito(
            ResultadoClasificacion(tipo, estacionario, autovalores, residuo, reducida), CriterioParada.MetodoDirecto, MetodoId.OPT_CLASIFICAR,
            evaluaciones = evaluaciones, avisos = avisos,
            comprobacion = Comprobacion(if (reducida) "x cumple las condiciones KKT" else "x es un punto estacionario (gradiente ≈ 0)", estacionario, residuo),
        )
    }
}
