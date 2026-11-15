package es.rafael.calcnumerica.nativa.sesion

import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import es.rafael.calcnumerica.core.common.ComparacionExacta
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor

/**
 * Fase 19B: el «Valor exacto» con el que se compara el resultado de cada módulo. Se guarda el texto escrito (una expresión: `sqrt(2)`, `pi/4`,
 * `[2, 3, -1]`) por [clave] (la del módulo), así que sigue ahí al recalcular o al volver a la pantalla mientras la app está abierta; no se guarda en el
 * proyecto. La expresión se evalúa con [evaluar] (el intérprete de la sesión, sin efectos: valen las variables del proyecto).
 */
@Stable
class ValoresExactos(private val evaluar: (String) -> Resultado<Valor>) {
    private val textos = mutableStateMapOf<String, String>()

    /** Lo aplicado («Comparar») en el módulo [clave]; vacío = no se compara. */
    fun texto(clave: String): String = textos[clave].orEmpty()

    fun aplicar(clave: String, texto: String) {
        if (texto.isBlank()) textos.remove(clave) else textos[clave] = texto.trim()
    }

    /** Lo que se muestra en la tarjeta. */
    sealed interface Estado {
        data class Comparado(val comparacion: ComparacionExacta.Comparada) : Estado

        /** El exacto no se pudo leer o no se puede comparar: [mensaje], en español, para el usuario. */
        data class NoValido(val mensaje: String) : Estado
    }

    /** Compara [resultado] con el exacto [texto] (`null` si el texto está vacío o el resultado es un fallo: no hay nada que comparar). */
    fun comparar(texto: String, resultado: Resultado<ConSalidas>): Estado? {
        if (texto.isBlank() || resultado !is Resultado.Exito) return null
        val exacto = when (val r = evaluar(texto)) {
            is Resultado.Exito -> r.valor
            is Resultado.Fallo -> return Estado.NoValido(r.error.mensaje)
        }
        return when (val c = ComparacionExacta.comparar(resultado.valor.salidas(), exacto, resultado.errorEstimado)) {
            is ComparacionExacta.Comparada -> Estado.Comparado(c)
            is ComparacionExacta.NoComparable -> Estado.NoValido(c.mensaje.replaceFirstChar { it.uppercase() } + ".")
        }
    }
}
