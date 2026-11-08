package es.rafael.calcnumerica.core.interp

import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Residuo
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Sustitucion
import kotlin.math.abs
import kotlin.math.cbrt
import kotlin.math.max
import kotlin.math.sqrt

/** El modelo y = f(x; p) de un ajuste no lineal (lo construye la app compilando la expresión del usuario). */
fun interface ModeloParametrico {
    fun evaluar(x: Double, p: DoubleArray): Double
}

/**
 * El modelo con los parámetros ajustados. [expresion] es la [fuente] del usuario con cada parámetro sustituido por su valor a precisión
 * completa: hace las mismas operaciones que [evaluar] y, guardada como función, da los mismos valores bit a bit.
 */
class ModeloAjustado internal constructor(
    val fuente: String,
    val nombres: List<String>,
    parametros: DoubleArray,
    private val modelo: ModeloParametrico,
) : Interpolante {
    private val p = parametros.copyOf()
    fun parametros(): DoubleArray = p.copyOf()

    override fun evaluar(x: Double): Double = modelo.evaluar(x, p)

    override fun formulaLegible(formato: (Double) -> String, maxLineas: Int): List<String> {
        val mapa = nombres.indices.associate { k -> nombres[k] to (if (p[k] < 0) "−" + formato(-p[k]) else formato(p[k])) }
        return listOf("y(x) = " + (Sustitucion.sustituir(fuente, mapa) ?: fuente))
    }

    private val texto: String? by lazy { Sustitucion.sustituir(fuente, nombres.indices.associate { nombres[it] to FormulaLegible.literal(p[it]) }) }
    private val problema: String? by lazy { val t = texto; if (t == null) "el modelo no es una expresión válida" else FormulaLegible.problemaDeExpresion(t) }
    override fun expresion(): String? = if (problema == null) texto else null
    override fun motivoSinExpresion(): String? = problema
    override fun copiaCompleta(): String = texto ?: fuente
    override fun toString() = "ModeloAjustado($fuente)"
}

/**
 * **Mínimos cuadrados no lineales por Levenberg-Marquardt** (Levenberg, 1944; Marquardt, 1963; con la escala de Moré, «The Levenberg-Marquardt
 * algorithm: implementation and theory», 1978): min S(p) = Σ wᵢ(yᵢ − f(xᵢ; p))². Cada paso resuelve min ‖Jδ − r‖² + λ‖Dδ‖² por QR del sistema
 * ampliado [J; √λ·D] (D² = diag(JᵀJ), la mayor vista), con el jacobiano por diferencias centradas de paso relativo ε^(1/3)·|pⱼ|; λ baja ×10
 * si el paso reduce S y sube ×10 si no. Para cuando el paso relativo de todos los parámetros es menor que la tolerancia, o S ya no baja y el
 * gradiente es nulo a la precisión de máquina. Los errores estándar asintóticos salen de σ²(JᵀWJ)⁻¹ en la solución (Seber y Wild, §2.1);
 * si J no tiene rango completo, los parámetros no son identificables y no se dan.
 */
object AjusteNoLineal {
    private const val EPS = 2.220446049250313E-16
    private val H_RELATIVO = cbrt(EPS)

