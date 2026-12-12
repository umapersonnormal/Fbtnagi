package com.camfbt.app.math3d

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Testes da matemática 3D: vetores, quaternions, Euler do Unity/VRChat e conversão de coordenadas. */
class Math3dTest {

    private fun assertVec(expected: Vec3, actual: Vec3, eps: Float = 1e-4f) {
        assertTrue("esperado $expected, veio $actual", expected.approxEquals(actual, eps))
    }

    private fun assertSameRotation(a: Quat, b: Quat, epsRad: Float = 1e-3f) {
        assertTrue("rotações diferentes: $a vs $b (ângulo ${a.angleTo(b)})", a.angleTo(b) < epsRad)
    }

    /** Matrizes padrão (vetor coluna) para conferir a ordem de Euler sem depender do código testado. */
    private fun rx(d: Double): Array<DoubleArray> {
        val r = Math.toRadians(d); val c = cos(r); val s = sin(r)
        return arrayOf(doubleArrayOf(1.0, 0.0, 0.0), doubleArrayOf(0.0, c, -s), doubleArrayOf(0.0, s, c))
    }
    private fun ry(d: Double): Array<DoubleArray> {
        val r = Math.toRadians(d); val c = cos(r); val s = sin(r)
        return arrayOf(doubleArrayOf(c, 0.0, s), doubleArrayOf(0.0, 1.0, 0.0), doubleArrayOf(-s, 0.0, c))
    }
    private fun rz(d: Double): Array<DoubleArray> {
        val r = Math.toRadians(d); val c = cos(r); val s = sin(r)
        return arrayOf(doubleArrayOf(c, -s, 0.0), doubleArrayOf(s, c, 0.0), doubleArrayOf(0.0, 0.0, 1.0))
    }
    private fun mul(a: Array<DoubleArray>, b: Array<DoubleArray>) =
        Array(3) { i -> DoubleArray(3) { j -> (0..2).sumOf { k -> a[i][k] * b[k][j] } } }

    @Test
    fun cross_followsUnityConvention() {
        assertVec(Vec3.FORWARD, Vec3.RIGHT cross Vec3.UP) // Vector3.Cross(right, up) = forward
        assertVec(Vec3.RIGHT, Vec3.UP cross Vec3.FORWARD)
    }

    @Test
    fun euler_yaw90_turnsForwardIntoRight() {
        // No Unity: Quaternion.Euler(0, 90, 0) * Vector3.forward = Vector3.right
        assertVec(Vec3.RIGHT, Quat.fromEulerUnityDegrees(0f, 90f, 0f) * Vec3.FORWARD)
        // Quaternion.Euler(90, 0, 0) * forward = down (X positivo inclina a frente para baixo)
        assertVec(Vec3(0f, -1f, 0f), Quat.fromEulerUnityDegrees(90f, 0f, 0f) * Vec3.FORWARD)
        // Quaternion.Euler(0, 0, 90) * right = up
        assertVec(Vec3.UP, Quat.fromEulerUnityDegrees(0f, 0f, 90f) * Vec3.RIGHT)
    }

    /** VRChat: "Euler em graus, aplicados na ordem Z, X, Y" = matriz Ry·Rx·Rz. */
    @Test
    fun euler_orderIsZXY_matchesMatrixProduct() {
        val x = 30.0; val y = 45.0; val z = 60.0
        val m = mul(ry(y), mul(rx(x), rz(z)))
        val q = Quat.fromEulerUnityDegrees(x.toFloat(), y.toFloat(), z.toFloat())
        val qm = q.toMatrix()
        for (i in 0..2) for (j in 0..2) assertEquals("m[$i][$j]", m[i][j], qm[i * 3 + j].toDouble(), 1e-5)
    }

    @Test
    fun euler_roundTripRandom() {
        val rnd = Random(42)
        repeat(2000) {
            val x = rnd.nextFloat() * 178f - 89f
            val y = rnd.nextFloat() * 360f - 180f
            val z = rnd.nextFloat() * 360f - 180f
            val q = Quat.fromEulerUnityDegrees(x, y, z)
            val e = q.toEulerUnityDegrees()
            assertSameRotation(q, Quat.fromEulerUnityDegrees(e.x, e.y, e.z))
            assertEquals(x, e.x, 0.05f)
        }
    }

    @Test
    fun euler_gimbalLockStillSameRotation() {
        val q = Quat.fromEulerUnityDegrees(90f, 30f, 20f)
        val e = q.toEulerUnityDegrees()
        assertSameRotation(q, Quat.fromEulerUnityDegrees(e.x, e.y, e.z), 2e-3f)
    }

