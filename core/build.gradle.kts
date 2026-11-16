import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidKotlinMultiplatformLibrary)
    alias(libs.plugins.kover)
}

kotlin {
    android {
        namespace = "com.hazlosano.core"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_11)
        }
    }

    iosArm64()
    iosSimulatorArm64()
    jvm()
    js { browser() }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.datetime)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}

// Cobertura (docs/pruebas.md). El mínimo es lo medido el 2026-11-15 (97.3 %, tras el slice 2 de pruebas-y-cobertura), redondeado hacia
// abajo: sólo se sube. Bajarlo tiene que ser un cambio deliberado, visible en el diff.
kover {
    reports {
        verify {
            rule("Cobertura de líneas de core") {
                minBound(97)
            }
        }
    }
}
