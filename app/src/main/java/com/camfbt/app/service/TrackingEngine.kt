package com.camfbt.app.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import androidx.lifecycle.LifecycleOwner
import com.camfbt.app.R
import com.camfbt.app.calibration.Calibration
import com.camfbt.app.calibration.CalibrationCues
import com.camfbt.app.calibration.CalibrationError
import com.camfbt.app.calibration.CalibrationResult
import com.camfbt.app.calibration.CalibrationStore
import com.camfbt.app.calibration.Calibrator
import com.camfbt.app.camera.CameraSource
import com.camfbt.app.config.AppSettings
import com.camfbt.app.config.CameraFacing
import com.camfbt.app.config.DataSource
import com.camfbt.app.config.Destination
import com.camfbt.app.config.NetValidation
import com.camfbt.app.config.PoseModel
import com.camfbt.app.config.SettingsStore
import com.camfbt.app.diagnostics.AppLog
import com.camfbt.app.diagnostics.DeviceStatus
import com.camfbt.app.diagnostics.PacketRateMeter
import com.camfbt.app.osc.OscLoopbackReceiver
import com.camfbt.app.osc.OscMessage
import com.camfbt.app.osc.OscSender
import com.camfbt.app.osc.ReceivedOsc
import com.camfbt.app.osc.TrackerOscEncoder
import com.camfbt.app.osc.VrcOsc
import com.camfbt.app.pose.PoseDetector
import com.camfbt.app.pose.PoseFrame
import com.camfbt.app.pose.SimulatedPose
import com.camfbt.app.trackers.BodyFrame
import com.camfbt.app.trackers.SolverConfig
import com.camfbt.app.trackers.TrackerPipeline
import com.google.android.datatransport.runtime.TransportRuntime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.Collections
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.ceil

/**
 * Motor de rastreamento (um só para o app inteiro). Threads:
 * - "camera-analysis": câmera + MediaPipe + cálculo dos trackers (ou "sim" no modo simulação);
 * - "osc-sender": envio OSC no ritmo escolhido (30 a 60 Hz);
 * - corrotinas leves para métricas, calibração e tela.
 * O [TrackingService] liga/desliga o motor e mantém o app vivo com a notificação.
 */
// Guardamos só o contexto da APLICAÇÃO (vive enquanto o app vive), então não há vazamento de memória.
@SuppressLint("StaticFieldLeak")
object TrackingEngine {

    private const val TAG = "Motor"

    private lateinit var app: Context
    lateinit var settingsStore: SettingsStore
        private set
    private lateinit var calibrationStore: CalibrationStore

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val sender = OscSender()
    private var cues: CalibrationCues? = null

    // ---------- Estados para a tela ----------
    private val _session = MutableStateFlow(SessionState())
    val session: StateFlow<SessionState> = _session.asStateFlow()
    private val _metrics = MutableStateFlow(Metrics())
    val metrics: StateFlow<Metrics> = _metrics.asStateFlow()
    private val _preview = MutableStateFlow<PreviewFrame?>(null)
    val preview: StateFlow<PreviewFrame?> = _preview.asStateFlow()
    private val _body = MutableStateFlow<BodyFrame?>(null)
    val body: StateFlow<BodyFrame?> = _body.asStateFlow()
    private val _calibration = MutableStateFlow(Calibration.DEFAULT)
    val calibration: StateFlow<Calibration> = _calibration.asStateFlow()
    private val _calState = MutableStateFlow<CalibrationState>(CalibrationState.Idle)
    val calibrationState: StateFlow<CalibrationState> = _calState.asStateFlow()
    private val _perf = MutableStateFlow<List<PerfSample>>(emptyList())
    val perf: StateFlow<List<PerfSample>> = _perf.asStateFlow()
    private val _loopback = MutableStateFlow(LoopbackSnapshot())
    val loopback: StateFlow<LoopbackSnapshot> = _loopback.asStateFlow()
    private val _testTracker = MutableStateFlow(TestTrackerState())
    val testTracker: StateFlow<TestTrackerState> = _testTracker.asStateFlow()

    val settings: StateFlow<AppSettings> get() = settingsStore.settings

