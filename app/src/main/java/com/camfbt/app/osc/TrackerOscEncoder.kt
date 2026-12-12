package com.camfbt.app.osc

import com.camfbt.app.filters.TrackerFilter
import com.camfbt.app.math3d.Vec3
import com.camfbt.app.trackers.BodyFrame
import com.camfbt.app.trackers.TrackerId

/**
 * Monta as mensagens OSC do VRChat a partir de um [BodyFrame]:
 * - `/tracking/trackers/N/position` = (x, y, z) em metros;
 * - `/tracking/trackers/N/rotation` = Euler em graus, ordem Z, X, Y (convertido do quaternion só aqui);
 * - `/tracking/trackers/head/position` se pedido (alinha o espaço com a sua cabeça no VRChat).
 * Posições recebem a previsão leve e nunca ficam abaixo do chão.
 */
object TrackerOscEncoder {

    fun encode(
        frame: BodyFrame,
        enabled: Set<TrackerId>,
        sendHeadPosition: Boolean,
        aheadSec: Float,
    ): List<OscMessage> {
        val out = ArrayList<OscMessage>(enabled.size * 2 + 1)
        for (id in TrackerId.entries) {
            if (id !in enabled) continue
            val pose = frame.trackers[id] ?: continue
            val v = frame.velocities[id] ?: Vec3.ZERO
            val p = TrackerFilter.predict(pose.position, v, aheadSec).let { if (it.y < 0f) Vec3(it.x, 0f, it.z) else it }
            if (!p.isFinite() || !pose.rotation.isFinite()) continue
            val e = pose.rotation.toEulerUnityDegrees()
            out += OscMessage.vector3(VrcOsc.trackerPosition(id.oscIndex), p.x, p.y, p.z)
            out += OscMessage.vector3(VrcOsc.trackerRotation(id.oscIndex), e.x, e.y, e.z)
        }
        if (sendHeadPosition) {
            frame.head?.takeIf { it.isFinite() }?.let { out += OscMessage.vector3(VrcOsc.HEAD_POSITION, it.x, it.y, it.z) }
        }
        return out
    }

    /**
     * Mensagem ÚNICA de rotação da cabeça (0, 0, 0) = "olhando para frente".
     * Pela documentação, uma mensagem isolada (sem outra em 300 ms) faz o VRChat alinhar o "para frente" na hora.
     */
    fun headYawAlignOnce(): OscMessage = OscMessage.vector3(VrcOsc.HEAD_ROTATION, 0f, 0f, 0f)
}
