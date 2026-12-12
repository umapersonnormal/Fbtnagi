package com.camfbt.app.filters

import com.camfbt.app.config.FilterSettings
import com.camfbt.app.math3d.Quat
import com.camfbt.app.math3d.Vec3
import com.camfbt.app.trackers.TrackerPose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.sqrt

/** Testes dos filtros (One Euro, rejeição de saltos, zona morta, previsão). */
class FiltersTest {

    private val dt = 1f / 30f

    private fun std(values: List<Float>): Float {
        val m = values.average().toFloat()
        return sqrt(values.map { (it - m) * (it - m) }.average().toFloat())
    }

    @Test
    fun oneEuro_constantInputStaysConstant() {
        val f = OneEuroFilter(1f, 0.5f)
        repeat(100) { assertEquals(2.5f, f.filter(2.5f, dt), 1e-6f) }
    }

    @Test
    fun oneEuro_reducesJitter() {
        val rnd = Random(1)
        val f = OneEuroFilter(1f, 0.5f)
        val raw = List(600) { 1f + (rnd.nextFloat() - 0.5f) * 0.02f } // tremedeira de ±1 cm
        val out = raw.map { f.filter(it, dt) }
        assertTrue("std filtrado ${std(out.drop(30))} deveria ser < metade do bruto ${std(raw)}", std(out.drop(30)) < std(raw) / 2)
    }

    @Test
    fun oneEuro_followsStepQuickly() {
        val f = OneEuroFilter(1f, 1f)
        f.filter(0f, dt)
        var y = 0f
        repeat(30) { y = f.filter(1f, dt) } // 1 segundo depois
        assertEquals(1f, y, 0.02f)
    }

    @Test
    fun oneEuroVec3_followsMovingTarget() {
        val f = OneEuroVec3(1f, 1f)
        var out = Vec3.ZERO
        for (i in 0..60) out = f.filter(Vec3(i * 0.05f, 0f, 0f), dt) // 1,5 m/s
        assertEquals(3.0f, out.x, 0.1f)
    }

    @Test
    fun oneEuroQuat_converges() {
        val f = OneEuroQuat(1f, 0.5f)
        f.filter(Quat.IDENTITY, dt)
        val target = Quat.fromEulerUnityDegrees(0f, 60f, 0f)
        var q = Quat.IDENTITY
        repeat(60) { q = f.filter(target, dt) }
        assertTrue(q.angleTo(target) < Math.toRadians(1.0))
    }

    @Test
    fun trackerFilter_rejectsImpossibleJump_thenAccepts() {
        val f = TrackerFilter(FilterSettings(maxSpeedMps = 6f, deadzoneMm = 0f, deadzoneDeg = 0f, posMinCutoff = 50f, posBeta = 0f))
        repeat(10) { f.update(TrackerPose(Vec3.ZERO, Quat.IDENTITY, 1f), dt) }
        // salto de 1 m em 1/30 s = 30 m/s: impossível
        val jumped = f.update(TrackerPose(Vec3(1f, 0f, 0f), Quat.IDENTITY, 1f), dt)
        assertTrue("deveria segurar a posição, veio ${jumped.position}", jumped.position.x < 0.05f)
        // Se o "salto" continuar por vários frames, passa a ser aceito (não trava para sempre).
        var last = jumped
        repeat(TrackerFilter.MAX_REJECTS + 5) { last = f.update(TrackerPose(Vec3(1f, 0f, 0f), Quat.IDENTITY, 1f), dt) }
        assertTrue("deveria aceitar depois, veio ${last.position}", last.position.x > 0.9f)
        assertTrue(f.rejectedTotal >= 1)
    }

    @Test
    fun trackerFilter_deadzoneKillsTinyJitter() {
        val f = TrackerFilter(FilterSettings(deadzoneMm = 4f, posMinCutoff = 50f, posBeta = 0f))
        val rnd = Random(3)
        var minX = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        repeat(300) { i ->
            val p = Vec3((rnd.nextFloat() - 0.5f) * 0.002f, 1f, 0f) // ±1 mm
            val out = f.update(TrackerPose(p, Quat.IDENTITY, 1f), dt)
            if (i > 10) {
                minX = minOf(minX, out.position.x); maxX = maxOf(maxX, out.position.x)
            }
        }
        assertTrue("variação ${maxX - minX} deveria ser < 0,5 mm", maxX - minX < 0.0005f)
    }

    @Test
    fun predict_limitsSpeedAndTime() {
        assertEquals(0.1f, TrackerFilter.predict(Vec3.ZERO, Vec3(1f, 0f, 0f), 0.1f).x, 1e-5f)
        // 0,5 s é limitado a 0,1 s; 10 m/s é limitado a 3 m/s
        assertEquals(0.3f, TrackerFilter.predict(Vec3.ZERO, Vec3(10f, 0f, 0f), 0.5f).x, 1e-5f)
    }
}
