// Pruebas de punta a punta: el app instalado tal cual, manejado desde fuera como lo haría una persona
// (UiAutomator) y desde el sistema (`adb shell`). Ver docs/pruebas.md.
//
// Corre en su propio proceso (self-instrumenting) y no dentro del app: así puede matar el proceso del
// app, como hace Android, y seguir viva para ver qué pasa después.
plugins {
    alias(libs.plugins.androidTest)
}

android {
    namespace = "com.hazlosano.e2e"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        // UiAutomator 2.3 pide API 21; matar y relanzar servicios como hoy, Android 8 o más.
        minSdk = 26
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    targetProjectPath = ":app:androidApp"
    experimentalProperties["android.experimental.self-instrumenting"] = true

    // El mismo emulador que las pruebas instrumentadas de :app:androidApp.
    testOptions {
        managedDevices {
            allDevices {
                create<com.android.build.api.dsl.ManagedVirtualDevice>("pixel6Api35") {
                    device = "Pixel 6"
                    apiLevel = 35
                    systemImageSource = "google"
                    testedAbi = "x86_64"
                }
            }
        }
    }
}

dependencies {
    implementation(libs.androidx.testRunner)
    implementation(libs.androidx.testExt.junit)
    implementation(libs.androidx.uiautomator)
    implementation(libs.kotlin.testJunit)
}
