plugins { id("org.jetbrains.kotlin.jvm") version "2.2.21" }
kotlin { jvmToolchain(17) }
dependencies {
    compileOnly("com.microsoft.onnxruntime:onnxruntime:1.27.0")
    testImplementation("com.microsoft.onnxruntime:onnxruntime:1.27.0")
    testImplementation(kotlin("test-junit"))
}
tasks.test {
    dependsOn(":app:prepareModels")
    testLogging { showStandardStreams = true }
}