    // ---------- Processamento ----------
    private val pipeline = TrackerPipeline()
    private val latestBody = AtomicReference<BodyFrame?>(null)
    @Volatile private var capture: MutableList<PoseFrame>? = null
    @Volatile private var resetPipeline = false
    private var cameraOwner: LifecycleOwner? = null
    private var camera: CameraSource? = null
    private var detector: PoseDetector? = null // só na thread da câmera
    private var detectorGpuPref = true
    private var detectorFailed = false
    private var simDispatcher: ExecutorCoroutineDispatcher? = null
    private var simJob: Job? = null
    private var streamJob: Job? = null
    private var testJob: Job? = null
    private var previewSeq = 0L

    // ---------- Contadores ----------
    private val camFrames = AtomicInteger()
    private val poseFrames = AtomicInteger()
    private val oscPackets = AtomicInteger()
    private val oscTotal = AtomicLong()
    @Volatile private var lastInferenceMs = 0f
    @Volatile private var lastLatencyMs = 0f
    @Volatile private var lastPoseNanos = 0L
    @Volatile private var avgVisibility = 0f
    @Volatile private var oscError: String? = null
    @Volatile private var localNetworkBlocked = false

    // ---------- Receptor interno (loopback) ----------
    private val rateMeter = PacketRateMeter()
    private val recentLock = Any()
    private val recent = ArrayDeque<ReceivedOsc>()
    private val loopbackReceived = AtomicLong()
    private val receiver = OscLoopbackReceiver(onPacket = ::onLoopbackPacket, onError = { AppLog.w(TAG, it) })

    private var initialized = false

    /** Chamado uma vez quando o app abre ([com.camfbt.app.CamFbtApp]). */
    @Synchronized
    fun init(context: Context) {
        if (initialized) return
        initialized = true
        app = context.applicationContext
        settingsStore = SettingsStore(app)
        calibrationStore = CalibrationStore(app)
        _calibration.value = calibrationStore.load()
        scope.launch { metricsLoop() }
        scope.launch { uiLoop() }
    }

    // =====================================================================
    // Sessão
    // =====================================================================

    /** Liga câmera/simulação + envio. [owner] = ciclo de vida do serviço (a câmera fica presa a ele). */
    @Synchronized
    fun start(owner: LifecycleOwner) {
        if (_session.value.status == SessionStatus.RUNNING || _session.value.status == SessionStatus.STARTING) return
        val s = settings.value
        val target = describeTarget(s)
        _session.value = SessionState(SessionStatus.STARTING, s.source, s.destination, target)
        AppLog.i(TAG, "Iniciando: fonte=${s.source}, destino=${s.destination} $target, ${s.effectiveSendRateHz} Hz, modelo=${s.effectiveModel}")
        resetPipeline = true
        latestBody.set(null)
        oscError = null
        localNetworkBlocked = false
        cameraOwner = owner

        if (s.destination == Destination.LOOPBACK) ensureLoopback()
        if (s.destination == Destination.VRCHAT && !NetValidation.isValidIpv4(s.targetIp)) {
            fail(app.getString(R.string.err_invalid_ip))
            return
        }
        when (s.source) {
            DataSource.CAMERA -> startCamera(owner, s)
            DataSource.SIMULATION -> startSimulation()
        }
        startStreaming()
        _session.update { it.copy(status = SessionStatus.RUNNING) }
    }

    /** Para tudo com segurança (câmera, simulação e envio). */
    @Synchronized
    fun stop() {
        if (_session.value.status == SessionStatus.STOPPED) return
        streamJob?.cancel()
        streamJob = null
        simJob?.cancel()
        simJob = null
        simDispatcher?.close()
        simDispatcher = null
        stopCamera()
        cameraOwner = null
        capture = null
        if (_calState.value is CalibrationState.Countdown || _calState.value == CalibrationState.Capturing) {
            _calState.value = CalibrationState.Idle
        }
        _preview.value = null
        latestBody.set(null)
        _body.value = null
        _session.value = SessionState(SessionStatus.STOPPED)
        AppLog.i(TAG, "Parado. Pacotes enviados nesta sessão: ${oscTotal.get()}")
    }

