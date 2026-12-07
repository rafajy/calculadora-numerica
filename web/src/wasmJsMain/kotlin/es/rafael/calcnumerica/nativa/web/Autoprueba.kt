package es.rafael.calcnumerica.nativa.web

import androidx.navigation.NavHostController
import es.rafael.calcnumerica.core.common.Nivel
import es.rafael.calcnumerica.core.formato.formatear
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.DefinicionGuardada
import es.rafael.calcnumerica.core.expr.ModoAngulo
import es.rafael.calcnumerica.core.notebook.TipoCelda
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.plot.Polilinea
import es.rafael.calcnumerica.nativa.datos.AlmacenWeb
import es.rafael.calcnumerica.nativa.datos.CeldaGuardada
import es.rafael.calcnumerica.nativa.datos.FilaProgreso
import es.rafael.calcnumerica.nativa.datos.Reciente
import es.rafael.calcnumerica.nativa.informes.BloqueInforme
import es.rafael.calcnumerica.nativa.informes.EscritorPdf
import es.rafael.calcnumerica.nativa.informes.EstiloTexto
import es.rafael.calcnumerica.nativa.informes.ModeloInforme
import es.rafael.calcnumerica.nativa.CalculadoraApp
import es.rafael.calcnumerica.nativa.dominio.Modulo
import es.rafael.calcnumerica.nativa.ui.RegistroAtajos
import kotlinx.coroutines.await
import kotlinx.coroutines.coroutineScope
import kotlin.js.JsAny
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.TimeSource

private fun jsBusqueda(): String = js("location.search")
private fun jsAsaPrivada(): kotlin.js.Promise<JsAny?> = js("navigator.storage.getDirectory().then((d) => d.getFileHandle('autoprueba-datos.json', { create: true })).catch(() => null)")

/**
 * La autoprueba de la versión web (la página abierta con «?autoprueba»): la misma comprobación que `TodosLosModulosTest` de ordenador, en la
 * app de verdad y en el navegador. En cada módulo toca el primer ejemplo con «Rellena y calcula» y espera a que llegue un resultado nuevo.
 * Escribe cada módulo y el resumen en la consola («AUTOPRUEBA …»), que lee quien la lanzó (Chrome sin ventana).
 */
object Autoprueba {
    val pedida: Boolean by lazy { runCatching { "autoprueba" in jsBusqueda() }.getOrDefault(false) }

    /** «?autoprueba=RAICES,EDO»: solo esos módulos (para buscar un fallo). */
    private val soloEstos: Set<String> by lazy {
        runCatching { Regex("autoprueba=([A-Za-z_0-9,]+)").find(jsBusqueda())?.groupValues?.get(1)?.split(',')?.toSet() }.getOrNull().orEmpty()
    }

