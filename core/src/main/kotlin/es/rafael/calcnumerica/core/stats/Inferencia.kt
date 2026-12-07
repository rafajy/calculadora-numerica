package es.rafael.calcnumerica.core.stats

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.interp.DistribucionT
import kotlin.math.abs
import kotlin.math.sqrt

/** Un intervalo de confianza: [inferior, superior] alrededor de [centro], al [nivel] (0,95 = 95 %). */
class Intervalo internal constructor(val centro: Double, val inferior: Double, val superior: Double, val nivel: Double) : ConSalidas {
    override fun salidas() = listOf(
        Salida("intervalo", Valor.Vector(doubleArrayOf(inferior, superior))),
        Salida("estimación", Valor.Escalar(centro)),
    )

    override fun toString() = "Intervalo($inferior, $superior)"
}

/**
 * Un contraste: el [estadistico], sus [gradosLibertad] y los valores p bilateral ([p]) y de cada cola: [pMenor] = P(T ≤ t) (alternativa «menor») y
 * [pMayor] = P(T ≥ t) (alternativa «mayor»).
 */
class Contraste internal constructor(val estadistico: Double, val gradosLibertad: Double, val p: Double, val pMenor: Double?, val pMayor: Double?) : ConSalidas {
    override fun salidas() = listOfNotNull(
        Salida("valor p", Valor.Escalar(p)),
        Salida("estadístico", Valor.Escalar(estadistico)),
        Salida("grados de libertad", Valor.Escalar(gradosLibertad)),
        pMenor?.let { Salida("p (alternativa menor)", Valor.Escalar(it)) },
        pMayor?.let { Salida("p (alternativa mayor)", Valor.Escalar(it)) },
    )

    override fun toString() = "Contraste(t=$estadistico, p=$p)"
}

/**
 * Intervalos de confianza y contrastes (fase 17C): intervalo t de la media, intervalo de Wilson de una proporción (Wilson, 1927; Agresti y Coull,
 * 1998: mejor cobertura que el de Wald), t de una muestra, t de Welch para dos muestras de varianzas distintas (Welch, 1947, con los grados de libertad
 * de Satterthwaite) y χ² de Pearson de bondad del ajuste.
 */
object Inferencia {
    private fun nivelInvalido(nivel: Double) = !(nivel > 0.0 && nivel < 1.0)

    private fun media(x: DoubleArray) = Descriptiva.sumaNeumaier(x) / x.size

    private fun varianza(x: DoubleArray): Double {
        val m = media(x)
        var s1 = 0.0
        var s2 = 0.0
        for (v in x) { val d = v - m; s1 += d; s2 += d * d }
        return maxOf(0.0, (s2 - s1 * s1 / x.size) / (x.size - 1))
    }

    private fun comprobarDatos(x: DoubleArray, nombre: String): ErrorNumerico? = when {
        x.size < 2 -> ErrorNumerico.ParametroInvalido(nombre, "hacen falta al menos 2 datos")
        x.any { !it.isFinite() } -> ErrorNumerico.ParametroInvalido(nombre, "hay un dato que no es un número finito")
        else -> null
    }

    /** x̄ ± t₍₁₊ₙᵢᵥₑₗ₎/₂,ₙ₋₁ · s/√n. */
    fun intervaloMedia(x: DoubleArray, nivel: Double): Resultado<Intervalo> {
        comprobarDatos(x, "datos")?.let { return Resultado.fallo(it) }
        if (nivelInvalido(nivel)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("nivel", "debe estar entre 0 y 1 (0,95 = 95 %)"))
        val n = x.size
        val m = media(x)
        val t = DistribucionT.cuantil((1 + nivel) / 2, n - 1.0)
        val radio = t * sqrt(varianza(x) / n)
        return Resultado.exito(Intervalo(m, m - radio, m + radio, nivel), CriterioParada.MetodoDirecto, MetodoId.ESTAD_INTERVALO, avisos = avisoNormalidad(n))
    }

    /** Intervalo de Wilson para [exitos] de [n]. */
    fun intervaloProporcion(exitos: Int, n: Int, nivel: Double): Resultado<Intervalo> {
        if (n < 1 || exitos < 0 || exitos > n) return Resultado.fallo(ErrorNumerico.ParametroInvalido("éxitos", "deben estar entre 0 y n (y n ≥ 1)"))
        if (nivelInvalido(nivel)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("nivel", "debe estar entre 0 y 1 (0,95 = 95 %)"))
        val z = Normal.cuantil((1 + nivel) / 2)
        val p = exitos.toDouble() / n
        val z2n = z * z / n
        val centro = (p + z2n / 2) / (1 + z2n)
        val radio = z * sqrt(p * (1 - p) / n + z2n / (4.0 * n)) / (1 + z2n)
        return Resultado.exito(Intervalo(p, maxOf(0.0, centro - radio), minOf(1.0, centro + radio), nivel), CriterioParada.MetodoDirecto, MetodoId.ESTAD_INTERVALO)
    }

