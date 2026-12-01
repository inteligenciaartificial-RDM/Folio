plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val base = (project.findProperty("folioVersion") as String?) ?: "1.2.0"
val parts = base.split(".").map { it.toIntOrNull() ?: 0 }
val code = parts.getOrElse(0) { 0 } * 10000 + parts.getOrElse(1) { 0 } * 100 + parts.getOrElse(2) { 0 }

android {
    namespace = "com.ronndu.folio"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.ronndu.folio"
        minSdk = 24
        targetSdk = 34
        versionCode = code
        versionName = base
        resValue("string", "build_run", System.getenv("GITHUB_RUN_NUMBER") ?: "local")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { resValues = true }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.drawerlayout:drawerlayout:1.2.0")
    implementation("androidx.documentfile:documentfile:1.0.1")
    implementation("com.github.mwiede:jsch:0.2.17")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
}
