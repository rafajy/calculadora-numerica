import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import javax.xml.parsers.DocumentBuilderFactory
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/*
 * La versión web de la calculadora (WebAssembly, Compose Multiplatform), con el permiso del 2026-12-07.
 *
 * Como `:escritorio`, compila EL MISMO código de la interfaz que la app de Android (`app/src/main/kotlin`), sin copiarlo, sobre el motor
 * de `:core-web` (las mismas fuentes que `:core`). Lo que solo existe en Android se resuelve igual que en ordenador: los archivos de Android
 * de punta a punta se excluyen y aquí está su versión web (con otro nombre: `…Web.kt`), y lo poco de Android y de Java que usan las
 * pantallas lo da una capa de compatibilidad (`src/wasmJsMain/kotlin/android/…`, `java/…`). Los textos, la ayuda y las fichas (en Android,
 * recursos) van generados como código; las letras se sirven como archivos junto a la página.
 */
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.jb.compose)
}

val appMain = rootProject.file("app/src/main")

/** Archivos de la app que son de Android de punta a punta (o de Java: base de datos, archivos): aquí va su versión web. */
val soloAndroid = listOf(
    "es/rafael/calcnumerica/nativa/MainActivity.kt",
    "es/rafael/calcnumerica/nativa/CalculadoraApp.kt",
    "es/rafael/calcnumerica/nativa/widget/**",
    "es/rafael/calcnumerica/nativa/plataforma/Atajos.kt",
    "es/rafael/calcnumerica/nativa/plataforma/InfoEntorno.kt",
    "es/rafael/calcnumerica/nativa/plataforma/SelectorDocumentos.kt",
    "es/rafael/calcnumerica/nativa/plataforma/Despachadores.kt",
    "es/rafael/calcnumerica/nativa/plataforma/LetraMonoespaciada.kt",
    "es/rafael/calcnumerica/nativa/plataforma/TextoRaw.kt",
    "es/rafael/calcnumerica/nativa/plataforma/Portapapeles.kt",
    "es/rafael/calcnumerica/nativa/datos/AppDatabase.kt",
    "es/rafael/calcnumerica/nativa/datos/AlmacenRoom.kt",
    "es/rafael/calcnumerica/nativa/datos/CopiaRecuperacion.kt",
    "es/rafael/calcnumerica/nativa/ui/graficos/ExportarPng.kt",
    "es/rafael/calcnumerica/nativa/ui/graficos/RenderizadorEscena.kt",
    "es/rafael/calcnumerica/nativa/ui/graficos3d/ExportarPng3D.kt",
    "es/rafael/calcnumerica/nativa/ui/graficos3d/RenderizadorTresD.kt",
    "es/rafael/calcnumerica/nativa/informes/EscritorPdf.kt",
)

// Las herramientas de WebAssembly se descargan de los repositorios de settings.gradle.kts (ver :core-web)
rootProject.plugins.withType<org.jetbrains.kotlin.gradle.targets.wasm.nodejs.WasmNodeJsRootPlugin> {
    rootProject.extensions.findByType<org.jetbrains.kotlin.gradle.targets.wasm.nodejs.WasmNodeJsEnvSpec>()?.downloadBaseUrl?.set(null as String?)
    rootProject.extensions.findByType<org.jetbrains.kotlin.gradle.targets.wasm.yarn.WasmYarnRootEnvSpec>()?.downloadBaseUrl?.set(null as String?)
}
plugins.withType<org.jetbrains.kotlin.gradle.targets.wasm.nodejs.WasmNodeJsPlugin> {
    extensions.findByType<org.jetbrains.kotlin.gradle.targets.wasm.nodejs.WasmNodeJsEnvSpec>()?.downloadBaseUrl?.set(null as String?)
}
rootProject.plugins.withType<org.jetbrains.kotlin.gradle.targets.wasm.binaryen.BinaryenPlugin> {
    rootProject.extensions.findByType<org.jetbrains.kotlin.gradle.targets.wasm.binaryen.BinaryenEnvSpec>()?.downloadBaseUrl?.set(null as String?)
}
plugins.withType<org.jetbrains.kotlin.gradle.targets.wasm.binaryen.BinaryenPlugin> {
    extensions.findByType<org.jetbrains.kotlin.gradle.targets.wasm.binaryen.BinaryenEnvSpec>()?.downloadBaseUrl?.set(null as String?)
}

