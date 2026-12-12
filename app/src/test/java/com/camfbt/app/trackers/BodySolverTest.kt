package com.camfbt.app.trackers

import com.camfbt.app.calibration.Calibration
import com.camfbt.app.calibration.CalibrationError
import com.camfbt.app.calibration.CalibrationResult
import com.camfbt.app.calibration.Calibrator
import com.camfbt.app.config.FilterSettings
import com.camfbt.app.math3d.Quat
import com.camfbt.app.math3d.Vec3
import com.camfbt.app.pose.Lm
import com.camfbt.app.pose.PoseFrame
import com.camfbt.app.pose.SimMotion
import com.camfbt.app.pose.SimulatedPose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** Testes do cálculo dos trackers, do anti-afundar e da calibração, usando o corpo simulado. */
class BodySolverTest {

    private val dt = 1f / 30f
    private val cfg = SolverConfig()

    private fun stand(t: Long = 0L, tilt: Quat = Quat.IDENTITY) =
        SimulatedPose.frame(SimulatedPose.BodyState(), t, tilt)

    private fun solveOnce(frame: PoseFrame, cal: Calibration = Calibration.DEFAULT, c: SolverConfig = cfg) =
        BodySolver().solve(frame, cal, c, dt)

    private fun angleDeg(a: Vec3, b: Vec3) =
        Math.toDegrees(kotlin.math.acos((a.normalized() dot b.normalized()).coerceIn(-1f, 1f).toDouble()))

    @Test
    fun standing_hipFacesForwardAndUp() {
        val body = solveOnce(stand())
        val hip = body.trackers.getValue(TrackerId.HIP)
        val e = hip.rotation.toEulerUnityDegrees()
        assertTrue("quadril deveria estar sem rotação, veio $e", abs(e.x) < 5f && abs(e.y) < 5f && abs(e.z) < 5f)
        assertTrue("quadril a ~0,9 m do chão, veio ${hip.position.y}", hip.position.y in 0.8f..1.0f)
    }

    /** O teste mais importante para o usuário: esquerda é esquerda. */
    @Test
    fun standing_leftFootIsOnTheLeft() {
        val body = solveOnce(stand())
        val l = body.trackers.getValue(TrackerId.LEFT_FOOT).position
        val r = body.trackers.getValue(TrackerId.RIGHT_FOOT).position
        // VRChat/Unity: +X é a direita da pessoa (olhando para +Z).
        assertTrue("pé esquerdo deveria ter X < 0, veio $l", l.x < -0.05f)
        assertTrue("pé direito deveria ter X > 0, veio $r", r.x > 0.05f)
        // E o pé aponta para frente (+Z): yaw perto de 0
        val footYaw = body.trackers.getValue(TrackerId.LEFT_FOOT).rotation.toEulerUnityDegrees().y
        assertTrue("pé deveria apontar para frente, yaw $footYaw", abs(footYaw) < 15f)
    }

    @Test
    fun swapLeftRight_invertsSides() {
        val body = solveOnce(stand(), c = cfg.copy(swapLeftRight = true))
        assertTrue(body.trackers.getValue(TrackerId.LEFT_FOOT).position.x > 0.05f)
    }

    @Test
    fun feetOnFloor_neverBelow() {
        val solver = BodySolver()
        for (i in 0 until 16 * 30) {
            val f = SimulatedPose.frameAt(i / 30.0, SimMotion.MIXED, i * 33_333_333L)
            val body = solver.solve(f, Calibration.DEFAULT, cfg, dt)
            body.joints.forEach { assertTrue("ponto abaixo do chão: $it", it.y >= 0f) }
            body.trackers.values.forEach { assertTrue(it.position.y >= 0f) }
            val lowest = GroundLock.FOOT_POINTS.minOf { body.joints[it].y }
            assertEquals("o pé mais baixo deve tocar o chão", 0f, lowest, 0.02f)
        }
    }

    /** Agachar: o quadril desce (o avatar não "afunda" os pés nem flutua). */
    @Test
    fun squat_hipGoesDown_feetStayOnFloor() {
        val standing = solveOnce(stand())
        val squat = solveOnce(SimulatedPose.frame(SimulatedPose.BodyState(squat = 0.3f), 0L))
        val dy = standing.trackers.getValue(TrackerId.HIP).position.y - squat.trackers.getValue(TrackerId.HIP).position.y
        assertTrue("quadril deveria descer ~0,3 m, desceu $dy", dy in 0.2f..0.4f)
        val feetY = squat.trackers.getValue(TrackerId.LEFT_FOOT).position.y
        assertTrue("pé deveria continuar perto do chão, y=$feetY", feetY < 0.12f)
    }

    /** Levantar a perna ESQUERDA sobe o joelho e o pé ESQUERDOS (o direito fica no chão). */
    @Test
    fun liftLeftKnee_leftSideGoesUp() {
        val body = solveOnce(SimulatedPose.frame(SimulatedPose.BodyState(leftKneeLift = 1.0f), 0L))
        val lk = body.trackers.getValue(TrackerId.LEFT_KNEE).position
        val rk = body.trackers.getValue(TrackerId.RIGHT_KNEE).position
        val lf = body.trackers.getValue(TrackerId.LEFT_FOOT).position
        val rf = body.trackers.getValue(TrackerId.RIGHT_FOOT).position
        assertTrue("joelho esquerdo ($lk) acima do direito ($rk)", lk.y > rk.y + 0.15f)
        assertTrue("pé esquerdo ($lf) acima do direito ($rf)", lf.y > rf.y + 0.15f)
        assertTrue("joelho levantado vai para frente (+Z)", lk.z > rk.z + 0.15f)
    }

