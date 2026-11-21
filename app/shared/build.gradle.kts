import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidKotlinMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.composeHotReload)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.sqldelight)
    alias(libs.plugins.kover)
}

sqldelight {
    databases {
        create("HazloSanoDatabase") {
            packageName.set("com.hazlosano.data.db")
        }
    }
}

kotlin {
    android {
        namespace = "com.hazlosano.shared"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()
        // Recursos Android propios: el icono de la notificación de grabación, que el sistema pide
        // como drawable y no puede venir de los recursos de Compose.
        androidResources {
            enable = true
        }
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_11)
        }
        // Pruebas del código Android en la computadora, con Robolectric (docs/pruebas.md). También
        // corren aquí las de commonTest, ahora sobre el runtime de Android.
        withHostTest {
            isIncludeAndroidResources = true
        }
    }

    listOf(
        iosArm64(),
        iosSimulatorArm64()
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "ComposeApp"
            isStatic = true
        }
    }

    jvm()

    js {
        browser()
        // Compose Multiplatform 1.12 refuses to run JS tests that have Compose UI on the classpath
        // unless webpack bundles them, which only happens for an executable binary (CMP-4906).
        binaries.executable()
        // Incremental JS compilation is switched off in gradle.properties (kotlin.incremental.js.ir).
    }

    // wasmJs omitted: SQLDelight runtime has no wasmJs artifact

    sourceSets {
        // setMain, resetMain and the test dispatchers are still experimental in coroutines-test.
        matching { it.name.endsWith("Test") }.configureEach {
            languageSettings.optIn("kotlinx.coroutines.ExperimentalCoroutinesApi")
        }
        commonMain.dependencies {
            implementation(projects.core)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.datetime)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.contentNegotiation)
            implementation(libs.ktor.serialization.kotlinxJson)
            implementation(libs.sqldelight.runtime)
            implementation(libs.sqldelight.coroutines)
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.ui)
            // El gesto de volver atras del sistema, en codigo comun y sin expect/actual. Desde
            // Compose Multiplatform 1.12 sustituye a ui-backhandler, que quedo obsoleto. En los
            // targets sin gesto propio no hace nada.
            implementation(libs.compose.navigationevent)
            implementation(libs.compose.components.resources)
            implementation(libs.compose.uiToolingPreview)
            implementation(libs.androidx.lifecycle.viewmodelCompose)
            implementation(libs.androidx.lifecycle.runtimeCompose)
            implementation(libs.coil.compose)
            implementation(libs.coil.network.ktor3)
            implementation(libs.compose.materialIconsExtended)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.kotlinx.datetime)
            implementation(libs.ktor.client.mock)
        }
        androidMain.dependencies {
            implementation(libs.sqldelight.android.driver)
            implementation(libs.play.services.location)
            implementation(libs.androidx.work.ktx)
            implementation(libs.compose.uiToolingPreview)
            implementation(libs.compose.uiTooling)
            implementation(libs.androidx.activity.compose)
            implementation(libs.ktor.client.android)
            implementation(libs.maplibre.android.sdk)
            implementation(libs.maplibre.geojson)
        }
        iosMain.dependencies {
            implementation(libs.sqldelight.native.driver)
            implementation(libs.ktor.client.darwin)
        }
        jvmMain.dependencies {
            implementation(libs.sqldelight.jdbc.driver)
            implementation(libs.sqlite.jdbc)
            implementation(libs.ktor.client.okhttp)
        }
        getByName("androidHostTest").dependencies {
            implementation(libs.kotlin.testJunit)
            implementation(libs.junit)
            implementation(libs.robolectric)
            implementation(libs.androidx.testCore)
            implementation(libs.androidx.work.testing)
        }
        jvmTest.dependencies {
            // Compose UI tests live here and not in commonTest: runComposeUiTest needs a real
            // toolkit to compose against, and a common test also runs on the browser target, where
            // every one of them fails. The desktop artifact is that toolkit.
            implementation(libs.compose.uiTest)
            implementation(compose.desktop.currentOs)
        }
        jsMain.dependencies {
            implementation(libs.ktor.client.js)
        }
    }
}

/**
 * Deja pasar `-Dtrace=<nombre>` y `-Droute=<nombre>` a las pruebas.
 *
 * Los arneses de calibración leen `traces/` entera; con `trace` se replaya una sola salida, que es
 * como se mira una traza concreta. `route` elige de qué otra traza sale la ruta que se seguía, para
 * `RouteFollowingReplay`. Ver `TraceFiles.kt`.
 */
tasks.withType<Test>().configureEach {
    listOf("trace", "route").forEach { name ->
        System.getProperty(name)?.let { systemProperty(name, it) }
    }
}

// Cobertura (docs/pruebas.md). Se excluye sólo lo que no escribimos: el código que generan
// SQLDelight y los recursos de Compose, y las vistas previas. El mismo filtro está en la raíz.
kover {
    reports {
        filters {
            excludes {
                packages("com.hazlosano.data.db.shared", "hazlosano.app.shared.generated.resources")
                classes("com.hazlosano.data.db.*Queries*", "com.hazlosano.data.db.*Entity", "com.hazlosano.data.db.HazloSanoDatabase*")
                classes("*ComposableSingletons*")
                annotatedBy("*.Preview")
            }
        }
        // Sólo se sube, redondeando hacia abajo lo medido. 2026-11-15: 57.5 % al empezar a medir (el
        // código Android, sin ninguna prueba, en 0 %); 66.7 % tras cubrir lo de las ramas apiladas;
        // 69.9 % con las primeras pruebas de Robolectric; 2026-11-20: 70.8 % con el mapa sin señal;
        // 2026-11-21: 71.7 % con el relieve.
        verify {
            rule("Cobertura de líneas de app/shared") {
                minBound(71)
            }
        }
    }
}
