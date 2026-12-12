package com.camfbt.app.trackers

import com.camfbt.app.math3d.Vec3
import com.camfbt.app.pose.Lm

/**
 * "Anti-afundar": mantém o corpo apoiado no chão (y = 0).
 *
 * 1. O pé mais baixo (calcanhar ou ponta) é colocado exatamente no chão. Por isso, ao agachar ou
 *    sentar, quem desce é o QUADRIL (como na vida real) e o avatar não afunda nem flutua.
 * 2. Contato do pé: um pé baixo (< [CONTACT_HEIGHT]) e quase parado (< [CONTACT_SPEED]) é "travado":
 *    fica exatamente no chão e não escorrega enquanto se mexer menos de [SLIDE_TOLERANCE].
 * 3. Nenhum ponto fica abaixo do chão.
 *
 * Limitação honesta: pulos não aparecem (os dois pés no ar parecem "pés encolhidos").
 */
class GroundLock {

    private val anchors = arrayOfNulls<Vec3>(2)
    private val prevCenter = arrayOfNulls<Vec3>(2)

    /** Contato atual de cada pé: [0] esquerdo, [1] direito. */
    val contact = BooleanArray(2)

    fun reset() {
        anchors.fill(null)
        prevCenter.fill(null)
        contact.fill(false)
    }

    /**
     * Aplica as regras acima nos [joints] (espaço do VRChat, 33 pontos), alterando o array.
     * @param dt segundos desde o frame anterior.
     */
    fun apply(joints: Array<Vec3>, dt: Float) {
        // 1. Pé mais baixo no chão.
        val lowest = FOOT_POINTS.minOf { joints[it].y }
        val shift = -lowest
        for (i in joints.indices) joints[i] = Vec3(joints[i].x, joints[i].y + shift, joints[i].z)

        // 2. Contato e trava de cada pé.
        for (side in 0..1) {
            val pts = if (side == 0) LEFT_FOOT else RIGHT_FOOT
            val bottom = pts.minOf { joints[it].y }
            val center = Vec3.average(pts.map { joints[it] }).horizontal()
            val prev = prevCenter[side]
            val speed = if (prev != null) center.distanceTo(prev) / dt.coerceAtLeast(1e-3f) else 0f
            prevCenter[side] = center
            val inContact = bottom < CONTACT_HEIGHT && speed < CONTACT_SPEED
            contact[side] = inContact
            if (inContact) {
                var anchor = anchors[side]
                if (anchor == null || anchor.distanceTo(center) > SLIDE_TOLERANCE) {
                    anchor = center
                    anchors[side] = anchor
                }
                val offset = Vec3(anchor.x - center.x, -bottom, anchor.z - center.z)
                for (i in pts) joints[i] = joints[i] + offset
            } else {
                anchors[side] = null
            }
        }

        // 3. Nada abaixo do chão.
        for (i in joints.indices) if (joints[i].y < 0f) joints[i] = Vec3(joints[i].x, 0f, joints[i].z)
    }

    companion object {
        const val CONTACT_HEIGHT = 0.05f
        const val CONTACT_SPEED = 0.4f
        const val SLIDE_TOLERANCE = 0.04f

        val LEFT_FOOT = intArrayOf(Lm.LEFT_ANKLE, Lm.LEFT_HEEL, Lm.LEFT_FOOT_INDEX)
        val RIGHT_FOOT = intArrayOf(Lm.RIGHT_ANKLE, Lm.RIGHT_HEEL, Lm.RIGHT_FOOT_INDEX)
        val FOOT_POINTS = intArrayOf(Lm.LEFT_HEEL, Lm.LEFT_FOOT_INDEX, Lm.RIGHT_HEEL, Lm.RIGHT_FOOT_INDEX)
    }
}