    /** t = (x̄ − μ₀)/(s/√n) con n − 1 grados de libertad. */
    fun tUnaMuestra(x: DoubleArray, mu0: Double): Resultado<Contraste> {
        comprobarDatos(x, "datos")?.let { return Resultado.fallo(it) }
        val n = x.size
        val s = sqrt(varianza(x))
        if (s == 0.0) return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("todos los datos son iguales: la desviación típica es 0 y el estadístico t no está definido"))
        val t = (media(x) - mu0) / (s / sqrt(n.toDouble()))
        return contrasteT(t, n - 1.0, avisoNormalidad(n))
    }

    /** t de Welch: (x̄ − ȳ)/√(s²ₓ/n + s²ᵧ/m) con los grados de libertad de Welch y Satterthwaite. */
    fun tWelch(x: DoubleArray, y: DoubleArray): Resultado<Contraste> {
        comprobarDatos(x, "primera muestra")?.let { return Resultado.fallo(it) }
        comprobarDatos(y, "segunda muestra")?.let { return Resultado.fallo(it) }
        val a = varianza(x) / x.size
        val b = varianza(y) / y.size
        if (a + b == 0.0) return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("las dos muestras son constantes: el estadístico t no está definido"))
        val t = (media(x) - media(y)) / sqrt(a + b)
        val gl = (a + b) * (a + b) / (a * a / (x.size - 1) + b * b / (y.size - 1))
        return contrasteT(t, gl, avisoNormalidad(minOf(x.size, y.size)))
    }

    private fun contrasteT(t: Double, gl: Double, avisos: List<Aviso>): Resultado<Contraste> {
        val cola = DistribucionT.cola(abs(t), gl) // P(T > |t|), sin cancelación
        val pMenor = if (t < 0) cola else 1.0 - cola
        val pMayor = if (t > 0) cola else 1.0 - cola
        return Resultado.exito(Contraste(t, gl, minOf(1.0, 2 * cola), pMenor, pMayor), CriterioParada.MetodoDirecto, MetodoId.ESTAD_CONTRASTE_T, avisos = avisos)
    }

    /**
     * χ² = Σ(Oᵢ − Eᵢ)²/Eᵢ con k − 1 grados de libertad. Sin [esperados], el reparto uniforme; con ellos, se reescalan al total observado (valen
     * proporciones o cuentas). Aviso de Cochran si algún Eᵢ < 5.
     */
    fun chiBondad(observados: DoubleArray, esperados: DoubleArray?): Resultado<Contraste> {
        val k = observados.size
        if (k < 2) return Resultado.fallo(ErrorNumerico.ParametroInvalido("observados", "hacen falta al menos 2 categorías"))
        if (observados.any { !(it >= 0) || !it.isFinite() }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("observados", "deben ser frecuencias no negativas"))
        val total = observados.sum()
        if (total <= 0) return Resultado.fallo(ErrorNumerico.ParametroInvalido("observados", "el total debe ser positivo"))
        val e = if (esperados == null) DoubleArray(k) { total / k } else {
            if (esperados.size != k) return Resultado.fallo(ErrorNumerico.ParametroInvalido("esperados", "debe haber tantos como observados ($k)"))
            if (esperados.any { !(it > 0) || !it.isFinite() }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("esperados", "deben ser positivos"))
            val s = esperados.sum()
            DoubleArray(k) { esperados[it] / s * total }
        }
        var chi = 0.0
        for (i in 0 until k) chi += (observados[i] - e[i]) * (observados[i] - e[i]) / e[i]
        val gl = k - 1.0
        val avisos = if (e.any { it < 5 }) listOf(Aviso(CodigoAviso.PRECISION_LIMITADA, "Alguna frecuencia esperada es menor que 5: la aproximación χ² puede no ser buena (regla de Cochran); conviene agrupar categorías.")) else emptyList()
        return Resultado.exito(Contraste(chi, gl, ChiCuadrado.supervivencia(chi, gl), null, null), CriterioParada.MetodoDirecto, MetodoId.ESTAD_CHI2_BONDAD, avisos = avisos)
    }

    private fun avisoNormalidad(n: Int): List<Aviso> =
        if (n < 30) listOf(Aviso(CodigoAviso.GENERAL, "Con $n datos el resultado supone que vienen de una distribución normal (o casi): con pocos datos muy asimétricos o con valores atípicos no es fiable.")) else emptyList()
}
