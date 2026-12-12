package com.camfbt.app.filters

import com.camfbt.app.config.FilterSettings
import com.camfbt.app.math3d.Quat
import com.camfbt.app.math3d.Vec3
import com.camfbt.app.trackers.TrackerPose

/**
 * Estabilização de UM tracker, nesta ordem:
 * 1. Rejeição de saltos impossíveis (velocidade acima de maxSpeed): segura a última posição boa
 *    por até [MAX_REJECTS] frames seguidos (depois aceita, para não travar para sempre).
 * 2. Filtro One Euro de posição e de rotação (slerp).
 * 3. Zona morta "suave": mudanças menores que a zona morta são atenuadas (tira a tremedeira parada).
 * Também calcula a velocidade, usada pela previsão de movimento no envio.
 */
class TrackerFilter(settings: FilterSettings) {

    private val pos = OneEuroVec3(settings.posMinCutoff, settings.posBeta)
    private val rot = OneEuroQuat(settings.rotMinCutoff, settings.rotBeta)
    private var s = settings

    private var lastAcceptedRaw: Vec3? = null
    private var lastOut: TrackerPose? = null
    private var rejects = 0

    /** Velocidade da saída (m/s), suavizada. */
    var velocity: Vec3 = Vec3.ZERO
        private set

    /** Quantos frames foram rejeitados como salto (total, para diagnóstico). */
    var rejectedTotal: Long = 0
        private set

    /** Atualiza os parâmetros (vindos da tela Suavização). */
    fun configure(settings: FilterSettings) {
        s = settings
        pos.minCutoff = settings.posMinCutoff
        pos.beta = settings.posBeta
        rot.minCutoff = settings.rotMinCutoff
        rot.beta = settings.rotBeta
    }

    fun reset() {
        pos.reset()
        rot.reset()
        lastAcceptedRaw = null
        lastOut = null
        rejects = 0
        velocity = Vec3.ZERO
    }

    /** Filtra a pose bruta [raw] chegando [dt] segundos depois da anterior. */
    fun update(raw: TrackerPose, dt: Float): TrackerPose {
        val safeDt = dt.coerceIn(1e-3f, 0.5f)

        // 1. Rejeição de saltos
        var input = raw.position
        val prevRaw = lastAcceptedRaw
        if (prevRaw != null) {
            val speed = prevRaw.distanceTo(input) / safeDt
            if (speed > s.maxSpeedMps && rejects < MAX_REJECTS) {
                rejects++
                rejectedTotal++
                input = prevRaw
            } else {
                rejects = 0
            }
        }
        lastAcceptedRaw = input

        // 2. One Euro
        var p = pos.filter(input, safeDt)
        var q = rot.filter(raw.rotation, safeDt)

        // 3. Zona morta suave
        val prev = lastOut
        if (prev != null) {
            val dz = s.deadzoneMm / 1000f
            if (dz > 0f) {
                val d = p - prev.position
                val len = d.length()
                if (len < dz) {
                    val w = (len / dz) * (len / dz)
                    p = prev.position + d * w
                }
            }
            val dzRad = Math.toRadians(s.deadzoneDeg.toDouble()).toFloat()
            if (dzRad > 0f) {
                val ang = prev.rotation.angleTo(q)
                if (ang < dzRad) {
                    val w = (ang / dzRad) * (ang / dzRad)
                    q = Quat.slerp(prev.rotation, q, w)
                }
            }
            val instVel = (p - prev.position) / safeDt
            velocity = Vec3.lerp(velocity, instVel, 0.5f)
        }

        val out = TrackerPose(p, q, raw.confidence)
        lastOut = out
        return out
    }

    companion object {
        const val MAX_REJECTS = 5

        /**
         * Previsão leve: anda [aheadSec] segundos na direção da [velocity].
         * Limites de segurança: no máximo 0,1 s à frente e 3 m/s.
         */
        fun predict(position: Vec3, velocity: Vec3, aheadSec: Float): Vec3 {
            val ahead = aheadSec.coerceIn(0f, 0.1f)
            val speed = velocity.length()
            val v = if (speed > 3f) velocity * (3f / speed) else velocity
            return position + v * ahead
        }
    }
}
