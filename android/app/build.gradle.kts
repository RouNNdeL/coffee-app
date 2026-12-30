plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}
android {
    namespace = "coffee.app"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    buildToolsVersion = "37.0.0"
    defaultConfig {
        applicationId = "coffee.dial"
        minSdk = 31; targetSdk = 36
        // until 1.0: the middle number goes up when something breaks (the app is emptied, or app and server have to change together), the last one for everything else
        versionCode = 73; versionName = "0.17.2"
        ndk { abiFilters += "arm64-v8a" }
    }
    // the key and its password are in ~/.gradle/gradle.properties, on GitHub in secrets. Without them the release build isn't signed
    signingConfigs {
        create("release") {
            providers.gradleProperty("signingKey").orNull?.let { storeFile = file(it) }
            storePassword = providers.gradleProperty("signingPassword").orNull; keyAlias = "coffee"; keyPassword = storePassword
        }
    }
    buildTypes { release { signingConfig = signingConfigs.getByName("release").takeIf { it.storeFile != null }; isMinifyEnabled = false } }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_21; targetCompatibility = JavaVersion.VERSION_21 }
    // stored compressed: the camera's reader would make the file twice as large
    packaging { jniLibs { useLegacyPackaging = true }; dex { useLegacyPackaging = true } }
    testOptions { unitTests { isIncludeAndroidResources = true; all { it.maxHeapSize = "1200m"; it.maxParallelForks = 2 } } }
    lint { warningsAsErrors = false; abortOnError = true }
}
// the app's tests talk to the real server
val coffeeServer = layout.buildDirectory.file("coffee-server")
val buildServer = tasks.register<Exec>("buildServer") {
    val source = rootProject.layout.projectDirectory.dir("../server"); inputs.files(fileTree(source) { include("*.go", "go.mod"); exclude("*_test.go") }); outputs.file(coffeeServer)
    workingDir(source); commandLine("go", "build", "-o", coffeeServer.get().asFile.path, ".")
}
tasks.withType<Test>().configureEach { dependsOn(buildServer); systemProperty("coffee.server", coffeeServer.get().asFile.path) }
dependencies {
    implementation(project(":core"))
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3") // only for its calendar
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.core:core-ktx:1.20.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    // reads the text on coffee bags, on the phone itself
    implementation("androidx.camera:camera-camera2:1.7.0")
    implementation("androidx.camera:camera-view:1.7.0")
    implementation("androidx.camera:camera-mlkit-vision:1.7.0")
    implementation("com.google.mlkit:text-recognition:16.0.1")
    implementation("com.google.mlkit:barcode-scanning:17.3.0")
    implementation("androidx.room:room-runtime:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
    testImplementation(platform("androidx.compose:compose-bom:2026.12.00"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
