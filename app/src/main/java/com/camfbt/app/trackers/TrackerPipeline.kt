package com.camfbt.app.trackers

import com.camfbt.app.calibration.Calibration
import com.camfbt.app.config.FilterSettings
import com.camfbt.app.filters.OneEuroVec3
import com.camfbt.app.filters.TrackerFilter
import com.camfbt.app.math3d.Vec3
import com.camfbt.app.pose.PoseFrame

/**
 * Corrente completa de um frame: [BodySolver] (pontos -> trackers brutos) -> [TrackerFilter] de cada tracker
 * -> cabeça filtrada -> [BodyFrame]. Usar sempre na mesma thread.
 */
class TrackerPipeline {

    private val solver = BodySolver()
    private val filters = TrackerId.entries.associateWith { TrackerFilter(FilterSettings()) }
    private val headFilter = OneEuroVec3(minCutoff = 0.8f, beta = 0.5f)
    private var lastCaptureNanos = 0L
    private var filterSettings: FilterSettings? = null

    /** Total de saltos rejeitados por todos os filtros (diagnóstico). */
    val rejectedJumps: Long get() = filters.values.sumOf { it.rejectedTotal }

    /** Limpa toda a memória (filtros, pontos segurados, travas de pé). Use após calibrar. */
    fun reset() {
        solver.reset()
        filters.values.forEach { it.reset() }
        headFilter.reset()
        lastCaptureNanos = 0L
    }

    fun process(frame: PoseFrame, cal: Calibration, cfg: SolverConfig, filter: FilterSettings, nowNanos: Long): BodyFrame {
        if (filter != filterSettings) {
            filterSettings = filter
            filters.values.forEach { it.configure(filter) }
            headFilter.minCutoff = filter.posMinCutoff * 0.8f
            headFilter.beta = filter.posBeta * 0.6f
        }
        val dt = if (lastCaptureNanos == 0L) 1f / 30f else ((frame.captureNanos - lastCaptureNanos) / 1e9f).coerceIn(1e-3f, 0.5f)
        lastCaptureNanos = frame.captureNanos

        val raw = solver.solve(frame, cal, cfg, dt)
        val out = HashMap<TrackerId, TrackerPose>(raw.trackers.size)
        val vel = HashMap<TrackerId, Vec3>(raw.trackers.size)
        for ((id, pose) in raw.trackers) {
            val f = filters.getValue(id)
            val filtered = f.update(pose, dt)
            // Garantia final: nenhum tracker abaixo do chão.
            val p = filtered.position
            out[id] = if (p.y < 0f) filtered.copy(position = Vec3(p.x, 0f, p.z)) else filtered
            vel[id] = f.velocity
        }
        val head = raw.head?.let { headFilter.filter(it, dt) }

        return BodyFrame(
            captureNanos = frame.captureNanos,
            processedNanos = nowNanos,
            trackers = out,
            velocities = vel,
            head = head,
            joints = raw.joints,
            jointConfidence = raw.confidence,
            leftFootContact = raw.leftFootContact,
            rightFootContact = raw.rightFootContact,
            calibrated = cal.calibrated,
        )
    }
}