    /** Reinicia a câmera com as configurações novas (frontal/traseira, resolução, FPS). */
    @Synchronized
    fun applyCameraSettings() {
        val owner = cameraOwner ?: return
        if (_session.value.status != SessionStatus.RUNNING || _session.value.source != DataSource.CAMERA) return
        stopCamera()
        startCamera(owner, settings.value)
    }

    private fun fail(message: String) {
        AppLog.e(TAG, message)
        _session.update { it.copy(status = SessionStatus.ERROR, message = message) }
    }

    /** Erro vindo de fora (ex.: o serviço não conseguiu iniciar). */
    fun reportError(message: String) {
        stop()
        _session.value = SessionState(SessionStatus.ERROR, message = message)
        AppLog.e(TAG, message)
    }

    private fun describeTarget(s: AppSettings): String = when (s.destination) {
        Destination.VRCHAT -> "${s.targetIp}:${s.targetPort}"
        Destination.LOOPBACK -> "127.0.0.1"
    }

    // =====================================================================
    // Câmera + MediaPipe
    // =====================================================================

    private fun startCamera(owner: LifecycleOwner, s: AppSettings) {
        detectorFailed = false
        val cam = CameraSource(
            context = app,
            facing = s.facing,
            resolution = s.effectiveResolution,
            targetFps = s.effectiveCameraFps,
            onFrame = ::onCameraFrame,
            onError = { msg -> _session.update { it.copy(message = msg) } },
        )
        camera = cam
        cam.start(owner)
    }

    private fun stopCamera() {
        val cam = camera ?: return
        camera = null
        cam.stop {
            detector?.close()
            detector = null
        }
    }

    /** Roda na thread "camera-analysis" para cada frame. */
    private fun onCameraFrame(bitmap: Bitmap, captureNanos: Long, focalPx: Float) {
        camFrames.incrementAndGet()
        val s = settings.value
        val front = s.facing == CameraFacing.FRONT
        var frame: PoseFrame? = null
        val det = ensureDetector(s.effectiveModel, s.useGpu)
        if (det != null) {
            try {
                frame = det.detect(bitmap, captureNanos, focalPx)
            } catch (e: Exception) {
                AppLog.e(TAG, "Erro do MediaPipe", e)
            }
            lastInferenceMs = det.lastInferenceMs
        }
        _preview.value = PreviewFrame(
            bitmap = bitmap,
            landmarks = frame?.image,
            visibility = frame?.visibility,
            width = bitmap.width,
            height = bitmap.height,
            frontCamera = front,
            seq = previewSeq++,
        )
        if (frame != null) processFrame(frame, s)
    }

    private fun ensureDetector(model: PoseModel, gpu: Boolean): PoseDetector? {
        val d = detector
        if (d != null && d.model == model && detectorGpuPref == gpu) return d
        if (detectorFailed && d == null && detectorGpuPref == gpu) return null
        d?.close()
        detector = null
        return try {
            detectorGpuPref = gpu
            PoseDetector(app, model, gpu).also {
                detector = it
                detectorFailed = false
                _session.update { st -> st.copy(usingGpu = it.usingGpu) }
            }
        } catch (e: Throwable) {
            detectorFailed = true
            AppLog.e(TAG, "Não consegui carregar o modelo $model", e)
            _session.update { it.copy(message = app.getString(R.string.err_model)) }
            null
        }
    }

    // =====================================================================
    // Simulação
    // =====================================================================

    private fun startSimulation() {
        val dispatcher = Executors.newSingleThreadExecutor { r -> Thread(r, "sim") }.asCoroutineDispatcher()
        simDispatcher = dispatcher
        simJob = scope.launch(dispatcher) {
            val start = System.nanoTime()
            var next = start
            val period = 1_000_000_000L / 30
            while (isActive) {
                val now = System.nanoTime()
                val s = settings.value
                val frame = SimulatedPose.frameAt((now - start) / 1e9, s.simMotion, now)
                camFrames.incrementAndGet()
                _preview.value = PreviewFrame(
                    bitmap = null,
                    landmarks = frame.image,
                    visibility = frame.visibility,
                    width = frame.imageWidth,
                    height = frame.imageHeight,
                    frontCamera = false,
                    seq = previewSeq++,
                )
                processFrame(frame, s)
                next += period
                val waitMs = (next - System.nanoTime()) / 1_000_000
                if (waitMs > 0) delay(waitMs) else next = System.nanoTime()
            }
        }
    }