    @Test
    fun euler_identityIsZero() {
        assertVec(Vec3.ZERO, Quat.IDENTITY.toEulerUnityDegrees())
    }

    @Test
    fun fromBasis_roundTrip() {
        val rnd = Random(7)
        repeat(500) {
            val q = Quat(rnd.nextFloat() - 0.5f, rnd.nextFloat() - 0.5f, rnd.nextFloat() - 0.5f, rnd.nextFloat() - 0.5f).normalized()
            assertSameRotation(q, Quat.fromBasis(q.right(), q.up(), q.forward()))
        }
    }

    @Test
    fun basis_fromUpRight_orthonormalizes() {
        val q = Basis.fromUpRight(Vec3(0.1f, 1f, 0f), Vec3(1f, 0.3f, 0.1f))!!
        assertTrue(q.up().y > 0.99f)
        assertEquals(0f, q.right() dot q.up(), 1e-5f)
        assertVec(q.right() cross q.up(), q.forward())
        assertTrue(Basis.fromUpRight(Vec3.UP, Vec3.UP) == null)
    }

    @Test
    fun slerp_endpointsAndMiddle() {
        val a = Quat.IDENTITY
        val b = Quat.fromEulerUnityDegrees(0f, 90f, 0f)
        assertSameRotation(a, Quat.slerp(a, b, 0f))
        assertSameRotation(b, Quat.slerp(a, b, 1f))
        assertSameRotation(Quat.fromEulerUnityDegrees(0f, 45f, 0f), Quat.slerp(a, b, 0.5f))
        // Caminho curto mesmo com sinal trocado
        val bNeg = Quat(-b.x, -b.y, -b.z, -b.w)
        assertSameRotation(Quat.fromEulerUnityDegrees(0f, 45f, 0f), Quat.slerp(a, bNeg, 0.5f))
    }

    @Test
    fun rotateVector_matchesMatrix() {
        val q = Quat.fromEulerUnityDegrees(10f, 20f, 30f)
        val v = Vec3(0.3f, -0.7f, 1.2f)
        val m = q.toMatrix()
        val expected = Vec3(
            m[0] * v.x + m[1] * v.y + m[2] * v.z,
            m[3] * v.x + m[4] * v.y + m[5] * v.z,
            m[6] * v.x + m[7] * v.y + m[8] * v.z,
        )
        assertVec(expected, q * v)
        assertVec(v, q.conjugate() * (q * v))
    }

    @Test
    fun wrapDegrees() {
        assertEquals(-170f, Quat.wrapDegrees(190f), 1e-4f)
        assertEquals(180f, Quat.wrapDegrees(-180f), 1e-4f)
        assertEquals(10f, Quat.wrapDegrees(370f), 1e-4f)
    }

    /** MediaPipe (Y para baixo) -> Unity (Y para cima): só o Y muda de sinal. */
    @Test
    fun mediaPipeToUnity_flipsY() {
        assertVec(Vec3(0.1f, 0.5f, 0.2f), CoordinateConversion.mediaPipeToUnity(0.1f, -0.5f, 0.2f))
    }

    /** Sem calibrar: pessoa de frente para a câmera -> a frente dela vira +Z e a direita dela vira +X. */
    @Test
    fun defaultCameraToWorld_personFacingCamera() {
        val r = CoordinateConversion.DEFAULT_CAMERA_TO_WORLD
        // A pessoa olha para a câmera: -Z no espaço da câmera.
        assertVec(Vec3.FORWARD, r * Vec3(0f, 0f, -1f))
        // A direita da pessoa aparece à ESQUERDA da imagem (-X).
        assertVec(Vec3.RIGHT, r * Vec3(-1f, 0f, 0f))
        assertVec(Vec3.UP, r * Vec3.UP)
    }

    @Test
    fun vec3_basics() {
        assertEquals(5f, Vec3(3f, 4f, 0f).length(), 1e-6f)
        assertVec(Vec3(1.5f, 2f, 2.5f), Vec3.mid(Vec3(1f, 1f, 1f), Vec3(2f, 3f, 4f)))
        assertVec(Vec3(2f, 0f, 0f), Vec3.average(listOf(Vec3(1f, 0f, 0f), Vec3(3f, 0f, 0f))))
        assertTrue(abs(Vec3.ZERO.normalized(Vec3.UP).y - 1f) < 1e-6f)
    }
}
