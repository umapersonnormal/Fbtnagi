package com.camfbt.app.pose

import com.camfbt.app.math3d.Vec3

/**
 * Índices dos 33 pontos do corpo do MediaPipe Pose (numeração oficial).
 * "Esquerda" e "direita" são do ponto de vista da PESSOA, não da imagem.
 */
object Lm {
    const val NOSE = 0
    const val LEFT_EYE = 2
    const val RIGHT_EYE = 5
    const val LEFT_EAR = 7
    const val RIGHT_EAR = 8
    const val LEFT_SHOULDER = 11
    const val RIGHT_SHOULDER = 12
    const val LEFT_ELBOW = 13
    const val RIGHT_ELBOW = 14
    const val LEFT_WRIST = 15
    const val RIGHT_WRIST = 16
    const val LEFT_HIP = 23
    const val RIGHT_HIP = 24
    const val LEFT_KNEE = 25
    const val RIGHT_KNEE = 26
    const val LEFT_ANKLE = 27
    const val RIGHT_ANKLE = 28
    const val LEFT_HEEL = 29
    const val RIGHT_HEEL = 30
    const val LEFT_FOOT_INDEX = 31
    const val RIGHT_FOOT_INDEX = 32
    const val COUNT = 33

    /** Pares esquerda/direita (para o recurso "inverter esquerda/direita"). */
    private val MIRROR = IntArray(COUNT) { it }.also { m ->
        val pairs = listOf(
            1 to 4, 2 to 5, 3 to 6, 7 to 8, 9 to 10, 11 to 12, 13 to 14, 15 to 16, 17 to 18,
            19 to 20, 21 to 22, 23 to 24, 25 to 26, 27 to 28, 29 to 30, 31 to 32,
        )
        for ((a, b) in pairs) {
            m[a] = b; m[b] = a
        }
    }

    /** Índice do ponto "espelho" (esquerdo <-> direito). */
    fun mirror(i: Int): Int = MIRROR[i]

    /** true se o ponto é do lado esquerdo da pessoa. */
    fun isLeft(i: Int): Boolean = i in setOf(1, 2, 3, 7, 9, 11, 13, 15, 17, 19, 21, 23, 25, 27, 29, 31)

    /** true se o ponto é do lado direito da pessoa. */
    fun isRight(i: Int): Boolean = i != 0 && mirror(i) != i && !isLeft(i)

    /** Ligações do esqueleto para desenhar (ossos). */
    val BONES: List<Pair<Int, Int>> = listOf(
        LEFT_SHOULDER to RIGHT_SHOULDER, LEFT_HIP to RIGHT_HIP,
        LEFT_SHOULDER to LEFT_HIP, RIGHT_SHOULDER to RIGHT_HIP,
        LEFT_SHOULDER to LEFT_ELBOW, LEFT_ELBOW to LEFT_WRIST,
        RIGHT_SHOULDER to RIGHT_ELBOW, RIGHT_ELBOW to RIGHT_WRIST,
        LEFT_HIP to LEFT_KNEE, LEFT_KNEE to LEFT_ANKLE, LEFT_ANKLE to LEFT_HEEL,
        LEFT_HEEL to LEFT_FOOT_INDEX, LEFT_ANKLE to LEFT_FOOT_INDEX,
        RIGHT_HIP to RIGHT_KNEE, RIGHT_KNEE to RIGHT_ANKLE, RIGHT_ANKLE to RIGHT_HEEL,
        RIGHT_HEEL to RIGHT_FOOT_INDEX, RIGHT_ANKLE to RIGHT_FOOT_INDEX,
        NOSE to LEFT_EYE, NOSE to RIGHT_EYE, LEFT_EYE to LEFT_EAR, RIGHT_EYE to RIGHT_EAR,
    )
}

/**
 * Resultado da detecção de pose para UM frame.
 *
 * @property captureNanos momento da captura (base System.nanoTime).
 * @property world pontos 3D do MediaPipe (metros, origem nos quadris, Y para baixo, Z para longe da câmera).
 * @property image pontos 2D normalizados (0..1) na imagem em pé e SEM espelho.
 * @property visibility chance (0..1) de cada ponto estar visível.
 * @property imageWidth largura da imagem analisada, em pixels.
 * @property imageHeight altura da imagem analisada, em pixels.
 * @property focalPx distância focal da câmera em pixels (para estimar deslocamento).
 * @property inferenceMs tempo que a IA levou neste frame.
 */
class PoseFrame(
    val captureNanos: Long,
    val world: Array<Vec3>,
    val image: Array<Vec3>,
    val visibility: FloatArray,
    val imageWidth: Int,
    val imageHeight: Int,
    val focalPx: Float,
    val inferenceMs: Float = 0f,
) {
    init {
        require(world.size == Lm.COUNT && image.size == Lm.COUNT && visibility.size == Lm.COUNT) {
            "PoseFrame precisa de ${Lm.COUNT} pontos"
        }
    }
}
