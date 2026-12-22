import org.gradle.api.attributes.Bundling

plugins {
    base
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
}

val ktlint: Configuration by configurations.creating
val detekt: Configuration by configurations.creating

dependencies {
    ktlint(libs.ktlint.cli) {
        attributes { attribute(Bundling.BUNDLING_ATTRIBUTE, objects.named(Bundling.EXTERNAL)) }
    }
    detekt(libs.detekt.cli)
}

val kotlinFiles = listOf("**/*.kt", "**/*.kts", "!**/build/**", "!**/.gradle/**")

val ktlintCheck by tasks.registering(JavaExec::class) {
    group = "verification"
    description = "Checks the format of the Kotlin code."
    classpath = ktlint
    mainClass = "com.pinterest.ktlint.Main"
    args(kotlinFiles)
}

tasks.register<JavaExec>("ktlintFormat") {
    group = "formatting"
    description = "Fixes the format of the Kotlin code."
    classpath = ktlint
    mainClass = "com.pinterest.ktlint.Main"
    jvmArgs("--add-opens=java.base/java.lang=ALL-UNNAMED")
    args(listOf("--format") + kotlinFiles)
}

val detektCheck by tasks.registering(JavaExec::class) {
    group = "verification"
    description = "Runs static analysis on the Kotlin code."
    classpath = detekt
    mainClass = "io.gitlab.arturbosch.detekt.cli.Main"
    args(
        "--input",
        layout.projectDirectory.asFile.path,
        "--excludes",
        "**/build/**,**/.gradle/**",
        "--config",
        layout.projectDirectory
            .file("config/detekt.yml")
            .asFile.path,
        "--build-upon-default-config",
    )
}

val checkSmsBoundary by tasks.registering(SmsBoundaryCheck::class) {
    group = "verification"
    description = "Fails if a module other than :core:telephony can send messages."
    root = layout.projectDirectory
    sources.from(
        fileTree(layout.projectDirectory) {
            include("**/src/**/*.kt", "**/src/**/*.java", "**/src/**/AndroidManifest.xml")
            exclude("**/build/**", "core/telephony/**")
        },
    )
}

tasks.check { dependsOn(ktlintCheck, detektCheck, checkSmsBoundary) }

/** Enforces docs/adr/0004-application-architecture.md and docs/adr/0014-testing-strategy-and-ci.md. */
abstract class SmsBoundaryCheck : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: ConfigurableFileCollection

    @get:Internal
    abstract val root: DirectoryProperty

    @TaskAction
    fun check() {
        val base = root.get().asFile
        val violations =
            sources.files.sorted().flatMap { file ->
                val pattern = if (file.extension == "xml") MANIFEST else CODE
                file.readLines().mapIndexedNotNull { index, line ->
                    pattern.find(line)?.let { "${file.relativeTo(base)}:${index + 1}: ${it.value}" }
                }
            }
        if (violations.isNotEmpty()) {
            throw GradleException(
                "Only :core:telephony may call the SMS and MMS APIs:\n" + violations.joinToString("\n"),
            )
        }
    }

    private companion object {
        val CODE =
            Regex(
                """\bSmsManager\b|\bsend(Multipart)?TextMessage\w*|\bsendDataMessage\b|""" +
                    """\b(send|download)MultimediaMessage\b|\bandroid\.telephony\.gsm\b""",
            )
        val MANIFEST = Regex("""android\.permission\.SEND_SMS\b""")
    }
}
