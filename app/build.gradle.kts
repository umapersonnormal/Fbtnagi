// Configuração do módulo do app CamFBT.
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// versionCode = número de commits do git. Assim cada build novo é sempre "mais novo"
// que o anterior e o Android aceita instalar por cima, tanto no build local quanto no GitHub.
val gitCommitCount: Int = runCatching {
    providers.exec { commandLine("git", "rev-list", "--count", "HEAD") }
        .standardOutput.asText.get().trim().toInt()
}.getOrDefault(1)

android {
    namespace = "com.camfbt.app"
    // Android 17 (API 37), versão menor 2: exigida pelas bibliotecas Compose atuais.
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.camfbt.app"
        minSdk = 26
        targetSdk = 37
        versionCode = gitCommitCount
        versionName = "0.1.$gitCommitCount"

        ndk {
            // Celulares ARM de 64 bits (S24 FE) e de 32 bits mais antigos.
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
            // Só no teste automático em emulador (GitHub Actions): inclui x86_64.
            if (providers.gradleProperty("camfbt.emulatorAbi").isPresent) abiFilters += "x86_64"
        }
    }

    signingConfigs {
        // Chave de TESTE versionada de propósito (não é segredo): permite que o APK
        // compilado aqui e o compilado no GitHub se atualizem um por cima do outro.
        // O APK de release (Fase 8) usará outra chave, secreta, fora do repositório.
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("debug")
        }
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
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

    lint {
        abortOnError = true
        checkReleaseBuilds = true
        // Avisos de "existe versão mais nova de biblioteca" não devem quebrar o build.
        disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion")
        // App feito para celulares ARM; não visamos Chromebooks x86_64.
        disable += "ChromeOsAbiSupport"
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.kotlinx.coroutines.android)
    debugImplementation(libs.compose.ui.tooling)

    testImplementation(libs.junit)
}