    private val modulos = listOf(
        Modulo.COMA_FLOTANTE, Modulo.QUE_NUMERO, Modulo.ENTEROS, Modulo.COMBINATORIA, Modulo.GRAFOS, Modulo.POLINOMIOS, Modulo.ALGEBRA_POLI,
        Modulo.SIMPLIFICACION, Modulo.MATRICES, Modulo.SISTEMAS, Modulo.ALGEBRA_EXACTA, Modulo.ALGEBRA_MAS, Modulo.ALGEBRA_DISPERSA,
        Modulo.DERIVADAS, Modulo.INTEGRALES, Modulo.APLICACIONES_INTEGRAL, Modulo.PRIMITIVAS, Modulo.SERIES, Modulo.TABLA_VALORES,
        Modulo.RAICES, Modulo.OPTIMIZACION,
        Modulo.INTEGRALES_MULTIPLES, Modulo.VECTORIAL, Modulo.COMPLEJA, Modulo.INTERPOLACION, Modulo.APROXIMACION, Modulo.FOURIER, Modulo.LAPLACE,
        Modulo.EDO, Modulo.EDO_EXACTA, Modulo.CONTORNO, Modulo.STURM_LIOUVILLE, Modulo.RETARDOS, Modulo.EDP, Modulo.ELEMENTOS_FINITOS,
        Modulo.EC_INTEGRAL, Modulo.ITERACIONES, Modulo.CAOS,
        Modulo.ESTADISTICA, Modulo.MULTIVARIANTE, Modulo.FINANZAS, Modulo.GRAFICOS, Modulo.GRAFICOS_3D, Modulo.MECANICA, Modulo.OSCILADORES, Modulo.ORBITAL, Modulo.FISICA_ESTADISTICA,
        Modulo.CIRCUITOS, Modulo.ELECTROSTATICA, Modulo.OPTICA, Modulo.SCHRODINGER, Modulo.SCHRODINGER_TIEMPO,
        Modulo.ESTEQUIOMETRIA, Modulo.TERMODINAMICA, Modulo.CINETICA_QUIMICA, Modulo.ACIDO_BASE, Modulo.CALOR_FISICO, Modulo.TUBERIAS, Modulo.CRECIMIENTO, Modulo.ECOLOGIA, Modulo.GENETICA, Modulo.EPIDEMIAS,
        Modulo.NEURONAS, Modulo.TEJIDO, Modulo.REACCION_DIFUSION, Modulo.FARMACOCINETICA, Modulo.ENZIMAS, Modulo.PROGRAMAS, Modulo.COMPARACIONES, Modulo.LABORATORIOS, Modulo.CONVERSOR,
    )

    private val detalle: Boolean by lazy { runCatching { "detalle" in jsBusqueda() }.getOrDefault(false) }
    private val descargar: Boolean by lazy { runCatching { "descargar" in jsBusqueda() }.getOrDefault(false) }

    /** Cuántos fotogramas pinta Compose en 10 pasos de reloj de fotogramas, y el mayor hueco entre dos. */
    private suspend fun fotogramas(): String {
        val t0 = TimeSource.Monotonic.markNow()
        var anterior = 0L
        var hueco = 0L
        repeat(10) {
            androidx.compose.runtime.withFrameNanos { }
            val ahora = t0.elapsedNow().inWholeMilliseconds
            hueco = maxOf(hueco, ahora - anterior)
            anterior = ahora
        }
        return "10 fotogramas en ${t0.elapsedNow().inWholeMilliseconds} ms (hueco máximo $hueco ms)"
    }

    /** Espera (sin bloquear: la app sigue pintando y calculando) a que se cumpla [cond], como mucho [ms]. */
    private suspend fun esperar(ms: Long, cond: () -> Boolean): Boolean {
        val inicio = TimeSource.Monotonic.markNow()
        while (inicio.elapsedNow().inWholeMilliseconds < ms) {
            if (cond()) return true
            delay(40)
        }
        return cond()
    }

    /** Lo que se guarda en un [AlmacenWeb] lo lee otro creado después (como al recargar la página). */
    private suspend fun almacen(): String? {
        val clave = "autoprueba/almacen"
        Navegador.Almacen.borrar(clave)
        val a = AlmacenWeb(clave)
        val p = a.crearProyecto("Física «I»", ModoAngulo.GRADOS, Nivel.AVANZADO)
        a.establecerProyectoActivo(p.id)
        a.guardarAjustes(mapOf("tema" to "OSCURO", "escala" to "1.15"))
        val defs = listOf(DefinicionGuardada.VariableFija("g", Valor.Escalar(9.80665)), DefinicionGuardada.VariableViva("v", "g*t"), DefinicionGuardada.Funcion("f", listOf("x", "y"), "x^2+y \"$\""))
        a.guardarDefiniciones(p.id, defs)
        val rec = listOf(Reciente(7, Valor.Escalar(-0.0), "1/(-inf)", true), Reciente(8, Valor.Escalar(1e-8), null, false))
        a.guardarRecientes(p.id, rec)
        val celdas = TipoCelda.entries.mapIndexed { i, t -> CeldaGuardada(t, "celda $i\ncon salto") }
        a.guardarCuaderno(p.id, celdas)
        val fila = FilaProgreso(2, 1, "3,14", true, 2, 1, false, 123456789L)
        a.guardarProgreso(p.id, "practica-1", fila)
        val b = AlmacenWeb(clave)
        val r = when {
            a.proyectos() != b.proyectos() -> "proyectos"
            b.proyectoActivo() != p.id -> "proyecto activo"
            a.leerAjustes() != b.leerAjustes() -> "ajustes"
            b.cargarDefiniciones(p.id) != defs -> "definiciones"
            b.cargarRecientes(p.id).map { it.id to it.expresion } != rec.map { it.id to it.expresion } -> "recientes"
            (b.cargarRecientes(p.id)[0].valor as Valor.Escalar).valor.toRawBits() != (-0.0).toRawBits() -> "−0 de un reciente"
            b.cargarCuaderno(p.id) != celdas -> "cuaderno"
            b.cargarProgreso(p.id, "practica-1") != listOf(fila) -> "progreso"
            b.crearProyecto("Otro", ModoAngulo.RADIANES, Nivel.SIMPLE).id != p.id + 1 -> "numeración de proyectos"
            else -> null
        }
        Navegador.Almacen.borrar(clave)
        return r
    }

