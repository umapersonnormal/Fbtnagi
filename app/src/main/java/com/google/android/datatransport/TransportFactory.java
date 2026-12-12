// CamFBT: substituto VAZIO da biblioteca de estatísticas do Google usada pelo MediaPipe.
// Nada aqui envia dados: todo evento é descartado. Ver app/build.gradle.kts (privacidade).
package com.google.android.datatransport;

/** Fábrica de canais de envio. */
public interface TransportFactory {
    <T> Transport<T> getTransport(
            String name, Class<T> payloadType, Encoding payloadEncoding, Transformer<T, byte[]> payloadTransformer);
}
