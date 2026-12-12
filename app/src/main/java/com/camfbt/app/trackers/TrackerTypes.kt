package com.camfbt.app.trackers

import com.camfbt.app.math3d.Quat
import com.camfbt.app.math3d.Vec3

/**
 * Os 8 trackers aceitos pelo VRChat (docs.vrchat.com/docs/osc-trackers), com o número OSC usado pelo app.
 * O VRChat decide qual tracker vai em qual osso na calibração de corpo inteiro (pela posição),
 * então o número é só uma convenção nossa.
 * Padrão: quadril + 2 pés (a documentação diz que enviar menos costuma funcionar melhor).
 */
enum class TrackerId(val oscIndex: Int, val defaultEnabled: Boolean) {
    HIP(1, true),
    CHEST(2, false),
    LEFT_FOOT(3, true),
    RIGHT_FOOT(4, true),
    LEFT_KNEE(5, false),
    RIGHT_KNEE(6, false),
    LEFT_ELBOW(7, false),
    RIGHT_ELBOW(8, false),
}

/** Posição (metros, espaço do VRChat), rotação e confiança (0..1) de um tracker. */
data class TrackerPose(val position: Vec3, val rotation: Quat, val confidence: Float)

/**
 * Resultado de um frame processado, pronto para enviar e para desenhar no Diagnóstico.
 *
 * @property captureNanos quando a câmera capturou o frame (System.nanoTime).
 * @property processedNanos quando o processamento terminou.
 * @property trackers trackers filtrados.
 * @property velocities velocidade de cada tracker (m/s), para a previsão.
 * @property head posição da cabeça (raiz da cabeça), se disponível.
 * @property joints os 33 pontos já no espaço do VRChat (chão em y = 0).
 * @property jointConfidence confiança de cada ponto.
 */
class BodyFrame(
    val captureNanos: Long,
    val processedNanos: Long,
    val trackers: Map<TrackerId, TrackerPose>,
    val velocities: Map<TrackerId, Vec3>,
    val head: Vec3?,
    val joints: Array<Vec3>,
    val jointConfidence: FloatArray,
    val leftFootContact: Boolean,
    val rightFootContact: Boolean,
    val calibrated: Boolean,
)
