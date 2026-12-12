package com.camfbt.app.trackers

import com.camfbt.app.calibration.Calibration
import com.camfbt.app.filters.OneEuroVec3
import com.camfbt.app.math3d.Basis
import com.camfbt.app.math3d.CoordinateConversion
import com.camfbt.app.math3d.Quat
import com.camfbt.app.math3d.Vec3
import com.camfbt.app.pose.Lm
import com.camfbt.app.pose.PoseFrame
import kotlin.math.abs

/** Opções do cálculo dos trackers. */
data class SolverConfig(
    val visibilityThreshold: Float = 0.5f,
    val swapLeftRight: Boolean = false,
    val trackRootMotion: Boolean = false,
    val groundLock: Boolean = true,
)

/** Saída do solver antes dos filtros. */
class RawBody(
    val joints: Array<Vec3>,
    val confidence: FloatArray,
    val trackers: Map<TrackerId, TrackerPose>,
    val head: Vec3?,
    val leftFootContact: Boolean,
    val rightFootContact: Boolean,
)

/**
 * Transforma os 33 pontos do MediaPipe em trackers do VRChat (posição + rotação).
 *
 * Passos:
 * 1. Converte para o padrão Unity (Y para cima) e, se pedido, troca esquerda/direita.
 * 2. Pontos com visibilidade abaixo do limite: segura a última posição boa e reduz a confiança aos poucos.
 * 3. (Opcional) deslocamento do corpo na sala, estimado pela imagem 2D.
 * 4. Aplica a calibração (rotação + escala) e o chão ([GroundLock]).
 * 5. Monta uma base ortonormal (direita, cima, frente) para cada tracker e vira quaternion.
 */
class BodySolver {

    private val lastGood = arrayOfNulls<Vec3>(Lm.COUNT)
    private val conf = FloatArray(Lm.COUNT)
    private val ground = GroundLock()
    private val rootFilter = OneEuroVec3(minCutoff = 0.4f, beta = 0.6f)
    private var autoOrigin: Vec3? = null
    private val lastRotation = HashMap<TrackerId, Quat>()

    fun reset() {
        lastGood.fill(null)
        conf.fill(0f)
        ground.reset()
        rootFilter.reset()
        autoOrigin = null
        lastRotation.clear()
    }

