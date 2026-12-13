package com.camfbt.app.pose

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import com.camfbt.app.config.PoseModel
import com.camfbt.app.diagnostics.AppLog
import com.camfbt.app.math3d.Vec3
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import java.io.Closeable

/**
 * Detector de pose com o MediaPipe Pose Landmarker (modo VIDEO, 1 pessoa).
 * Tenta a GPU primeiro (se pedido) e cai para a CPU se a GPU falhar.
 * Deve ser usado sempre na MESMA thread (a thread de análise da câmera).
 */
class PoseDetector(
    context: Context,
    val model: PoseModel,
    preferGpu: Boolean,
) : Closeable {

    private val landmarker: PoseLandmarker

    /** true se está rodando na GPU. */
    val usingGpu: Boolean

    private var lastTimestampMs = 0L

    /** Tempo da IA no último frame (ms), com ou sem pessoa encontrada. */
    var lastInferenceMs = 0f
        private set

    init {
        val appContext = context.applicationContext
        var created: PoseLandmarker? = null
        var gpu = false
        if (preferGpu) {
            try {
                created = create(appContext, Delegate.GPU)
                gpu = true
            } catch (e: Throwable) {
                AppLog.w(TAG, "GPU indisponível para o MediaPipe, usando CPU (${e.message})")
            }
        }
        if (created == null) created = create(appContext, Delegate.CPU)
        landmarker = created
        usingGpu = gpu
        AppLog.i(TAG, "Modelo ${model.name} carregado (${if (gpu) "GPU" else "CPU"})")
    }

    private fun create(context: Context, delegate: Delegate): PoseLandmarker {
        val base = BaseOptions.builder()
            .setModelAssetPath("models/${model.assetName}")
            .setDelegate(delegate)
            .build()
        val options = PoseLandmarker.PoseLandmarkerOptions.builder()
            .setBaseOptions(base)
            .setRunningMode(RunningMode.VIDEO)
            .setNumPoses(1)
            .setMinPoseDetectionConfidence(0.5f)
            .setMinPosePresenceConfidence(0.5f)
            .setMinTrackingConfidence(0.5f)
            .setOutputSegmentationMasks(false)
            .build()
        return PoseLandmarker.createFromOptions(context, options)
    }

    /**
     * Detecta a pose em [bitmap] (imagem em pé, sem espelho).
     * @return o frame com os 33 pontos, ou null se nenhuma pessoa foi encontrada.
     */
    fun detect(bitmap: Bitmap, captureNanos: Long, focalPx: Float): PoseFrame? {
        // O modo VIDEO exige carimbos de tempo sempre crescentes.
        var ts = captureNanos / 1_000_000L
        if (ts <= lastTimestampMs) ts = lastTimestampMs + 1
        lastTimestampMs = ts

        val start = SystemClock.elapsedRealtimeNanos()
        val result = landmarker.detectForVideo(BitmapImageBuilder(bitmap).build(), ts)
        val inferenceMs = (SystemClock.elapsedRealtimeNanos() - start) / 1e6f
        lastInferenceMs = inferenceMs

        val norm = result.landmarks().firstOrNull() ?: return null
        val world = result.worldLandmarks().firstOrNull() ?: return null
        if (norm.size < Lm.COUNT || world.size < Lm.COUNT) return null

        val w = Array(Lm.COUNT) { i -> Vec3(world[i].x(), world[i].y(), world[i].z()) }
        val img = Array(Lm.COUNT) { i -> Vec3(norm[i].x(), norm[i].y(), norm[i].z()) }
        val vis = FloatArray(Lm.COUNT) { i ->
            val v = norm[i].visibility().orElse(1f)
            val p = norm[i].presence().orElse(1f)
            minOf(v, p).coerceIn(0f, 1f)
        }
        return PoseFrame(captureNanos, w, img, vis, bitmap.width, bitmap.height, focalPx, inferenceMs)
    }

    override fun close() {
        landmarker.close()
    }

    private companion object {
        const val TAG = "Pose"
    }
}
