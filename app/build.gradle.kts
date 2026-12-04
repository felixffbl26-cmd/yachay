plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.yachay.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.yachay.app"
        minSdk = 28
        targetSdk = 35
        versionCode = 2
        versionName = "2.0.0"
        ndk {
            // Vosk trae librerías nativas: sólo las de teléfonos reales y del emulador de PC.
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
    }

    buildTypes {
        release {
            // R8 quita el código que no se usa: el SDK de Claude y los íconos pesan ~90 MB sin esto.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Firmado con la clave de depuración para poder instalar el APK directo en el celular.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
    }

    lint {
        // El detector de LiveData de AndroidX se cae con Kotlin 2.0 (error del propio lint, no de la
        // app). Esta app no usa LiveData.
        disable += "NullSafeMutableLiveData"
    }

    packaging {
        resources {
            // Archivos de metadatos repetidos entre los jars del SDK de Claude (Jackson, OkHttp, Kotlin).
            excludes += listOf(
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE*",
                "META-INF/NOTICE*",
                "META-INF/*.kotlin_module",
                "META-INF/versions/9/previous-compilation-data.bin",
                "META-INF/INDEX.LIST",
            )
        }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.service)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // Apuntes con IA.
    implementation(libs.anthropic.java)
    // Transcripción de voz a texto sin conexión (español).
    implementation(libs.vosk.android) { exclude(group = "net.java.dev.jna") }
    implementation("${libs.jna.get()}@aar")

    // Vidrio con desenfoque real detrás (Liquid Glass) en Android 12+; en versiones viejas, translúcido.
    implementation(libs.haze)

    testImplementation(libs.junit)
    // android.jar trae org.json sólo como stubs: en las pruebas JVM hace falta el de verdad.
    testImplementation(libs.org.json)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