    @Test
    fun lowVisibility_holdsLastGoodPoint() {
        val solver = BodySolver()
        val good = stand()
        val first = solver.solve(good, Calibration.DEFAULT, cfg, dt)
        // Tornozelo esquerdo "some" e o MediaPipe chuta um lugar absurdo
        val world = good.world.copyOf()
        world[Lm.LEFT_ANKLE] = Vec3(5f, 5f, 5f)
        val vis = good.visibility.copyOf()
        vis[Lm.LEFT_ANKLE] = 0.1f
        val bad = PoseFrame(1L, world, good.image, vis, good.imageWidth, good.imageHeight, good.focalPx)
        val second = solver.solve(bad, Calibration.DEFAULT, cfg, dt)
        assertTrue(first.joints[Lm.LEFT_ANKLE].approxEquals(second.joints[Lm.LEFT_ANKLE], 0.02f))
        assertTrue("confiança deve cair", second.confidence[Lm.LEFT_ANKLE] < first.confidence[Lm.LEFT_ANKLE])
    }

    @Test
    fun rootMotion_estimatesDistanceFromImage() {
        val root = BodySolver.estimateRoot(stand(), false)!!
        assertEquals(SimulatedPose.CAMERA_DISTANCE, root.z, 0.15f)
        assertEquals(0f, root.x, 0.05f)
    }

    @Test
    fun hingeRight_fallbackWhenStraight() {
        val r = BodySolver.hingeRight(Vec3(0f, -1f, 0f), Vec3(0f, -1f, 0f), Vec3.RIGHT)
        assertTrue(r.approxEquals(Vec3.RIGHT, 1e-4f))
    }

    // ---------- Calibração ----------

    private fun frames(tilt: Quat, vis: Float = 0.95f) =
        List(30) { SimulatedPose.frame(SimulatedPose.BodyState(), it * 33_333_333L, tilt, vis) }

    /** Celular inclinado 15° para baixo e girado 25°: a calibração deixa o quadril reto e para frente. */
    @Test
    fun calibration_fixesTiltedCamera() {
        val tilt = Quat.fromEulerUnityDegrees(15f, 25f, 3f)
        val res = Calibrator.compute(frames(tilt), userHeightM = 1.68f, swapLeftRight = false, nowMs = 1L)
        assertTrue("calibração deveria funcionar: $res", res is CalibrationResult.Success)
        val cal = (res as CalibrationResult.Success).calibration
        val hip = solveOnce(stand(tilt = tilt), cal).trackers.getValue(TrackerId.HIP).rotation
        assertTrue("cima do quadril deve ser +Y (${angleDeg(hip.up(), Vec3.UP)}°)", angleDeg(hip.up(), Vec3.UP) < 3.0)
        assertTrue("frente do quadril deve ser +Z (${angleDeg(hip.forward(), Vec3.FORWARD)}°)", angleDeg(hip.forward(), Vec3.FORWARD) < 5.0)
    }

    @Test
    fun calibration_scalesToUserHeight() {
        val res = Calibrator.compute(frames(Quat.IDENTITY), userHeightM = 1.68f, swapLeftRight = false, nowMs = 1L)
        val cal = (res as CalibrationResult.Success).calibration
        assertEquals(1.68f, cal.measuredHeightM * cal.scale, 1e-3f)
        // Altura do nariz no mundo ≈ 0,90 × 1,68 m (com o chão travado)
        val body = solveOnce(stand(), cal)
        val noseY = body.joints[Lm.NOSE].y
        assertEquals(0.90f * 1.68f, noseY, 0.05f)
    }

    @Test
    fun calibration_floorOffsetPutsFeetOnFloorWithoutGroundLock() {
        val cal = (Calibrator.compute(frames(Quat.IDENTITY), 1.68f, false, 1L) as CalibrationResult.Success).calibration
        val body = solveOnce(stand(), cal, cfg.copy(groundLock = false))
        val lowest = GroundLock.FOOT_POINTS.minOf { body.joints[it].y }
        assertEquals(0f, lowest, 0.01f)
    }

    @Test
    fun calibration_rejectsBackToCamera() {
        val back = Quat.fromEulerUnityDegrees(0f, 180f, 0f)
        val res = Calibrator.compute(frames(back), 1.68f, false, 1L)
        assertTrue(res is CalibrationResult.Failure && res.error == CalibrationError.NOT_FACING)
    }

    @Test
    fun calibration_rejectsLowVisibility() {
        val res = Calibrator.compute(frames(Quat.IDENTITY, vis = 0.2f), 1.68f, false, 1L)
        assertTrue(res is CalibrationResult.Failure && res.error == CalibrationError.LOW_VISIBILITY)
    }

    @Test
    fun calibration_rejectsEmpty() {
        val res = Calibrator.compute(emptyList(), 1.68f, false, 1L)
        assertTrue(res is CalibrationResult.Failure && res.error == CalibrationError.NO_BODY)
    }

    // ---------- Pipeline completo ----------

    @Test
    fun pipeline_mixedMotion_staysFiniteAndAboveFloor() {
        val p = TrackerPipeline()
        for (i in 0 until 20 * 30) {
            val t = i * 33_333_333L
            val body = p.process(SimulatedPose.frameAt(i / 30.0, SimMotion.MIXED, t), Calibration.DEFAULT, cfg, FilterSettings(), t)
            assertEquals(TrackerId.entries.size, body.trackers.size)
            body.trackers.values.forEach {
                assertTrue(it.position.isFinite() && it.rotation.isFinite())
                assertTrue(it.position.y >= 0f)
            }
            val head = body.head
            assertTrue("cabeça acima do quadril: $head", head != null && head.y > body.trackers.getValue(TrackerId.HIP).position.y)
        }
    }
}
