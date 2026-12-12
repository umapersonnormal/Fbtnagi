// CamFBT: substituto VAZIO da biblioteca de estatísticas do Google usada pelo MediaPipe.
// Nada aqui envia dados: todo evento é descartado. Ver app/build.gradle.kts (privacidade).
package com.google.android.datatransport;

/** Converte um evento em bytes (assinatura igual à da biblioteca original). */
public interface Transformer<T, U> {
    U apply(T input);
}
