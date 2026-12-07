package es.rafael.calcnumerica.core.ode

import java.lang.System
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.expr.FuncionReal
import es.rafael.calcnumerica.core.expr.Nombres
import es.rafael.calcnumerica.core.expr.ReferenciasExpresion

/**
 * Lee un sistema de EDO escrito una ecuación por línea (o separadas por «;»), SPEC §13: `y' = -2*t*y`, `y1' = y2`, `x'' = -x - 0.1*x'`
 * (la prima vale como `'` o `′`, y `″` como dos). Una ecuación de orden k en `y` crea los estados y, y′, …, y⁽ᵏ⁻¹⁾ y se reduce a primer orden
 * (y)′ = y′, …, (y⁽ᵏ⁻¹⁾)′ = f. En el lado derecho se pueden usar t, todos los estados (con sus primas) y las variables y funciones de la sesión;
 * un estado con el nombre de una variable de la sesión la tapa dentro de la EDO ([SistemaEdo.tapadas]).
 */
object ParserSistema {
    private val ECUACION = Regex("""^\s*([A-Za-z_][A-Za-z0-9_]*)\s*('+)\s*=(.*)$""")
    private val DERIVADA = Regex("""([A-Za-z_][A-Za-z0-9_]*)('+)""")

    private class Ecuacion(val nombre: String, val orden: Int, val derecha: String, val linea: Int)

    fun analizar(texto: String, contexto: Contexto): Analizado<SistemaEdo> {
        val normal = texto.replace('′', '\'').replace("″", "''").replace("‴", "'''")
        val lineas = normal.split('\n', ';').map { it.trim() }.withIndex().filter { it.value.isNotEmpty() && !it.value.startsWith("#") }
        if (lineas.isEmpty()) return error("escribe al menos una ecuación, por ejemplo y' = -y")
        val ecuaciones = ArrayList<Ecuacion>()
        val tapadas = ArrayList<String>()
        for ((i, linea) in lineas) {
            val m = ECUACION.matchEntire(linea) ?: return error("línea ${i + 1}: cada ecuación es «nombre' = expresión» (y' = -y, o y'' = -y para orden 2)")
            val nombre = m.groupValues[1]
            if (nombre == "t") return error("línea ${i + 1}: «t» es la variable independiente, no puede ser un estado")
            Nombres.motivoReservado(nombre)?.let { return error("línea ${i + 1}: $it") }
            // auditoría 2026-11-29 (BUG-001): el estado tapa a la variable de la sesión con su nombre (se avisa), como el índice de `sum`
            if (contexto.esDefinidoPublico(nombre)) tapadas.add(nombre)
            if (ecuaciones.any { it.nombre == nombre }) return error("línea ${i + 1}: hay dos ecuaciones para «$nombre»")
            val derecha = m.groupValues[3].trim()
            if (derecha.isEmpty()) return error("línea ${i + 1}: falta el lado derecho")
            ecuaciones.add(Ecuacion(nombre, m.groupValues[2].length, derecha, i + 1))
        }
        // los estados en orden: cada ecuación aporta y, y′, …, y⁽ᵏ⁻¹⁾; internamente y′ se llama y__d1
        val internos = ArrayList<String>()
        val visibles = ArrayList<String>()
        for (e in ecuaciones) for (k in 0 until e.orden) {
            internos.add(interno(e.nombre, k))
            visibles.add(e.nombre + primas(k))
        }
        val ordenDe = ecuaciones.associate { it.nombre to it.orden }
        val funciones = ArrayList<FuncionReal>()
        var autonomo = true
        for (e in ecuaciones) {
            // y′, y″… del lado derecho → nombres internos; una derivada que no es un estado es un error claro
            var fallo: String? = null
            val derecha = DERIVADA.replace(e.derecha) { r ->
                val n = r.groupValues[1]
                val k = r.groupValues[2].length
                val orden = ordenDe[n]
                when {
                    orden == null -> { fallo = fallo ?: "«$n${primas(k)}»: solo los estados tienen derivadas (${visibles.joinToString(", ")})"; r.value }
                    k >= orden -> { fallo = fallo ?: "«$n${primas(k)}» no es un estado: en una ecuación de orden $orden solo se pueden usar ${(0 until orden).joinToString(", ") { n + primas(it) }}"; r.value }
                    else -> interno(n, k)
                }
            }
            fallo?.let { return error("línea ${e.linea}: $it") }
            if (ReferenciasExpresion.usa(derecha, "t") != false) autonomo = false
            when (val c = CompiladorReal.compilar(derecha, listOf("t") + internos, contexto)) {
                is Analizado.Ok -> funciones.add(c.valor)
                is Analizado.Error -> return error("línea ${e.linea}: ${c.error.mensaje.replace(Regex("__d(\\d)")) { primas(it.groupValues[1].toInt()) }}")
            }
        }
        val n = internos.size
        // el índice de cada derivada más alta (la que da la ecuación) y de cada cadena y → y′
        val indiceEcuacion = IntArray(ecuaciones.size)
        var k = 0
        for ((j, e) in ecuaciones.withIndex()) { k += e.orden; indiceEcuacion[j] = k - 1 }
        val esUltimo = BooleanArray(n).also { m -> for (i in indiceEcuacion) m[i] = true }
        val campo = CampoEdo { t, y, dy ->
            val args = DoubleArray(n + 1)
            args[0] = t
            System.arraycopy(y, 0, args, 1, n)
            for (i in 0 until n) if (!esUltimo[i]) dy[i] = y[i + 1]
            for (j in ecuaciones.indices) dy[indiceEcuacion[j]] = funciones[j].evaluar(args)
        }
        // fase 23D: q″ = a(t, q) si todas las ecuaciones son de orden 2 y ningún lado derecho usa una velocidad
        val mecanico = ecuaciones.all { it.orden == 2 } && ecuaciones.all { e ->
            val derecha = DERIVADA.replace(e.derecha) { r -> interno(r.groupValues[1], r.groupValues[2].length) }
            ecuaciones.all { otra -> ReferenciasExpresion.usa(derecha, interno(otra.nombre, 1)) == false }
        }
        return Analizado.Ok(SistemaEdo(visibles, autonomo, mecanico, tapadas = tapadas, campo = campo))
    }

