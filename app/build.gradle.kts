plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Cada ejecución de GitHub Actions sube el número: 1.0.1, 1.0.2, 1.0.3...
val run = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
val base = (project.findProperty("folioVersion") as String?) ?: "1.0"

android {
    namespace = "com.ronndu.folio"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.ronndu.folio"
        minSdk = 24
        targetSdk = 34
        versionCode = run
        versionName = "$base.$run"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.drawerlayout:drawerlayout:1.2.0")
    implementation("androidx.documentfile:documentfile:1.0.1")
}
