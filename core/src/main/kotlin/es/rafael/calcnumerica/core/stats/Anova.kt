package es.rafael.calcnumerica.core.stats

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.plataforma.textoDouble
import java.lang.Math
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.sqrt

/** La tabla de un ANOVA de un factor: grados de libertad, sumas y medias de cuadrados entre y dentro de los grupos, F, su p, R² y σ residual. */
class TablaAnova internal constructor(
    val glEntre: Int,
    val glDentro: Int,
    val scEntre: Double,
    val scDentro: Double,
    val f: Double,
    val p: Double,
    /** El nombre de cada grupo (su etiqueta), su media y su número de datos. */
    val grupos: List<String>,
    medias: DoubleArray,
    tamanos: IntArray,
) : ConSalidas {
    private val m = medias.copyOf()
    private val t = tamanos.copyOf()
    val medias: DoubleArray get() = m.copyOf()
    val tamanos: IntArray get() = t.copyOf()
    val cmEntre: Double get() = scEntre / glEntre
    val cmDentro: Double get() = scDentro / glDentro
    val r2: Double get() = scEntre / (scEntre + scDentro)

    /** Desviación típica residual √CM dentro. */
    val sigma: Double get() = sqrt(cmDentro)

    /** Filas «entre», «dentro» y «total»: gl, SC, CM (0 en el total), F y p (0 donde no se aplican). */
    fun tabla(): Valor.Tabla = Valor.Tabla(
        listOf("gl", "SC", "CM", "F", "p"),
        listOf(
            doubleArrayOf(glEntre.toDouble(), scEntre, cmEntre, f, p),
            doubleArrayOf(glDentro.toDouble(), scDentro, cmDentro, 0.0, 0.0),
            doubleArrayOf((glEntre + glDentro).toDouble(), scEntre + scDentro, 0.0, 0.0, 0.0),
        ),
    )

    fun tablaGrupos(): Valor.Tabla = Valor.Tabla(listOf("n", "media"), m.indices.map { doubleArrayOf(t[it].toDouble(), m[it]) })

    override fun salidas() = listOf(
        Salida("valor p", Valor.Escalar(p)),
        Salida("F", Valor.Escalar(f)),
        Salida("R²", Valor.Escalar(r2)),
        Salida("tabla ANOVA", tabla()),
        Salida("medias de los grupos", tablaGrupos()),
    )

    override fun toString() = "TablaAnova(F=$f, p=$p)"
}

/**
 * ANOVA de un factor (fase 21J; Montgomery, *Design and Analysis of Experiments*, cap. 3): SC dentro = ΣΣ(yᵢⱼ − ȳᵢ)², SC entre = Σnᵢ(ȳᵢ − ȳ)²,
 * F = CM entre / CM dentro con (k − 1, N − k) grados de libertad. Todo se calcula sobre los datos DESPLAZADOS por un dato de la muestra
 * (z = y − y₁, una resta exacta cuando los datos comparten sus primeras cifras), con medias corregidas en una segunda pasada y sumas
 * compensadas: así los conjuntos del NIST con 13 cifras constantes (SmLs07–09) dan lo mismo que sus datos sin esas cifras (algoritmo de dos
 * pasadas de Chan, Golub y LeVeque, 1983; Simon y Lesage, 1989, para la evaluación del NIST).
 */