    // =====================================================================
    // Trackers
    // =====================================================================

    /** Pontos -> trackers (thread da câmera ou da simulação). */
    private fun processFrame(frame: PoseFrame, s: AppSettings) {
        if (resetPipeline) {
            resetPipeline = false
            pipeline.reset()
        }
        capture?.add(frame)
        val cfg = SolverConfig(
            visibilityThreshold = s.visibilityThreshold,
            swapLeftRight = s.swapLeftRight,
            trackRootMotion = s.trackRootMotion,
            groundLock = s.groundLock,
        )
        val now = System.nanoTime()
        latestBody.set(pipeline.process(frame, _calibration.value, cfg, s.filter, now))
        poseFrames.incrementAndGet()
        lastPoseNanos = now
        avgVisibility = frame.visibility.average().toFloat()
    }

    // =====================================================================
    // Envio OSC
    // =====================================================================

    private fun startStreaming() {
        streamJob = scope.launch(sender.dispatcher) {
            var cachedKey = ""
            var target: InetSocketAddress? = null
            var next = System.nanoTime()
            while (isActive) {
                val s = settings.value
                val key = "${s.destination}|${s.targetIp}|${s.targetPort}|${receiver.port}"
                if (key != cachedKey) {
                    cachedKey = key
                    target = resolveTarget(s)
                }
                val body = latestBody.get()
                val t = target
                if (body != null && t != null) {
                    val now = System.nanoTime()
                    val ahead = (now - body.processedNanos) / 1e9f + s.filter.predictionMs / 1000f
                    val msgs = TrackerOscEncoder.encode(body, s.enabledTrackers, s.sendHeadPosition, ahead)
                    try {
                        sender.sendBlocking(t, msgs)
                        oscPackets.addAndGet(msgs.size)
                        oscTotal.addAndGet(msgs.size.toLong())
                        lastLatencyMs = (now - body.captureNanos) / 1e6f
                        localNetworkBlocked = false
                        if (oscError != null) {
                            AppLog.i(TAG, "Envio OSC voltou a funcionar")
                            oscError = null
                        }
                    } catch (e: IOException) {
                        if (oscError == null) AppLog.e(TAG, "Falha no envio OSC para $t", e)
                        oscError = e.message ?: e::class.java.simpleName
                        if (isLocalNetworkBlock(e) && !localNetworkBlocked) {
                            localNetworkBlocked = true
                            AppLog.w(TAG, "O Android bloqueou a rede local (EPERM): falta a permissão de rede local (Android 17+)")
                        }
                        delay(500)
                    }
                }
                val period = 1_000_000_000L / s.effectiveSendRateHz.coerceIn(10, 120)
                next += period
                val waitMs = (next - System.nanoTime()) / 1_000_000
                if (waitMs > 0) delay(waitMs) else next = System.nanoTime()
            }
        }
    }

    private fun resolveTarget(s: AppSettings): InetSocketAddress? = when (s.destination) {
        Destination.LOOPBACK -> receiver.port?.let { InetSocketAddress(InetAddress.getLoopbackAddress(), it) }
        Destination.VRCHAT -> if (NetValidation.isValidIpv4(s.targetIp)) {
            InetSocketAddress(InetAddress.getByName(s.targetIp), s.targetPort)
        } else {
            null
        }
    }

    // =====================================================================
    // Calibração
    // =====================================================================

