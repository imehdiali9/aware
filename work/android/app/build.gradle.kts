plugins { id("com.android.application"); id("org.jetbrains.kotlin.android"); id("org.jetbrains.kotlin.plugin.compose") }
val awareApiUrl = providers.gradleProperty("AWARE_API_URL").orElse("").get()
android {
    namespace = "in.present.attendance"
    compileSdk = 35
    defaultConfig { buildConfigField("String", "AWARE_API_URL", "\"" + awareApiUrl.replace("\\", "\\\\").replace("\"", "\\\"") + "\""); applicationId = "in.present.attendance"; minSdk = 26; targetSdk = 35; versionCode = 15; versionName = "0.14.0"; testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner" }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    testOptions { unitTests.isIncludeAndroidResources = true }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.09.03"))
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation(platform("androidx.compose:compose-bom:2024.09.03"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation(platform("androidx.compose:compose-bom:2024.09.03"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}

// Android Studio 2026.2's Build action requests these aggregate task names.
// AGP 8.13 exposes variant-specific compilation tasks instead.
tasks.register("unitTestClasses") {
    group = "build"
    description = "Compile local Android test sources for all variants."
    dependsOn(tasks.matching { it.name.startsWith("compile") && it.name.endsWith("UnitTestSources") })
}
tasks.register("androidTestClasses") {
    group = "build"
    description = "Compile instrumented Android test sources."
    dependsOn(tasks.matching { it.name.startsWith("compile") && it.name.endsWith("AndroidTestSources") })
}
