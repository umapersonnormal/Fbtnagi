package com.camfbt.app.math3d

/**
 * Conversão entre o sistema do MediaPipe e o do Unity/VRChat.
 *
 * MediaPipe (world landmarks, imagem SEM espelho): metros, origem no meio dos quadris,
 * +X para a direita da imagem, +Y para BAIXO, +Z para longe da câmera.
 * Esse sistema é de mão direita.
 *
 * Unity/VRChat: metros, +X direita, +Y para CIMA, +Z frente, mão esquerda.
 *
 * Inverter só o Y transforma um no outro (inverter um eixo troca a "mão" do sistema):
 * o resultado é o "espaço da câmera no padrão Unity": +X direita da imagem, +Y cima, +Z para longe da câmera.
 */
object CoordinateConversion {

    /** Ponto do MediaPipe (x, y, z) -> espaço da câmera no padrão Unity. */
    fun mediaPipeToUnity(x: Float, y: Float, z: Float): Vec3 = Vec3(x, -y, z)

    /**
     * Rotação padrão "antes da calibração": supõe a câmera de pé (sem inclinação) e a pessoa de frente para ela.
     * A pessoa olha para a câmera (-Z da câmera); giramos 180° em Y para que a frente dela vire +Z
     * e a direita dela (que aparece à esquerda na imagem, -X) vire +X.
     */
    val DEFAULT_CAMERA_TO_WORLD: Quat = Quat.fromAxisAngle(Vec3.UP, Math.PI.toFloat())
}