    fun solve(frame: PoseFrame, cal: Calibration, cfg: SolverConfig, dt: Float): RawBody {
        // 1. Padrão Unity (+ troca esquerda/direita)
        val (cam, vis) = toUnityCamera(frame, cfg.swapLeftRight)

        // 2. Visibilidade: segura o último ponto bom
        for (i in 0 until Lm.COUNT) {
            if (vis[i] >= cfg.visibilityThreshold) {
                lastGood[i] = cam[i]
                conf[i] = vis[i]
            } else {
                val held = lastGood[i]
                if (held != null) {
                    cam[i] = held
                    conf[i] *= CONFIDENCE_DECAY
                } else {
                    conf[i] = vis[i]
                }
            }
        }

        // 3. Deslocamento na sala (relativo à origem da calibração)
        var rootRel = Vec3.ZERO
        if (cfg.trackRootMotion) {
            val root = estimateRoot(frame, cfg.swapLeftRight)
            if (root != null) {
                val origin = if (cal.calibrated) cal.originCam else (autoOrigin ?: root.also { autoOrigin = it })
                rootRel = rootFilter.filter(root - origin, dt)
            }
        }

        // 4. Calibração + chão
        val joints = Array(Lm.COUNT) { cal.toWorld(cam[it] + rootRel) }
        if (cfg.groundLock) {
            ground.apply(joints, dt)
        } else {
            for (i in joints.indices) joints[i] = Vec3(joints[i].x, joints[i].y + cal.floorOffset, joints[i].z)
            for (i in joints.indices) if (joints[i].y < 0f) joints[i] = Vec3(joints[i].x, 0f, joints[i].z)
        }

        // 5. Trackers
        val trackers = HashMap<TrackerId, TrackerPose>(TrackerId.entries.size)
        val j = joints
        val hipC = Vec3.mid(j[Lm.LEFT_HIP], j[Lm.RIGHT_HIP])
        val shC = Vec3.mid(j[Lm.LEFT_SHOULDER], j[Lm.RIGHT_SHOULDER])
        val spineUp = shC - hipC
        val hipRight = j[Lm.RIGHT_HIP] - j[Lm.LEFT_HIP]
        val shoulderRight = j[Lm.RIGHT_SHOULDER] - j[Lm.LEFT_SHOULDER]

        // Quadril: meio dos quadris; direita = quadril esq -> dir; cima = coluna.
        put(trackers, TrackerId.HIP, hipC, Basis.fromUpRight(spineUp, hipRight), Lm.LEFT_HIP, Lm.RIGHT_HIP, Lm.LEFT_SHOULDER, Lm.RIGHT_SHOULDER)
        // Peito: 70% do caminho do quadril aos ombros; direita = ombros; cima = coluna.
        put(trackers, TrackerId.CHEST, Vec3.lerp(hipC, shC, 0.7f), Basis.fromUpRight(spineUp, shoulderRight), Lm.LEFT_SHOULDER, Lm.RIGHT_SHOULDER, Lm.LEFT_HIP, Lm.RIGHT_HIP)

        // Pés: entre tornozelo e ponta; frente = calcanhar -> ponta; cima = do meio do pé para o tornozelo.
        for (left in listOf(true, false)) {
            val ankle = j[if (left) Lm.LEFT_ANKLE else Lm.RIGHT_ANKLE]
            val heel = j[if (left) Lm.LEFT_HEEL else Lm.RIGHT_HEEL]
            val toe = j[if (left) Lm.LEFT_FOOT_INDEX else Lm.RIGHT_FOOT_INDEX]
            val rot = Basis.fromForwardUp(toe - heel, ankle - Vec3.mid(heel, toe))
            put(
                trackers, if (left) TrackerId.LEFT_FOOT else TrackerId.RIGHT_FOOT, Vec3.mid(ankle, toe), rot,
                if (left) Lm.LEFT_ANKLE else Lm.RIGHT_ANKLE, if (left) Lm.LEFT_HEEL else Lm.RIGHT_HEEL,
                if (left) Lm.LEFT_FOOT_INDEX else Lm.RIGHT_FOOT_INDEX,
            )
        }

        // Joelhos: no joelho; cima = joelho -> quadril; direita = eixo da dobra (quadril, joelho, tornozelo),
        // misturado com a direita do quadril quando a perna está quase reta (a dobra fica indefinida).
        for (left in listOf(true, false)) {
            val hip = j[if (left) Lm.LEFT_HIP else Lm.RIGHT_HIP]
            val knee = j[if (left) Lm.LEFT_KNEE else Lm.RIGHT_KNEE]
            val ankle = j[if (left) Lm.LEFT_ANKLE else Lm.RIGHT_ANKLE]
            val right = hingeRight(knee - hip, ankle - knee, hipRight)
            put(
                trackers, if (left) TrackerId.LEFT_KNEE else TrackerId.RIGHT_KNEE, knee, Basis.fromUpRight(hip - knee, right),
                if (left) Lm.LEFT_HIP else Lm.RIGHT_HIP, if (left) Lm.LEFT_KNEE else Lm.RIGHT_KNEE,
                if (left) Lm.LEFT_ANKLE else Lm.RIGHT_ANKLE,
            )
        }

        // Cotovelos: no cotovelo; cima = cotovelo -> ombro; direita = eixo da dobra do braço ou dos ombros.
        for (left in listOf(true, false)) {
            val shoulder = j[if (left) Lm.LEFT_SHOULDER else Lm.RIGHT_SHOULDER]
            val elbow = j[if (left) Lm.LEFT_ELBOW else Lm.RIGHT_ELBOW]
            val wrist = j[if (left) Lm.LEFT_WRIST else Lm.RIGHT_WRIST]
            val right = hingeRight(elbow - shoulder, wrist - elbow, shoulderRight)
            put(
                trackers, if (left) TrackerId.LEFT_ELBOW else TrackerId.RIGHT_ELBOW, elbow, Basis.fromUpRight(shoulder - elbow, right),
                if (left) Lm.LEFT_SHOULDER else Lm.RIGHT_SHOULDER, if (left) Lm.LEFT_ELBOW else Lm.RIGHT_ELBOW,
                if (left) Lm.LEFT_WRIST else Lm.RIGHT_WRIST,
            )
        }

        // Cabeça: meio das orelhas, um pouco abaixo (aproxima a raiz da cabeça, não os olhos).
        val head = headPosition(j)

        return RawBody(
            joints = joints,
            confidence = conf.copyOf(),
            trackers = trackers,
            head = head,
            leftFootContact = cfg.groundLock && ground.contact[0],
            rightFootContact = cfg.groundLock && ground.contact[1],
        )
    }

    private fun put(out: HashMap<TrackerId, TrackerPose>, id: TrackerId, pos: Vec3, rot: Quat?, vararg points: Int) {
        val rotation = rot?.takeIf { it.isFinite() } ?: lastRotation[id] ?: Quat.IDENTITY
        lastRotation[id] = rotation
        val c = points.minOf { conf[it] }
        out[id] = TrackerPose(pos, rotation, c)
    }

