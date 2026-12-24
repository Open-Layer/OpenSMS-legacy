plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.hilt)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    namespace = "app.opensms.feature.gateway"
    compileSdk =
        libs.versions.compileSdk
            .get()
            .toInt()

    defaultConfig {
        minSdk =
            libs.versions.minSdk
                .get()
                .toInt()
        consumerProguardFiles("consumer-rules.pro")
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }
}

dependencies {
    implementation(project(":core:data"))
    implementation(project(":core:messaging"))

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.hilt.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.firebase.messaging)
    implementation(libs.hilt.android)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.ktor.server.cio)
    debugImplementation(libs.androidx.compose.ui.tooling)
    ksp(libs.hilt.compiler)

    testImplementation(testFixtures(project(":core:data")))
    testImplementation(testFixtures(project(":core:messaging")))
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.snakeyaml)
}

/** The app has a copy of the contract, so that the user can save it. */
abstract class CopyContract : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val contract: RegularFileProperty

    @get:OutputDirectory
    abstract val assets: DirectoryProperty

    @TaskAction
    fun copy() {
        contract.get().asFile.copyTo(assets.file("openapi.yaml").get().asFile, overwrite = true)
    }
}

androidComponents.onVariants { variant ->
    val copy =
        tasks.register<CopyContract>("copy${variant.name.replaceFirstChar(Char::uppercase)}Contract") {
            contract.set(rootProject.layout.projectDirectory.file("../../docs/openapi.yaml"))
        }
    variant.sources.assets?.addGeneratedSourceDirectory(copy, CopyContract::assets)
}

// The tests compare the server with this document.
tasks.withType<Test>().configureEach {
    inputs
        .file(rootProject.file("../../docs/openapi.yaml"))
        .withPropertyName("openApi")
        .withPathSensitivity(PathSensitivity.RELATIVE)
}
