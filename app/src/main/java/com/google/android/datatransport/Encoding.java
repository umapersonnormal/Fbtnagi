// CamFBT: substituto VAZIO da biblioteca de estatísticas do Google usada pelo MediaPipe.
// Nada aqui envia dados: todo evento é descartado. Ver app/build.gradle.kts (privacidade).
package com.google.android.datatransport;

/** Formato de codificação (só guarda o nome). */
public final class Encoding {
    private final String name;

    private Encoding(String name) {
        this.name = name;
    }

    public static Encoding of(String name) {
        return new Encoding(name);
    }

    public String getName() {
        return name;
    }
}
