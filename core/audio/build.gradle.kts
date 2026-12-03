plugins {
    alias(libs.plugins.kotlin.jvm)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    api(project(":core:domain"))
    implementation(libs.javax.inject)
    // Whisper decoding is written against the ONNX Runtime API; Android supplies onnxruntime-android.
    compileOnly(libs.onnxruntime.jvm)
    testImplementation(libs.onnxruntime.jvm)
    testImplementation(libs.junit)
}

tasks.withType<Test> {
    // Optional end-to-end check on an exported model: -PwhisperDir=/path/to/whisper-fa
    (project.findProperty("whisperDir") as String?)?.let { systemProperty("whisperDir", it) }
    maxHeapSize = "2g"
}
