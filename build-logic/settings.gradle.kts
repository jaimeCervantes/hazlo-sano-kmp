// Lógica de build propia, con sus pruebas. La incluye settings.gradle.kts de la raíz.
rootProject.name = "build-logic"

dependencyResolutionManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
    }
}
