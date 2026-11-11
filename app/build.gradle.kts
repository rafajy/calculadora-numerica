plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    // Kotlin va integrado en AGP 9: no se aplica org.jetbrains.kotlin.android.
}

android {
    namespace = "es.rafael.calcnumerica.nativa"

    // El SDK instalado es la plataforma 37.2 (API 37, versión menor 2).
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }
    buildToolsVersion = "37.0.0"

    defaultConfig {
        // Identificador distinto del de CalcNum (es.rafael.calcnumerica): ambas apps conviven en el móvil.
        applicationId = "es.rafael.calcnumerica.nativa"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "0.0.1-fase0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        // Igual que debug pero NO depurable: sirve para medir el rendimiento real de los cálculos
        // (una APK depurable ejecuta el código mucho más despacio). Firmada con la clave de debug.
        create("medicion") {
            initWith(getByName("debug"))
            isDebuggable = false
            matchingFallbacks += "debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        animationsDisabled = true
    }

    lint {
        checkDependencies = true
        abortOnError = true
        warningsAsErrors = false
    }

    sourceSets {
        // los esquemas exportados son recursos de las pruebas en dispositivo (MigrationTestHelper)
        getByName("androidTest").assets.directories.add("$projectDir/schemas")
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

// Room exporta el esquema de cada versión de la base de datos (la prueba de migración lo necesita, R11).
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

kotlin {
    compilerOptions {
        allWarningsAsErrors = true
    }
}

dependencies {
    implementation(project(":core"))

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(testFixtures(project(":core")))

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    // Compose arrastra Espresso 3.5.0, que falla en Android 17 (InputManager.getInstance).
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(libs.kotlin.test)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(testFixtures(project(":core")))

    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

// Las pruebas JVM de fichas y Ayuda leen `res/raw` directamente: si cambia un JSON, deben repetirse aunque no cambie el código.
tasks.withType<Test>().configureEach {
    inputs.dir("src/main/res/raw").withPropertyName("textosRaw").withPathSensitivity(PathSensitivity.RELATIVE)
}
