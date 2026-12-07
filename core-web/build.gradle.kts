import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

/*
 * El motor de cálculo para la versión web (WebAssembly), con el permiso del 2026-12-07.
 *
 * Compila LAS MISMAS fuentes que `:core` (`core/src/main/kotlin`) para la web, sin copiarlas ni cambiar su estructura: `:core` sigue siendo un
 * módulo JVM puro para Android y ordenador. Lo que en la web no existe (las clases de Java que usa el motor: `java.math.BigInteger`,
 * `BigDecimal`, `MathContext`, `java.lang.Math`, `java.util.Arrays`…) lo da una capa de compatibilidad:
 *  - `commonMain`: las reimplementaciones, con la MISMA semántica que Java (`EnteroJava`, `DecimalJava`, `MathJava`…), los números grandes
 *    sobre kotlin-multiplatform-bignum;
 *  - `jvmTest`: las compara con las clases reales de Java (miles de operaciones al azar: deben dar exactamente lo mismo). El destino JVM de
 *    este módulo solo existe para esto;
 *  - `wasmJsMain`: el motor y las clases `java.…` de la web, que remiten a las de `commonMain`;
 *  - `wasmJsTest`: las pruebas del motor (`core/src/test`), en Node.js.
 */
plugins {
    alias(libs.plugins.kotlin.multiplatform)
}

val core = rootProject.file("core/src")

// Las herramientas de WebAssembly (Node.js, Yarn, Binaryen) se descargan de los repositorios declarados en settings.gradle.kts (el proyecto
// no deja declararlos en los módulos): sin URL propia, Kotlin no añade los suyos.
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

kotlin {
    jvm()
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        nodejs {
            testTask { useMocha { timeout = "600s" } }
        }
    }
    sourceSets {
        commonMain.dependencies {
            implementation(libs.ionspin.bignum)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
        jvmTest.dependencies {
            implementation(libs.junit)
            // solo para leer en las pruebas el PDF que escribe DocumentoPdf (biblioteca de pruebas)
            implementation(libs.apache.pdfbox)
        }
        wasmJsMain {
            kotlin.srcDir(core.resolve("main/kotlin"))
            // lo que el motor tiene solo para la JVM: aquí va la versión web (con el mismo nombre de función)
            kotlin.exclude(
                "es/rafael/calcnumerica/core/plataforma/Sincronizado.kt",
                "es/rafael/calcnumerica/core/plataforma/TextoDouble.kt",
                "es/rafael/calcnumerica/core/plataforma/Recursos.kt",
                "es/rafael/calcnumerica/core/plataforma/LecturaNumeros.kt",
                "es/rafael/calcnumerica/core/formato/Formato.kt",
            )
        }
        wasmJsTest {
            kotlin.srcDir(core.resolve("test/kotlin"))
            kotlin.srcDir(core.resolve("testFixtures/kotlin"))
            // solo en la JVM: las parametrizadas de JUnit (no hay equivalente en kotlin.test), las que usan hilos de Java, las que leen
            // archivos del proyecto y las que comparan con las clases de Java
            kotlin.exclude(
                "es/rafael/calcnumerica/core/RecursosPrueba.kt",
                "es/rafael/calcnumerica/core/SoloJvm.kt",
                "es/rafael/calcnumerica/core/testutil/RecursosFixture.kt",
                "es/rafael/calcnumerica/core/expr/PilaMinimaTest.kt",
                "es/rafael/calcnumerica/core/expr/ProgramasTest.kt",
                "es/rafael/calcnumerica/core/expr/CompiladorRealTest.kt",
                "es/rafael/calcnumerica/core/common/BateriaReferenciasTest.kt",
                "es/rafael/calcnumerica/core/ApisDeAndroidTest.kt",
                "es/rafael/calcnumerica/core/deriv/DerivacionTest.kt",
                "es/rafael/calcnumerica/core/deriv/PasoComplejoTest.kt",
                "es/rafael/calcnumerica/core/deriv/RichardsonTest.kt",
                "es/rafael/calcnumerica/core/expr/ComplejosEnLenguajeTest.kt",
                "es/rafael/calcnumerica/core/expr/ComplejosTest.kt",
                "es/rafael/calcnumerica/core/expr/EvaluadorTest.kt",
                "es/rafael/calcnumerica/core/expr/FuncionesReferenciaTest.kt",
                "es/rafael/calcnumerica/core/expr/ParserTest.kt",
                "es/rafael/calcnumerica/core/formato/FormateadorPropioTest.kt",
                "es/rafael/calcnumerica/core/formato/FormatoTest.kt",
                "es/rafael/calcnumerica/core/quad/AdaptativosTest.kt",
                "es/rafael/calcnumerica/core/quad/CompuestasTest.kt",
                "es/rafael/calcnumerica/core/quad/FilonTest.kt",
                "es/rafael/calcnumerica/core/quad/LimitesInfinitosTest.kt",
                "es/rafael/calcnumerica/core/quad/RombergTest.kt",
                "es/rafael/calcnumerica/core/quad/TanhSinhTest.kt",
                "es/rafael/calcnumerica/core/quad/ValorPrincipalTest.kt",
                "es/rafael/calcnumerica/core/roots/BateriaApsTest.kt",
                "es/rafael/calcnumerica/core/roots/MetodosAbiertosTest.kt",
                "es/rafael/calcnumerica/core/roots/MetodosConEncierroTest.kt",
                "es/rafael/calcnumerica/core/teaching/PracticasTest.kt",
            )
        }
    }
}

