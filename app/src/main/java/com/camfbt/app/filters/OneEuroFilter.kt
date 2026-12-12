package com.camfbt.app.filters

import com.camfbt.app.math3d.Quat
import com.camfbt.app.math3d.Vec3
import kotlin.math.PI

/**
 * Filtro One Euro (Casiez, Roussel e Vogel, 2012).
 *
 * Ideia simples: quando o ponto está parado, suaviza MUITO (tira a tremedeira);
 * quando está se mexendo rápido, suaviza POUCO (para não atrasar).
 * - [minCutoff] (Hz): suavização quando parado. Menor = mais suave, porém com mais atraso.
 * - [beta]: quanto a velocidade "solta" o filtro. Maior = responde mais rápido aos movimentos.
 * - [dCutoff] (Hz): suavização da velocidade estimada (normalmente 1 Hz).
 */
object OneEuro {
    /** Fator de mistura (0..1) de um passa-baixa com corte [cutoffHz] e passo [dt] segundos. */
    fun alpha(cutoffHz: Float, dt: Float): Float {
        val tau = 1f / (2f * PI.toFloat() * cutoffHz.coerceAtLeast(1e-3f))
        return 1f / (1f + tau / dt.coerceAtLeast(1e-4f))
    }
}

/** One Euro para um número. */
class OneEuroFilter(var minCutoff: Float, var beta: Float, var dCutoff: Float = 1f) {
    private var hasPrev = false
    private var xHat = 0f
    private var dxHat = 0f

    fun reset() {
        hasPrev = false
    }

    fun filter(x: Float, dt: Float): Float {
        if (!hasPrev) {
            hasPrev = true
            xHat = x
            dxHat = 0f
            return x
        }
        val dx = (x - xHat) / dt.coerceAtLeast(1e-4f)
        dxHat += OneEuro.alpha(dCutoff, dt) * (dx - dxHat)
        val cutoff = minCutoff + beta * kotlin.math.abs(dxHat)
        xHat += OneEuro.alpha(cutoff, dt) * (x - xHat)
        return xHat
    }
}

/**
 * One Euro para posição 3D. A velocidade usada é a do vetor inteiro (m/s), então os 3 eixos
 * são suavizados juntos (sem "puxar" a trajetória para os eixos).
 */
class OneEuroVec3(var minCutoff: Float, var beta: Float, var dCutoff: Float = 1f) {
    private var hasPrev = false
    private var xHat = Vec3.ZERO
    private var dxHat = Vec3.ZERO

    fun reset() {
        hasPrev = false
    }

    fun filter(x: Vec3, dt: Float): Vec3 {
        if (!hasPrev) {
            hasPrev = true
            xHat = x
            dxHat = Vec3.ZERO
            return x
        }
        val safeDt = dt.coerceAtLeast(1e-4f)
        val dx = (x - xHat) / safeDt
        dxHat = Vec3.lerp(dxHat, dx, OneEuro.alpha(dCutoff, safeDt))
        val cutoff = minCutoff + beta * dxHat.length()
        xHat = Vec3.lerp(xHat, x, OneEuro.alpha(cutoff, safeDt))
        return xHat
    }
}

/**
 * One Euro para rotação (quaternion), usando slerp. A "velocidade" é a velocidade angular (rad/s).
 */
class OneEuroQuat(var minCutoff: Float, var beta: Float, var dCutoff: Float = 1f) {
    private var hasPrev = false
    private var qHat = Quat.IDENTITY
    private var speedHat = 0f

    fun reset() {
        hasPrev = false
    }

    fun filter(q: Quat, dt: Float): Quat {
        val qn = q.normalized()
        if (!hasPrev) {
            hasPrev = true
            qHat = qn
            speedHat = 0f
            return qn
        }
        val safeDt = dt.coerceAtLeast(1e-4f)
        val speed = qHat.angleTo(qn) / safeDt
        speedHat += OneEuro.alpha(dCutoff, safeDt) * (speed - speedHat)
        val cutoff = minCutoff + beta * speedHat
        qHat = Quat.slerp(qHat, qn, OneEuro.alpha(cutoff, safeDt))
        return qHat
    }
}