    /** Un informe con todo lo que tiene uno de verdad (títulos, datos, texto numérico, aviso, tabla, gráfica), como PDF (descargado con «&descargar»). */
    private fun informe(): Int {
        val xs = DoubleArray(200) { it * 0.05 }
        val seno = PlotScene(listOf(Polilinea(xs, DoubleArray(200) { kotlin.math.sin(xs[it]) }, 0xFF1565C0.toInt())))
        val m = ModeloInforme(
            "Raíces: λ₁ ≈ 0,5", "∫₀¹ √x dx = 2/3", "Calculadora Numérica (autoprueba web)",
            listOf(
                BloqueInforme.Seccion("Datos del problema"),
                BloqueInforme.Datos(listOf("f(x)" to "sin(x) − x/2", "Intervalo" to "[1, 3]", "Tolerancia" to "1e-12")),
                BloqueInforme.Seccion("Resultado"),
                BloqueInforme.Parrafo("x* = 1,895494267033981", EstiloTexto.NUMERICO),
                BloqueInforme.Parrafo("Convergencia cuadrática: |eₖ₊₁| ≈ C·|eₖ|² · ñandú", EstiloTexto.NORMAL),
                BloqueInforme.Parrafo("Aviso: la derivada es pequeña cerca de x = π/3", EstiloTexto.AVISO),
                BloqueInforme.Tabla(listOf("k", "xₖ", "|f(xₖ)|"), (0..60).map { listOf("$it", "1,8$it", "1e-${it % 16}") }, "Iteraciones"),
                BloqueInforme.Grafico(seno, "y = sin(x)"),
            ),
        )
        val bytes = EscritorPdf.bytes(m)
        // descargarlo solo si se pide («&descargar»): Firefox abre el PDF en otra pestaña y deja esta en segundo plano (y frenada)
        if (descargar) Navegador.descargar("autoprueba.pdf", "application/pdf", bytes)
        return bytes.size
    }

