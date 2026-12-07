package es.rafael.calcnumerica.core.linalg

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.Candidato
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comparacion
import es.rafael.calcnumerica.core.common.Comparador
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.abs
import kotlin.math.max

/** La comparación de los métodos de sistemas lineales sobre el mismo A·x = b: [comparacion] es la tabla completa; en las salidas, −1 es «no se aplica». */
class ComparacionSistemas internal constructor(val comparacion: Comparacion<SolucionSistema>) : ConSalidas {
    override fun salidas(): List<Salida> {
        val filas = comparacion.filas.mapIndexed { k, f ->
            doubleArrayOf(k + 1.0, f.residuo ?: -1.0, if (f.exito) f.iteraciones.toDouble() else -1.0, f.tiempoMs.toDouble(), f.discrepancia ?: -1.0)
        }
        return listOf(Salida("comparación", Valor.Tabla(listOf("n.º", "residuo ‖b − A·x‖₂", "iteraciones", "tiempo (ms)", "discrepancia"), filas)))
    }

    override fun toString() = "ComparacionSistemas(${comparacion.filas.size} métodos)"
}

/**
 * **Comparación de métodos de sistemas lineales** (SPEC §10, §15): LU, QR, Jacobi, Gauss-Seidel, SOR(ω) y gradiente conjugado sobre el mismo sistema, lado a
 * lado, con su residuo, iteraciones, tiempo y la discrepancia ‖x − x_ref‖∞/‖x_ref‖∞ con la solución de menor residuo (◆). Un método que no se aplica
 * (diverge, la matriz no es SPD, no es cuadrada…) es una fila con su motivo, no un fallo de la comparación.
 */
object CompararSistemas {
    fun de(a: Valor.Matriz, b: DoubleArray, omega: Double = 1.2, opciones: OpcionesIterativas = OpcionesIterativas(), ctx: ContextoCalculo = contextoPorOmision()): Resultado<ComparacionSistemas> {
        SistemasComunes.validar(a, b, cuadrada = false)?.let { return Resultado.fallo(it) }
        Estacionario.validarOmega(omega)?.let { return Resultado.fallo(it) }
        val candidatos = listOf<Candidato<SolucionSistema>>(
            Candidato(MetodoId.SISTEMAS_LU, Trabajo { c -> SistemasLineales.lu(a, b, c) }),
            Candidato(MetodoId.SISTEMAS_QR, Trabajo { c -> SistemasLineales.qr(a, b, c) }),
            Candidato(MetodoId.SISTEMAS_JACOBI, Trabajo { c -> Jacobi.resolver(a, b, opciones, c) }),
            Candidato(MetodoId.SISTEMAS_GAUSS_SEIDEL, Trabajo { c -> GaussSeidel.resolver(a, b, opciones, c) }),
            Candidato(MetodoId.SISTEMAS_SOR, Trabajo { c -> SOR.resolver(a, b, omega, opciones, c) }),
            Candidato(MetodoId.SISTEMAS_GRADIENTE_CONJUGADO, Trabajo { c -> GradienteConjugado.resolver(a, b, opciones, c) }),
        )
        val c = Comparador.comparar(candidatos, ctx) { v, ref ->
            val x = v.x
            val y = ref.x
            var d = 0.0
            var norma = 0.0
            for (i in 0 until x.tamano) { d = max(d, abs(x[i] - y[i])); norma = max(norma, abs(y[i])) }
            if (norma == 0.0) d else d / norma
        }
        if (c.filas.none { it.exito }) return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("ningún método pudo resolver el sistema"))
        val avisos = ArrayList<Aviso>()
        val fallidos = c.filas.filter { !it.exito }
        if (fallidos.isNotEmpty()) {
            avisos.add(Aviso(CodigoAviso.GENERAL, "No se aplican o no convergen: " + fallidos.joinToString("; ") { "${it.metodo.name.removePrefix("SISTEMAS_")}: ${it.mensaje}" }))
        }
        return Resultado.exito(ComparacionSistemas(c), CriterioParada.MetodoDirecto, MetodoId.SISTEMAS_COMPARAR, avisos = avisos)
    }
}
