package com.camfbt.app.osc

/**
 * Endereços e regras do OSC Trackers do VRChat, conforme
 * https://docs.vrchat.com/docs/osc-trackers (atualizada em 13/11/2025):
 * - trackers numerados de 1 a 8 (não existe 0);
 * - cada endereço recebe 3 floats: posição em metros ou Euler em graus (ordem Z, X, Y);
 * - VRChat recebe na porta 9000 por padrão.
 */
object VrcOsc {
    const val DEFAULT_PORT = 9000
    const val MAX_TRACKERS = 8

    const val HEAD_POSITION = "/tracking/trackers/head/position"
    const val HEAD_ROTATION = "/tracking/trackers/head/rotation"

    /** Endereço da posição do tracker [index] (1 a 8). */
    fun trackerPosition(index: Int): String {
        require(index in 1..MAX_TRACKERS) { "Tracker precisa ser de 1 a $MAX_TRACKERS: $index" }
        return "/tracking/trackers/$index/position"
    }

    /** Endereço da rotação do tracker [index] (1 a 8). */
    fun trackerRotation(index: Int): String {
        require(index in 1..MAX_TRACKERS) { "Tracker precisa ser de 1 a $MAX_TRACKERS: $index" }
        return "/tracking/trackers/$index/rotation"
    }
}
