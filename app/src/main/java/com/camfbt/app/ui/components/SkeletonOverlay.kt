package com.camfbt.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.text.style.TextAlign
import com.camfbt.app.ui.theme.Muted
import com.camfbt.app.ui.theme.Surface1
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.camfbt.app.pose.Lm
import com.camfbt.app.service.PreviewFrame

/** Cor do lado ESQUERDO da pessoa (azul) e do DIREITO (laranja), em todo o app. */
val LeftColor = Color(0xFF8DB4D9)
val RightColor = Color(0xFFE0A46E)
val CenterColor = Color(0xFFE6E6E6)

/** Cor de um ponto/osso conforme o lado da pessoa. */
fun sideColor(i: Int): Color = when {
    Lm.isLeft(i) -> LeftColor
    Lm.isRight(i) -> RightColor
    else -> CenterColor
}

/**
 * Imagem da câmera (a mesma que foi analisada) com o esqueleto desenhado por cima.
 * [mirror] espelha só o DESENHO (como um espelho), sem mudar o que é enviado ao VRChat.
 * No modo simulação não há imagem: o esqueleto aparece sobre fundo escuro.
 */
@Composable
fun CameraPreview(frame: PreviewFrame?, mirror: Boolean, placeholder: String, modifier: Modifier = Modifier) {
    // Sem imagem: área mais baixa (16:9), para o botão Conectar aparecer sem rolar a tela.
    val ratio = if (frame != null && frame.height > 0) frame.width.toFloat() / frame.height else 16f / 9f
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(max = 520.dp)
            .aspectRatio(ratio, matchHeightConstraintsFirst = false)
            .clip(MaterialTheme.shapes.medium)
            .background(Surface1)
            // Corta o desenho na borda: pontos fora da imagem não "vazam" por cima do resto da tela.
            .clipToBounds(),
        contentAlignment = Alignment.Center,
    ) {
        if (frame == null) {
            Text(
                placeholder,
                style = MaterialTheme.typography.bodySmall,
                color = Muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(24.dp),
            )
            return@Box
        }
        val flip = if (mirror) -1f else 1f
        frame.bitmap?.let { bmp ->
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize().graphicsLayer(scaleX = flip),
            )
        }
        val pts = frame.landmarks
        val vis = frame.visibility
        if (pts != null && vis != null) {
            Canvas(Modifier.fillMaxSize().graphicsLayer(scaleX = flip)) {
                fun p(i: Int) = Offset(pts[i].x * size.width, pts[i].y * size.height)
                for ((a, b) in Lm.BONES) {
                    val alpha = minOf(vis[a], vis[b]).coerceIn(0.15f, 1f)
                    val color = if (Lm.isLeft(a) && Lm.isLeft(b)) LeftColor else if (Lm.isRight(a) && Lm.isRight(b)) RightColor else CenterColor
                    drawLine(color.copy(alpha = alpha), p(a), p(b), strokeWidth = 4f, cap = StrokeCap.Round)
                }
                for (i in 0 until Lm.COUNT) {
                    if (i in 1..10 && i != Lm.NOSE) continue
                    drawCircle(sideColor(i).copy(alpha = vis[i].coerceIn(0.15f, 1f)), radius = 4f, center = p(i))
                }
                // Pontos onde ficam os trackers principais (quadril e pés), maiores.
                val hip = Offset((p(Lm.LEFT_HIP).x + p(Lm.RIGHT_HIP).x) / 2, (p(Lm.LEFT_HIP).y + p(Lm.RIGHT_HIP).y) / 2)
                val ring = androidx.compose.ui.graphics.drawscope.Stroke(width = 3f)
                drawCircle(CenterColor, radius = 10f, center = hip, style = ring)
                drawCircle(LeftColor, radius = 10f, center = p(Lm.LEFT_ANKLE), style = ring)
                drawCircle(RightColor, radius = 10f, center = p(Lm.RIGHT_ANKLE), style = ring)
            }
        }
    }
}
