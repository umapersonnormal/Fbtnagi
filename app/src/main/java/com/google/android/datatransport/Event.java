// CamFBT: substituto VAZIO da biblioteca de estatísticas do Google usada pelo MediaPipe.
// Nada aqui envia dados: todo evento é descartado. Ver app/build.gradle.kts (privacidade).
package com.google.android.datatransport;

/** Um evento de estatística (nunca é enviado). */
public final class Event<T> {
    private final T payload;

    private Event(T payload) {
        this.payload = payload;
    }

    public static <T> Event<T> ofData(T payload) {
        return new Event<>(payload);
    }

    public T getPayload() {
        return payload;
    }
}
