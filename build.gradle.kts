// Arquivo raiz: só declara os plugins; quem os aplica é o módulo :app.
// O plugin kotlin-android é declarado (sem aplicar) para fixar a versão do Kotlin
// usada pelo Kotlin embutido no Android Gradle Plugin 9.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
