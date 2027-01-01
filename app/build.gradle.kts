plugins {
    id("com.android.application") version "8.13.2"
    id("org.jetbrains.kotlin.android") version "2.2.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.21"
}

kotlin { jvmToolchain(17) }

android {
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    namespace = "io.github.nmyo.mangalens"
    compileSdk = 36
    defaultConfig {
        applicationId = "io.github.nmyo.mangalens"
        minSdk = 29
        targetSdk = 36
        versionCode = 2
        versionName = "0.2.0-dev"
    }
    buildFeatures { compose = true }
    androidResources { noCompress += "onnx" }
    sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("generated/offlineAssets"))
}

val prepareModels by tasks.registering(Exec::class) {
    workingDir(rootDir)
    commandLine("python3", "tools/models.py")
}
tasks.named("preBuild") { dependsOn(prepareModels) }

dependencies {
    implementation(project(":inference"))
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.27.0")
    implementation(platform("androidx.compose:compose-bom:2025.12.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.activity:activity-compose:1.12.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
}
