package es.rafael.calcnumerica.core.chem

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.plataforma.toDoubleOrNull
import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.opt.BrentMin
import es.rafael.calcnumerica.core.opt.ParametrosMinimo
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.roots.ParametrosRaiz
import es.rafael.calcnumerica.core.roots.Toms748
import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow

/** El tipo de un componente de la disolución. */
enum class TipoComponente(val palabras: String) {
    /** Se disocia del todo: aporta C de un anión espectador (HCl, HNO₃). */
    ACIDO_FUERTE("acido fuerte"),

    /** Aporta C de un catión espectador y C de OH⁻ (NaOH, KOH). */
    BASE_FUERTE("base fuerte"),

    /** HₙA neutro con sus n pKa (acético, carbónico, fosfórico). */
    ACIDO("acido"),

    /** B neutra con los pKa de sus ácidos conjugados BHₙⁿ⁺ (amoniaco, aminas). */
    BASE("base"),

    /** La sal del anión Aⁿ⁻ con n cationes espectadores (acetato sódico, carbonato sódico). */
    SAL_ACIDO("sal de acido"),

    /** La sal del catión BHₙⁿ⁺ con n aniones espectadores (cloruro amónico). */
    SAL_BASE("sal de base"),
}

/** Un componente de la disolución: su [tipo], su [concentracion] total (mol/L) y, si es débil, sus [pKa] de menor a mayor. */
class ComponenteAB(val tipo: TipoComponente, val concentracion: Double, pKa: DoubleArray) {
    private val pk = pKa.copyOf()
    val pKa: DoubleArray get() = pk.copyOf()
    val debil: Boolean get() = tipo != TipoComponente.ACIDO_FUERTE && tipo != TipoComponente.BASE_FUERTE

    /** La misma especie a otra concentración (en una valoración, por la dilución). */
    fun con(c: Double) = ComponenteAB(tipo, c, pk)

    /** El número de protones intercambiables. */
    val protones: Int get() = pk.size

    /** La carga de la forma más protonada: 0 en los ácidos (HₙA) y n en las bases (BHₙⁿ⁺). */
    internal val cargaProtonada: Int get() = if (tipo == TipoComponente.ACIDO || tipo == TipoComponente.SAL_ACIDO) 0 else pk.size

    /** La carga de los iones espectadores por mol del componente. */
    internal val espectador: Int get() = when (tipo) {
        TipoComponente.ACIDO_FUERTE -> -1
        TipoComponente.BASE_FUERTE -> 1
        TipoComponente.SAL_ACIDO -> pk.size
        TipoComponente.SAL_BASE -> -pk.size
        else -> 0
    }

    override fun toString() = "${tipo.palabras}, $concentracion" + pk.joinToString("") { ", $it" }
}

/** Lo leído de un texto de componentes. */
class DisolucionAB internal constructor(val componentes: List<ComponenteAB>) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(Salida("concentraciones", Valor.Vector(DoubleArray(componentes.size) { componentes[it].concentracion })))
}

/** Una especie en el equilibrio: su [nombre], el [sistema] (componente) al que pertenece, su [concentracion] y su [fraccion] dentro del sistema. */
class EspecieAB(val nombre: String, val sistema: Int, val concentracion: Double, val fraccion: Double)

/** El equilibrio: [ph], [h] = [H⁺], [oh] = [OH⁻], las [especies] de los componentes débiles y la fuerza iónica (informativa). */
class EquilibrioAB internal constructor(val ph: Double, val h: Double, val oh: Double, val especies: List<EspecieAB>, val fuerzaIonica: Double, val pKw: Double) : ConSalidas {
    override fun salidas(): List<Salida> = buildList {
        add(Salida("pH", Valor.Escalar(ph)))
        add(Salida("[H⁺] y [OH⁻]", Valor.Vector(doubleArrayOf(h, oh))))
        if (especies.isNotEmpty()) add(Salida("especies", Valor.Tabla(listOf("sistema", "concentración", "fracción"), especies.map { doubleArrayOf(it.sistema + 1.0, it.concentracion, it.fraccion) })))
    }
}

