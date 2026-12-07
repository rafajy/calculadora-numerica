package java.text

/** `java.text.Normalizer` en la web: la normalización Unicode del navegador (`String.prototype.normalize`), la misma norma que Java. */
object Normalizer {
    enum class Form { NFD, NFC, NFKD, NFKC }

    fun normalize(texto: CharSequence, forma: Form): String = normalizar(texto.toString(), forma.name)
}

private fun normalizar(t: String, forma: String): String = js("t.normalize(forma)")
