package es.rafael.calcnumerica.nativa.ui.calculadora

/**
 * El contenido del editor: texto y posición del cursor (0 = antes del primer carácter). Inmutable: cada
 * operación devuelve el nuevo estado, que es lo que guarda [DeshacerRehacer].
 */
data class TextoEditable(val texto: String = "", val cursor: Int = 0) {
    init {
        require(cursor in 0..texto.length) { "cursor $cursor fuera de 0..${texto.length}" }
    }

    fun insertar(fragmento: String): TextoEditable =
        TextoEditable(texto.substring(0, cursor) + fragmento + texto.substring(cursor), cursor + fragmento.length)

    /** Borra el carácter anterior al cursor. */
    fun borrarAtras(): TextoEditable =
        if (cursor == 0) this else TextoEditable(texto.removeRange(cursor - 1, cursor), cursor - 1)

    fun izquierda(): TextoEditable = if (cursor == 0) this else copy(cursor = cursor - 1)
    fun derecha(): TextoEditable = if (cursor == texto.length) this else copy(cursor = cursor + 1)
    fun colocar(posicion: Int): TextoEditable = copy(cursor = posicion.coerceIn(0, texto.length))
    fun vaciar(): TextoEditable = TextoEditable()
}
