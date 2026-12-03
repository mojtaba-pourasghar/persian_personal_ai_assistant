import java.util.Properties

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

val local = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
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
        // Owner's LLM server (tools/llm-server). The token lives in the git-ignored local.properties.
        val llmUrl = local.getProperty("alita.llmServerUrl") ?: (project.findProperty("alita.llmServerUrl") as String?) ?: ""
        val llmToken = local.getProperty("alita.llmToken") ?: (project.findProperty("alita.llmToken") as String?) ?: ""
        buildConfigField("String", "LLM_SERVER_URL", "\"$llmUrl\"")
        buildConfigField("String", "LLM_TOKEN", "\"$llmToken\"")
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
    implementation(project(":core:security"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation("${libs.vosk.android.get().module}:${libs.vosk.android.get().version}@aar")
    implementation("${libs.jna.get().module}:${libs.jna.get().version}@aar")
    implementation(libs.onnxruntime.android)
    testImplementation(libs.junit)
}
