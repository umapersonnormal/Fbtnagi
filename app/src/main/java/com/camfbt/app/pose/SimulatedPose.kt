package com.camfbt.app.pose

import com.camfbt.app.math3d.Quat
import com.camfbt.app.math3d.Vec3
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/** Tipo de movimento do modo simulação. */
enum class SimMotion { STAND, SQUAT, MARCH, MIXED }

/**
 * Gera um corpo falso, no MESMO formato que o MediaPipe entrega (world landmarks com Y para baixo,
 * Z para longe da câmera, origem nos quadris), de uma pessoa de frente para a câmera.
 *
 * Serve para testar trackers, filtros, calibração, OSC e o VRChat sem câmera e sem se mexer.
 * Também é usado nos testes automáticos.
 */
object SimulatedPose {

    /** Distância simulada da câmera até o quadril (m). */
    const val CAMERA_DISTANCE = 2.5f

    /** Distância focal simulada (pixels) e tamanho da imagem simulada (retrato). */
    const val FOCAL_PX = 560f
    const val IMAGE_W = 480
    const val IMAGE_H = 640

    private const val THIGH = 0.43f
    private const val SHIN = 0.42f
    private const val LEG = THIGH + SHIN

    /** Estado do corpo num instante. */
    data class BodyState(
        val squat: Float = 0f, // quanto o quadril desceu (m)
        val leftKneeLift: Float = 0f, // ângulo da coxa esquerda para frente (rad)
        val rightKneeLift: Float = 0f,
        val sway: Float = 0f, // balanço lateral (m)
    )

    /** Estado do corpo no tempo [t] (segundos) para o movimento [motion]. */
    fun stateAt(t: Double, motion: SimMotion): BodyState = when (motion) {
        SimMotion.STAND -> BodyState(sway = (0.01 * sin(2 * PI * 0.3 * t)).toFloat())
        SimMotion.SQUAT -> {
            val phase = (1 - cos(2 * PI * t / 3.0)) / 2 // 0..1..0 a cada 3 s
            BodyState(squat = (0.35 * phase).toFloat())
        }
        SimMotion.MARCH -> {
            val s = sin(2 * PI * 0.8 * t)
            BodyState(
                leftKneeLift = (max(0.0, s) * 1.1).toFloat(),
                rightKneeLift = (max(0.0, -s) * 1.1).toFloat(),
            )
        }
        SimMotion.MIXED -> {
            val cycle = t % 16.0
            when {
                cycle < 4 -> stateAt(t, SimMotion.STAND)
                cycle < 10 -> stateAt(cycle - 4, SimMotion.SQUAT)
                else -> stateAt(cycle - 10, SimMotion.MARCH)
            }
        }
    }

