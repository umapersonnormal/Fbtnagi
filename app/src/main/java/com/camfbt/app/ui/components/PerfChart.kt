package com.camfbt.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.camfbt.app.service.PerfSample

val ChartCameraColor = Color(0xFF8C8C8C)
val ChartPoseColor = Color(0xFFEDEDED)
val ChartLatencyColor = Color(0xFFE0A46E)

/**
 * Gráfico dos últimos 2 minutos: FPS da câmera (cinza), FPS da pose (branco) — escala 0 a 60 —
 * e latência (laranja) — escala 0 a 200 ms. Linha guia no meio = 30 FPS e 100 ms (as metas).
 */
@Composable
fun PerfChart(samples: List<PerfSample>, modifier: Modifier = Modifier) {
    Canvas(
        modifier.fillMaxWidth().height(140.dp)
            .clip(androidx.compose.material3.MaterialTheme.shapes.medium)
            .background(com.camfbt.app.ui.theme.Surface1),
    ) {
        val w = size.width
        val h = size.height
        // Linha da meta: 30 FPS = metade da escala de FPS; 100 ms = metade da escala de latência.
        drawLine(Color(0xFF2A2A2A), Offset(0f, h / 2), Offset(w, h / 2), 1f)
        if (samples.size < 2) return@Canvas
        val n = 120
        fun x(i: Int) = w * (i + (n - samples.size)) / (n - 1).toFloat()
        fun series(color: Color, value: (PerfSample) -> Float, max: Float) {
            val path = Path()
            samples.forEachIndexed { i, s ->
                val y = h - (value(s) / max).coerceIn(0f, 1f) * h
                if (i == 0) path.moveTo(x(i), y) else path.lineTo(x(i), y)
            }
            drawPath(path, color, style = Stroke(2.5f))
        }
        series(ChartCameraColor, { it.cameraFps }, 60f)
        series(ChartPoseColor, { it.poseFps }, 60f)
        series(ChartLatencyColor, { it.latencyMs }, 200f)
    }
}
