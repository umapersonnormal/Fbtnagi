package com.camfbt.app.math3d

import kotlin.math.abs

/**
 * Monta bases ortonormais (direita, cima, frente) a partir de direções aproximadas
 * vindas dos pontos do corpo, e devolve a rotação correspondente.
 */
object Basis {

    /**
     * Base a partir de "cima" (prioritário) e "direita" (aproximada).
     * frente = direita × cima (regra do Unity). Devolve null se as direções forem inválidas/paralelas.
     */
    fun fromUpRight(upHint: Vec3, rightHint: Vec3): Quat? {
        val up = upHint.normalized()
        if (up == Vec3.ZERO) return null
        val rightOrtho = rightHint - up * (rightHint dot up)
        val right = rightOrtho.normalized()
        if (right == Vec3.ZERO) return null
        val forward = right cross up
        return Quat.fromBasis(right, up, forward)
    }

    /**
     * Base a partir de "frente" (prioritária) e "cima" (aproximado).
     * direita = cima × frente. Devolve null se as direções forem inválidas/paralelas.
     */
    fun fromForwardUp(forwardHint: Vec3, upHint: Vec3): Quat? {
        val forward = forwardHint.normalized()
        if (forward == Vec3.ZERO) return null
        val upOrtho = upHint - forward * (upHint dot forward)
        val up = upOrtho.normalized()
        if (up == Vec3.ZERO) return null
        val right = up cross forward
        return Quat.fromBasis(right, up, forward)
    }

    /** true se [a] e [b] são quase paralelos (ou um deles é quase zero). */
    fun nearlyParallel(a: Vec3, b: Vec3, sinThreshold: Float = 0.1f): Boolean {
        val na = a.normalized()
        val nb = b.normalized()
        if (na == Vec3.ZERO || nb == Vec3.ZERO) return true
        return (na cross nb).length() < sinThreshold || abs(na dot nb) > 0.999f
    }
}
