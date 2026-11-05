package es.rafael.calcnumerica.core.roots

import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.Resultado
import kotlin.test.assertIs

internal fun contexto() = ContextoLimitado(Limites.Predeterminados)

internal fun f(cuerpo: (Double) -> Double) = FuncionEscalar { cuerpo(it) }

/** Un éxito con su raíz. */
internal fun Resultado<Raiz>.raiz(): Double = assertIs<Resultado.Exito<Raiz>>(this, toString()).valor.x

internal fun Resultado<Raiz>.exito(): Resultado.Exito<Raiz> = assertIs(this, toString())

internal fun Resultado<Raiz>.fallo(): Resultado.Fallo = assertIs(this, toString())

/** Cuenta cuántas veces se evalúa la función. */
internal class Contada(private val cuerpo: (Double) -> Double) : FuncionEscalar {
    var llamadas = 0
        private set

    override fun evaluar(x: Double): Double {
        llamadas++
        return cuerpo(x)
    }
}