    /** Começa a calibração com contagem regressiva (voz/bipe/vibração). */
    fun calibrate() {
        val st = _calState.value
        if (st is CalibrationState.Countdown || st == CalibrationState.Capturing) return
        if (_session.value.status != SessionStatus.RUNNING) {
            _calState.value = CalibrationState.Failed(null, app.getString(R.string.cal_need_session))
            return
        }
        scope.launch {
            val s = settings.value
            val c = withContext(Dispatchers.Main) {
                (cues ?: CalibrationCues(app).also { cues = it }).also { if (s.voiceCues) it.prepareVoice() }
            }
            AppLog.i(TAG, "Calibração: contagem de ${s.calibrationDelaySec} s")
            try {
                for (sec in s.calibrationDelaySec downTo 1) {
                    _calState.value = CalibrationState.Countdown(sec)
                    if (s.voiceCues) c.speak(sec.toString())
                    c.beep()
                    if (s.vibration) c.vibrate(80)
                    delay(1000)
                }
                _calState.value = CalibrationState.Capturing
                if (s.voiceCues) c.speak(app.getString(R.string.cal_voice_hold))
                val frames = Collections.synchronizedList(mutableListOf<PoseFrame>())
                capture = frames
                delay(1200)
                capture = null
                val list = synchronized(frames) { frames.toList() }
                when (val r = Calibrator.compute(list, s.userHeightM, s.swapLeftRight, System.currentTimeMillis())) {
                    is CalibrationResult.Success -> {
                        _calibration.value = r.calibration
                        calibrationStore.save(r.calibration)
                        resetPipeline = true
                        if (s.sendHeadRotationOnCalibrate) sendHeadYawAlign()
                        _calState.value = CalibrationState.Success(r.calibration)
                        AppLog.i(
                            TAG,
                            "Calibração OK com ${list.size} frames: altura medida %.2f m, escala %.3f, chão %.2f m".format(
                                r.calibration.measuredHeightM, r.calibration.scale, r.calibration.floorOffset,
                            ),
                        )
                        c.beep(long = true)
                        if (s.vibration) c.vibrate(400)
                        if (s.voiceCues) c.speak(app.getString(R.string.cal_voice_done))
                    }
                    is CalibrationResult.Failure -> {
                        _calState.value = CalibrationState.Failed(r.error, r.detail)
                        AppLog.w(TAG, "Calibração falhou (${r.error}): ${r.detail}, ${list.size} frames")
                        c.beep(); delay(200); c.beep()
                        if (s.vibration) c.vibrate(700)
                        if (s.voiceCues) c.speak(app.getString(calibrationErrorText(r.error)))
                    }
                }
            } catch (e: CancellationException) {
                capture = null
                throw e
            }
        }
    }

    /**
     * EPERM no envio UDP = o Android bloqueou o pacote. No Android 17+, a causa típica é a
     * "proteção de rede local": falta a permissão ACCESS_LOCAL_NETWORK para falar com o Quest/PC.
     */
    fun isLocalNetworkBlock(e: Throwable): Boolean {
        var c: Throwable? = e
        while (c != null) {
            if (c.message?.contains("EPERM") == true) return true
            c = c.cause
        }
        return false
    }

    /** Texto do erro de calibração (para a tela e para a voz). */
    fun calibrationErrorText(e: CalibrationError?): Int = when (e) {
        CalibrationError.NO_BODY -> R.string.cal_err_no_body
        CalibrationError.LOW_VISIBILITY -> R.string.cal_err_visibility
        CalibrationError.NOT_UPRIGHT -> R.string.cal_err_upright
        CalibrationError.NOT_FACING -> R.string.cal_err_facing
        CalibrationError.BAD_HEIGHT -> R.string.cal_err_height
        null -> R.string.cal_need_session
    }

    /** Volta para a calibração padrão. */
    fun resetCalibration() {
        _calibration.value = Calibration.DEFAULT
        calibrationStore.clear()
        resetPipeline = true
        _calState.value = CalibrationState.Idle
        AppLog.i(TAG, "Calibração apagada (usando o padrão)")
    }

    /** Envia UMA mensagem de rotação da cabeça (0,0,0): o VRChat alinha o "para frente" na hora. */
    private fun sendHeadYawAlign() {
        scope.launch(sender.dispatcher) {
            val t = resolveTarget(settings.value) ?: return@launch
            try {
                sender.sendBlocking(t, listOf(TrackerOscEncoder.headYawAlignOnce()))
                AppLog.i(TAG, "Alinhamento de direção (head/rotation 0,0,0) enviado uma vez")
            } catch (e: IOException) {
                AppLog.w(TAG, "Não consegui enviar o alinhamento de direção: ${e.message}")
            }
        }
    }