    private fun headPosition(j: Array<Vec3>): Vec3? {
        val earsOk = conf[Lm.LEFT_EAR] > 0.3f && conf[Lm.RIGHT_EAR] > 0.3f
        val base = when {
            earsOk -> Vec3.mid(j[Lm.LEFT_EAR], j[Lm.RIGHT_EAR])
            conf[Lm.NOSE] > 0.3f -> j[Lm.NOSE]
            else -> return null
        }
        return base - Vec3(0f, HEAD_ROOT_DROP, 0f)
    }

    companion object {
        /** Quanto a confiança cai por frame quando o ponto some. */
        const val CONFIDENCE_DECAY = 0.9f

        /** A raiz da cabeça do avatar fica um pouco abaixo da linha das orelhas (m). */
        const val HEAD_ROOT_DROP = 0.04f

        /**
         * Converte o frame do MediaPipe para o espaço da câmera no padrão Unity, trocando esquerda/direita
         * se pedido. Devolve (pontos, visibilidades) em arrays novos.
         */
        fun toUnityCamera(frame: PoseFrame, swap: Boolean): Pair<Array<Vec3>, FloatArray> {
            val pts = Array(Lm.COUNT) { i ->
                val src = if (swap) Lm.mirror(i) else i
                val w = frame.world[src]
                CoordinateConversion.mediaPipeToUnity(w.x, w.y, w.z)
            }
            val vis = FloatArray(Lm.COUNT) { i -> frame.visibility[if (swap) Lm.mirror(i) else i] }
            return pts to vis
        }

        /**
         * Estima onde o quadril está no espaço da câmera (padrão Unity), usando a imagem 2D:
         * compara o tamanho dos ossos em pixels com o tamanho 3D deles (modelo de câmera pinhole).
         * Profundidade = foco × tamanho_3D / tamanho_2D. Devolve null se não der para estimar.
         */
        fun estimateRoot(frame: PoseFrame, swap: Boolean): Vec3? {
            fun idx(i: Int) = if (swap) Lm.mirror(i) else i
            val segments = arrayOf(
                Lm.LEFT_SHOULDER to Lm.RIGHT_SHOULDER, Lm.LEFT_HIP to Lm.RIGHT_HIP,
                Lm.LEFT_SHOULDER to Lm.LEFT_HIP, Lm.RIGHT_SHOULDER to Lm.RIGHT_HIP,
                Lm.LEFT_HIP to Lm.LEFT_KNEE, Lm.RIGHT_HIP to Lm.RIGHT_KNEE,
                Lm.LEFT_KNEE to Lm.LEFT_ANKLE, Lm.RIGHT_KNEE to Lm.RIGHT_ANKLE,
            )
            var sum3d = 0f
            var sum2d = 0f
            val w = frame.imageWidth.toFloat()
            val h = frame.imageHeight.toFloat()
            for ((a0, b0) in segments) {
                val a = idx(a0)
                val b = idx(b0)
                if (frame.visibility[a] < 0.5f || frame.visibility[b] < 0.5f) continue
                val wa = frame.world[a]
                val wb = frame.world[b]
                val dx3 = wa.x - wb.x
                val dy3 = wa.y - wb.y
                sum3d += kotlin.math.sqrt(dx3 * dx3 + dy3 * dy3)
                val ia = frame.image[a]
                val ib = frame.image[b]
                val dx2 = (ia.x - ib.x) * w
                val dy2 = (ia.y - ib.y) * h
                sum2d += kotlin.math.sqrt(dx2 * dx2 + dy2 * dy2)
            }
            if (sum2d < 10f || sum3d < 0.1f || frame.focalPx <= 0f) return null
            val z = frame.focalPx * sum3d / sum2d
            val hipU = (frame.image[Lm.LEFT_HIP].x + frame.image[Lm.RIGHT_HIP].x) / 2f * w
            val hipV = (frame.image[Lm.LEFT_HIP].y + frame.image[Lm.RIGHT_HIP].y) / 2f * h
            val x = (hipU - w / 2f) * z / frame.focalPx
            val yDown = (hipV - h / 2f) * z / frame.focalPx
            return CoordinateConversion.mediaPipeToUnity(x, yDown, z)
        }

        /**
         * Eixo "direita" de uma articulação que dobra (joelho, cotovelo): perpendicular ao plano
         * dos dois segmentos. Com o membro quase reto usa [fallbackRight]; no meio, mistura os dois.
         */
        fun hingeRight(upper: Vec3, lower: Vec3, fallbackRight: Vec3): Vec3 {
            val n = upper.normalized() cross lower.normalized()
            val sinAngle = n.length()
            val fb = fallbackRight.normalized()
            if (sinAngle < 0.1f) return fb
            var hinge = n / sinAngle
            if ((hinge dot fb) < 0f) hinge = -hinge
            val w = ((sinAngle - 0.1f) / 0.2f).coerceIn(0f, 1f)
            val mixed = fb * (1f - w) + hinge * w
            return if (abs(mixed.length()) < 1e-4f) fb else mixed.normalized()
        }
    }
}
