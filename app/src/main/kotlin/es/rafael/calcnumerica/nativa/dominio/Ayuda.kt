package es.rafael.calcnumerica.nativa.dominio

import es.rafael.calcnumerica.nativa.plataforma.textoRaw
import android.content.res.Resources
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.expr.Interprete
import es.rafael.calcnumerica.core.expr.ModoAngulo
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.comoTexto
import es.rafael.calcnumerica.nativa.ui.exactoComoTexto
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Un ejemplo de la Ayuda: lo que se escribe en la calculadora ([entrada]), lo que se ve como resultado ([esperado]) y, si lo hay, el valor
 * exacto que aparece debajo ([exacto]). [grados]: el ejemplo supone la unidad de ángulo en grados.
 */
data class EjemploAyuda(val entrada: String, val esperado: String, val exacto: String? = null, val grados: Boolean = false, val nota: String? = null)

data class SeccionAyuda(val id: String, val titulo: String, val parrafos: List<String>, val ejemplos: List<EjemploAyuda>)

/**
 * La Ayuda con ejemplos (SPEC §2), en `res/raw/ayuda.json` (texto largo en español, como las fichas docentes: decisión 11 del plan). Cada ejemplo
 * es ejecutable: `AyudaTest` lo calcula con el intérprete y exige que se vea exactamente lo que la Ayuda dice.
 */
object Ayuda {
    fun leer(texto: String): List<SeccionAyuda> {
        val raiz = Json.parseToJsonElement(texto).jsonObject
        return raiz.getValue("secciones").jsonArray.map { e ->
            val o = e.jsonObject
            SeccionAyuda(
                id = o.texto("id"),
                titulo = o.texto("titulo"),
                parrafos = o.getValue("parrafos").jsonArray.map { it.jsonPrimitive.content },
                ejemplos = o["ejemplos"]?.jsonArray.orEmpty().map { x ->
                    val j = x.jsonObject
                    EjemploAyuda(
                        entrada = j.texto("entrada"),
                        esperado = j.texto("esperado"),
                        exacto = j["exacto"]?.jsonPrimitive?.contentOrNull,
                        grados = j["grados"]?.jsonPrimitive?.booleanOrNull ?: false,
                        nota = j["nota"]?.jsonPrimitive?.contentOrNull,
                    )
                },
            )
        }
    }

    fun cargar(res: Resources): List<SeccionAyuda> = leer(textoRaw(res, R.raw.ayuda))

    /**
     * Fase 30G (usabilidad): el buscador de la Ayuda: las secciones de [secciones] en las que sale cada palabra de [consulta] (en el título, en un
     * párrafo o en un ejemplo), sin distinguir mayúsculas ni tildes. Con la consulta vacía, todas.
     */
    fun filtrar(secciones: List<SeccionAyuda>, consulta: String): List<SeccionAyuda> {
        val palabras = plano(consulta).split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (palabras.isEmpty()) return secciones
        return secciones.filter { s ->
            val texto = plano((listOf(s.titulo) + s.parrafos + s.ejemplos.flatMap { listOfNotNull(it.entrada, it.esperado, it.nota) }).joinToString(" "))
            palabras.all { it in texto }
        }
    }

    private fun plano(s: String): String = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").lowercase()

    /**
     * Lo que muestra la calculadora al calcular [e] en un proyecto vacío: el resultado y su exacto (o el mensaje de error). Es lo que comprueba
     * `AyudaTest`, con el mismo intérprete y el mismo formato que la pantalla.
     */
    fun calcular(e: EjemploAyuda): Pair<String, String?> {
        val interprete = Interprete(Contexto())
        if (e.grados) interprete.contexto.modoAngulo = ModoAngulo.GRADOS
        return when (val r = interprete.ejecutar(e.entrada, enSesion = false)) {
            is Resultado.Exito<Valor> -> r.valor.comoTexto() to r.valor.exactoComoTexto()
            is Resultado.Fallo -> ("error: " + r.error.mensaje) to null
        }
    }

    private fun JsonObject.texto(campo: String): String = getValue(campo).jsonPrimitive.content
}
