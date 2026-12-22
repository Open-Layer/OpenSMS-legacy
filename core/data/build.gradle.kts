plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "app.opensms.core.data"
    compileSdk =
        libs.versions.compileSdk
            .get()
            .toInt()

    defaultConfig {
        minSdk =
            libs.versions.minSdk
                .get()
                .toInt()
    }
}

dependencies {
    api(project(":core:model"))
}
