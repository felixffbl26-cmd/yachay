import java.util.Properties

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
        versionCode = 11
        versionName = "3.0.8"
        ndk {
            // Vosk trae librerías nativas: sólo las de teléfonos reales y del emulador de PC.
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
    }

    // La clave con que se firma Yachay. Tiene que ser SIEMPRE la misma: Android sólo instala una
    // actualización encima si viene firmada con la clave de la versión instalada. Está en
    // `firma/` (fuera de Git): guarda una copia de esa carpeta.
    val firma = Properties().apply {
        rootProject.file("firma/firma.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
    }
    signingConfigs {
        create("yachay") {
            if (firma.isNotEmpty()) {
                storeFile = file(firma.getProperty("storeFile"))
                storePassword = firma.getProperty("storePassword")
                keyAlias = firma.getProperty("keyAlias")
                keyPassword = firma.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            if (firma.isNotEmpty()) signingConfig = signingConfigs.getByName("yachay")
        }
        release {
            // R8 quita el código y los íconos que no se usan.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName(if (firma.isNotEmpty()) "yachay" else "debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += "-Xskip-metadata-version-check"
    }

    buildFeatures {
        compose = true
    }

    lint {
        // El detector de LiveData de AndroidX se cae con Kotlin 2.0 (error del propio lint, no de la
        // app). Esta app no usa LiveData.
        disable += "NullSafeMutableLiveData"
    }

    // Un APK por tipo de procesador (los celulares usan arm64; BlueStacks y los emuladores, x86_64)
    // y uno universal. Cada uno pesa la mitad que el universal: las actualizaciones bajan más rápido.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "x86_64")
            isUniversalApk = true
        }
    }

    packaging {
        // Las bibliotecas nativas (IA, voz, lector de texto) van comprimidas: el APK pesa menos.
        jniLibs { useLegacyPackaging = true }
        resources {
            // Archivos de metadatos repetidos entre las bibliotecas.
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
    implementation(libs.mlkit.text)
    // Transcripción de voz a texto sin conexión (español).
    implementation(libs.vosk.android) { exclude(group = "net.java.dev.jna") }
    implementation("${libs.jna.get()}@aar")

    // Vidrio con desenfoque real detrás (Liquid Glass) en Android 12+; en versiones viejas, translúcido.
    implementation(libs.haze)
    implementation(libs.litertlm)

    testImplementation(libs.junit)
    // android.jar trae org.json sólo como stubs: en las pruebas JVM hace falta el de verdad.
    testImplementation(libs.org.json)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