    /**
     * La función del evento g(t, y) escrita en t y los estados de [ecuaciones] (con sus primas: `x' - 1`); se admite «= 0» al final o
     * «lado = lado» (g = lado − lado).
     */
    fun analizarEvento(evento: String, ecuaciones: String, contexto: Contexto): Analizado<FuncionEvento> {
        val sistema = when (val a = analizar(ecuaciones, contexto)) {
            is Analizado.Ok -> a.valor
            is Analizado.Error -> return a
        }
        val visibles = sistema.nombres
        val ordenes = LinkedHashMap<String, Int>()
        for (v in visibles) {
            val base = v.trimEnd('′', '″', '‴').substringBefore('⁽')
            ordenes[base] = (ordenes[base] ?: 0) + 1
        }
        val internos = ordenes.flatMap { (n, k) -> (0 until k).map { interno(n, it) } }
        var texto = evento.replace('′', '\'').replace("″", "''").replace("‴", "'''").trim()
        if (texto.isEmpty()) return Analizado.Error(ErrorNumerico.ParametroInvalido("evento", "escribe g(t, y), por ejemplo y - 2"))
        val igual = texto.indexOf('=')
        if (igual >= 0) {
            val derecha = texto.substring(igual + 1).trim()
            texto = if (derecha == "0") texto.substring(0, igual).trim() else "(${texto.substring(0, igual)}) - ($derecha)"
        }
        var fallo: String? = null
        val sustituido = DERIVADA.replace(texto) { r ->
            val n = r.groupValues[1]
            val k = r.groupValues[2].length
            val orden = ordenes[n]
            if (orden == null || k >= orden) { fallo = fallo ?: "«$n${primas(k)}» no es un estado (${visibles.joinToString(", ")})"; r.value } else interno(n, k)
        }
        fallo?.let { return Analizado.Error(ErrorNumerico.ParametroInvalido("evento", it)) }
        return when (val c = CompiladorReal.compilar(sustituido, listOf("t") + internos, contexto)) {
            is Analizado.Ok -> {
                val f = c.valor
                Analizado.Ok(FuncionEvento { t, y -> f.evaluar(doubleArrayOf(t) + y) })
            }
            is Analizado.Error -> Analizado.Error(ErrorNumerico.ParametroInvalido("evento", c.error.mensaje.replace(Regex("__d(\\d)")) { primas(it.groupValues[1].toInt()) }))
        }
    }

    private fun interno(nombre: String, k: Int) = if (k == 0) nombre else "${nombre}__d$k"

    internal fun primas(k: Int): String = when (k) {
        0 -> ""
        1 -> "′"
        2 -> "″"
        3 -> "‴"
        else -> "⁽$k⁾"
    }

    private fun error(mensaje: String) = Analizado.Error(ErrorNumerico.ParametroInvalido("ecuaciones", mensaje))
}
