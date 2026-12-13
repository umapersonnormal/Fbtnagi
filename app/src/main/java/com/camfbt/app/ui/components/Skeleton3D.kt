package com.camfbt.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.camfbt.app.math3d.Vec3
import com.camfbt.app.pose.Lm
import com.camfbt.app.trackers.BodyFrame
import com.camfbt.app.trackers.TrackerId
import kotlin.math.cos
import kotlin.math.sin

/** Pontos de vista da visão 3D. */
enum class View3D(val yawDeg: Float, val pitchDeg: Float) {
    /** De frente, como um espelho: a SUA direita aparece à direita da tela. */
    MIRROR(0f, 12f),
    SIDE(90f, 8f),
    TOP(0f, 89f),
}

/**
 * Esqueleto 3D no espaço do VRChat, com os eixos de cada tracker:
 * vermelho = X (direita), verde = Y (cima), azul = Z (frente). Arraste para girar.
 * Grade = chão (y = 0). Linha branca no chão = "frente" (+Z).
 */
@Composable
fun Skeleton3D(
    body: BodyFrame?,
    view: View3D,
    extraYawDeg: Float,
    onDragYaw: (Float) -> Unit,
    enabledTrackers: Set<TrackerId>,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier
            .fillMaxWidth()
            .height(360.dp)
            .clip(androidx.compose.material3.MaterialTheme.shapes.medium)
            .background(com.camfbt.app.ui.theme.Surface1)
            .pointerInput(Unit) {
                detectDragGestures { change, drag ->
                    change.consume()
                    onDragYaw(drag.x * 0.4f)
                }
            },
    ) {
        val yaw = Math.toRadians((view.yawDeg + extraYawDeg).toDouble()).toFloat()
        val pitch = Math.toRadians(view.pitchDeg.toDouble()).toFloat()
        val center = body?.let { Vec3.mid(it.joints[Lm.LEFT_HIP], it.joints[Lm.RIGHT_HIP]).horizontal() } ?: Vec3.ZERO
        val k = size.height / 2.3f
        val cx = size.width / 2f
        val cy = if (view == View3D.TOP) size.height / 2f else size.height * 0.92f

        fun project(p: Vec3): Offset {
            val v = p - center
            // Visão "espelho": X da tela = X do mundo; giramos em Y pelo yaw e inclinamos pelo pitch.
            val x1 = v.x * cos(yaw) - v.z * sin(yaw)
            val z1 = v.x * sin(yaw) + v.z * cos(yaw)
            val y2 = v.y * cos(pitch) + z1 * sin(pitch)
            return Offset(cx + x1 * k, cy - y2 * k)
        }

        // Chão: grade de 2 x 2 m
        val grid = Color(0xFF262626)
        for (i in -4..4) {
            val d = i * 0.25f
            drawLine(grid, project(center + Vec3(d, 0f, -1f)), project(center + Vec3(d, 0f, 1f)), 1.5f)
            drawLine(grid, project(center + Vec3(-1f, 0f, d)), project(center + Vec3(1f, 0f, d)), 1.5f)
        }
        drawLine(Color(0x99EDEDED), project(center), project(center + Vec3(0f, 0f, 0.6f)), 3f, cap = StrokeCap.Round)

        if (body == null) return@Canvas
        val j = body.joints
        for ((a, b) in Lm.BONES) {
            val c = if (Lm.isLeft(a) && Lm.isLeft(b)) LeftColor else if (Lm.isRight(a) && Lm.isRight(b)) RightColor else CenterColor
            val alpha = minOf(body.jointConfidence[a], body.jointConfidence[b]).coerceIn(0.2f, 1f)
            drawLine(c.copy(alpha = alpha), project(j[a]), project(j[b]), 4f, cap = StrokeCap.Round)
        }
        body.head?.let { drawCircle(Color.White, 7f, project(it)) }

        // Eixos dos trackers
        for ((id, pose) in body.trackers) {
            val on = id in enabledTrackers
            val len = if (on) 0.15f else 0.08f
            val w = if (on) 5f else 2f
            val o = project(pose.position)
            drawLine(Color(0xFFE5484D), o, project(pose.position + pose.rotation.right() * len), w)
            drawLine(Color(0xFF46A758), o, project(pose.position + pose.rotation.up() * len), w)
            drawLine(Color(0xFF3E63DD), o, project(pose.position + pose.rotation.forward() * len), w)
            drawCircle(if (on) Color(0xFFEDEDED) else Color(0xFF555555), if (on) 5f else 3f, o)
        }
        // Pés em contato com o chão ficam marcados com um anel verde.
        if (body.leftFootContact) drawCircle(Color(0xFF7BD88F), 12f, project(j[Lm.LEFT_HEEL]), style = androidx.compose.ui.graphics.drawscope.Stroke(3f))
        if (body.rightFootContact) drawCircle(Color(0xFF7BD88F), 12f, project(j[Lm.RIGHT_HEEL]), style = androidx.compose.ui.graphics.drawscope.Stroke(3f))
    }
}
