plugins {
    alias(libs.plugins.android.library)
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
    }
}

dependencies {
    implementation(project(":core:data"))
    implementation(project(":core:messaging"))
}
