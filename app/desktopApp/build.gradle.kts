import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

dependencies {
    implementation(projects.app.shared)
    implementation(compose.desktop.currentOs)
    implementation(libs.kotlinx.coroutinesSwing)
}

compose.desktop {
    application {
        mainClass = "com.hazlosano.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "com.hazlosano"
            packageVersion = "1.0.0"

            windows { iconFile.set(project.file("icons/hazlo-sano.ico")) }
            macOS { iconFile.set(project.file("icons/hazlo-sano.icns")) }
            linux { iconFile.set(project.file("icons/hazlo-sano.png")) }
        }
    }
}