/** Un texto como literal de Kotlin (en trozos: un literal no puede pasar de 65 535 bytes). */
fun literal(t: String): String {
    fun escapar(s: String) = buildString {
        for (c in s) when (c) {
            '\\' -> append("\\\\")
            '"' -> append("\\\"")
            '$' -> append("\\$")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> append(c)
        }
    }
    val trozos = t.chunked(15_000)
    return if (trozos.size <= 1) "\"" + escapar(t) + "\"" else trozos.joinToString(" + ", "(", ")") { "\"" + escapar(it) + "\"" }
}

/**
 * `R` (los mismos identificadores que en ordenador) y los recursos como código: los textos de `strings.xml` (con los de la web encima:
 * `web/src/main/res/values/strings.xml`, los que en la app hablan del móvil), tal como están en el XML (se procesan al usarlos, como
 * `aapt`), y los archivos de `res/raw` con las frases de la web cambiadas (`web/src/main/res/sustituciones-raw.json`). Las letras se copian
 * a la carpeta de la página.
 */
val generarRecursos by tasks.registering {
    val res = appMain.resolve("res")
    val propios = project.file("src/main/res")
    val fuentesPdf = rootProject.file("escritorio/src/main/resources/fuentes-pdf")
    val salidaFuente = layout.buildDirectory.dir("generated/recursos/kotlin")
    val salidaRecursos = layout.buildDirectory.dir("generated/recursos/resources")
    inputs.dir(res).withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.dir(propios).withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.dir(fuentesPdf).withPathSensitivity(PathSensitivity.RELATIVE)
    outputs.dir(salidaFuente)
    outputs.dir(salidaRecursos)
    doLast {
        fun documento(f: File) = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(f)
        val doc = documento(res.resolve("values/strings.xml"))
        val web = documento(propios.resolve("values/strings.xml"))
        fun elementos(d: org.w3c.dom.Document, etiqueta: String): List<org.w3c.dom.Element> {
            val nodos = d.getElementsByTagName(etiqueta)
            return (0 until nodos.length).map { nodos.item(it) as org.w3c.dom.Element }
        }
        val cadenas = elementos(doc, "string")
        val propiasWeb = elementos(web, "string").associate { it.getAttribute("name") to it.textContent }
        val faltan = propiasWeb.keys - cadenas.map { it.getAttribute("name") }.toSet()
        check(faltan.isEmpty()) { "textos de la web que no existen en la app: $faltan" }
        val plurales = elementos(doc, "plurals")
        fun archivos(carpeta: String) = res.resolve(carpeta).listFiles().orEmpty().map { it.name.substringBefore('.') }.distinct().sorted()
        val tipos = linkedMapOf(
            "string" to cadenas.map { it.getAttribute("name") },
            "plurals" to plurales.map { it.getAttribute("name") },
            "raw" to archivos("raw"),
            "font" to archivos("font"),
            "drawable" to archivos("drawable"),
            "mipmap" to listOf("ic_launcher"),
        )
        val dir = salidaFuente.get().asFile.resolve("es/rafael/calcnumerica/nativa").apply { mkdirs() }
        val r = StringBuilder("// Generado por :web:generarRecursos a partir de app/src/main/res. No editar.\npackage es.rafael.calcnumerica.nativa\n\n")
        r.append("@Suppress(\"ClassName\", \"ObjectPropertyName\", \"unused\")\nobject R {\n")
        tipos.entries.forEachIndexed { t, (tipo, lista) ->
            r.append("    object $tipo {\n")
            lista.forEachIndexed { i, n -> r.append("        const val $n = ${0x7f000000 + ((t + 1) shl 16) + i}\n") }
            r.append("    }\n")
        }
        r.append("}\n")
        dir.resolve("R.kt").writeText(r.toString())
        val t = StringBuilder("// Generado por :web:generarRecursos. No editar.\npackage es.rafael.calcnumerica.nativa.web\n\n")
        t.append("/** Los textos de strings.xml (con los de la web encima), en el orden de R.string, tal como están en el XML. */\n")
        t.append("internal val CADENAS: Array<String> = arrayOf(\n")
        for (e in cadenas) t.append("    ").append(literal(propiasWeb[e.getAttribute("name")] ?: e.textContent)).append(",\n")
        t.append(")\n\n/** Las formas de cada plural (cantidad → texto), en el orden de R.plurals. */\ninternal val PLURALES: Array<Map<String, String>> = arrayOf(\n")
        for (p in plurales) {
            val items = p.getElementsByTagName("item")
            t.append("    mapOf(")
            for (i in 0 until items.length) {
                val it = items.item(i) as org.w3c.dom.Element
                t.append(literal(it.getAttribute("quantity"))).append(" to ").append(literal(it.textContent)).append(", ")
            }
            t.append("),\n")
        }
        t.append(")\n\n/** Los archivos de res/raw (con las frases de la web cambiadas), en el orden de R.raw. */\ninternal val RAW: Array<String> = arrayOf(\n")
        val sustituciones = groovy.json.JsonSlurper().parse(propios.resolve("sustituciones-raw.json")) as Map<*, *>
        for (nombre in tipos.getValue("raw")) {
            val f = res.resolve("raw").listFiles().orEmpty().first { it.name.substringBefore('.') == nombre }
            var texto = f.readText(Charsets.UTF_8)
            @Suppress("UNCHECKED_CAST")
            for (par in (sustituciones[nombre] as? List<List<String>>).orEmpty()) {
                check(par[0] in texto) { "ya no está en $nombre: «${par[0]}»" }
                texto = texto.replace(par[0], par[1])
            }
            t.append("    ").append(literal(texto)).append(",\n")
        }
        t.append(")\n\n/** Los archivos de letra (res/font), en el orden de R.font: se sirven en «fuentes/». */\ninternal val FUENTES: Array<String> = arrayOf(\n")
        val dirFuentes = salidaRecursos.get().asFile.resolve("fuentes").apply { mkdirs() }
        for (nombre in tipos.getValue("font")) {
            val f = res.resolve("font").listFiles().orEmpty().first { it.name.substringBefore('.') == nombre }
            f.copyTo(dirFuentes.resolve(f.name), overwrite = true)
            t.append("    ").append(literal(f.name)).append(",\n")
        }
        t.append(")\n")
        // DejaVu (libre): la monoespaciada y la de los símbolos que Inter no tiene
        for (f in listOf("DejaVuSans.ttf", "DejaVuSans-Bold.ttf", "DejaVuSansMono.ttf", "LICENCIA-DejaVu.txt")) fuentesPdf.resolve(f).copyTo(dirFuentes.resolve(f), overwrite = true)
        val dirWeb = salidaFuente.get().asFile.resolve("es/rafael/calcnumerica/nativa/web").apply { mkdirs() }
        dirWeb.resolve("RecursosGenerados.kt").writeText(t.toString())
    }
}

