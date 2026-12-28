plugins {
    id("org.jetbrains.kotlin.kapt")
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")

}

// Firebase (notifications push) : activé seulement si google-services.json est présent dans app/,
// sinon l'appli compile et fonctionne normalement avec la surveillance toutes les 15 min.
if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}

// Version auto-incrémentée : 1 commit git = +1 (versionCode et dernier chiffre du versionName)
val gitCommitCount: Int = runCatching {
    providers.exec {
        commandLine("git", "rev-list", "--count", "HEAD")
        isIgnoreExitValue = true
    }.standardOutput.asText.get().trim().toInt()
}.getOrDefault(1).coerceAtLeast(1)

android {
    namespace = "ci.kalyno.app"
    compileSdk = 36

    signingConfigs {
        create("release") {
            val ksPath = System.getenv("KALYNO_KEYSTORE_PATH")
            if (ksPath != null) {
                storeFile = file(ksPath)
                storePassword = System.getenv("KALYNO_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KALYNO_KEY_ALIAS")
                keyPassword = System.getenv("KALYNO_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            if (System.getenv("KALYNO_KEYSTORE_PATH") != null) {
                signingConfig = signingConfigs.getByName("release")
            }
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    defaultConfig {
        applicationId = "ci.kalyno.app"
        minSdk = 23
        targetSdk = 36
        versionCode = gitCommitCount
        versionName = "1.0.$gitCommitCount"
// Ajoute ceci pour filtrer les architectures et réduire drastiquement la taille :
        ndk {
            abiFilters.addAll(setOf("armeabi-v7a", "arm64-v8a"))
    }
}

    buildFeatures {
        compose = true
    }

    compileOptions {
        // java.time sur Android 6 et 7 (minSdk 24)
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")
    implementation("androidx.room:room-runtime:2.7.1")
    implementation("androidx.room:room-ktx:2.7.1")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    kapt("androidx.room:room-compiler:2.7.1")
    implementation("com.caverock:androidsvg-aar:1.4")
    // Conversation vocale en direct (WebSocket) : « Explique à KALYNO »
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.credentials:credentials:1.5.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.5.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")

    implementation(platform("androidx.compose:compose-bom:2025.10.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.runtime:runtime-saveable")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.animation:animation")
    implementation("ru.noties:jlatexmath-android:0.2.0")

    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
    // org.json réel pour les tests JVM (celui d'Android n'est qu'une coquille vide hors appareil)
    testImplementation("org.json:json:20260814")


implementation(platform("com.google.firebase:firebase-bom:34.19.0"))
implementation("com.google.firebase:firebase-messaging")
}
