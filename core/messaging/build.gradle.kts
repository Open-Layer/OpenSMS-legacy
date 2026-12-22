plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
}

android {
    namespace = "app.opensms.core.messaging"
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

    testFixtures {
        enable = true
    }
}

dependencies {
    api(project(":core:model"))
    implementation(project(":core:data"))
    implementation(project(":core:telephony"))
    implementation(libs.hilt.android)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.libphonenumber)
    ksp(libs.hilt.compiler)

    testFixturesImplementation(project(":core:data"))
    testFixturesImplementation(project(":core:telephony"))
    testFixturesImplementation(testFixtures(project(":core:data")))
    testFixturesImplementation(libs.robolectric)

    testImplementation(testFixtures(project(":core:data")))
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
}