/*
 * Los recursos del motor (`core/src/main/resources`: las referencias de mpmath) como código, para la web, donde no hay classpath:
 * `RECURSOS_MOTOR["/referencias/funciones.csv"]` es su texto.
 */
val generarRecursosMotor by tasks.registering {
    val origen = core.resolve("main/resources")
    val destino = layout.buildDirectory.dir("generated/recursosMotor/kotlin")
    inputs.dir(origen).withPathSensitivity(PathSensitivity.RELATIVE)
    outputs.dir(destino)
    doLast {
        val sb = StringBuilder("// Generado por :core-web:generarRecursosMotor a partir de core/src/main/resources. No editar.\n")
        sb.append("package es.rafael.calcnumerica.core.plataforma\n\ninternal val RECURSOS_MOTOR: Map<String, String> = mapOf(\n")
        origen.walkTopDown().filter { it.isFile }.sortedBy { it.path }.forEach { f ->
            val ruta = "/" + f.relativeTo(origen).invariantSeparatorsPath
            val texto = f.readText(Charsets.UTF_8)
            fun escapar(texto: String) = buildString {
                for (c in texto) when (c) {
                    '\\' -> append("\\\\")
                    '"' -> append("\\\"")
                    '$' -> append("\\$")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else -> append(c)
                }
            }
            sb.append("    \"").append(ruta).append("\" to listOf(")
            // en trozos del texto original (un literal de Kotlin no puede pasar de 65 535 bytes; así ningún escape queda partido)
            texto.chunked(15_000).forEach { sb.append("\"").append(escapar(it)).append("\", ") }
            sb.append(").joinToString(\"\"),\n")
        }
        sb.append(")\n")
        val dir = destino.get().asFile.resolve("es/rafael/calcnumerica/core/plataforma").apply { mkdirs() }
        dir.resolve("RecursosMotor.kt").writeText(sb.toString())
    }
}
kotlin.sourceSets.named("wasmJsMain") { kotlin.srcDir(generarRecursosMotor.map { layout.buildDirectory.dir("generated/recursosMotor/kotlin").get() }) }

/** Lo mismo con los recursos de las pruebas del motor y de sus utilidades (`core/src/test` y `testFixtures`): `RECURSOS_PRUEBAS`. */
val generarRecursosPruebas by tasks.registering {
    val origenes = listOf(core.resolve("test/resources"), core.resolve("testFixtures/resources"))
    val destino = layout.buildDirectory.dir("generated/recursosPruebas/kotlin")
    for (o in origenes) inputs.dir(o).withPathSensitivity(PathSensitivity.RELATIVE)
    outputs.dir(destino)
    doLast {
        val sb = StringBuilder("// Generado por :core-web:generarRecursosPruebas a partir de core/src/test y testFixtures. No editar.\n")
        sb.append("package es.rafael.calcnumerica.core\n\nval RECURSOS_PRUEBAS: Map<String, String> = mapOf(\n")
        origenes.flatMap { o -> o.walkTopDown().filter { it.isFile }.map { o to it } }.sortedBy { it.second.path }.forEach { (origen, f) ->
            val ruta = "/" + f.relativeTo(origen).invariantSeparatorsPath
            val texto = f.readText(Charsets.UTF_8)
            fun escapar(texto: String) = buildString {
                for (c in texto) when (c) {
                    '\\' -> append("\\\\")
                    '"' -> append("\\\"")
                    '$' -> append("\\$")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else -> append(c)
                }
            }
            sb.append("    \"").append(ruta).append("\" to listOf(")
            // en trozos del texto original (un literal de Kotlin no puede pasar de 65 535 bytes; así ningún escape queda partido)
            texto.chunked(15_000).forEach { sb.append("\"").append(escapar(it)).append("\", ") }
            sb.append(").joinToString(\"\"),\n")
        }
        sb.append(")\n")
        val dir = destino.get().asFile.resolve("es/rafael/calcnumerica/core").apply { mkdirs() }
        dir.resolve("RecursosPruebas.kt").writeText(sb.toString())
    }
}
kotlin.sourceSets.named("wasmJsTest") { kotlin.srcDir(generarRecursosPruebas.map { layout.buildDirectory.dir("generated/recursosPruebas/kotlin").get() }) }

tasks.named<Test>("jvmTest") {
    useJUnit()
}
