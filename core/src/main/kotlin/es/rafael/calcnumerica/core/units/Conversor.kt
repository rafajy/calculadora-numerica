package es.rafael.calcnumerica.core.units

import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.ulp

/**
 * Conversor de unidades (SPEC §15). El número de partida se toma como el decimal que se ve (`0.1` es 0,1, no el doble
 * binario más cercano), la conversión afín `(v + d₁)·m₁/q₁ → base → ·q₂/m₂ − d₂` se hace en decimal con 50 cifras y el
 * resultado se redondea UNA vez al doble más cercano. Así 25 °C son 77 °F y 0,1 km son 100 m exactos, y una conversión
 * compuesta (de → base → a) da lo mismo que la directa salvo ese último redondeo.
 *
 * Un valor por debajo del cero absoluto (temperatura) es un error tipado, no un número; un resultado que no cabe en un
 * doble también.
 */
object Conversor {
    private val MC = MathContext(50, RoundingMode.HALF_EVEN)

    internal fun aBase(v: BigDecimal, u: Unidad): BigDecimal = v.add(u.desplazamiento, MC).multiply(u.mul, MC).divide(u.div, MC)

    internal fun deBase(b: BigDecimal, u: Unidad): BigDecimal = b.multiply(u.div, MC).divide(u.mul, MC).subtract(u.desplazamiento, MC)

    /** El doble más cercano a [b] (la lectura de una cadena decimal está correctamente redondeada en la JVM y en ART). */
    private fun aDouble(b: BigDecimal): Double = java.lang.Double.parseDouble(b.toString())

    /** El decimal que representa [v] tal como se escribe (el más corto que lo identifica). */
    private fun decimal(v: Double): BigDecimal = BigDecimal(java.lang.Double.toString(v))

    /** Cómo se escribe un valor en un mensaje: hasta 10 cifras, coma decimal y signo menos tipográfico. */
    internal fun texto(b: BigDecimal): String {
        val r = b.round(MathContext(10, RoundingMode.HALF_EVEN)).stripTrailingZeros()
        val s = if (r.compareTo(BigDecimal.ZERO) == 0) "0" else if (abs(r.scale()) <= 12) r.toPlainString() else r.toString()
        return s.replace('.', ',').replace('-', '−')
    }

    /** Convierte [valor] de la unidad [de] a la unidad [a] (de la misma magnitud). */
    fun convertir(valor: Double, de: Unidad, a: Unidad): Resultado<Valor.Escalar> {
        val magnitud = Magnitud.entries.firstOrNull { de in it.unidades }
        if (magnitud == null || a !in magnitud.unidades) {
            return Resultado.fallo(ErrorNumerico.ParametroInvalido("unidades", "«${de.simbolo}» y «${a.simbolo}» no son de la misma magnitud"))
        }
        if (!valor.isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("valor", "el valor que se convierte debe ser un número finito"))
        val v = decimal(valor)
        val base = aBase(v, de)
        if (magnitud.absoluta && base.signum() < 0) {
            val cero = deBase(BigDecimal.ZERO, de)
            return Resultado.fallo(
                ErrorNumerico.ParametroInvalido(
                    "valor",
                    "${texto(v)} ${de.simbolo} está por debajo del cero absoluto (${texto(cero)} ${de.simbolo}); para un incremento use «Diferencia de temperatura»",
                ),
            )
        }
        val exacto = deBase(base, a)
        val r = aDouble(exacto)
        if (!r.isFinite()) {
            return Resultado.fallo(ErrorNumerico.ResultadoNoFinito("${texto(v)} ${de.simbolo} en ${a.simbolo} no cabe en un número de doble precisión"))
        }
        val avisos = ArrayList<Aviso>()
        if (exacto.signum() != 0 && (r == 0.0 || abs(r) < java.lang.Double.MIN_NORMAL)) {
            avisos.add(Aviso(CodigoAviso.GENERAL, "el resultado es tan pequeño que pierde cifras (por debajo de 2,2·10⁻³⁰⁸)"))
        }
        // comprobación: volver de [a] a [de] con el resultado redondeado; la discrepancia es la de los dos redondeos
        val vuelta = aDouble(deBase(aBase(decimal(r), a), de))
        val escala = max(abs(valor), abs(aDouble(deBase(BigDecimal.ZERO, de))))
        val discrepancia = if (escala == 0.0) abs(vuelta) else abs(vuelta - valor) / escala
        val superada = abs(vuelta - valor) <= 8 * max(escala.ulp, java.lang.Double.MIN_VALUE) || avisos.isNotEmpty()
        return Resultado.exito(
            Valor.Escalar(r),
            CriterioParada.MetodoDirecto,
            MetodoId.CONVERSOR_UNIDADES,
            avisos = avisos,
            comprobacion = Comprobacion("ida y vuelta (${a.simbolo} → ${de.simbolo})", superada, discrepancia),
        )
    }

    /** La magnitud a la que pertenece [u]. */
    fun magnitudDe(u: Unidad): Magnitud = Magnitud.entries.first { u in it.unidades }
}
