package es.rafael.calcnumerica.nativa.dominio

import es.rafael.calcnumerica.core.plataforma.toDoubleOrNull
import androidx.annotation.StringRes
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.nativa.R
import java.text.Normalizer

/**
 * Fase 30C (decidido el 2026-12-02): el sentido llano de una tolerancia, que va DELANTE de su valor técnico, nunca en su lugar: «Precisión alta:
 * tolerancia 1e-12». Los umbrales siguen a las cifras que pide cada tolerancia en doble precisión (ε ≈ 2,2e-16): hasta 1e-14 es casi todo lo que
 * da la máquina; hasta 1e-9, nueve cifras o más; hasta 1e-5, lo de una calculadora; hasta 1e-2, un par de cifras.
 */
enum class NivelPrecision(val clave: String, @StringRes val texto: Int, private val hasta: Double) {
    MAXIMA("prec_maxima", R.string.prec_maxima, 1e-14),
    ALTA("prec_alta", R.string.prec_alta, 1e-9),
    MEDIA("prec_media", R.string.prec_media, 1e-5),
    BAJA("prec_baja", R.string.prec_baja, 1e-2),
    MUY_BAJA("prec_muy_baja", R.string.prec_muy_baja, Double.POSITIVE_INFINITY);

    companion object {
        /** El nivel de una tolerancia [tol]; `null` si no es un número positivo finito (el campo ya dirá su error al calcular). */
        fun de(tol: Double): NivelPrecision? = if (!tol.isFinite() || tol <= 0.0) null else entries.first { tol <= it.hasta }

        /** El nivel de lo escrito en un campo de tolerancia («1e-12»); `null` si no es un número. */
        fun deTexto(texto: String): NivelPrecision? = texto.trim().toDoubleOrNull()?.let { de(it) }

        /**
         * El [resumen] de unas opciones plegadas («Tolerancia relativa: 1e-10 · …») con el sentido de cada tolerancia delante: «Precisión alta:
         * tolerancia relativa 1e-10». Lo que no es una tolerancia con un número positivo queda igual. [nombre] da el texto de cada nivel.
         */
        fun anotar(resumen: String, nombre: (NivelPrecision) -> String): String = resumen.split(" · ").joinToString(" · ") { parte ->
            val i = parte.indexOf(": ")
            val etiqueta = if (i > 0) parte.substring(0, i) else return@joinToString parte
            val valor = parte.substring(i + 2)
            val n = deTexto(valor)
            if (n == null || !esTolerancia(etiqueta)) parte else "${nombre(n)}: ${etiqueta.replaceFirstChar { it.lowercase() }} ${valor.trim()}"
        }

        /** ¿Es [etiqueta] la de un campo de tolerancia relativa o absoluta? Las de ulps (un número de unidades) no: su escala es otra. */
        fun esTolerancia(etiqueta: String): Boolean {
            val e = plano(etiqueta)
            return e.startsWith("tolerancia") && "ulp" !in e
        }
    }
}

/**
 * Fase 30C (estudio, 4.2): cómo se comprobó un resultado, en palabras llanas, a partir del nombre técnico de la comprobación que da el motor
 * (`Comprobacion.metodo`). El veredicto dice «comprobado sustituyendo la solución (Reevaluación de f(x): Brent)»: el nombre técnico sigue entre
 * paréntesis. Una comprobación que es el nombre de otro método («Simpson adaptativo») es repetir el cálculo con él. Lo que no encaja en ninguna
 * forma conocida se dice como antes («comprobado: …»).
 */
enum class Comprobado(val clave: String, val claveNo: String, @StringRes val si: Int, @StringRes val no: Int, private vararg val pistas: String) {
    SUSTITUYENDO(
        "ver_comp_sustituyendo", "ver_nocomp_sustituyendo", R.string.ver_comp_sustituyendo, R.string.ver_nocomp_sustituyendo,
        "reevaluacion", "residuo", "sustituid", "sustituirla", "cumple la ecuacion", "interpola los", "error hacia atras",
    ),
    REPITIENDO(
        "ver_comp_repitiendo", "ver_nocomp_repitiendo", R.string.ver_comp_repitiendo, R.string.ver_nocomp_repitiendo,
        "veces menor", "malla de", "con la mitad", "propia malla", "los mismos", "otra regla", "repetir", "ventana de",
        // el nombre de otro método: se repitió el cálculo con él
        "simpson", "gauss", "kronrod", "romberg", "trapecio", "tanh-sinh", "clenshaw", "runge", "dormand", "rk4", "newton", "brent", "biseccion",
        "monte carlo", "otro metodo",
    ),
    DERIVANDO("ver_comp_derivando", "ver_nocomp_derivando", R.string.ver_comp_derivando, R.string.ver_nocomp_derivando, "derivada de la primitiva"),
    RECOMPONIENDO(
        "ver_comp_recomponiendo", "ver_nocomp_recomponiendo", R.string.ver_comp_recomponiendo, R.string.ver_nocomp_recomponiendo,
        "recomponer", "reconstruyen", "= cociente",
    ),
    OTRA("ver_comp_otra", "ver_nocomp_otra", R.string.ver_comp_otra, R.string.ver_nocomp_otra);

    companion object {
        /** La forma llana de la comprobación técnica [metodo] (sin importar mayúsculas ni tildes). */
        fun de(metodo: String): Comprobado {
            val m = plano(metodo)
            return entries.firstOrNull { c -> c.pistas.any { it in m } } ?: OTRA
        }
    }
}

/**
 * Fase 30C: las tolerancias con las que paró un método (las de su [CriterioParada]), para decirlas en la frase de precisión de cualquier módulo:
 * «Precisión: ± 1,2e-10 (error estimado), con tolerancia 1e-12». `null` si el método no paró por una tolerancia (directo, exacto, pasos fijos…)
 * o si todas son 0 («no se usa»).
 */
data class Tolerancias(val absoluta: Double?, val relativa: Double?) {
    companion object {
        fun de(criterio: CriterioParada): Tolerancias? = when (criterio) {
            is CriterioParada.ToleranciaAbsoluta -> Tolerancias(criterio.tol.util(), null)
            is CriterioParada.ToleranciaRelativa -> Tolerancias(null, criterio.tol.util())
            is CriterioParada.ToleranciaCombinada -> Tolerancias(criterio.tolAbs.util(), criterio.tolRel.util())
            else -> null
        }?.takeIf { it.absoluta != null || it.relativa != null }

        /** Una tolerancia 0 (o no finita) no se usa: no se dice. */
        private fun Double.util(): Double? = takeIf { it.isFinite() && it > 0.0 }
    }
}

/** Sin tildes y en minúsculas. */
private fun plano(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").lowercase()

/**
 * Fase 30C: una tolerancia escrita como se escribe a mano: «1e-10», «2,5e-8» (sin los ceros de relleno de la mantisa de [corto], que da tres
 * cifras: «1,00e-10»). Lo que no está en notación científica queda igual.
 */
fun toleranciaCompacta(corto: String): String = corto.replace(Regex("(\\d)[,.]?0+(?=e)"), "$1").replace(Regex("([,.]\\d*?[1-9])0+(?=e)"), "$1")
