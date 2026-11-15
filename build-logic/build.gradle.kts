plugins {
    `kotlin-dsl`
}

gradlePlugin {
    plugins {
        create("changeCoverage") {
            id = "hazlosano.change-coverage"
            implementationClass = "com.hazlosano.buildlogic.coverage.ChangeCoveragePlugin"
        }
    }
}

dependencies {
    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
}
