package es.rafael.calcnumerica.nativa.dominio

import es.rafael.calcnumerica.core.common.AreaReferencia
import es.rafael.calcnumerica.core.common.BateriaReferencias
import es.rafael.calcnumerica.core.common.Calculado
import es.rafael.calcnumerica.core.common.CasoReferencia
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.ToleranciaCaso
import es.rafael.calcnumerica.core.expr.Contexto

/**
 * «Comprobar este móvil» (fase 21E): la batería de referencias de `:core` ([BateriaReferencias]) más el ejemplo ejecutable de cada ficha
 * docente (14A), con la tolerancia que declara la ficha. Es lo que corre la pantalla y lo que corre `CoreEnDispositivoTest`: el recuento es
 * el mismo por construcción.
 */
object Autoverificacion {
    fun casos(fichas: Collection<Ficha>): List<CasoReferencia> = BateriaReferencias.casos() + casosFichas(fichas)

    /** Un caso por ficha con ejemplo, en el orden de [es.rafael.calcnumerica.core.common.MetodoId]; sin «esperado» basta con que termine bien. */
    fun casosFichas(fichas: Collection<Ficha>): List<CasoReferencia> = fichas.sortedBy { it.metodo.ordinal }.mapNotNull { f ->
        val ej = f.ejemplo ?: return@mapNotNull null
        CasoReferencia(AreaReferencia.FICHAS, f.metodo.name, ej.esperado.orEmpty(), ToleranciaCaso.Relativa(ej.tolerancia, suelo = 1.0)) { ctx ->
            when (val r = EjecutorEjemplos.ejecutar(f.metodo, ej, Contexto(), ctx)) {
                is Resultado.Fallo -> Calculado.Error(r.error.mensaje)
                is Resultado.Exito -> if (ej.esperado == null) {
                    Calculado.Numeros(emptyList())
                } else {
                    r.valor.salidas().getOrNull(ej.salida)?.valor?.let { Fichas.numeros(it, ej.columnas) }?.let { Calculado.Numeros(it) }
                        ?: Calculado.Error("la salida ${ej.salida} del ejemplo no es numérica")
                }
            }
        }
    }
}
