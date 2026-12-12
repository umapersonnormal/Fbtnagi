package com.camfbt.app.math3d

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Vetor 3D imutável (metros, quando é posição).
 * No espaço do VRChat/Unity: +X direita, +Y cima, +Z frente (mão esquerda).
 */
data class Vec3(val x: Float, val y: Float, val z: Float) {

    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(s: Float) = Vec3(x * s, y * s, z * s)
    operator fun div(s: Float) = Vec3(x / s, y / s, z / s)
    operator fun unaryMinus() = Vec3(-x, -y, -z)

    infix fun dot(o: Vec3): Float = x * o.x + y * o.y + z * o.z

    /** Produto vetorial com a fórmula padrão (a mesma que o Unity usa em Vector3.Cross). */
    infix fun cross(o: Vec3) = Vec3(
        y * o.z - z * o.y,
        z * o.x - x * o.z,
        x * o.y - y * o.x,
    )

    fun length(): Float = sqrt(x * x + y * y + z * z)
    fun lengthSquared(): Float = x * x + y * y + z * z

    /** Mesmo sentido, comprimento 1. Se o vetor for quase zero, devolve [fallback]. */
    fun normalized(fallback: Vec3 = ZERO): Vec3 {
        val l = length()
        return if (l < 1e-6f) fallback else this / l
    }

    fun distanceTo(o: Vec3): Float = (this - o).length()

    /** Só a parte horizontal (Y = 0). */
    fun horizontal(): Vec3 = Vec3(x, 0f, z)

    fun isFinite(): Boolean = x.isFinite() && y.isFinite() && z.isFinite()

    fun approxEquals(o: Vec3, eps: Float = 1e-4f): Boolean =
        abs(x - o.x) <= eps && abs(y - o.y) <= eps && abs(z - o.z) <= eps

    override fun toString(): String = String.format(java.util.Locale.US, "(%.3f, %.3f, %.3f)", x, y, z)

    companion object {
        val ZERO = Vec3(0f, 0f, 0f)
        val RIGHT = Vec3(1f, 0f, 0f)
        val UP = Vec3(0f, 1f, 0f)
        val FORWARD = Vec3(0f, 0f, 1f)

        /** Interpolação linear: t=0 dá [a], t=1 dá [b]. */
        fun lerp(a: Vec3, b: Vec3, t: Float) = Vec3(
            a.x + (b.x - a.x) * t,
            a.y + (b.y - a.y) * t,
            a.z + (b.z - a.z) * t,
        )

        fun mid(a: Vec3, b: Vec3) = lerp(a, b, 0.5f)

        /** Média de uma lista de vetores. */
        fun average(list: List<Vec3>): Vec3 {
            if (list.isEmpty()) return ZERO
            var sx = 0.0
            var sy = 0.0
            var sz = 0.0
            for (v in list) {
                sx += v.x; sy += v.y; sz += v.z
            }
            val n = list.size
            return Vec3((sx / n).toFloat(), (sy / n).toFloat(), (sz / n).toFloat())
        }
    }
}
