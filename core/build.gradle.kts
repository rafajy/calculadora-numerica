import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    // Utilidades de prueba (tolerancias, escalas) compartidas con las pruebas de :app en dispositivo.
    `java-test-fixtures`
}

java {
    sourceCompatibility = JavaVersion.VERSION_1_8
    targetCompatibility = JavaVersion.VERSION_1_8
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_1_8
        // Solo la API de Java 8: impide usar a propósito o sin querer Math.fma, List.of, String.isBlank,
        // List.reversed()... que no existen en Android API 24 (riesgo R3 de PLAN.md).
        freeCompilerArgs.add("-Xjdk-release=8")
        // Un aviso del compilador en código numérico suele ser un fallo en potencia.
        allWarningsAsErrors = true
    }
}

dependencies {
    // :core NO tiene dependencias de Android ni de terceros (solo la biblioteca estándar de Kotlin).
    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit)
    testImplementation(testFixtures(project))
}

tasks.test {
    useJUnit()
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}
