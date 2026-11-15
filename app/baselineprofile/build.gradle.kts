// Genera el perfil de arranque de :app:androidApp abriendo el app de verdad en un teléfono conectado.
// Ver docs/features/arranque-rapido.md, slice 5, y docs/medir-arranque.md.
plugins {
    alias(libs.plugins.androidTest)
    alias(libs.plugins.baselineprofile)
}

android {
    namespace = "com.hazlosano.baselineprofile"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        // Macrobenchmark necesita API 28; el perfil generado sirve igual para el minSdk del app.
        minSdk = 28
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    targetProjectPath = ":app:androidApp"
}

baselineProfile {
    // El teléfono de pruebas, por USB; no hay emulador gestionado configurado.
    useConnectedDevices = true
}

dependencies {
    implementation(libs.androidx.testExt.junit)
    implementation(libs.androidx.benchmark.macroJunit4)
}
