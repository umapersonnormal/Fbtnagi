package com.camfbt.app.math3d

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Quaternion de rotação (x, y, z, w), mesma convenção do Unity:
 * girar um vetor v é q * v * q⁻¹ e as matrizes são as padrão (vetor coluna).
 *
 * Guardamos rotações sempre como quaternion (sem "gimbal lock") e só convertemos
 * para ângulos de Euler na hora de enviar ao VRChat.
 */
data class Quat(val x: Float, val y: Float, val z: Float, val w: Float) {

    /** Composição: primeiro aplica [o], depois este. */
    operator fun times(o: Quat) = Quat(
        w * o.x + x * o.w + y * o.z - z * o.y,
        w * o.y - x * o.z + y * o.w + z * o.x,
        w * o.z + x * o.y - y * o.x + z * o.w,
        w * o.w - x * o.x - y * o.y - z * o.z,
    )

    /** Gira o vetor [v]. */
    operator fun times(v: Vec3): Vec3 {
        // v' = v + 2w(q×v) + 2(q×(q×v)), forma rápida do produto q v q*
        val qv = Vec3(x, y, z)
        val t = (qv cross v) * 2f
        return v + t * w + (qv cross t)
    }

    fun conjugate() = Quat(-x, -y, -z, w)

    /** Inversa (para quaternion unitário é igual ao conjugado). */
    fun inverse(): Quat {
        val n = x * x + y * y + z * z + w * w
        return if (n < 1e-12f) IDENTITY else Quat(-x / n, -y / n, -z / n, w / n)
    }

    fun dot(o: Quat): Float = x * o.x + y * o.y + z * o.z + w * o.w

    fun normalized(): Quat {
        val n = sqrt(x * x + y * y + z * z + w * w)
        return if (n < 1e-9f) IDENTITY else Quat(x / n, y / n, z / n, w / n)
    }

    fun isFinite(): Boolean = x.isFinite() && y.isFinite() && z.isFinite() && w.isFinite()

    /** Ângulo (radianos) entre esta rotação e [o]. */
    fun angleTo(o: Quat): Float {
        val d = abs(dot(o)).coerceAtMost(1f)
        return 2f * acos(d)
    }

    /** Eixos locais girados: direita (X), cima (Y), frente (Z). */
    fun right(): Vec3 = this * Vec3.RIGHT
    fun up(): Vec3 = this * Vec3.UP
    fun forward(): Vec3 = this * Vec3.FORWARD

    /** Matriz 3x3 (linha por linha) equivalente. */
    fun toMatrix(): FloatArray {
        val xx = x * x; val yy = y * y; val zz = z * z
        val xy = x * y; val xz = x * z; val yz = y * z
        val wx = w * x; val wy = w * y; val wz = w * z
        return floatArrayOf(
            1 - 2 * (yy + zz), 2 * (xy - wz), 2 * (xz + wy),
            2 * (xy + wz), 1 - 2 * (xx + zz), 2 * (yz - wx),
            2 * (xz - wy), 2 * (yz + wx), 1 - 2 * (xx + yy),
        )
    }

    /**
     * Ângulos de Euler em GRAUS no formato do VRChat/Unity: (x, y, z) tais que a rotação é
     * aplicada na ordem Z, depois X, depois Y (R = Ry · Rx · Rz). Cada ângulo fica em (-180, 180].
     */
    fun toEulerUnityDegrees(): Vec3 {
        val m = normalized().toMatrix()
        val m02 = m[2]; val m10 = m[3]; val m11 = m[4]; val m12 = m[5]
        val m00 = m[0]; val m20 = m[6]; val m22 = m[8]
        val sx = (-m12).coerceIn(-1f, 1f)
        val ex = asin(sx)
        val ey: Float
        val ez: Float
        if (abs(sx) < 0.99999f) {
            ey = atan2(m02, m22)
            ez = atan2(m10, m11)
        } else {
            // Trava de cardan (X = ±90°): Z fica 0 e Y absorve o giro.
            ey = atan2(-m20, m00)
            ez = 0f
        }
        return Vec3(wrapDegrees(Math.toDegrees(ex.toDouble()).toFloat()), wrapDegrees(Math.toDegrees(ey.toDouble()).toFloat()), wrapDegrees(Math.toDegrees(ez.toDouble()).toFloat()))
    }

