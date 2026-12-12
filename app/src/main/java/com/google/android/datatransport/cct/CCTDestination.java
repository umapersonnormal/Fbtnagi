// CamFBT: substituto VAZIO da biblioteca de estatísticas do Google usada pelo MediaPipe.
// Nada aqui envia dados: todo evento é descartado. Ver app/build.gradle.kts (privacidade).
package com.google.android.datatransport.cct;

import com.google.android.datatransport.runtime.Destination;

/** Destino "servidor do Google" da biblioteca original. Aqui não aponta para lugar nenhum. */
public final class CCTDestination implements Destination {
    public static final CCTDestination INSTANCE = new CCTDestination();

    private CCTDestination() {
    }
}
