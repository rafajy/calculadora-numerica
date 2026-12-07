import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import javax.xml.parsers.DocumentBuilderFactory

/*
 * Versión de ordenador (Windows, macOS y Linux), con Compose Multiplatform (permiso del 2026-12-06).
 *
 * Compila EL MISMO código de la interfaz que la app de Android (`app/src/main/kotlin`), sin copiarlo: así las dos versiones no se separan. Lo que
 * solo existe en Android se resuelve de dos formas:
 *  - los archivos de la app que son de Android de punta a punta (la actividad, el widget, el PDF, la base de datos…) se excluyen y este módulo
 *    trae su versión de ordenador, con la misma API (`src/main/kotlin/es/...`);
 *  - lo poco de Android que usan las pantallas (los textos `R.string`, `stringResource`, `Resources`, `Uri`…) lo da una capa de compatibilidad
 *    pequeña (`src/main/kotlin/android/...`, `.../androidx/...`), que lee los mismos `strings.xml`, `res/raw` y fuentes de la app.
 */
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.jb.compose)
    alias(libs.plugins.ksp)
}

val appMain = rootProject.file("app/src/main")

/** Archivos de la app que son de Android de punta a punta: este módulo trae los suyos, con la misma API. */
val soloAndroid = listOf(
    "es/rafael/calcnumerica/nativa/MainActivity.kt",
    "es/rafael/calcnumerica/nativa/CalculadoraApp.kt",
    "es/rafael/calcnumerica/nativa/widget/**",
    "es/rafael/calcnumerica/nativa/plataforma/Atajos.kt",
    "es/rafael/calcnumerica/nativa/plataforma/InfoEntorno.kt",
    "es/rafael/calcnumerica/nativa/plataforma/SelectorDocumentos.kt",
    "es/rafael/calcnumerica/nativa/datos/AppDatabase.kt",
    "es/rafael/calcnumerica/nativa/ui/graficos/ExportarPng.kt",
    "es/rafael/calcnumerica/nativa/ui/graficos/RenderizadorEscena.kt",
    "es/rafael/calcnumerica/nativa/ui/graficos3d/ExportarPng3D.kt",
    "es/rafael/calcnumerica/nativa/ui/graficos3d/RenderizadorTresD.kt",
    "es/rafael/calcnumerica/nativa/informes/EscritorPdf.kt",
)

// El código compartido con Android, sin los archivos solo de Android (las exclusiones valen para todas las raíces de fuentes: por eso las
// versiones de ordenador de esos archivos se llaman distinto, `…Escritorio.kt`).
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}
kotlin {
    compilerOptions { jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17 }
    sourceSets.main {
        kotlin.srcDir(appMain.resolve("kotlin"))
        kotlin.exclude(soloAndroid)
    }
}

/**
 * Los identificadores `R.string.x`, `R.plurals.x`, `R.raw.x`, `R.font.x`… de Android, generados a partir de `app/src/main/res`. Cada recurso
 * recibe un número; `recursos/ids_<tipo>.txt` guarda los nombres en ese orden para buscarlos al ejecutar.
 */