/** Las fracciones αⱼ(pH) de un componente débil, de pH 0 a 14 ([nombres] de las especies, de la más protonada a la menos). */
class EspeciacionAB internal constructor(val nombres: List<String>, val ph: DoubleArray, val fracciones: List<DoubleArray>)

/** Un punto de equivalencia: el [volumen] del máximo de dpH/dV y su [ph]. */
data class Equivalencia(val volumen: Double, val ph: Double)

/** La curva de valoración: el pH y dpH/dV en cada volumen añadido, y las [equivalencias]. */
class ValoracionAB internal constructor(volumenes: DoubleArray, ph: DoubleArray, derivada: DoubleArray, val equivalencias: List<Equivalencia>) : ConSalidas {
    private val v = volumenes.copyOf()
    private val p = ph.copyOf()
    private val d = derivada.copyOf()
    val volumenes: DoubleArray get() = v.copyOf()
    val ph: DoubleArray get() = p.copyOf()
    val derivada: DoubleArray get() = d.copyOf()

    override fun salidas(): List<Salida> = buildList {
        if (equivalencias.isNotEmpty()) add(Salida("equivalencias (V, pH)", Valor.Tabla(listOf("V", "pH"), equivalencias.map { doubleArrayOf(it.volumen, it.ph) })))
        add(Salida("curva de valoración", Valor.Tabla(listOf("V", "pH", "dpH/dV"), v.indices.map { doubleArrayOf(v[it], p[it], d[it]) })))
    }
}

/**
 * **Equilibrio ácido-base** (fase 26F, PQ02; Harris, *Quantitative Chemical Analysis*, 9.ª ed., 2016, cap. 8–11; Butler, *Ionic Equilibrium*,
 * 1998, cap. 3–4):
 * - Cada componente débil con n pKa reparte su concentración entre n + 1 formas: αⱼ ∝ Ka₁·…·Kaⱼ/[H⁺]ʲ (calculadas en logaritmos, sin desbordar).
 * - El pH es la raíz del **balance de carga** G(pH) = [H⁺] − Kw/[H⁺] + Σ cargas = 0, que es monótono en el pH (la carga media de cada sistema
 *   baja al subir el pH): raíz única, con encierro garantizado en [−2, 16], por TOMS 748. Sin aproximaciones (vale para HCl 1e-8 M: 6,978).
 * - Valoración: el analito (V₀) y el titulante se diluyen al mezclarse; dpH/dV = −G_V/G_pH, con las dos derivadas del balance en forma cerrada
 *   (d n̄/d ln[H⁺] es la varianza del número de protones). Las equivalencias son los máximos locales de dpH/dV con relieve (al menos el doble
 *   que los valles vecinos), afinados con Brent y luego como raíz de d²pH/dV² por TOMS 748 (Brent no baja de √ε en x).
 * Concentraciones (no actividades): la fuerza iónica se da para saber cuándo esta aproximación empieza a fallar.
 */
object AcidoBase {
    const val MAX_COMPONENTES = 10
    const val MAX_PKA = 4
    const val MAX_PUNTOS = 2001
    private val LN10 = ln(10.0)

