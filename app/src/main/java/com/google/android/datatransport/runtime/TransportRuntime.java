// CamFBT: substituto VAZIO da biblioteca de estatísticas do Google usada pelo MediaPipe.
// Nada aqui envia dados: todo evento é descartado. Ver app/build.gradle.kts (privacidade).
package com.google.android.datatransport.runtime;

import android.content.Context;

import com.google.android.datatransport.Transport;
import com.google.android.datatransport.TransportFactory;

import java.util.concurrent.atomic.AtomicLong;

/** Substituto que DESCARTA todos os eventos. Conta quantos foram descartados (para testes/diagnóstico). */
public final class TransportRuntime {
    private static final TransportRuntime INSTANCE = new TransportRuntime();
    private static final AtomicLong DISCARDED = new AtomicLong();

    private TransportRuntime() {
    }

    public static void initialize(Context context) {
        // Nada: não agenda envio nenhum.
    }

    public static TransportRuntime getInstance() {
        return INSTANCE;
    }

    /** Quantos eventos de estatística o MediaPipe tentou enviar (e foram descartados). */
    public static long discardedEvents() {
        return DISCARDED.get();
    }

    public TransportFactory newFactory(Destination destination) {
        return new TransportFactory() {
            @Override
            public <T> Transport<T> getTransport(
                    String name,
                    Class<T> payloadType,
                    com.google.android.datatransport.Encoding payloadEncoding,
                    com.google.android.datatransport.Transformer<T, byte[]> payloadTransformer) {
                return event -> DISCARDED.incrementAndGet();
            }
        };
    }
}