val generarR by tasks.registering {
    val res = appMain.resolve("res")
    val salidaFuente = layout.buildDirectory.dir("generated/r/kotlin")
    val salidaRecursos = layout.buildDirectory.dir("generated/r/resources")
    inputs.dir(res).withPathSensitivity(PathSensitivity.RELATIVE)
    outputs.dir(salidaFuente)
    outputs.dir(salidaRecursos)
    doLast {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(res.resolve("values/strings.xml"))
        fun nombres(etiqueta: String): List<String> {
            val nodos = doc.getElementsByTagName(etiqueta)
            return (0 until nodos.length).map { (nodos.item(it) as org.w3c.dom.Element).getAttribute("name") }
        }
        fun archivos(carpeta: String) = res.resolve(carpeta).listFiles().orEmpty().map { it.name.substringBefore('.') }.distinct().sorted()
        val tipos = linkedMapOf(
            "string" to nombres("string"),
            "plurals" to nombres("plurals"),
            "raw" to archivos("raw"),
            "font" to archivos("font"),
            "drawable" to archivos("drawable"),
            "mipmap" to listOf("ic_launcher"),
        )
        val dirFuente = salidaFuente.get().asFile.resolve("es/rafael/calcnumerica/nativa").apply { mkdirs() }
        val dirRecursos = salidaRecursos.get().asFile.resolve("recursos").apply { mkdirs() }
        val texto = StringBuilder("// Generado por :escritorio:generarR a partir de app/src/main/res. No editar.\npackage es.rafael.calcnumerica.nativa\n\n")
        texto.append("@Suppress(\"ClassName\", \"ObjectPropertyName\", \"unused\")\nobject R {\n")
        tipos.entries.forEachIndexed { t, (tipo, lista) ->
            texto.append("    object $tipo {\n")
            // como en Android: 0x7f, el tipo y el índice (así un id de un tipo nunca vale por el de otro)
            lista.forEachIndexed { i, n -> texto.append("        const val $n = ${0x7f000000 + ((t + 1) shl 16) + i}\n") }
            texto.append("    }\n")
            dirRecursos.resolve("ids_$tipo.txt").writeText(lista.joinToString("\n"))
        }
        texto.append("}\n")
        dirFuente.resolve("R.kt").writeText(texto.toString())
        // los textos, las fuentes y los JSON de la app, tal cual
        res.resolve("values/strings.xml").copyTo(dirRecursos.resolve("strings.xml"), overwrite = true)
        for (carpeta in listOf("raw", "font")) res.resolve(carpeta).copyRecursively(dirRecursos.resolve(carpeta), overwrite = true)
    }
}
kotlin.sourceSets.main { kotlin.srcDir(generarR.map { layout.buildDirectory.dir("generated/r/kotlin").get() }) }
sourceSets.main { resources.srcDir(generarR.map { layout.buildDirectory.dir("generated/r/resources").get() }) }

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(project(":core"))
    implementation(compose.desktop.currentOs)
    implementation(libs.jb.compose.material3)
    implementation(libs.jb.compose.icons.extended)
    implementation(libs.jb.lifecycle.viewmodel.compose)
    implementation(libs.jb.lifecycle.runtime.compose)
    implementation(libs.jb.navigation.compose)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.sqlite.bundled)
    implementation(libs.apache.pdfbox)
    implementation(libs.androidx.annotation)
    implementation(libs.kotlinx.serialization.json)
    ksp(libs.androidx.room.compiler)

    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlinx.coroutines.test)
    @OptIn(org.jetbrains.compose.ExperimentalComposeLibrary::class)
    testImplementation(compose.uiTest)
}

compose.desktop {
    application {
        mainClass = "es.rafael.calcnumerica.nativa.escritorio.MainKt"
        // para dar a la ventana su «clase» de X11 (WM_CLASS = calculadora-numerica, ver Main.kt): así el escritorio de Linux la empareja con
        // su lanzador del menú (StartupWMClass) y el dock la muestra con su icono, agrupada
        jvmArgs += listOf("--add-opens=java.desktop/sun.awt.X11=ALL-UNNAMED")
        // compilación de publicación (`packageReleaseDeb`, `createReleaseDistributable`…): sin los iconos que no se usan (ver reglas-proguard.pro)
        buildTypes.release.proguard {
            isEnabled = true
            optimize = false
            obfuscate = false
            configurationFiles.from(project.file("reglas-proguard.pro"))
        }
        nativeDistributions {
            targetFormats(TargetFormat.Deb, TargetFormat.Rpm, TargetFormat.Msi, TargetFormat.Exe, TargetFormat.Dmg)
            // el nombre que se ve (menú, carpeta en Windows y macOS), el mismo que en el móvil (app_nombre); en Linux el paquete y la carpeta van sin
            // tilde ni espacio
            packageName = "Calculadora Numérica"
            packageVersion = "1.0.0"
            description = "Métodos numéricos, gráficas e informes, sin conexión"
            vendor = "Calculadora Numérica"
            linux {
                packageName = "calculadora-numerica"
                iconFile.set(project.file("iconos/calculadora-numerica.png"))
                menuGroup = "Science;Math;"
                appCategory = "science"
                shortcut = true
            }
            windows {
                iconFile.set(project.file("iconos/calculadora-numerica.ico"))
                menuGroup = "Calculadora Numérica"
                shortcut = true
                menu = true
            }
        }
    }
}