    /** «?autoprueba=medir»: cuánto tarda cada clase de operación (para comparar navegadores). */
    private suspend fun medir() {
        fun cronometro(nombre: String, f: () -> Any?) {
            val t = TimeSource.Monotonic.markNow()
            val r = f()
            println("AUTOPRUEBA MEDIDA $nombre: ${t.elapsedNow().inWholeMilliseconds} ms ($r)")
        }
        cronometro("1e7 operaciones con Double") { var s = 0.0; for (i in 0 until 10_000_000) s += kotlin.math.sqrt(i.toDouble()) * 1.0000001; s }
        cronometro("1e5 lecturas del reloj (System.nanoTime)") { var s = 0L; repeat(100_000) { s += java.lang.System.nanoTime() and 1L }; s }
        cronometro("2000 productos de enteros de 300 cifras") { var a = java.math.BigInteger("7".repeat(300)); repeat(2000) { a = a.multiply(java.math.BigInteger.valueOf(3)).mod(java.math.BigInteger("9".repeat(300))) }; a.bitLength() }
        cronometro("1e5 excepciones lanzadas y atrapadas") { var n = 0; repeat(100_000) { try { throw IllegalStateException("x") } catch (e: IllegalStateException) { n++ } }; n }
        cronometro("1e5 excepciones ligeras") { var n = 0; repeat(100_000) { try { throw es.rafael.calcnumerica.core.plataforma.ExcepcionLigera(null) } catch (e: RuntimeException) { n++ } }; n }
        cronometro("1e4 formatos %.6g") { var n = 0; repeat(10_000) { n += "%.6g".formatear(it * 1.234).length }; n }
        cronometro("1e4 textos de Double") { var n = 0; repeat(10_000) { n += es.rafael.calcnumerica.core.plataforma.textoDouble(it * 1.234).length }; n }
        cronometro("1e5 llamadas a JavaScript (localStorage)") { var n = 0; repeat(100_000) { n += (Navegador.Almacen.leer("nada")?.length ?: 1) }; n }
        suspend fun cronometroS(nombre: String, f: suspend () -> Any?) {
            val t = TimeSource.Monotonic.markNow()
            val r = f()
            println("AUTOPRUEBA MEDIDA $nombre: ${t.elapsedNow().inWholeMilliseconds} ms ($r)")
        }
        cronometroS("500 yield()") { repeat(500) { kotlinx.coroutines.yield() }; 500 }
        cronometroS("500 withContext(Default)") { var n = 0; repeat(500) { n += kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { 1 } }; n }
        cronometroS("500 launch+join") { coroutineScope { repeat(500) { launch { }.join() } }; 500 }
        cronometroS("100 delay(1)") { repeat(100) { delay(1) }; 100 }
        cronometroS("100 withTimeout(10 s)") { repeat(100) { kotlinx.coroutines.withTimeout(10_000) { 1 } }; 100 }
        cronometro("evaluar 1e4 expresiones") {
            val i = es.rafael.calcnumerica.core.expr.Interprete()
            var n = 0; repeat(10_000) { if (i.ejecutar("sin(${it % 7})^2+cos(${it % 7})^2") is es.rafael.calcnumerica.core.common.Resultado.Exito) n++ }; n
        }
    }

    /** Una copia de todo se lee igual que se escribió; y el archivo de datos (uno del sistema de archivos privado del navegador, que no
     *  necesita selector) se reescribe solo tras un cambio. */
    private suspend fun copias(): String? {
        val texto = CopiaDatos.json()
        val r = CopiaDatos.leerCopia(texto).getOrElse { return "la copia no se lee: ${it.message}" }
        val esperadas = Navegador.Almacen.claves().filter { k -> Navegador.Almacen.PREFIJOS.any { k.startsWith(it) } }.toSet()
        if (r.claves.keys != esperadas) return "la copia no tiene todas las claves"
        if (r.claves.any { (k, v) -> Navegador.Almacen.leer(k) != v }) return "la copia cambia algún valor"
        if (CopiaDatos.leerCopia("{\"formato\":\"otro\"}").isSuccess) return "acepta un archivo que no es copia"
        if (!CopiaDatos.puedeEnlazar) return null
        if (CopiaDatos.enlace.value != CopiaDatos.Enlace.Ninguno) return null // ya hay un archivo de datos: no se toca
        // en file:// no hay sistema de archivos privado (origen opaco): el archivo de datos no se puede probar sin selector
        val asa = jsAsaPrivada().await<JsAny?>() ?: return null.also { println("AUTOPRUEBA archivo de datos: aquí no se puede probar (sin sistema de archivos privado)") }
        CopiaDatos.enlazarCon(asa)
        Navegador.Almacen.escribir("calculadora/autoprueba", "cambio-${TimeSource.Monotonic.markNow()}")
        val marca = Navegador.Almacen.leer("calculadora/autoprueba")!!
        var llego = false
        repeat(40) { if (!llego) { delay(200); llego = CopiaDatos.leerArchivoEnlazado()?.contains(marca) == true } }
        Navegador.Almacen.borrar("calculadora/autoprueba")
        val estado = CopiaDatos.enlace.value
        CopiaDatos.desenlazar()
        return when {
            !llego -> "el archivo de datos no se reescribió (estado: $estado)"
            estado !is CopiaDatos.Enlace.Conectado || estado.error != null -> "estado del archivo: $estado"
            else -> null
        }
    }

