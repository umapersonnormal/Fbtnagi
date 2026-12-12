package com.camfbt.app.camera

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.os.SystemClock
import android.util.Range
import android.util.Size
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.camera2.interop.cameraCharacteristics
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import androidx.lifecycle.LifecycleOwner
import com.camfbt.app.config.CameraFacing
import com.camfbt.app.config.CameraResolution
import com.camfbt.app.diagnostics.AppLog
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.tan

/**
 * Câmera com CameraX, só com análise de imagem (sem PreviewView): o app mostra na tela a MESMA imagem
 * que foi analisada, então o esqueleto desenhado bate exatamente com a foto.
 *
 * - Fila de tamanho 1 (STRATEGY_KEEP_ONLY_LATEST): se a análise atrasar, frames velhos são descartados.
 * - Cada frame vira um Bitmap "em pé" e SEM espelho (o espelho é só no desenho da tela).
 * - [onFrame] roda numa thread própria ("camera-analysis"), que também roda o MediaPipe.
 */
class CameraSource(
    private val context: Context,
    private val facing: CameraFacing,
    private val resolution: CameraResolution,
    private val targetFps: Int,
    private val onFrame: (bitmap: Bitmap, captureNanos: Long, focalPx: Float) -> Unit,
    private val onError: (message: String) -> Unit,
) {
    private val executor: ExecutorService = Executors.newSingleThreadExecutor { r ->
        Thread(r, "camera-analysis").apply { priority = Thread.MAX_PRIORITY - 1 }
    }
    private var provider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var analysis: ImageAnalysis? = null

    // Buffers reaproveitados (evita criar ~30 bitmaps por segundo).
    private var rawBitmap: Bitmap? = null
    private val pool = arrayOfNulls<Bitmap>(3)
    private var poolIndex = 0
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val matrix = Matrix()

    private var focalMm = 0f
    private var sensorLongMm = 0f
    private var timestampIsRealtime = true

    /** Liga a câmera e associa ao ciclo de vida [owner] (o serviço de rastreamento). */
    fun start(owner: LifecycleOwner) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            try {
                val p = future.get()
                provider = p
                bind(p, owner)
            } catch (e: Exception) {
                AppLog.e(TAG, "Falha ao abrir a câmera", e)
                onError("Falha ao abrir a câmera: ${e.message}")
            }
        }, ContextCompat.getMainExecutor(context))
    }

    @SuppressLint("UnsafeOptInUsageError")
    @androidx.annotation.OptIn(ExperimentalCamera2Interop::class)
    private fun bind(p: ProcessCameraProvider, owner: LifecycleOwner) {
        val selector = if (facing == CameraFacing.FRONT) {
            CameraSelector.DEFAULT_FRONT_CAMERA
        } else {
            CameraSelector.DEFAULT_BACK_CAMERA
        }
        if (!p.hasCamera(selector)) {
            onError("Este celular não tem câmera ${if (facing == CameraFacing.FRONT) "frontal" else "traseira"}")
            return
        }

        // Características da câmera: lente (para a distância focal), FPS suportados e relógio do carimbo de tempo.
        val info = p.availableCameraInfos.firstOrNull { selector.filter(listOf(it)).isNotEmpty() }
        var fpsRange: Range<Int>? = null
        if (info != null) {
            val chars = info.cameraCharacteristics
            focalMm = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull() ?: 0f
            val sensor = chars.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
            sensorLongMm = if (sensor != null) max(sensor.width, sensor.height) else 0f
            timestampIsRealtime = chars.get(CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE) ==
                CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE_REALTIME
            val ranges = chars.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
            fpsRange = chooseFpsRange(ranges?.toList().orEmpty(), targetFps)
        }

        val resSelector = ResolutionSelector.Builder()
            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
            .setResolutionStrategy(
                ResolutionStrategy(
                    Size(resolution.width, resolution.height),
                    ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                ),
            )
            .build()
        val builder = ImageAnalysis.Builder()
            .setResolutionSelector(resSelector)
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
        if (fpsRange != null) {
            // Na CameraX 1.7 a API nova de interop ainda não expõe opções de captura para ImageAnalysis;
            // o Extender (marcado como obsoleto) continua funcionando.
            @Suppress("DEPRECATION")
            Camera2Interop.Extender(builder)
                .setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, fpsRange)
        }
        val a = builder.build()
        a.setAnalyzer(executor) { image -> analyze(image) }
        analysis = a

        p.unbindAll()
        val cam = p.bindToLifecycle(owner, selector, a)
        camera = cam
        cam.cameraInfo.cameraState.observe(owner) { state -> onCameraState(state) }
        AppLog.i(
            TAG,
            "Câmera ${facing.name} ligada: pedido ${resolution.width}x${resolution.height}, FPS ${fpsRange ?: "padrão"}, " +
                "lente ${"%.2f".format(focalMm)} mm",
        )
    }

    private fun onCameraState(state: CameraState) {
        val err = state.error ?: return
        val msg = when (err.code) {
            CameraState.ERROR_CAMERA_IN_USE -> "Câmera ocupada por outro app"
            CameraState.ERROR_MAX_CAMERAS_IN_USE -> "Muitas câmeras abertas ao mesmo tempo"
            CameraState.ERROR_CAMERA_DISABLED -> "Câmera desativada pelo sistema"
            CameraState.ERROR_CAMERA_FATAL_ERROR -> "Erro grave da câmera (reinicie o celular)"
            CameraState.ERROR_DO_NOT_DISTURB_MODE_ENABLED -> "Modo Não Perturbe bloqueou a câmera"
            CameraState.ERROR_STREAM_CONFIG -> "Configuração de câmera não suportada"
            CameraState.ERROR_OTHER_RECOVERABLE_ERROR -> "Erro temporário da câmera (tentando de novo)"
            else -> "Erro de câmera (código ${err.code})"
        }
        AppLog.w(TAG, "$msg [estado ${state.type}]")
        onError(msg)
    }

    private fun analyze(image: ImageProxy) {
        try {
            val captureNanos = toNanoTime(image.imageInfo.timestamp)
            val rotation = image.imageInfo.rotationDegrees
            val plane = image.planes[0]
            // A linha pode ter "sobra" (rowStride): o bitmap bruto usa a largura real da linha.
            val rowPixels = plane.rowStride / plane.pixelStride
            val raw = rawBitmap?.takeIf { it.width == rowPixels && it.height == image.height }
                ?: createBitmap(rowPixels, image.height).also { rawBitmap = it }
            plane.buffer.rewind()
            raw.copyPixelsFromBuffer(plane.buffer)

            // Imagem em pé (girada), sem espelho.
            val outW = if (rotation % 180 == 0) image.width else image.height
            val outH = if (rotation % 180 == 0) image.height else image.width
            val target = pool[poolIndex]?.takeIf { it.width == outW && it.height == outH }
                ?: createBitmap(outW, outH).also { pool[poolIndex] = it }
            poolIndex = (poolIndex + 1) % pool.size
            matrix.reset()
            matrix.postTranslate(-image.width / 2f, -image.height / 2f)
            matrix.postRotate(rotation.toFloat())
            matrix.postTranslate(outW / 2f, outH / 2f)
            Canvas(target).drawBitmap(raw, matrix, paint)

            onFrame(target, captureNanos, focalPx(outW, outH))
        } catch (e: Exception) {
            AppLog.e(TAG, "Erro ao processar frame", e)
        } finally {
            image.close()
        }
    }

    /** Distância focal em pixels para a imagem [w]x[h]. Sem dados da lente, supõe 65° no lado maior. */
    private fun focalPx(w: Int, h: Int): Float {
        val longPx = max(w, h).toFloat()
        return if (focalMm > 0f && sensorLongMm > 0f) {
            focalMm / sensorLongMm * longPx
        } else {
            (longPx / 2f) / tan(Math.toRadians(32.5).toFloat())
        }
    }

    /** Converte o carimbo de tempo da câmera para a base System.nanoTime. */
    private fun toNanoTime(sensorTs: Long): Long {
        val nowNano = System.nanoTime()
        val clockNow = if (timestampIsRealtime) SystemClock.elapsedRealtimeNanos() else nowNano
        val age = clockNow - sensorTs
        // Proteção: se o carimbo vier em outra base (idade absurda), usa "agora".
        return if (age in 0..2_000_000_000L) nowNano - age else nowNano
    }

    /**
     * Desliga a câmera e libera a thread. [cleanupOnAnalysisThread] roda na thread de análise
     * depois do último frame (ex.: fechar o MediaPipe com segurança).
     */
    fun stop(cleanupOnAnalysisThread: () -> Unit = {}) {
        ContextCompat.getMainExecutor(context).execute {
            try {
                analysis?.clearAnalyzer()
                provider?.unbindAll()
            } catch (e: Exception) {
                AppLog.w(TAG, "Erro ao desligar a câmera: ${e.message}")
            }
            camera = null
            executor.execute {
                try {
                    cleanupOnAnalysisThread()
                } catch (e: Exception) {
                    AppLog.w(TAG, "Erro na limpeza: ${e.message}")
                }
            }
            executor.shutdown()
        }
    }

    companion object {
        private const val TAG = "Camera"

        /** Escolhe a faixa de FPS mais próxima de [target] (preferindo FPS fixo). */
        fun chooseFpsRange(ranges: List<Range<Int>>, target: Int): Range<Int>? {
            if (ranges.isEmpty()) return null
            return ranges.minWithOrNull(
                compareBy<Range<Int>>({ abs(it.upper - target) }, { it.upper - it.lower }),
            )
        }
    }
}