    // =====================================================================
    // Ferramentas de teste
    // =====================================================================

    /** Abre o receptor interno (127.0.0.1). Devolve a porta. */
    fun ensureLoopback(): Int? = try {
        val p = receiver.start()
        if (_loopback.value.port == null) AppLog.i(TAG, "Receptor interno aberto em 127.0.0.1:$p")
        _loopback.update { it.copy(port = p) }
        p
    } catch (e: IOException) {
        AppLog.e(TAG, "Não consegui abrir o receptor interno", e)
        null
    }

    /** Envia UM pacote OSC conhecido para o receptor interno. */
    fun sendLoopbackTestPacket() {
        scope.launch(sender.dispatcher) {
            val port = ensureLoopback() ?: return@launch
            val msg = OscMessage.vector3(VrcOsc.trackerPosition(1), 0.1f, 1.0f, -0.25f)
            try {
                sender.sendBlocking(InetSocketAddress(InetAddress.getLoopbackAddress(), port), listOf(msg))
                AppLog.i(TAG, "Loopback: enviado ${msg.address} ${msg.typeTags} [${msg.argsToDisplay()}] (${msg.encode().size} bytes)")
            } catch (e: IOException) {
                AppLog.e(TAG, "Loopback: falha ao enviar", e)
            }
        }
    }

    fun clearLoopback() {
        rateMeter.clear()
        synchronized(recentLock) { recent.clear() }
        loopbackReceived.set(0)
        _loopback.update { it.copy(stats = emptyList(), recent = emptyList(), received = 0) }
    }

    private fun onLoopbackPacket(p: ReceivedOsc) {
        rateMeter.record(p.message.address, p.timestampNanos)
        val n = loopbackReceived.incrementAndGet()
        synchronized(recentLock) {
            if (recent.size >= 30) recent.removeLast()
            recent.addFirst(p)
        }
        // Loga o 1º pacote e depois 1 a cada 300 (para não encher o log).
        if (n == 1L || n % 300 == 0L) {
            AppLog.i(TAG, "Loopback: recebido ${p.message.address} ${p.message.typeTags} [${p.message.argsToDisplay()}] (${p.sizeBytes} bytes), total $n")
        }
    }

    /**
     * Envia o tracker 1 parado (0, 1, 0 m; rotação 0) por 10 s a 30 Hz, para ver se aparece no VRChat.
     * Só funciona com o rastreamento parado (senão o tracker 1 já está em uso).
     */
    fun sendTestTracker() {
        if (testJob?.isActive == true) return
        if (_session.value.status == SessionStatus.RUNNING) {
            _testTracker.value = TestTrackerState(error = app.getString(R.string.test_stop_first))
            return
        }
        val s = settings.value
        testJob = scope.launch(sender.dispatcher) {
            val t = if (s.destination == Destination.LOOPBACK) ensureLoopback()?.let { resolveTarget(s) } else resolveTarget(s)
            if (t == null) {
                _testTracker.value = TestTrackerState(error = app.getString(R.string.err_invalid_ip))
                return@launch
            }
            AppLog.i(TAG, "Tracker de teste: enviando tracker 1 para $t por 10 s a 30 Hz")
            val pos = OscMessage.vector3(VrcOsc.trackerPosition(1), 0f, 1f, 0f)
            val rot = OscMessage.vector3(VrcOsc.trackerRotation(1), 0f, 0f, 0f)
            var sent = 0L
            val start = System.nanoTime()
            var next = start
            val duration = 10_000_000_000L
            try {
                while (isActive) {
                    val elapsed = System.nanoTime() - start
                    if (elapsed >= duration) break
                    sender.sendBlocking(t, listOf(pos, rot))
                    sent += 2
                    _testTracker.value = TestTrackerState(true, ceil((duration - elapsed) / 1e9).toInt(), sent)
                    next += 1_000_000_000L / 30
                    val w = (next - System.nanoTime()) / 1_000_000
                    if (w > 0) delay(w) else next = System.nanoTime()
                }
                _testTracker.value = TestTrackerState(packets = sent, finished = true)
                AppLog.i(TAG, "Tracker de teste: concluído, $sent pacotes")
            } catch (e: IOException) {
                val msg = if (isLocalNetworkBlock(e)) app.getString(R.string.err_local_network) else e.message ?: "IOException"
                _testTracker.value = TestTrackerState(packets = sent, error = msg)
                AppLog.e(TAG, "Tracker de teste: falha depois de $sent pacotes", e)
            } catch (e: CancellationException) {
                _testTracker.value = TestTrackerState(packets = sent)
                throw e
            }
        }
    }