    suspend fun ejecutar(app: CalculadoraApp, nav: NavHostController, atajos: RegistroAtajos) {
        println("AUTOPRUEBA guardado en ${Navegador.Almacen.modo}")
        if ("guardar" in soloEstos) {
            Navegador.Almacen.escribir("autoprueba/persistencia", "guardado")
            CopiaDatos.esperarEscritura()
            println("AUTOPRUEBA FIN guardado")
            return
        }
        if ("leer" in soloEstos) {
            println("AUTOPRUEBA FIN leído: ${Navegador.Almacen.leer("autoprueba/persistencia")}")
            Navegador.Almacen.borrar("autoprueba/persistencia")
            CopiaDatos.esperarEscritura()
            return
        }
        val fc = runCatching { copias() }.getOrElse { "${it::class.simpleName}: ${it.message}" }
        println("AUTOPRUEBA copias ${fc ?: "ok"}")
        if ("medir" in soloEstos) {
            medir()
            println("AUTOPRUEBA FIN medidas")
            return
        }
        val fa = runCatching { almacen() }.getOrElse { "${it::class.simpleName}: ${it.message}" }
        println("AUTOPRUEBA almacén ${fa ?: "ok"}")
        val pdf = runCatching { "ok, ${informe()} bytes" }.getOrElse { "${it::class.simpleName}: ${it.message}" }
        println("AUTOPRUEBA PDF $pdf")
        app.sesion.cambiarNivel(Nivel.AVANZADO)
        app.sesion.cambiarAjustes { it.copy(ejemploCalcula = true, bienvenidaVista = true) }
        delay(500)
        val fallos = ArrayList<String>()
        val inicioTotal = TimeSource.Monotonic.markNow()
        for (m in modulos.filter { soloEstos.isEmpty() || it.name in soloEstos }) {
            val inicio = TimeSource.Monotonic.markNow()
            val motivo = runCatching {
                nav.navigate(m.ruta)
                if (!esperar(8_000) { atajos.pantalla != null }) return@runCatching "la pantalla no se abrió"
                delay(300)
                val p = atajos.pantalla ?: return@runCatching "la pantalla no se abrió"
                val antes = p.resultado()
                val ejemplo = p.primerEjemplo ?: return@runCatching "sin ejemplos"
                if (detalle) println("AUTOPRUEBA DETALLE $m antes del ejemplo: ${fotogramas()}")
                ejemplo()
                if (detalle) println("AUTOPRUEBA DETALLE $m tras el ejemplo: ${fotogramas()}")
                val ok = esperar(120_000) { val q = atajos.pantalla; q != null && q.resultado() != 0 && q.resultado() != antes && !q.calculando() }
                val q = atajos.pantalla
                if (ok) null else "no llegó el resultado (calculando: ${q?.calculando()}, resultado: ${q?.resultado()} antes ${antes})"
            }.getOrElse { "${it::class.simpleName}: ${it.message}" }
            println("AUTOPRUEBA $m ${motivo ?: "ok"} (${inicio.elapsedNow().inWholeMilliseconds} ms)")
            if (motivo != null) fallos += "$m: $motivo"
            runCatching { nav.popBackStack() }
            esperar(5_000) { atajos.pantalla == null }
            delay(150)
        }
        val n = modulos.count { soloEstos.isEmpty() || it.name in soloEstos }
        println("AUTOPRUEBA FIN ${n - fallos.size} de $n en ${inicioTotal.elapsedNow().inWholeSeconds} s" + (if (fallos.isEmpty()) "" else "; fallan: " + fallos.joinToString(" | ")))
    }
}
