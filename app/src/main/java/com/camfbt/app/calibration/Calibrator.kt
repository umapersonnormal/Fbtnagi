package com.camfbt.app.calibration

import com.camfbt.app.math3d.Basis
import com.camfbt.app.math3d.Vec3
import com.camfbt.app.pose.Lm
import com.camfbt.app.pose.PoseFrame
import com.camfbt.app.trackers.BodySolver
import kotlin.math.acos

/** Motivo de uma calibração não ter dado certo. */
enum class CalibrationError {
    /** Nenhum frame com pessoa durante a captura. */
    NO_BODY,
    /** Pontos importantes pouco visíveis (corpo cortado, pouca luz). */
    LOW_VISIBILITY,
    /** Pessoa deitada/inclinada demais ou celular muito torto. */
    NOT_UPRIGHT,
    /** Pessoa de costas ou de lado (ou esquerda/direita trocadas). */
    NOT_FACING,
    /** Altura medida absurda. */
    BAD_HEIGHT,
}

/** Resultado da calibração. */
sealed class CalibrationResult {
    data class Success(val calibration: Calibration) : CalibrationResult()
    data class Failure(val error: CalibrationError, val detail: String) : CalibrationResult()
}

/**
 * Calcula a calibração a partir de ~1 s de frames com a pessoa parada, em pé e de frente para a câmera
 * (T-pose ou A-pose; os braços não importam para a conta).
 *
 * - "Cima": dos tornozelos até os ombros (corrige celular inclinado).
 * - "Direita": do quadril/ombro esquerdo para o direito.
 * - "Frente" (yaw): direita × cima. A rotação leva a sua frente para +Z do VRChat.
 * - Escala: sua altura informada / altura medida (nariz até calcanhar ÷ [NOSE_HEIGHT_RATIO]).
 * - Origem: posição do quadril na imagem nesse momento. Chão: o pé mais baixo.
 */
object Calibrator {

    /** Altura do nariz acima do calcanhar, como fração da altura total (aproximação antropométrica). */
    const val NOSE_HEIGHT_RATIO = 0.90f

    private val KEY_POINTS = intArrayOf(
        Lm.NOSE, Lm.LEFT_SHOULDER, Lm.RIGHT_SHOULDER, Lm.LEFT_HIP, Lm.RIGHT_HIP,
        Lm.LEFT_ANKLE, Lm.RIGHT_ANKLE, Lm.LEFT_HEEL, Lm.RIGHT_HEEL,
    )

    fun compute(frames: List<PoseFrame>, userHeightM: Float, swapLeftRight: Boolean, nowMs: Long): CalibrationResult {
        if (frames.isEmpty()) return CalibrationResult.Failure(CalibrationError.NO_BODY, "0 frames")

        // Média de cada ponto (no espaço da câmera, padrão Unity) e da visibilidade.
        val sums = Array(Lm.COUNT) { mutableListOf<Vec3>() }
        val visSum = FloatArray(Lm.COUNT)
        val roots = mutableListOf<Vec3>()
        for (f in frames) {
            val pts = BodySolver.toUnityCamera(f, swapLeftRight)
            for (i in 0 until Lm.COUNT) {
                sums[i] += pts.first[i]
                visSum[i] += pts.second[i]
            }
            BodySolver.estimateRoot(f, swapLeftRight)?.let { roots += it }
        }
        val p = Array(Lm.COUNT) { Vec3.average(sums[it]) }
        val vis = FloatArray(Lm.COUNT) { visSum[it] / frames.size }

        val minVis = KEY_POINTS.minOf { vis[it] }
        if (minVis < 0.5f) {
            return CalibrationResult.Failure(CalibrationError.LOW_VISIBILITY, "visibilidade mínima %.2f".format(minVis))
        }

        val midAnkle = Vec3.mid(p[Lm.LEFT_ANKLE], p[Lm.RIGHT_ANKLE])
        val midShoulder = Vec3.mid(p[Lm.LEFT_SHOULDER], p[Lm.RIGHT_SHOULDER])
        val up = (midShoulder - midAnkle).normalized()
        val right = (p[Lm.RIGHT_HIP] - p[Lm.LEFT_HIP]) + (p[Lm.RIGHT_SHOULDER] - p[Lm.LEFT_SHOULDER])
        val body = Basis.fromUpRight(up, right)
            ?: return CalibrationResult.Failure(CalibrationError.NOT_UPRIGHT, "base degenerada")

        // Em pé? (até 50° de inclinação entre o corpo e o "cima" da câmera)
        val tiltDeg = Math.toDegrees(acos((up dot Vec3.UP).coerceIn(-1f, 1f).toDouble()))
        if (tiltDeg > 50.0) {
            return CalibrationResult.Failure(CalibrationError.NOT_UPRIGHT, "inclinação %.0f°".format(tiltDeg))
        }
        // De frente? A frente da pessoa deve apontar para a câmera (-Z da câmera).
        val forwardCam = body.forward()
        if (forwardCam.z > -0.3f) {
            return CalibrationResult.Failure(CalibrationError.NOT_FACING, "frente.z = %.2f".format(forwardCam.z))
        }

        val midHeel = Vec3.mid(p[Lm.LEFT_HEEL], p[Lm.RIGHT_HEEL])
        val noseHeight = (p[Lm.NOSE] - midHeel) dot up
        val measured = noseHeight / NOSE_HEIGHT_RATIO
        if (measured !in 0.6f..2.6f) {
            return CalibrationResult.Failure(CalibrationError.BAD_HEIGHT, "altura medida %.2f m".format(measured))
        }
        val scale = (userHeightM / measured).coerceIn(0.3f, 3f)

        val cameraToWorld = body.conjugate()
        val origin = if (roots.isNotEmpty()) Vec3.average(roots) else Vec3.ZERO
        val partial = Calibration(cameraToWorld = cameraToWorld, scale = scale, originCam = origin)
        val lowestFoot = GroundPoints.minOf { partial.toWorld(p[it]).y }
        return CalibrationResult.Success(
            partial.copy(
                floorOffset = -lowestFoot,
                measuredHeightM = measured,
                calibrated = true,
                timestampMs = nowMs,
            ),
        )
    }

    private val GroundPoints = intArrayOf(Lm.LEFT_HEEL, Lm.RIGHT_HEEL, Lm.LEFT_FOOT_INDEX, Lm.RIGHT_FOOT_INDEX)
}
