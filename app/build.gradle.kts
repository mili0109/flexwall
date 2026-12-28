plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

// Firma Release opcional: solo se activa si el entorno aporta las cuatro variables.
val releaseKeystore: String? = System.getenv("FLEXWALL_KEYSTORE_FILE")?.takeIf { file(it).exists() }

android {
    namespace = "com.flexwall"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.flexwall.app"
        minSdk = 29
        // 36 a propósito: con 37, Android 17 bloquea sin permiso adicional los servidores de la red local.
        targetSdk = 36
        versionCode = 1
        versionName = "0.8.0"
        // URL pública del backend (no es un secreto). También se puede cambiar en Ajustes.
        val apiUrl = providers.gradleProperty("flexwall.apiUrl").getOrElse("")
        buildConfigField("String", "DEFAULT_API_URL", "\"$apiUrl\"")
    }

    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = System.getenv("FLEXWALL_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("FLEXWALL_KEY_ALIAS")
                keyPassword = System.getenv("FLEXWALL_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Sin clave propia se firma con la de depuración: se puede instalar para probar, no publicar.
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    androidResources {
        noCompress += listOf("mp4", "gif", "webp")
    }
    // Los fondos de demostración se comparten con el backend.
    sourceSets.getByName("main").assets.directories.add("../demo-content")
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core)
    implementation(libs.androidx.activity)
    implementation(libs.androidx.lifecycle.compose)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(libs.androidx.navigation)
    implementation(libs.androidx.window)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.navigation.suite)
    implementation(libs.compose.icons)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.datastore)
    implementation(libs.media3.exoplayer)
    implementation(libs.coil.compose)
    implementation(libs.coil.okhttp)
    implementation(libs.retrofit)
    implementation(libs.retrofit.serialization)
    implementation(libs.okhttp)
    implementation(libs.serialization.json)
    implementation(libs.coroutines.android)

    testImplementation(libs.junit)
}
