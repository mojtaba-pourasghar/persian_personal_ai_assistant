plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "ir.alita.engines"
    compileSdk = 35
    defaultConfig {
        minSdk = 26
        val server = (project.findProperty("alita.modelServerUrl") as String?) ?: ""
        val key = (project.findProperty("alita.modelPublicKey") as String?) ?: ""
        buildConfigField("String", "MODEL_SERVER_URL", "\"$server\"")
        buildConfigField("String", "MODEL_PUBLIC_KEY", "\"$key\"")
    }
    buildFeatures { buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    api(project(":assistant"))
    api(project(":tts"))
    implementation(project(":core:data"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation("${libs.vosk.android.get().module}:${libs.vosk.android.get().version}@aar")
    implementation("${libs.jna.get().module}:${libs.jna.get().version}@aar")
    implementation(libs.onnxruntime.android)
    testImplementation(libs.junit)
}