    fun stopTestTracker() {
        testJob?.cancel()
    }

    // =====================================================================
    // Métricas
    // =====================================================================

    private suspend fun metricsLoop() {
        var lastNanos = System.nanoTime()
        var tick = 0
        var device = DeviceStatus.read(app)
        var second = 0L
        while (true) {
            delay(500)
            val now = System.nanoTime()
            val dt = (now - lastNanos) / 1e9f
            lastNanos = now
            if (tick++ % 4 == 0) device = runCatching { DeviceStatus.read(app) }.getOrDefault(device)
            val running = _session.value.status == SessionStatus.RUNNING
            val bodyVisible = running && now - lastPoseNanos < 500_000_000L
            val m = Metrics(
                cameraFps = camFrames.getAndSet(0) / dt,
                poseFps = poseFrames.getAndSet(0) / dt,
                inferenceMs = lastInferenceMs,
                // Sem corpo visível o último valor ficaria "congelado": mostra 0 (a tela exibe "–").
                latencyMs = if (bodyVisible) lastLatencyMs else 0f,
                oscPacketsPerSec = oscPackets.getAndSet(0) / dt,
                oscPacketsTotal = oscTotal.get(),
                oscError = oscError,
                localNetworkBlocked = localNetworkBlocked,
                bodyVisible = bodyVisible,
                avgVisibility = if (bodyVisible) avgVisibility else 0f,
                rejectedJumps = pipeline.rejectedJumps,
                batteryPercent = device.batteryPercent,
                batteryTempC = device.batteryTempC,
                charging = device.charging,
                thermalStatus = device.thermalStatus,
                telemetryDiscarded = TransportRuntime.discardedEvents(),
            )
            _metrics.value = m
            if (running && tick % 2 == 0) {
                second++
                val list = _perf.value
                _perf.value = (if (list.size >= 120) list.drop(1) else list) + PerfSample(second, m.cameraFps, m.poseFps, m.latencyMs)
            }
            // Resumo no log a cada 5 s (ajuda quando você copia os logs para a conversa).
            if (running && tick % 10 == 0) {
                AppLog.i(
                    TAG,
                    "Desempenho: câmera %.1f fps, pose %.1f fps, IA %.0f ms, latência %.0f ms, OSC %.0f pacotes/s, corpo %s, %.0f °C, bateria %d%%".format(
                        m.cameraFps, m.poseFps, m.inferenceMs, m.latencyMs, m.oscPacketsPerSec,
                        if (m.bodyVisible) "visível" else "não visto", m.batteryTempC, m.batteryPercent,
                    ),
                )
                if (_loopback.value.port != null) {
                    val nowN = System.nanoTime()
                    rateMeter.snapshot(nowN).filter { it.hz > 0.0 }.forEach {
                        AppLog.i(TAG, "Loopback: %.1f Hz em %s (total %d)".format(it.hz, it.address, it.total))
                    }
                }
            }
        }
    }

    /** Atualiza o corpo e o loopback na tela ~15 vezes por segundo. */
    private suspend fun uiLoop() {
        while (true) {
            delay(66)
            _body.value = latestBody.get()
            if (_loopback.value.port != null) {
                val stats = rateMeter.snapshot(System.nanoTime())
                val rec = synchronized(recentLock) { recent.toList() }
                _loopback.update { it.copy(stats = stats, recent = rec, received = loopbackReceived.get()) }
            }
        }
    }
}