    fun ajustar(
        fuente: String,
        modelo: ModeloParametrico,
        nombres: List<String>,
        p0: DoubleArray,
        x: DoubleArray,
        y: DoubleArray,
        pesos: DoubleArray? = null,
        evaluarEn: DoubleArray = DoubleArray(0),
        opciones: OpcionesAjuste = OpcionesAjuste(),
        ctx: ContextoCalculo = ComunInterpolacion.porOmision(),
    ): Resultado<ResultadoAjuste> {
        val m = p0.size
        if (m == 0 || nombres.size != m) return Resultado.fallo(ErrorNumerico.ParametroInvalido("parámetros", "hace falta al menos un parámetro, con un valor inicial por nombre"))
        if (!p0.all { it.isFinite() }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("parámetros", "los valores iniciales deben ser finitos"))
        if (x.size != y.size || x.isEmpty()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("datos", "hacen falta puntos (x, y): hay ${x.size} abscisas y ${y.size} ordenadas"))
        for (i in x.indices) if (!x[i].isFinite() || !y[i].isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("datos", "el punto ${i + 1} no es finito"))
        if (pesos != null) {
            if (pesos.size != x.size) return Resultado.fallo(ErrorNumerico.ParametroInvalido("pesos", "hace falta un peso por punto"))
            pesos.indexOfFirst { !(it >= 0 && it.isFinite()) }.takeIf { it >= 0 }?.let { return Resultado.fallo(ErrorNumerico.ParametroInvalido("pesos", "el peso del punto ${it + 1} debe ser un número ≥ 0")) }
        }
        ComunInterpolacion.validarPuntos(evaluarEn)?.let { return Resultado.fallo(it) }
        val usados = x.indices.filter { (pesos?.get(it) ?: 1.0) > 0 }.toIntArray()
        val n = usados.size
        if (n < m) return Resultado.fallo(ErrorNumerico.ParametroInvalido("datos", "hay $m parámetros y solo $n puntos: hacen falta al menos tantos puntos como parámetros"))
        ctx.reservarCeldas((n + m).toLong() * m + 4L * n)
        val raiz = DoubleArray(n) { sqrt(pesos?.get(usados[it]) ?: 1.0) }
        var evaluaciones = 0L

        /** r = √w·(y − f): `null` si f no está definida (o no es finita) en algún punto. */
        fun residuos(p: DoubleArray): DoubleArray? {
            ctx.punto()
            val r = DoubleArray(n)
            for (k in 0 until n) {
                val i = usados[k]
                val f = modelo.evaluar(x[i], p)
                evaluaciones++
                if (!f.isFinite()) return null
                r[k] = raiz[k] * (y[i] - f)
            }
            ctx.contarEvaluaciones(n)
            return r
        }
        fun suma(r: DoubleArray) = r.sumOf { it * it }

        /** J = ∂f/∂p ponderado (n × m) por diferencias centradas; `null` si f no está definida alrededor. */
        fun jacobiano(p: DoubleArray): Array<DoubleArray>? {
            val j = Array(n) { DoubleArray(m) }
            for (c in 0 until m) {
                val h = H_RELATIVO * (if (p[c] != 0.0) abs(p[c]) else 1.0)
                val mas = p.copyOf().also { it[c] += h }
                val menos = p.copyOf().also { it[c] -= h }
                val rMas = residuos(mas) ?: return null
                val rMenos = residuos(menos) ?: return null
                val dh = mas[c] - menos[c]
                for (k in 0 until n) j[k][c] = -(rMas[k] - rMenos[k]) / dh // r = √w(y − f) ⇒ ∂f√w/∂p = −∂r/∂p
            }
            return j
        }

        var p = p0.copyOf()
        var r = residuos(p) ?: return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(null, "el modelo no está definido (o no es finito) en algún punto con los valores iniciales de los parámetros"))
        var s = suma(r)
        var lambda = 1e-3
        val d = DoubleArray(m)
        var iter = 0
        var criterio: CriterioParada? = null
        val escalaY = sqrt(usados.sumOf { val w = pesos?.get(it) ?: 1.0; w * y[it] * y[it] })
        while (iter < opciones.maxIteraciones && criterio == null) {
            iter++
            val j = jacobiano(p) ?: return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(null, "el modelo no está definido cerca de los parámetros actuales"), Valor.Vector(p), iter, evaluaciones)
            for (c in 0 until m) d[c] = max(d[c], sqrt(j.sumOf { it[c] * it[c] }))
            // gradiente: Jᵀr; si es nulo frente a ‖J‖‖r‖ (coseno de MINPACK), es un punto estacionario
            var coseno = 0.0
            val normaR = sqrt(s)
            for (c in 0 until m) {
                val g = (0 until n).sumOf { j[it][c] * r[it] }
                if (d[c] > 0 && normaR > 0) coseno = max(coseno, abs(g) / (d[c] * normaR))
            }
            if (s == 0.0 || normaR <= EPS * escalaY) { criterio = CriterioParada.Exacto; break }
            if (coseno <= 1e-14) { criterio = CriterioParada.PrecisionMaquina; break }
            var aceptado = false
            while (!aceptado) {
                // min ‖[J; √λ D] δ − [r; 0]‖
                val filas = Array(n + m) { k -> if (k < n) j[k].copyOf() else DoubleArray(m).also { it[k - n] = sqrt(lambda) * (if (d[k - n] > 0) d[k - n] else 1.0) } }
                val lado = DoubleArray(n + m) { if (it < n) r[it] else 0.0 }
                val delta = MinimosCuadradosQR.resolver(filas, lado, ctx).coeficientes
                val nuevo = DoubleArray(m) { p[it] + delta[it] }
                val rn = if (nuevo.all { it.isFinite() }) residuos(nuevo) else null
                val sn = rn?.let { suma(it) } ?: Double.POSITIVE_INFINITY
                if (sn < s) {
                    val pequeno = (0 until m).all { abs(delta[it]) <= opciones.tolerancia * (abs(nuevo[it]) + opciones.tolerancia) }
                    val sinMejora = s - sn <= opciones.tolerancia * opciones.tolerancia * s
                    p = nuevo
                    r = checkNotNull(rn)
                    s = sn
                    lambda = max(lambda / 10, 1e-15)
                    aceptado = true
                    if (pequeno || sinMejora) criterio = CriterioParada.ToleranciaRelativa(opciones.tolerancia)
                } else {
                    lambda *= 10
                    if (lambda > 1e16) {
                        // ningún paso reduce S: el mínimo está a la precisión de máquina (o el problema está degenerado)
                        criterio = CriterioParada.PrecisionMaquina
                        break
                    }
                }
            }
        }
        if (criterio == null) {
            return Resultado.fallo(ErrorNumerico.NoConverge(iter, opciones.maxIteraciones, "Levenberg-Marquardt"), Valor.Vector(p), iter, evaluaciones)
        }
        // inferencia en la solución
        val j = jacobiano(p) ?: return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(null, "el modelo no está definido cerca de la solución"), Valor.Vector(p), iter, evaluaciones)
        val qr = MinimosCuadradosQR.resolver(j, DoubleArray(n), ctx)
        val modeloAjustado = ModeloAjustado(fuente, nombres, p, modelo)
        val yh = DoubleArray(x.size) { modelo.evaluar(x[it], p) }
        val est = Inferencia.calcular(y, yh, pesos, m, qr.inversaNormal)
        val avisos = ArrayList<Aviso>()
        avisos.add(Aviso(CodigoAviso.MINIMO_LOCAL_CANDIDATO, "es un mínimo local de la suma de cuadrados desde estos valores iniciales: otro arranque podría dar otro ajuste"))
        if (!qr.rangoCompleto) avisos.add(Aviso(CodigoAviso.JACOBIANO_SINGULAR, "los parámetros no son identificables con estos datos (el jacobiano no tiene rango completo): hay combinaciones que dan el mismo ajuste; no se dan errores estándar"))
        if (criterio == CriterioParada.PrecisionMaquina && iter <= 1 && s > 0) avisos.add(Aviso(CodigoAviso.GENERAL, "los valores iniciales ya eran un punto estacionario"))
        if (est.gradosLibertad == 0) avisos.add(Aviso(CodigoAviso.GENERAL, "sin grados de libertad (tantos parámetros como puntos): no se pueden estimar errores estándar"))
        val resultado = ResultadoAjuste(
            modeloAjustado, nombres, p, if (qr.rangoCompleto) est.covarianza else null, est.sigma, est.r2, est.gradosLibertad, x, y, yh, pesos, null,
            evaluarEn, DoubleArray(evaluarEn.size) { modelo.evaluar(evaluarEn[it], p) }, iter,
        )
        // comprobación: gradiente nulo (coseno entre Jᵀr y las columnas)
        var coseno = 0.0
        val normaR = sqrt(s)
        for (c in 0 until m) {
            val norma = sqrt(j.sumOf { it[c] * it[c] })
            val g = (0 until n).sumOf { j[it][c] * r[it] }
            if (norma > 0 && normaR > 0) coseno = max(coseno, abs(g) / (norma * normaR))
        }
        return Resultado.exito(
            resultado, criterio, MetodoId.AJUSTE_NO_LINEAL,
            residuo = Residuo(normaR, max(escalaY, Double.MIN_VALUE), "‖√w·(y − f(x; p))‖₂"),
            iteraciones = iter, evaluaciones = evaluaciones, avisos = avisos,
            comprobacion = Comprobacion("gradiente de la suma de cuadrados nulo (coseno entre Jᵀr y J)", coseno <= 1e-6 || s == 0.0, coseno),
        )
    }
}
