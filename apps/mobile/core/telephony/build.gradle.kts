plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
}

android {
    namespace = "app.opensms.core.telephony"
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

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        debug {
            // A deliberate action, because it can cost money: docs/adr/0014-testing-strategy-and-ci.md
            val realTransport =
                providers
                    .gradleProperty(
                        "opensms.realTransport",
                    ).map(String::toBoolean)
                    .getOrElse(false)
            if (realTransport) logger.warn("This debug build sends REAL messages.")
            buildConfigField("boolean", "REAL_TRANSPORT", realTransport.toString())
        }
    }
}

dependencies {
    api(project(":core:model"))
    implementation(libs.hilt.android)
    implementation(libs.kotlinx.coroutines.core)
    ksp(libs.hilt.compiler)

    testImplementation(libs.androidx.test.core)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
}