kotlin {
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        outputModuleName = "calculadora"
        browser {
            commonWebpackConfig { outputFileName = "calculadora.js" }
        }
        binaries.executable()
    }
    sourceSets {
        wasmJsMain {
            kotlin.srcDir(appMain.resolve("kotlin"))
            kotlin.exclude(soloAndroid)
            kotlin.srcDir(generarRecursos.map { layout.buildDirectory.dir("generated/recursos/kotlin").get() })
            resources.srcDir(generarRecursos.map { layout.buildDirectory.dir("generated/recursos/resources").get() })
            dependencies {
                implementation(project(":core-web"))
                implementation(compose.runtime)
                implementation(compose.foundation)
                implementation(compose.ui)
                implementation(libs.jb.compose.material3)
                implementation(libs.jb.compose.icons.extended)
                implementation(libs.jb.lifecycle.viewmodel.compose)
                implementation(libs.jb.lifecycle.runtime.compose)
                implementation(libs.jb.navigation.compose)
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.androidx.room.common)
                implementation(libs.androidx.annotation)
            }
        }
    }
}

/*
 * La web lista para publicar en cualquier alojamiento estático (GitHub Pages, un servidor propio…): `./gradlew :web:publicable` deja en
 * `web/build/publicar/` la página, el WebAssembly, las letras y los iconos, sin los mapas de depuración. El almacén del service worker se
 * llama con la fecha de la compilación: al publicar una versión nueva, la anterior se borra del navegador.
 */
val publicable by tasks.registering(Sync::class) {
    description = "La versión web lista para publicar (web/build/publicar)"
    group = "distribution"
    from(tasks.named("wasmJsBrowserDistribution"))
    exclude("**/*.map")
    into(layout.buildDirectory.dir("publicar"))
    val version = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmm"))
    inputs.property("version", version)
    filesMatching("sw.js") { filter { it.replace("'calculadora-v1'", "'calculadora-$version'") } }
}
