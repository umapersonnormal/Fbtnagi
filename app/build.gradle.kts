// Configuração do módulo do app CamFBT.
import java.io.FileInputStream
import java.net.URI
import java.security.MessageDigest
import java.util.Properties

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

// ---------- Chave de assinatura do APK de release (NUNCA vai para o repositório) ----------
// Lida de variáveis de ambiente (GitHub Actions) ou de keystore.properties (local, ignorado pelo git).
val releaseKeyProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) FileInputStream(f).use { load(it) }
}
fun releaseKey(name: String): String? = System.getenv("CAMFBT_$name") ?: releaseKeyProps.getProperty(name)
val releaseStoreFile = releaseKey("KEYSTORE_FILE")?.let { rootProject.file(it) }?.takeIf { it.exists() }
val hasReleaseKey = releaseStoreFile != null && releaseKey("KEYSTORE_PASSWORD") != null
// Só para o teste automático no emulador: assina o release com a chave de teste.
val releaseWithDebugKey = providers.gradleProperty("camfbt.releaseWithDebugKey").isPresent

// ---------- Modelos do MediaPipe (baixados no build, conferidos por SHA-256) ----------
abstract class DownloadPoseModelsTask : DefaultTask() {
    /** nome do arquivo -> "url|sha256" */
    @get:Input
    abstract val models: MapProperty<String, String>

    /** Pasta de cache que sobrevive a "clean" (evita baixar de novo). */
    @get:Internal
    abstract val cacheDir: DirectoryProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun download() {
        val out = outputDir.get().asFile.resolve("models").apply { mkdirs() }
        val cache = cacheDir.get().asFile.apply { mkdirs() }
        for ((name, spec) in models.get()) {
            val (url, sha) = spec.split("|")
            val cached = cache.resolve(name)
            if (!cached.exists() || sha256(cached) != sha) {
                logger.lifecycle("Baixando modelo $name")
                val tmp = cache.resolve("$name.part")
                URI(url).toURL().openStream().use { input -> tmp.outputStream().use { input.copyTo(it) } }
                val got = sha256(tmp)
                if (got != sha) {
                    tmp.delete()
                    throw GradleException("SHA-256 do modelo $name não confere: esperado $sha, recebido $got")
                }
                tmp.renameTo(cached)
            }
            cached.copyTo(out.resolve(name), overwrite = true)
        }
    }

    private fun sha256(f: java.io.File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { s ->
            val buf = ByteArray(1 shl 16)
            while (true) {
                val n = s.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}

val modelBase = "https://storage.googleapis.com/mediapipe-models/pose_landmarker"
val downloadPoseModels = tasks.register<DownloadPoseModelsTask>("downloadPoseModels") {
    models.put(
        "pose_landmarker_lite.task",
        "$modelBase/pose_landmarker_lite/float16/1/pose_landmarker_lite.task|59929e1d1ee95287735ddd833b19cf4ac46d29bc7afddbbf6753c459690d574a",
    )
    models.put(
        "pose_landmarker_full.task",
        "$modelBase/pose_landmarker_full/float16/1/pose_landmarker_full.task|5134a3aad27a58b93da0088d431f366da362b44e3ccfbe3462b3827a839011b1",
    )
    models.put(
        "pose_landmarker_heavy.task",
        "$modelBase/pose_landmarker_heavy/float16/1/pose_landmarker_heavy.task|64437af838a65d18e5ba7a0d39b465540069bc8aae8308de3e318aad31fcbc7b",
    )
    cacheDir.set(rootProject.layout.projectDirectory.dir(".gradle/camfbt-models"))
    outputDir.set(layout.buildDirectory.dir("generated/camfbtModels"))
}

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
        // Android 9+: exigido pelo MediaPipe 1.3.0 (a especificação pedia 26; ver relatório).
        minSdk = 28
        targetSdk = 37
        versionCode = gitCommitCount
        versionName = "1.0.$gitCommitCount"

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
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        // Chave SECRETA do release: só existe se você configurar (veja docs/FASE8.md).
        if (hasReleaseKey) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = releaseKey("KEYSTORE_PASSWORD")
                keyAlias = releaseKey("KEY_ALIAS") ?: "camfbt"
                keyPassword = releaseKey("KEY_PASSWORD") ?: releaseKey("KEYSTORE_PASSWORD")
            }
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
                "proguard-rules.pro",
            )
            signingConfig = when {
                hasReleaseKey -> signingConfigs.getByName("release")
                releaseWithDebugKey -> signingConfigs.getByName("debug")
                else -> null
            }
        }
    }

    // Os modelos .task precisam ficar sem compressão para o MediaPipe abrir direto do APK.
    androidResources {
        noCompress += "task"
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

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(downloadPoseModels, DownloadPoseModelsTask::outputDir)
    }
}

// Privacidade: o MediaPipe 1.3.0 traz uma biblioteca que envia estatísticas de uso ao Google
// (com.google.android.datatransport). Ela é removida aqui e substituída por uma versão vazia
// (pasta src/main/java/com/google/android/datatransport) que descarta tudo.
// litertlm (modelos de linguagem) também é removido: não é usado pelo rastreamento de pose.
configurations.configureEach {
    exclude(group = "com.google.android.datatransport")
    exclude(group = "com.google.ai.edge.litertlm")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.service)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.camera.core)
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.mediapipe.tasks.vision)
    debugImplementation(libs.compose.ui.tooling)

    testImplementation(libs.junit)
}