    /**
     * Gera o frame do MediaPipe para o [state].
     * @param cameraTilt rotação extra aplicada como se a câmera estivesse inclinada/girada
     *                   (no sistema do MediaPipe). Usado nos testes de calibração.
     */
    fun frame(
        state: BodyState,
        captureNanos: Long,
        cameraTilt: Quat = Quat.IDENTITY,
        visibility: Float = 0.95f,
    ): PoseFrame {
        val p = arrayOfNulls<Vec3>(Lm.COUNT)
        val sq = state.squat.coerceIn(0f, 0.6f)

        // Tronco: inclina para frente (para a câmera = -Z) ao agachar.
        val lean = sq * 1.3f
        fun torso(x: Float, height: Float, z: Float) =
            Vec3(x + state.sway, -height * cos(lean) , z - height * sin(lean))

        p[Lm.LEFT_HIP] = Vec3(0.10f + state.sway, 0f, 0f)
        p[Lm.RIGHT_HIP] = Vec3(-0.10f + state.sway, 0f, 0f)
        p[Lm.LEFT_SHOULDER] = torso(0.19f, 0.50f, 0f)
        p[Lm.RIGHT_SHOULDER] = torso(-0.19f, 0.50f, 0f)
        p[Lm.NOSE] = torso(0f, 0.66f, -0.09f)
        p[1] = torso(0.02f, 0.69f, -0.07f)
        p[Lm.LEFT_EYE] = torso(0.035f, 0.69f, -0.07f)
        p[3] = torso(0.05f, 0.69f, -0.06f)
        p[4] = torso(-0.02f, 0.69f, -0.07f)
        p[Lm.RIGHT_EYE] = torso(-0.035f, 0.69f, -0.07f)
        p[6] = torso(-0.05f, 0.69f, -0.06f)
        p[Lm.LEFT_EAR] = torso(0.075f, 0.67f, 0f)
        p[Lm.RIGHT_EAR] = torso(-0.075f, 0.67f, 0f)
        p[9] = torso(0.025f, 0.62f, -0.08f)
        p[10] = torso(-0.025f, 0.62f, -0.08f)

        // Braços em "A" (relativos ao ombro).
        for (side in listOf(1f, -1f)) {
            val shoulder = if (side > 0) p[Lm.LEFT_SHOULDER]!! else p[Lm.RIGHT_SHOULDER]!!
            val elbow = shoulder + Vec3(0.07f * side, 0.26f, 0.02f)
            val wrist = elbow + Vec3(0.04f * side, 0.25f, -0.02f)
            if (side > 0) {
                p[Lm.LEFT_ELBOW] = elbow; p[Lm.LEFT_WRIST] = wrist
                p[17] = wrist + Vec3(0.01f, 0.06f, 0f); p[19] = wrist + Vec3(0f, 0.07f, -0.01f); p[21] = wrist + Vec3(-0.02f, 0.04f, -0.02f)
            } else {
                p[Lm.RIGHT_ELBOW] = elbow; p[Lm.RIGHT_WRIST] = wrist
                p[18] = wrist + Vec3(-0.01f, 0.06f, 0f); p[20] = wrist + Vec3(0f, 0.07f, -0.01f); p[22] = wrist + Vec3(0.02f, 0.04f, -0.02f)
            }
        }

        // Pernas.
        for (side in listOf(1f, -1f)) {
            val left = side > 0
            val hip = if (left) p[Lm.LEFT_HIP]!! else p[Lm.RIGHT_HIP]!!
            val lift = if (left) state.leftKneeLift else state.rightKneeLift
            val knee: Vec3
            val ankle: Vec3
            if (lift > 0.01f) {
                // Coxa sobe para frente; canela fica na vertical.
                knee = hip + Vec3(0f, THIGH * cos(lift), -THIGH * sin(lift))
                ankle = knee + Vec3(0f, SHIN, 0.02f)
            } else {
                // Pé plantado: o "chão" sobe em relação ao quadril quando agacha. IK de 2 segmentos.
                val d = (LEG - sq).coerceIn(0.3f, LEG)
                val yk = (THIGH * THIGH - SHIN * SHIN + d * d) / (2 * d)
                val zk = -sqrt(max(0f, THIGH * THIGH - yk * yk))
                knee = hip + Vec3(0f, yk, zk)
                ankle = hip + Vec3(0f, d, 0f)
            }
            val heel = ankle + Vec3(0f, 0.06f, 0.05f)
            val toe = ankle + Vec3(0.01f * side, 0.07f, -0.14f)
            if (left) {
                p[Lm.LEFT_KNEE] = knee; p[Lm.LEFT_ANKLE] = ankle; p[Lm.LEFT_HEEL] = heel; p[Lm.LEFT_FOOT_INDEX] = toe
            } else {
                p[Lm.RIGHT_KNEE] = knee; p[Lm.RIGHT_ANKLE] = ankle; p[Lm.RIGHT_HEEL] = heel; p[Lm.RIGHT_FOOT_INDEX] = toe
            }
        }

        val world = Array(Lm.COUNT) { i -> cameraTilt * p[i]!! }

        // Projeção 2D: o quadril desce na imagem quando agacha (o MediaPipe 2D mostra isso).
        val root = Vec3(0f, sq, CAMERA_DISTANCE)
        val image = Array(Lm.COUNT) { i ->
            val c = world[i] + cameraTilt * Vec3(0f, sq, 0f) + Vec3(0f, 0f, root.z)
            val u = IMAGE_W / 2f + FOCAL_PX * c.x / c.z
            val v = IMAGE_H / 2f + FOCAL_PX * c.y / c.z
            Vec3(u / IMAGE_W, v / IMAGE_H, world[i].z)
        }
        val vis = FloatArray(Lm.COUNT) { visibility }
        return PoseFrame(captureNanos, world, image, vis, IMAGE_W, IMAGE_H, FOCAL_PX, inferenceMs = 0f)
    }

    /** Atalho: frame do movimento [motion] no tempo [t]. */
    fun frameAt(t: Double, motion: SimMotion, captureNanos: Long): PoseFrame =
        frame(stateAt(t, motion), captureNanos)
}
