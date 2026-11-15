package com.hazlosano.buildlogic.coverage

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.UntrackedTask
import org.gradle.process.ExecOperations
import java.io.ByteArrayOutputStream
import java.util.Locale
import javax.inject.Inject

/**
 * Registra `changeCoverage` en el proyecto raíz. Ver docs/pruebas.md.
 *
 * Propiedades (con `-P`): `changeCoverage.base` (por defecto `main`) y `changeCoverage.minimum`
 * (por defecto `80`).
 */
class ChangeCoveragePlugin : Plugin<Project> {
    override fun apply(project: Project) {
        project.tasks.register("changeCoverage", ChangeCoverageTask::class.java) {
            group = "verification"
            description = "Falla si las líneas nuevas o modificadas respecto a la rama base tienen menos cobertura que el mínimo."
            dependsOn("koverXmlReport")
            report.set(project.layout.buildDirectory.file("reports/kover/report.xml"))
            repository.set(project.layout.projectDirectory)
            base.set(project.providers.gradleProperty("changeCoverage.base").orElse("main"))
            minimumPercent.set(
                project.providers.gradleProperty("changeCoverage.minimum").map(String::toDouble).orElse(80.0),
            )
            measuredModules.set(setOf("core", "app/shared"))
            // androidMain lo miden las pruebas de Robolectric (androidHostTest). iOS y web, no.
            measuredSourceSets.set(setOf("commonMain", "jvmMain", "androidMain"))
        }
    }
}

/** Depende de git y del árbol de trabajo, que Gradle no sabe seguir: se ejecuta siempre. */
@UntrackedTask(because = "Lee git y el árbol de trabajo")
abstract class ChangeCoverageTask : DefaultTask() {

    @get:InputFile
    abstract val report: RegularFileProperty

    @get:Internal
    abstract val repository: DirectoryProperty

    @get:Input
    abstract val base: Property<String>

    @get:Input
    abstract val minimumPercent: Property<Double>

    @get:Input
    abstract val measuredModules: SetProperty<String>

    @get:Input
    abstract val measuredSourceSets: SetProperty<String>

    @get:Inject
    abstract val exec: ExecOperations

    @TaskAction
    fun check() {
        val root = repository.get().asFile
        val mergeBase = git("merge-base", base.get(), "HEAD").trim()
        // Contra el punto donde la rama salió de la base, y sobre el árbol de trabajo: entra lo
        // commiteado en la rama y lo que todavía no se commitea.
        val changes = ChangedLines.fromUnifiedDiff(git("diff", "-U0", "--no-color", "--no-ext-diff", mergeBase)).toMutableMap()
        for (path in git("ls-files", "--others", "--exclude-standard").lineSequence().filter { it.endsWith(".kt") }) {
            val file = root.resolve(path)
            changes += ChangedLines.allLinesOf(path, file.readLines().size)
        }

        val result = ChangeCoverage.compute(
            changes = changes,
            report = KoverLines.fromXml(report.get().asFile.readText()),
            measuredCode = MeasuredCode(measuredModules.get(), measuredSourceSets.get()),
        )
        logger.lifecycle(describe(result))

        if (!result.passes(minimumPercent.get())) {
            throw GradleException(
                "Las líneas del cambio tienen ${result.percent.format()} de cobertura; el mínimo es " +
                    "${minimumPercent.get().format()}. Arriba están las que faltan por probar.",
            )
        }
    }

    private fun describe(result: ChangeCoverageResult): String = buildString {
        appendLine("Cobertura del cambio respecto a ${base.get()}:")
        val percent = result.percent
        if (percent == null) {
            appendLine("  No hay líneas ejecutables medidas en el cambio.")
        } else {
            appendLine("  ${result.covered} de ${result.measured} líneas cubiertas (${percent.format()}).")
        }
        if (result.uncovered.isNotEmpty()) {
            appendLine("  Sin cubrir:")
            result.uncovered.groupBy { it.path }.forEach { (path, lines) ->
                appendLine("    $path: ${lines.joinToString { it.line.toString() }}")
            }
        }
        if (result.unmeasuredFiles.isNotEmpty()) {
            appendLine("  Sin medir (Kover no mide este código todavía; pruébalo en su capa):")
            result.unmeasuredFiles.forEach { appendLine("    $it") }
        }
    }

    private fun Double?.format(): String = if (this == null) "—" else String.format(Locale.ROOT, "%.1f %%", this)

    private fun git(vararg args: String): String {
        val out = ByteArrayOutputStream()
        exec.exec {
            workingDir = repository.get().asFile
            commandLine(listOf("git") + args)
            standardOutput = out
        }
        return out.toString(Charsets.UTF_8)
    }
}
