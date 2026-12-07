package java.util

private fun jsCampos(ms: Double): String = js("(() => { const d = new Date(ms); return [d.getFullYear(), d.getMonth() + 1, d.getDate(), d.getHours(), d.getMinutes(), d.getSeconds()].join(','); })()")
private fun jsAhora(): Double = js("Date.now()")

/** `java.util.Date` en la web: un instante en milisegundos; sus campos, en la hora local del navegador. */
class Date(val time: Long = jsAhora().toLong()) {
    internal fun campos(): List<Int> = jsCampos(time.toDouble()).split(',').map { it.toInt() }
}
