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
    val versionApp = providers.gradleProperty("calculadora.version")
    val codigoApp = providers.gradleProperty("calculadora.codigo")
    inputs.property("versionApp", versionApp)
    inputs.property("codigoApp", codigoApp)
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
        // el número de versión, el de gradle.properties (calculadora.version / calculadora.codigo), para Ajustes
        dirFuente.resolve("VersionApp.kt").writeText(
            "// Generado a partir de gradle.properties. No editar.\npackage es.rafael.calcnumerica.nativa\n\n" +
                "/** La versión publicada (gradle.properties): la misma que la APK y el .deb. */\nobject VersionApp {\n" +
                "    const val NOMBRE = \"${versionApp.get()}\"\n    const val CODIGO = ${codigoApp.get()}\n}\n",
        )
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
            packageVersion = providers.gradleProperty("calculadora.version").get()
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
    // TodosLosModulosTest tarda ≈ 40 s solo; con otras pruebas a la vez pasaba del minuto que runTest da por defecto (no hace caso de testTimeout)
    systemProperty("kotlinx.coroutines.test.default_timeout", "5m")
}

/*
 * Las pruebas de interfaz contra la compilación de PUBLICACIÓN, la que ProGuard reduce: que lo que va en el .deb funciona igual (los 71
 * módulos, los atajos, el PDF). La biblioteca de pruebas de Compose usa partes de Compose que la app no usa (y que ProGuard quita), así que
 * [proguardPruebas] repite la MISMA pasada de ProGuard (la configuración que genera el complemento, con reglas-proguard.pro) añadiendo como
 * entrada las clases de prueba y sus bibliotecas: lo que la app necesita queda igual que en el .deb.
 */
val herramientaProguard by configurations.creating
dependencies { herramientaProguard("com.guardsquare:proguard-base:7.8.0") }
val dirProguardPruebas = layout.buildDirectory.dir("proguard-pruebas")
val proguardPruebas by tasks.registering(JavaExec::class) {
    description = "La pasada de ProGuard de publicación, con las pruebas de interfaz como entrada"
    dependsOn("proguardReleaseJars", "testClasses")
    val tmpCompose = layout.buildDirectory.dir("compose/tmp")
    val clasesPrueba = sourceSets.test.get().output.classesDirs
    val bibliotecasPrueba = configurations["testRuntimeClasspath"] - configurations["runtimeClasspath"]
    // todo lo que entra en la pasada: la app, sus bibliotecas, las pruebas y las reglas (si no, Gradle la daría por hecha tras cambiar la app)
    inputs.files(tasks.named("jar"), configurations["runtimeClasspath"], clasesPrueba, bibliotecasPrueba, file("reglas-proguard.pro"))
    inputs.dir(tmpCompose.map { it.dir("proguardReleaseJars") })
    outputs.dir(dirProguardPruebas)
    classpath = herramientaProguard
    mainClass = "proguard.ProGuard"
    val config = dirProguardPruebas.map { it.file("config.pro").asFile }
    args(config.map { "@${it.path}" }.get())
    doFirst {
        val salida = dirProguardPruebas.get().dir("salida").asFile.apply { deleteRecursively(); mkdirs() }
        val generada = tmpCompose.get().dir("proguardReleaseJars").asFile
        val publicacion = tmpCompose.get().dir("main-release/proguard").asFile.path
        val texto = StringBuilder()
        // la de publicación, con la salida en otra carpeta
        texto.append(generada.resolve("root-config.pro").readText().replace(generada.resolve("jars-config.pro").path, dirProguardPruebas.get().file("jars.pro").asFile.path))
        dirProguardPruebas.get().file("jars.pro").asFile.writeText(generada.resolve("jars-config.pro").readText().replace(publicacion, salida.path))
        // y las pruebas: sus clases (en es.rafael…, que ya se conserva entero) y sus bibliotecas, enteras
        val entradas = StringBuilder()
        clasesPrueba.files.filter { it.exists() }.forEachIndexed { n, d -> entradas.append("-injars '${d.path}'\n-outjars '${salida.resolve("pruebas-$n").path}'\n") }
        bibliotecasPrueba.files.forEachIndexed { n, j -> entradas.append("-injars '${j.path}'(!META-INF/versions/**)\n-outjars '${salida.resolve("prueba-$n-${j.name}").path}'\n") }
        texto.append("\n").append(entradas)
        texto.append("-keep class androidx.compose.ui.test.** { *; }\n-keep class org.junit.** { *; }\n-keep class junit.** { *; }\n-keep class org.hamcrest.** { *; }\n-keep class kotlin.test.** { *; }\n")
        config.get().writeText(texto.toString())
    }
}

val testPublicacion by tasks.registering(Test::class) {
    description = "Pruebas de interfaz sobre la compilación de publicación (tras ProGuard)"
    group = "verification"
    dependsOn(proguardPruebas)
    useJUnit()
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = files(dirProguardPruebas.map { d -> d.dir("salida").asFile.listFiles().orEmpty().sortedBy { it.name } }) + sourceSets.test.get().output.resourcesDir.let { files(it) }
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