    override fun toString(): String =
        String.format(java.util.Locale.US, "Quat(%.4f, %.4f, %.4f, %.4f)", x, y, z, w)

    companion object {
        val IDENTITY = Quat(0f, 0f, 0f, 1f)

        /** Rotação de [angleRad] radianos em torno do [axis]. */
        fun fromAxisAngle(axis: Vec3, angleRad: Float): Quat {
            val a = axis.normalized(Vec3.UP)
            val s = sin(angleRad / 2)
            return Quat(a.x * s, a.y * s, a.z * s, cos(angleRad / 2))
        }

        /** Mesmo que Quaternion.Euler(x, y, z) do Unity (graus; ordem Z, X, Y). */
        fun fromEulerUnityDegrees(xDeg: Float, yDeg: Float, zDeg: Float): Quat {
            val qx = fromAxisAngle(Vec3.RIGHT, Math.toRadians(xDeg.toDouble()).toFloat())
            val qy = fromAxisAngle(Vec3.UP, Math.toRadians(yDeg.toDouble()).toFloat())
            val qz = fromAxisAngle(Vec3.FORWARD, Math.toRadians(zDeg.toDouble()).toFloat())
            return (qy * qx * qz).normalized()
        }

        /**
         * Rotação que leva os eixos padrão para a base ortonormal dada:
         * X -> [right], Y -> [up], Z -> [forward]. A base precisa ser ortonormal e com forward = right × up.
         */
        fun fromBasis(right: Vec3, up: Vec3, forward: Vec3): Quat {
            // Colunas da matriz: right, up, forward.
            val m00 = right.x; val m01 = up.x; val m02 = forward.x
            val m10 = right.y; val m11 = up.y; val m12 = forward.y
            val m20 = right.z; val m21 = up.z; val m22 = forward.z
            val trace = m00 + m11 + m22
            val q = if (trace > 0f) {
                val s = sqrt(trace + 1f) * 2f
                Quat((m21 - m12) / s, (m02 - m20) / s, (m10 - m01) / s, 0.25f * s)
            } else if (m00 > m11 && m00 > m22) {
                val s = sqrt(1f + m00 - m11 - m22) * 2f
                Quat(0.25f * s, (m01 + m10) / s, (m02 + m20) / s, (m21 - m12) / s)
            } else if (m11 > m22) {
                val s = sqrt(1f + m11 - m00 - m22) * 2f
                Quat((m01 + m10) / s, 0.25f * s, (m12 + m21) / s, (m02 - m20) / s)
            } else {
                val s = sqrt(1f + m22 - m00 - m11) * 2f
                Quat((m02 + m20) / s, (m12 + m21) / s, 0.25f * s, (m10 - m01) / s)
            }
            return q.normalized()
        }

        /**
         * Interpolação esférica (slerp) de [a] até [b]: t=0 dá [a], t=1 dá [b].
         * Sempre pelo caminho mais curto.
         */
        fun slerp(a: Quat, b: Quat, t: Float): Quat {
            var bb = b
            var d = a.dot(b)
            if (d < 0f) {
                bb = Quat(-b.x, -b.y, -b.z, -b.w)
                d = -d
            }
            if (d > 0.9995f) {
                // Muito próximos: interpolação linear normalizada é estável.
                return Quat(
                    a.x + (bb.x - a.x) * t,
                    a.y + (bb.y - a.y) * t,
                    a.z + (bb.z - a.z) * t,
                    a.w + (bb.w - a.w) * t,
                ).normalized()
            }
            val theta0 = acos(d)
            val theta = theta0 * t
            val sinTheta0 = sin(theta0)
            val s0 = cos(theta) - d * sin(theta) / sinTheta0
            val s1 = sin(theta) / sinTheta0
            return Quat(
                a.x * s0 + bb.x * s1,
                a.y * s0 + bb.y * s1,
                a.z * s0 + bb.z * s1,
                a.w * s0 + bb.w * s1,
            ).normalized()
        }

        /** Coloca um ângulo em (-180, 180]. */
        fun wrapDegrees(deg: Float): Float {
            var d = deg % 360f
            if (d > 180f) d -= 360f
            if (d <= -180f) d += 360f
            return d
        }
    }
}
