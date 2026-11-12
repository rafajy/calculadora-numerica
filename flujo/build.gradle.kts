// Pruebas de CAJA NEGRA de la APK con R8 (PLAN 15B, «flujo completo en la APK release»): instalan la variante `medicion` de :app (el mismo código
// que la release, firmada con la clave de debug) y la manejan como una persona, con UiAutomator, desde otro proceso. Así pueden cerrar la app,
// matar su proceso y girar el móvil. Se ejecutan con `./gradlew :flujo:connectedMedicionAndroidTest`.
plugins {
    alias(libs.plugins.android.test)
}

android {
    namespace = "es.rafael.calcnumerica.flujo"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }
    buildToolsVersion = "37.0.0"

    defaultConfig {
        minSdk = 24
        targetSdk = 37
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        create("medicion") {
            isDebuggable = true
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    targetProjectPath = ":app"
    // las pruebas corren en su propio proceso: pueden matar el de la app y volver a abrirla
    experimentalProperties["android.experimental.self-instrumenting"] = true
}

// solo existe la variante que prueba la APK con R8
androidComponents {
    beforeVariants(selector().all()) { it.enable = it.buildType == "medicion" }
}

kotlin {
    compilerOptions {
        allWarningsAsErrors = true
    }
}

dependencies {
    implementation(libs.androidx.test.ext.junit)
    implementation(libs.androidx.test.runner)
    implementation(libs.androidx.test.uiautomator)
    implementation(libs.junit)
}