object Anova {
    fun unFactor(grupos: List<DoubleArray>, ctx: ContextoCalculo, nombres: List<String> = grupos.indices.map { "${it + 1}" }): Resultado<TablaAnova> {
        val k = grupos.size
        if (k < 2) return Resultado.fallo(ErrorNumerico.ParametroInvalido("grupos", "hacen falta al menos 2 grupos"))
        if (grupos.any { it.isEmpty() }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("grupos", "hay un grupo sin datos"))
        if (grupos.any { g -> !g.all { it.isFinite() } }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("datos", "hay un dato que no es un número finito"))
        val total = grupos.sumOf { it.size }
        if (total - k < 1) return Resultado.fallo(ErrorNumerico.ParametroInvalido("grupos", "con un dato por grupo no hay variación dentro de los grupos: hace falta algún grupo con 2 o más datos"))
        ctx.reservarCeldas(total.toLong())
        val c = grupos[0][0]
        val z = grupos.map { g -> DoubleArray(g.size) { g[it] - c } }
        ctx.punto()
        val mz = DoubleArray(k) { Momentos.media(z[it]) }
        // media global: la de todos los z (no la media de las medias)
        val todos = DoubleArray(total).also { a -> var i = 0; for (g in z) for (v in g) a[i++] = v }
        val mg = Momentos.media(todos)
        var scDentro = 0.0
        var compD = 0.0
        for (i in 0 until k) {
            val d = DoubleArray(z[i].size) { z[i][it] - mz[i] }
            val s = Descriptiva.sumaNeumaier(d)
            // corrección de dos pasadas: Σd² − (Σd)²/n quita el error de redondeo de la media
            val sc = Momentos.sumaCuadrados(d) - s * s / d.size
            val yv = sc - compD
            val tv = scDentro + yv
            compD = (tv - scDentro) - yv
            scDentro = tv
        }
        val scEntre = Descriptiva.sumaNeumaier(DoubleArray(k) { val d = mz[it] - mg; z[it].size * d * d })
        if (scDentro <= 0.0) {
            return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("dentro de cada grupo todos los datos son iguales: no hay variación dentro de los grupos y F no está definida"))
        }
        val glE = k - 1
        val glD = total - k
        val f = (scEntre / glE) / (scDentro / glD)
        val p = DistribucionF.cola(f, glE.toDouble(), glD.toDouble())
        val avisos = ArrayList<Aviso>()
        val cuasivar = (0 until k).filter { z[it].size >= 2 }.map { i -> var s = 0.0; for (v in z[i]) s += (v - mz[i]) * (v - mz[i]); s / (z[i].size - 1) }
        if (cuasivar.size >= 2 && cuasivar.min() > 0 && cuasivar.max() / cuasivar.min() > 16) {
            avisos.add(Aviso(CodigoAviso.GENERAL, "Las varianzas de los grupos son muy distintas (una es más de 16 veces otra): el ANOVA supone varianzas iguales; Kruskal–Wallis no lo necesita."))
        }
        if (grupos.any { it.size < 5 }) avisos.add(Aviso(CodigoAviso.GENERAL, "Con grupos de menos de 5 datos el ANOVA supone que vienen de distribuciones normales."))
        return Resultado.exito(
            TablaAnova(glE, glD, scEntre, scDentro, f, p, nombres, DoubleArray(k) { mz[it] + c }, IntArray(k) { grupos[it].size }),
            CriterioParada.MetodoDirecto, MetodoId.ESTAD_ANOVA, avisos = avisos,
        )
    }

    /** Formato «largo»: una columna de [valores] y otra con la etiqueta (numérica) del grupo de cada uno; los grupos, ordenados por etiqueta. */
    fun deColumnas(valores: DoubleArray, grupos: DoubleArray, ctx: ContextoCalculo): Resultado<TablaAnova> {
        if (valores.size != grupos.size) return Resultado.fallo(ErrorNumerico.ParametroInvalido("grupos", "debe haber una etiqueta por dato"))
        if (!grupos.all { it.isFinite() }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("grupos", "hay una etiqueta que no es un número finito"))
        val etiquetas = grupos.distinct().sorted()
        val lista = etiquetas.map { e -> valores.indices.filter { grupos[it] == e }.map { valores[it] }.toDoubleArray() }
        return unFactor(lista, ctx, etiquetas.map { e -> if (e == Math.rint(e) && kotlin.math.abs(e) < 1e15) e.toLong().toString() else textoDouble(e) })
    }
}
