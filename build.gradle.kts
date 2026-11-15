plugins {
    // this is necessary to avoid the plugins to be loaded multiple times
    // in each subproject's classloader
    alias(libs.plugins.androidApplication) apply false
    alias(libs.plugins.androidLibrary) apply false
    alias(libs.plugins.androidTest) apply false
    alias(libs.plugins.baselineprofile) apply false
    alias(libs.plugins.androidKotlinMultiplatformLibrary) apply false
    alias(libs.plugins.kotlinAndroid) apply false
    alias(libs.plugins.composeHotReload) apply false
    alias(libs.plugins.composeMultiplatform) apply false
    alias(libs.plugins.composeCompiler) apply false
    alias(libs.plugins.kotlinJvm) apply false
    alias(libs.plugins.kotlinMultiplatform) apply false
    alias(libs.plugins.kotlinSerialization) apply false
    alias(libs.plugins.ktor) apply false
    alias(libs.plugins.sqldelight) apply false
    // Aplicado aquí (no `apply false`): la raíz junta la cobertura de los módulos en un solo reporte.
    alias(libs.plugins.kover)
    // `changeCoverage`: build-logic/, docs/pruebas.md.
    id("hazlosano.change-coverage")
}

// El reporte conjunto: `.\gradlew.bat koverHtmlReport` deja build/reports/kover/html/index.html.
dependencies {
    kover(projects.core)
    kover(projects.app.shared)
}

kover {
    reports {
        // El mismo filtro que app/shared/build.gradle.kts: lo generado no es código nuestro.
        filters {
            excludes {
                packages("com.hazlosano.data.db.shared", "hazlosano.app.shared.generated.resources")
                classes("com.hazlosano.data.db.*Queries*", "com.hazlosano.data.db.*Entity", "com.hazlosano.data.db.HazloSanoDatabase*")
                classes("*ComposableSingletons*")
                annotatedBy("*.Preview")
            }
        }
    }
}