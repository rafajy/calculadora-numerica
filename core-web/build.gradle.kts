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
        }
        wasmJsMain {
            kotlin.srcDir(core.resolve("main/kotlin"))
            // lo que el motor tiene solo para la JVM: aquí va la versión web (con el mismo nombre de función)
            kotlin.exclude(
                "es/rafael/calcnumerica/core/plataforma/Sincronizado.kt",
                "es/rafael/calcnumerica/core/plataforma/TextoDouble.kt",
                "es/rafael/calcnumerica/core/plataforma/Recursos.kt",
                "es/rafael/calcnumerica/core/formato/Formato.kt",
            )
        }
        wasmJsTest {
            kotlin.srcDir(core.resolve("test/kotlin"))
            kotlin.srcDir(core.resolve("testFixtures/kotlin"))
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
            val escapado = buildString {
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
            // en trozos: un literal de texto de Kotlin no puede pasar de 65 535 bytes
            sb.append("    \"").append(ruta).append("\" to listOf(")
            escapado.chunked(20_000).forEach { sb.append("\"").append(it).append("\", ") }
            sb.append(").joinToString(\"\"),\n")
        }
        sb.append(")\n")
        val dir = destino.get().asFile.resolve("es/rafael/calcnumerica/core/plataforma").apply { mkdirs() }
        dir.resolve("RecursosMotor.kt").writeText(sb.toString())
    }
}
kotlin.sourceSets.named("wasmJsMain") { kotlin.srcDir(generarRecursosMotor.map { layout.buildDirectory.dir("generated/recursosMotor/kotlin").get() }) }

tasks.named<Test>("jvmTest") {
    useJUnit()
}