tasks.test {
    useJUnit()
}

/*
 * Las pruebas de interfaz contra los jars de la compilación de PUBLICACIÓN, los que ProGuard deja (sin los iconos que no se usan): que lo que
 * va en el .deb funciona igual (los 71 módulos, los atajos, el PDF). Los jars de ProGuard van primero y de las dependencias de las pruebas solo
 * las propias de las pruebas, para que no se cuelen los originales.
 */
val testPublicacion by tasks.registering(Test::class) {
    description = "Pruebas de interfaz sobre los jars de publicación (tras ProGuard)"
    group = "verification"
    dependsOn("proguardReleaseJars")
    useJUnit()
    val pruebas = sourceSets.test.get().output
    val proguard = layout.buildDirectory.dir("compose/tmp/main-release/proguard")
    testClassesDirs = pruebas.classesDirs
    classpath = pruebas + files(proguard.map { d -> d.asFileTree.matching { include("*.jar") } }) +
        (configurations["testRuntimeClasspath"] - configurations["runtimeClasspath"])
    filter {
        includeTestsMatching("*TodosLosModulosTest")
        includeTestsMatching("*AtajosEnPantallaTest")
        includeTestsMatching("*EscritorPdfEscritorioTest")
        includeTestsMatching("*CapturasTest")
    }
}

/*
 * El lanzador del menú de Linux que genera jpackage no trae `StartupWMClass` (con la que el escritorio empareja la ventana con su lanzador y
 * el dock la agrupa bajo su icono) ni palabras clave para buscarla, y el complemento de Compose no deja cambiar su plantilla. Así que, una
 * vez hecho el .deb, se le añaden esas líneas con `dpkg-deb` (la misma herramienta con la que jpackage lo construye).
 */
val lineasLanzador = listOf(
    "StartupWMClass=calculadora-numerica",
    "GenericName=Calculadora científica",
    "Keywords=calculadora;matemáticas;métodos numéricos;integrales;derivadas;matrices;ecuaciones;gráficas;",
)
tasks.matching { it.name == "packageDeb" || it.name == "packageReleaseDeb" }.configureEach {
    doLast {
        val carpeta = outputs.files.files.first { it.isDirectory }
        fun ejecutar(vararg orden: String) {
            val p = ProcessBuilder(*orden).redirectErrorStream(true).start()
            val salida = p.inputStream.bufferedReader().readText()
            check(p.waitFor() == 0) { "${orden.joinToString(" ")}: $salida" }
        }
        for (deb in carpeta.walkTopDown().filter { it.extension == "deb" }.toList()) {
            val tmp = temporaryDir.resolve("deb").apply { deleteRecursively() }
            ejecutar("dpkg-deb", "-R", deb.path, tmp.path)
            val lanzadores = tmp.walkTopDown().filter { it.isFile && it.extension == "desktop" }.toList()
            check(lanzadores.isNotEmpty()) { "el .deb no trae lanzador" }
            for (l in lanzadores) {
                val previas = l.readLines().filter { r -> lineasLanzador.none { r.startsWith(it.substringBefore('=') + "=") } }
                l.writeText((previas.filter { it.isNotBlank() } + lineasLanzador).joinToString("\n") + "\n")
            }
            ejecutar("dpkg-deb", "--root-owner-group", "--build", tmp.path, deb.path)
            tmp.deleteRecursively()
        }
    }
}
