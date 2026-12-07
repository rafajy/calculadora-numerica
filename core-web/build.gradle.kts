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
            kotlin.exclude("es/rafael/calcnumerica/core/plataforma/**")
        }
        wasmJsTest {
            kotlin.srcDir(core.resolve("test/kotlin"))
            kotlin.srcDir(core.resolve("testFixtures/kotlin"))
        }
    }
}

tasks.named<Test>("jvmTest") {
    useJUnit()
}
