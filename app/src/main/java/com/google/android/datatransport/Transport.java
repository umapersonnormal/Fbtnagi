// CamFBT: substituto VAZIO da biblioteca de estatísticas do Google usada pelo MediaPipe.
// Nada aqui envia dados: todo evento é descartado. Ver app/build.gradle.kts (privacidade).
package com.google.android.datatransport;

/** Canal de envio de estatísticas. */
public interface Transport<T> {
    void send(Event<T> event);
}