    private fun sinTildes(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").lowercase()

    /**
     * Lee los componentes: uno por línea, «tipo, C[, pKa₁, …]» (también con «;», tabulador o espacios), con tipo «ácido fuerte», «base fuerte»,
     * «ácido», «base», «sal de ácido» o «sal de base» (sin distinguir mayúsculas ni tildes); «#» comenta.
     */
    fun leer(texto: String): Resultado<DisolucionAB> {
        val lista = ArrayList<ComponenteAB>()
        for ((k, bruta) in texto.lines().withIndex()) {
            val linea = sinTildes(bruta.substringBefore('#')).trim()
            if (linea.isEmpty()) continue
            val tipo = TipoComponente.entries.sortedByDescending { it.palabras.length }.firstOrNull { linea.startsWith(it.palabras) }
                ?: return Resultado.fallo(ErrorNumerico.ParametroInvalido("línea ${k + 1}", "debe empezar por «ácido fuerte», «base fuerte», «ácido», «base», «sal de ácido» o «sal de base»"))
            val resto = linea.removePrefix(tipo.palabras).trim().trimStart(',', ';').trim()
            val partes = resto.split(',', ';', '\t', ' ').map { it.trim() }.filter { it.isNotEmpty() }
            val numeros = partes.map { it.toDoubleOrNull() ?: return Resultado.fallo(ErrorNumerico.ParametroInvalido("línea ${k + 1}", "«$it» no es un número")) }
            if (numeros.isEmpty()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("línea ${k + 1}", "falta la concentración"))
            val c = numeros[0]
            if (!(c >= 0 && c <= 100)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("línea ${k + 1}", "la concentración debe estar entre 0 y 100 mol/L"))
            val pka = numeros.drop(1).toDoubleArray()
            val fuerte = tipo == TipoComponente.ACIDO_FUERTE || tipo == TipoComponente.BASE_FUERTE
            if (fuerte && pka.isNotEmpty()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("línea ${k + 1}", "un ácido o una base fuerte no lleva pKa"))
            if (!fuerte && pka.isEmpty()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("línea ${k + 1}", "falta al menos un pKa"))
            if (pka.size > MAX_PKA) return Resultado.fallo(ErrorNumerico.ParametroInvalido("línea ${k + 1}", "como mucho $MAX_PKA pKa"))
            if (pka.any { !(it > -5 && it < 20) }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("línea ${k + 1}", "los pKa deben estar entre −5 y 20"))
            for (j in 1 until pka.size) if (pka[j] < pka[j - 1]) return Resultado.fallo(ErrorNumerico.ParametroInvalido("línea ${k + 1}", "los pKa van de menor a mayor"))
            lista.add(ComponenteAB(tipo, c, pka))
        }
        if (lista.isEmpty()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("componentes", "escribe al menos un componente"))
        if (lista.size > MAX_COMPONENTES) return Resultado.fallo(ErrorNumerico.ParametroInvalido("componentes", "como mucho $MAX_COMPONENTES"))
        return Resultado.exito(DisolucionAB(lista), CriterioParada.MetodoDirecto, MetodoId.QUIM_PH)
    }

    /** Las fracciones α₀…αₙ (de la forma más protonada a la menos) a [ph], en logaritmos para no desbordar. */
    fun fracciones(pKa: DoubleArray, ph: Double): DoubleArray {
        val n = pKa.size
        val l = DoubleArray(n + 1)
        for (j in 1..n) l[j] = l[j - 1] + ph - pKa[j - 1]
        val m = l.max()
        val t = DoubleArray(n + 1) { 10.0.pow(l[it] - m) }
        val s = t.sum()
        return DoubleArray(n + 1) { t[it] / s }
    }

    /** La carga por mol de [c] a [ph] (con los espectadores) y su derivada respecto de ln[H⁺] (la varianza de los protones). */
    private fun carga(c: ComponenteAB, ph: Double): Pair<Double, Double> {
        if (!c.debil) return c.espectador.toDouble() to 0.0
        val a = fracciones(c.pKa, ph)
        var media = 0.0
        var cuad = 0.0
        for (j in a.indices) { val q = (c.cargaProtonada - j).toDouble(); media += a[j] * q; cuad += a[j] * q * q }
        return (c.espectador + media) to (cuad - media * media)
    }

    /** El balance de carga G(pH) (positivas − negativas, mol/L) y dG/d ln[H⁺]. */
    private fun balance(comp: List<ComponenteAB>, ph: Double, kw: Double): Pair<Double, Double> {
        val h = 10.0.pow(-ph)
        val oh = kw / h
        var g = h - oh
        var dg = h + oh
        for (c in comp) {
            if (c.concentracion == 0.0) continue
            val (q, v) = carga(c, ph)
            g += c.concentracion * q
            dg += c.concentracion * v
        }
        return g to dg
    }

    /** El pH de [comp] (o un fallo si no hay raíz en [−2, 16]). */
    private fun resolver(comp: List<ComponenteAB>, kw: Double, ctx: ContextoCalculo): Double? {
        val f = FuncionEscalar { ph -> ctx.contarEvaluaciones(1); balance(comp, ph, kw).first }
        val a = -2.0
        val b = 16.0
        val fa = f.evaluar(a)
        val fb = f.evaluar(b)
        if (fa == 0.0) return a
        if (fb == 0.0) return b
        if (fa < 0 || fb > 0) return null
        return when (val r = Toms748.resolver(f, a, b, ParametrosRaiz(1e-15, 1e-15, 200), ctx)) {
            is Resultado.Exito -> r.valor.x
            is Resultado.Fallo -> null
        }
    }

    private fun nombres(c: ComponenteAB, letra: Char): List<String> {
        val n = c.protones
        val sub = "₀₁₂₃₄₅₆₇₈₉"
        val sup = "⁰¹²³⁴⁵⁶⁷⁸⁹"
        fun h(k: Int) = when (k) { 0 -> ""; 1 -> "H"; else -> "H" + sub[k] }
        fun carga(z: Int) = when { z == 0 -> ""; abs(z) == 1 -> if (z > 0) "⁺" else "⁻"; else -> sup[abs(z)].toString() + if (z > 0) "⁺" else "⁻" }
        return (0..n).map { j ->
            val protones = n - j
            val z = c.cargaProtonada - j
            if (c.cargaProtonada == 0) h(protones) + letra + carga(z) else letra + h(protones) + carga(z)
        }
    }

    private fun validarKw(pKw: Double): ErrorNumerico? = if (!(pKw in 10.0..18.0)) ErrorNumerico.ParametroInvalido("pKw", "entre 10 y 18 (14 a 25 °C)") else null

    /** El equilibrio de la disolución [comp] (pKw = 14 a 25 °C por omisión). */
    fun ph(comp: List<ComponenteAB>, pKw: Double = 14.0, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<EquilibrioAB> {
        if (comp.isEmpty()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("componentes", "escribe al menos un componente"))
        validarKw(pKw)?.let { return Resultado.fallo(it) }
        val kw = 10.0.pow(-pKw)
        val ph = resolver(comp, kw, ctx) ?: return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("el balance de carga no cambia de signo entre pH −2 y 16: las concentraciones son demasiado grandes"))
        val h = 10.0.pow(-ph)
        val oh = kw / h
        val especies = ArrayList<EspecieAB>()
        var fuerza = h + oh
        var letra = 'A'
        for ((k, c) in comp.withIndex()) {
            if (c.debil) {
                val a = fracciones(c.pKa, ph)
                val nom = nombres(c, if (c.tipo == TipoComponente.ACIDO || c.tipo == TipoComponente.SAL_ACIDO) letra else 'B')
                for (j in a.indices) {
                    especies.add(EspecieAB(nom[j], k, c.concentracion * a[j], a[j]))
                    val z = (c.cargaProtonada - j).toDouble()
                    fuerza += c.concentracion * a[j] * z * z
                }
                if (c.tipo == TipoComponente.ACIDO || c.tipo == TipoComponente.SAL_ACIDO) letra++
            }
            fuerza += c.concentracion * abs(c.espectador)
        }
        fuerza /= 2
        val avisos = ArrayList<Aviso>()
        if (fuerza > 0.1) avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "la fuerza iónica (${"%.2g".formatearRaiz(fuerza)} M) es alta: con concentraciones en lugar de actividades, el pH puede desviarse varias décimas"))
        val (g, _) = balance(comp, ph, kw)
        val escala = max(h + oh, comp.sumOf { it.concentracion * (1 + it.protones) })
        return Resultado.exito(
            EquilibrioAB(ph, h, oh, especies, fuerza, pKw), CriterioParada.ToleranciaAbsoluta(1e-15), MetodoId.QUIM_PH, avisos = avisos,
            comprobacion = Comprobacion("el balance de carga se cumple en el pH hallado (relativo a la concentración total)", abs(g) <= 1e-10 * escala, abs(g) / escala),
        )
    }

    /** Las curvas αⱼ(pH) de [c] de pH 0 a 14. */
    fun especiacion(c: ComponenteAB, puntos: Int = 281): EspeciacionAB {
        require(c.debil) { "solo los componentes débiles tienen especiación" }
        val ph = DoubleArray(puntos) { 14.0 * it / (puntos - 1) }
        val f = List(c.protones + 1) { DoubleArray(puntos) }
        for (k in ph.indices) { val a = fracciones(c.pKa, ph[k]); for (j in a.indices) f[j][k] = a[j] }
        return EspeciacionAB(nombres(c, if (c.tipo == TipoComponente.ACIDO || c.tipo == TipoComponente.SAL_ACIDO) 'A' else 'B'), ph, f)
    }

    private fun mezcla(analito: List<ComponenteAB>, v0: Double, titulante: ComponenteAB, v: Double): List<ComponenteAB> =
        analito.map { it.con(it.concentracion * v0 / (v0 + v)) } + titulante.con(titulante.concentracion * v / (v0 + v))

    /** El pH tras añadir [v] del [titulante] a [v0] del [analito] (NaN si no tiene solución en [−2, 16]). */
    fun phValoracion(analito: List<ComponenteAB>, v0: Double, titulante: ComponenteAB, v: Double, pKw: Double = 14.0, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Double =
        resolver(mezcla(analito, v0, titulante, v), 10.0.pow(-pKw), ctx) ?: Double.NaN

    /** dpH/dV = −G_V/G_pH en [v] (con el pH ya resuelto). */
    private fun derivada(analito: List<ComponenteAB>, v0: Double, titulante: ComponenteAB, v: Double, ph: Double, kw: Double): Double {
        val m = mezcla(analito, v0, titulante, v)
        val (_, dlnh) = balance(m, ph, kw)
        // G_V: las concentraciones del analito bajan como V₀/(V₀ + V) y la del titulante sube como V/(V₀ + V)
        val d = (v0 + v) * (v0 + v)
        var gv = 0.0
        for (c in analito) gv += -c.concentracion * v0 / d * carga(c, ph).first
        gv += titulante.concentracion * v0 / d * carga(titulante, ph).first
        // G_pH = dG/d ln h · d ln h/dpH = −ln 10 · dG/d ln h
        return gv / (LN10 * dlnh)
    }

    /**
     * La valoración de [v0] del [analito] con el [titulante], de 0 a [vMax] en [puntos] volúmenes: el pH y dpH/dV en cada uno y las
     * equivalencias (los máximos de dpH/dV con relieve, afinados con Brent).
     */
    fun valorar(analito: List<ComponenteAB>, v0: Double, titulante: ComponenteAB, vMax: Double, puntos: Int = 401, pKw: Double = 14.0, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<ValoracionAB> {
        if (analito.isEmpty()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("analito", "escribe al menos un componente"))
        if (!(v0 > 0 && v0.isFinite())) return Resultado.fallo(ErrorNumerico.ParametroInvalido("V₀", "el volumen inicial debe ser positivo"))
        if (!(vMax > 0 && vMax.isFinite())) return Resultado.fallo(ErrorNumerico.ParametroInvalido("volumen final", "debe ser positivo"))
        if (puntos !in 21..MAX_PUNTOS) return Resultado.fallo(ErrorNumerico.ParametroInvalido("puntos", "entre 21 y $MAX_PUNTOS"))
        if (titulante.concentracion == 0.0) return Resultado.fallo(ErrorNumerico.ParametroInvalido("titulante", "su concentración debe ser positiva"))
        validarKw(pKw)?.let { return Resultado.fallo(it) }
        val kw = 10.0.pow(-pKw)
        val v = DoubleArray(puntos) { vMax * it / (puntos - 1) }
        val p = DoubleArray(puntos)
        val d = DoubleArray(puntos)
        for (k in v.indices) {
            ctx.punto()
            p[k] = resolver(mezcla(analito, v0, titulante, v[k]), kw, ctx) ?: return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("sin pH entre −2 y 16 en V = ${v[k]}: las concentraciones son demasiado grandes"))
            d[k] = derivada(analito, v0, titulante, v[k], p[k], kw)
        }
        // máximos locales de |dpH/dV| interiores con relieve: al menos el doble que el menor valor entre este máximo y los vecinos (o los extremos)
        val a = DoubleArray(puntos) { abs(d[it]) }
        val picos = (1 until puntos - 1).filter { a[it] > a[it - 1] && a[it] >= a[it + 1] }
        val equivalencias = ArrayList<Equivalencia>()
        for ((n, i) in picos.withIndex()) {
            val izq = if (n == 0) 0 else picos[n - 1]
            val der = if (n == picos.size - 1) puntos - 1 else picos[n + 1]
            val valleI = (izq..i).minOf { a[it] }
            val valleD = (i..der).minOf { a[it] }
            if (a[i] < 2 * max(valleI, valleD)) continue
            val f = es.rafael.calcnumerica.core.roots.FuncionEscalar { x ->
                val ph = resolver(mezcla(analito, v0, titulante, x), kw, ctx) ?: return@FuncionEscalar Double.NaN
                -abs(derivada(analito, v0, titulante, x, ph, kw))
            }
            val vb = when (val r = BrentMin.minimizar(f, v[i - 1], v[i + 1], ParametrosMinimo(1e-12 * vMax, 1e-12, 300), ctx)) {
                is Resultado.Exito -> r.valor.x
                is Resultado.Fallo -> v[i]
            }
            // Brent no baja de √ε·V en x; en un salto brusco eso son décimas de milésima de pH. Se afina como raíz de d²pH/dV² (diferencias de la
            // derivada exacta con un paso mucho menor que la anchura del salto) por TOMS 748, si cambia de signo alrededor
            val delta = 1e-7 * (v[i + 1] - v[i - 1])
            val d2 = es.rafael.calcnumerica.core.roots.FuncionEscalar { x -> f.evaluar(x - delta) - f.evaluar(x + delta) }
            val ancho = 4 * 1.5e-8 * max(abs(vb), v[i + 1] - v[i - 1])
            val a0 = max(v[i - 1], vb - ancho)
            val b0 = minOf(v[i + 1], vb + ancho)
            val ga = d2.evaluar(a0)
            val gb = d2.evaluar(b0)
            val ve = if (ga.isFinite() && gb.isFinite() && ga * gb < 0) {
                when (val r = Toms748.resolver(d2, a0, b0, ParametrosRaiz(1e-15 * vMax, 1e-15, 200), ctx)) {
                    is Resultado.Exito -> r.valor.x
                    is Resultado.Fallo -> vb
                }
            } else vb
            val phe = resolver(mezcla(analito, v0, titulante, ve), kw, ctx) ?: continue
            equivalencias.add(Equivalencia(ve, phe))
        }
        val avisos = ArrayList<Aviso>()
        if (equivalencias.isEmpty()) avisos.add(Aviso(CodigoAviso.GENERAL, "no hay ningún salto de pH claro en el intervalo: amplía el volumen final o revisa las concentraciones"))
        return Resultado.exito(ValoracionAB(v, p, d, equivalencias), CriterioParada.ToleranciaAbsoluta(1e-15), MetodoId.QUIM_VALORACION, avisos = avisos)
    }
}
