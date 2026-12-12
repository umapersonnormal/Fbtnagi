# Regras do R8 (encolhedor de código) para o APK de release.
# O R8 apaga classes que "parecem" não usadas. O MediaPipe é chamado pela parte nativa (C++/JNI)
# e usa protobuf por reflexão: se o R8 apagar/renomear essas classes, o app fecha ao abrir a câmera.

# Mantém números de linha nos erros, para os logs serem úteis.
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod

# MediaPipe (Java chamado pelo código nativo)
-keep class com.google.mediapipe.** { *; }
-keep interface com.google.mediapipe.** { *; }
-dontwarn com.google.mediapipe.**

# Protobuf lite usado pelo MediaPipe (acessa campos por reflexão)
-keep class * extends com.google.protobuf.GeneratedMessageLite { *; }
-keep class com.google.protobuf.** { *; }
-dontwarn com.google.protobuf.**

# Bibliotecas que o MediaPipe referencia mas que o app não usa (removidas no build.gradle.kts)
-dontwarn com.google.ai.edge.litertlm.**
-dontwarn com.google.android.datatransport.**
-dontwarn com.google.auto.value.**
-dontwarn javax.annotation.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn org.checkerframework.**
-dontwarn com.google.j2objc.annotations.**
-dontwarn javax.lang.model.**

# Flogger (logs internos do MediaPipe) usa reflexão para achar o "backend"
-keep class com.google.common.flogger.** { *; }
-dontwarn com.google.common.flogger.**

# Nosso substituto vazio de estatísticas: manter as assinaturas exatas que o MediaPipe chama.
-keep class com.google.android.datatransport.** { *; }

# Métodos nativos em geral
-keepclasseswithmembernames class * {
    native <methods>;
}
