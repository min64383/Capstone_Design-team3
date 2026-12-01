package hearspace.core.types

import hearspace.core.geometry.Mat4
import hearspace.core.geometry.Vec3

// 데이터 계약 (MVP_SPEC §6). 좌표계는 월드(W, +Y 위)와 카메라(C_cv: +X 오른쪽, +Y 아래, +Z 앞)만 쓴다.

/** ARCore 추적 상태를 core 타입으로 옮긴 것. */
enum class TrackingState { TRACKING, PAUSED, STOPPED }

/** 대표점 계산 방식 (§7.4). */
enum class RepStrategy { CENTROID, NEAREST, CORRIDOR_NEAREST, CORRIDOR_BAND }

/** 통로 안 부분의 높이 분류 (§7.4). */
enum class HeightClass { FLOOR, BODY, HEAD }

/** 느린 경로 입력으로 쓸 ARCore 깊이 종류(F6): 일반(평활·채움, 30 Hz) 또는 원시(+신뢰도, 10~30 Hz). */
enum class DepthSource { SMOOTHED, RAW }

/**
 * ARCore 카메라 설정의 깊이 센서(ToF) 사용(M47, `depth.sensorUsage`). AUTO = 설정을 고르지 않음(ARCore 기본 선택, 지금 동작),
 * DO_NOT_USE·REQUIRE_AND_USE = 그 깊이 센서 사용의 카메라 설정만 고른다. 앱 전용(재생은 쓰지 않음).
 */
enum class DepthSensorUsage { AUTO, DO_NOT_USE, REQUIRE_AND_USE }

/** 깊이 영상 앞단 ③ 평면 추출(IMPROVE_SPEC §6.1.1 M13.1c): NONE = 안 함(기준선), RANSAC = 바닥·벽 평면. */
enum class PlaneMode { NONE, RANSAC }

/** 깊이 영상 영역 분할(IMPROVE_SPEC §6 C3, M13.1 ②): NONE = 끔(기준선), REGION = 깊이 연속 영역 키우기. */
enum class SegmentMode { NONE, REGION }

/** RGB 안내 깊이 보정(M13.7): NONE = 끔(기준선), WEIGHTED_MEDIAN = 막 후보 픽셀을 밝기 가중 중앙값으로. */
/**
 * RGB 안내 깊이 보정 방식(M13.7, M23). WEIGHTED_MEDIAN = 막 후보를 밝기 가중 중앙값으로([hearspace.core.frontend.RgbGuide]),
 * EDGE = RGB 경계 위치로 앞·뒤 면 깊이에 옮김(Ra, [hearspace.core.frontend.RgbEdge]), EDGE_MARGIN = EDGE + 배경 당김을 배경 깊이로(Rb).
 * EDGE·EDGE_MARGIN에서 RGB 경계가 없거나 바닥 경계인 막은 WEIGHTED_MEDIAN으로 처리한다.
 */
enum class RgbGuideMode { NONE, WEIGHTED_MEDIAN, EDGE, EDGE_MARGIN }

/** RGB 안내 깊이 보정(M13.7)에 쓰는 같은 카메라의 밝기 영상. [K]는 이 영상의 내부 파라미터, [luma]는 행 우선 0~255. */
class GuideImage(val tCaptureNs: Long, val luma: ByteArray, val K: Intrinsics)

/**
 * ARCore 의미 영상(M49): 화소 값 = [SemanticLabel.pixel]. [K]·[worldFromCam]은 이 영상 촬영 시각의 내부 파라미터와 C_cv → W 자세.
 * 깊이 장에는 그 깊이를 전달한 프레임까지 받은 가장 최근 영상을 붙인다(과거만).
 */
class LabelImage(val tCaptureNs: Long, val labels: ByteArray, val K: Intrinsics, val worldFromCam: hearspace.core.geometry.Mat4) {
    private val camFromWorld = worldFromCam.rigidInverse()

    /** 월드 점 [pW]가 맺히는 화소의 라벨 값. 카메라 뒤이거나 영상 밖이면 −1. */
    fun pixelAt(pW: hearspace.core.geometry.Vec3): Int = indexAt(pW).let { if (it < 0) -1 else labels[it].toInt() and 0xFF }

    /** 월드 점 [pW]가 맺히는 화소의 번호(행 우선). 카메라 뒤이거나 영상 밖이면 −1. */
    fun indexAt(pW: hearspace.core.geometry.Vec3): Int {
        val c = camFromWorld.transformPoint(pW)
        if (c.z <= 0f) return -1
        val u = (K.fx * c.x / c.z + K.cx).toInt()
        val v = (K.fy * c.y / c.z + K.cy).toInt()
        if (u < 0 || v < 0 || u >= K.width || v >= K.height) return -1
        return v * K.width + u
    }
}

/** 바닥 높이 추정 원천(M13.1c): HISTOGRAM = 높이 히스토그램 최빈값(기준선), PLANE = 평면 추출의 바닥(없으면 갱신하지 않고 유지). */
/** SINGLE preserves obstacle guidance; ELEVATION adds diagnostic geometry only. */
enum class FloorMode { SINGLE, ELEVATION }

enum class FloorSource { HISTOGRAM, PLANE }

/**
 * 요소 분해에서 바닥 칸을 가르는 방식(M35, TRISTATE 지도만): BAND = 전역 바닥 추정 + 띠(M32 임시 규칙, 기준선),
 * REGION_PLANE = `floor.regionM` 영역마다 지도 칸에 맞춘 바닥면 + 같은 띠(Patchwork++의 영역별 바닥면).
 */
enum class FloorDecompose { BAND, REGION_PLANE }

/**
 * 통로 판정 방식(M44): BOX = 진행 방향 고정 폭 상자 + 가장자리 구조물 제거(기준선),
 * WALKABLE = 단면마다 보행선을 포함하는 빈 좌우 구간이 몸 폭(`corridor.widthM`)보다 좁을 때만 그 단면의 몸 폭 안 칸을 장애물로(걸을 수 있는 영역, M44 첫 설계 F),
 * BOUNDARY = BOX에서 진행 방향 ±α 안의 길게 이어진 옆 경계(벽)를 더 빼되 양쪽 경계 사이가 몸 폭보다 좁은 곳은 남김(M44 재설계).
 */
enum class CorridorJudgeMode { BOX, WALKABLE, BOUNDARY, LABEL }

/**
 * 지도 갱신 규칙(IMPROVE_SPEC §6.1.1): HITS = 관측 횟수·점수(기준선), LOG_ODDS = 로그 오즈 점유(OctoMap, M13.2),
 * TSDF = 부호 있는 거리의 가중 평균, 표면 근처 칸만 점유(M13.6).
 */
enum class MapMode { HITS, LOG_ODDS, TSDF, TRISTATE }

/**
 * HITS의 표 세기(M13.5): NONE = 깊이 한 장에 한 표(기준선), DISTANCE = 한 장의 표를 거리 가중치 min(1, (`map.weightRefM` / 거리)²)로.
 * 근거: 평평한 바닥 실측(`tools/analysis/depth_error.py`)에서 1.5~2 m 바닥 σ 3~7 cm, 2 m 밖은 꼬리(10 cm 넘게 벗어난 점) 50~60%.
 */
enum class HitWeighting { NONE, DISTANCE, CONFIDENCE }

/**
 * HITS 빈 곳 감쇠 한 번의 세기(M54 결과 검토, 사용자 제안): NONE = `map.decayPerObservation` 그대로(기준선), CONFIDENCE = 그 칸을 비었다고 본
 * 깊이 화소의 원시 신뢰도 구간 지도 무게(`depth.mapConfidenceWeights`)를 곱함. 점유 격자에서 차지·빈 증거는 같은 센서 모형에서 나오므로(Thrun 2005)
 * 표에 신뢰도 무게를 주면 감쇠에도 같은 무게를 준다. `map.hitWeighting` CONFIDENCE일 때만.
 */
enum class DecayWeighting { NONE, CONFIDENCE }

/**
 * 지도에 넣는 사람·차량(`vision.movingLabels`) 라벨 화소의 깊이 원천(M54): SMOOTHED = 평활 화소 그대로(기준선), RAW = 평활 화소는 지도·빈 곳 감쇠에서
 * 빼고(후보 세기용 이번 장 점에는 남김) 새 원시 장의 같은 라벨 원시 점(신뢰도 ≥ `vision.movableRawMinConfidence`)을 넣는다.
 */
enum class MovableDepth { SMOOTHED, RAW }

/** 장애물 원천 O(`vision.obstacleDepth` RAW)에서 원시가 없는 장애물 라벨 화소(M56 3.7절): SMOOTHED = 평활로 채움(M55 O), NONE = 채우지 않음(P처럼 판). */
enum class ObstacleFill { SMOOTHED, NONE }

/** 바닥 높이 히스토그램의 점 무게(M54): NONE = 한 점 하나(기준선), CONFIDENCE = 그 자리 원시 신뢰도 구간의 바닥 무게(`depth.floorConfidenceWeights`). */
/** DISTANCE(M55): 지도와 같은 거리 무게 min(1, (`map.weightRefM`/거리)²) — 깊이 오차가 거리에 따라 커져 가까운 바닥을 더 믿는다. */
enum class FloorWeighting { NONE, CONFIDENCE, DISTANCE }

/** TRISTATE 관측 가중 곡선(M33). */
enum class TriWeight { SIGMA, SIGMA_INCIDENCE, DISTANCE }

/** TRISTATE 빈 증거 판정(M33). */
enum class TriFree { RAY, PROJECTION }

/** TRISTATE 빈 곳 판정(M33). NOT_OCCUPIED = M32(기록이 있고 점유가 아님), EVIDENCE = F > H이고 F ≥ `minPrecision`. */
enum class TriFreeRule { NOT_OCCUPIED, EVIDENCE }

/** 로컬 맵의 건강 상태. */
enum class MapHealth { OK, DEGRADED }

/** RGB 의미 인식 없이 Depth/복셀 기하로 분류한 실내 보행 공간 형태. */
enum class IndoorGeometryType {
    FLAT,
    OCCUPIED,
    WALL,
    OVERHANG,
    STEP_UP,
    STEP_DOWN,
    STAIRS_UP,
    STAIRS_DOWN,
    SLOPE_UP,
    SLOPE_DOWN,
    FLOOR_LOSS,
    NARROW_PASSAGE,
    OPENING,
    UNKNOWN,
}

/** 거리 bin 하나의 지면 높이 추정. heightM=null이면 신뢰 가능한 지면 관측이 없었다. */
data class GroundProfileBin(
    val alongStartM: Float,
    val alongEndM: Float,
    val heightM: Float?,
    val nPoints: Int,
)

/** 한 형태 후보. distanceM은 사용자 진행방향 기준 가장 가까운 위치. */
data class GeometryFinding(
    val type: IndoorGeometryType,
    val distanceM: Float,
    val confidence: Float,
    val detail: String = "",
)

/** 한 깊이 프레임에서 얻은 실내 기하 분석 결과. 사용자 안내에는 아직 직접 연결하지 않는다. */
data class IndoorGeometryResult(
    val primary: IndoorGeometryType,
    val findings: List<GeometryFinding>,
    val groundProfile: List<GroundProfileBin>,
)

/** 진행 방향 거리 구간 (§7.5). */
enum class Band { STOP, WARN, SILENT }

/** 장애물 음원의 음색 (§7.6). */
enum class SoundKind { FLOOR_PULSE, HEAD_TONE }

/** 안내 상태 기계의 상태 (§7.5). */
enum class GuidanceState { NORMAL, DEGRADED, UNKNOWN, PAUSED }

/** 비공간 알림음 (§7.6: 시작, 준비 완료, 정지, 확인 불가, 준비 대기 중 반복음 — M9). */
enum class AlertKind { START, READY, PAUSE, UNKNOWN, WAITING }

/**
 * 안내 도중 확인 불가의 단계(2026-12-01). 음원은 두 단계 모두 끈다(§2.2-4·5). 다른 것은 알리는 방식뿐:
 * [CHECKING] = 들어간 뒤 `state.checkingS`까지(짧은 끊김, 똑 소리만), [LOST] = 그 뒤(경고음·진동·"잠시 멈춰 주세요").
 * 시작·재개 뒤 준비 대기와 확인 불가가 아닐 때는 [NONE].
 */
enum class LossLevel { NONE, CHECKING, LOST }

/** 핀홀 내부 파라미터(픽셀). C_cv 규약으로 역투영할 때 쓴다. */
data class Intrinsics(
    val fx: Float,
    val fy: Float,
    val cx: Float,
    val cy: Float,
    val width: Int,
    val height: Int,
)

/** 빠른 경로 입력. ARCore 프레임마다 하나. */
data class PoseFrame(
    val tCaptureNs: Long,
    val tracking: TrackingState,
    /** C_cv → W 변환. */
    val worldFromCam: Mat4,
)

/**
 * 느린 경로 입력. 배열은 생성 후 수정하지 않는다(원시 배열은 성능 때문에 그대로 쓴다).
 * 동등성은 배열 내용으로 비교한다.
 */
data class DepthFrame(
    val tCaptureNs: Long,
    /** 행 우선 `K.width × K.height`, 0 = 무효. */
    val depthMm: ShortArray,
    /** 0~255, 없으면 null. */
    val confidence: ByteArray?,
    val K: Intrinsics,
    /** 깊이 촬영 시각의 C_cv → W 변환. */
    val worldFromCam: Mat4,
    /** "arcore_depth" | "arcore_raw_depth" | "synthetic" */
    val source: String,
    /** RGB 안내 보정용 밝기 영상(과거 것만, M13.7). 없으면 null. 같음 비교에는 넣지 않는다. */
    val guide: GuideImage? = null,
    /**
     * 화소마다 깊이의 출처(M37, 재생 전용 학습형 장): [PIXEL_MEASURED] 설정 원천의 측정값, [PIXEL_LEARNED] 학습형, [PIXEL_SMOOTHED_FILL] 평활 채움.
     * null이면 모두 측정값. 3상태 지도가 출처별 오차 σ를 쓴다([DepthConfig.sigmaM]).
     */
    val pixelSource: ByteArray? = null,
    /** 의미 영상(M49, 과거 것만). 없으면 null. 같음 비교에는 넣지 않는다. */
    val labels: LabelImage? = null,
    /** 이 깊이를 전달한 프레임까지 받은 가장 최근 원시 깊이 장(M49 `track.measureFrom` RAW_MASK). 없으면 null. 같음 비교에는 넣지 않는다. */
    val raw: DepthFrame? = null,
) {
    companion object {
        const val PIXEL_MEASURED = 0
        const val PIXEL_LEARNED = 1
        const val PIXEL_SMOOTHED_FILL = 2
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DepthFrame) return false
        return tCaptureNs == other.tCaptureNs &&
            depthMm.contentEquals(other.depthMm) &&
            (confidence?.contentEquals(other.confidence) ?: (other.confidence == null)) &&
            K == other.K &&
            worldFromCam == other.worldFromCam &&
            source == other.source &&
            (pixelSource?.contentEquals(other.pixelSource) ?: (other.pixelSource == null))
    }

    override fun hashCode(): Int {
        var h = tCaptureNs.hashCode()
        h = 31 * h + depthMm.contentHashCode()
        h = 31 * h + (confidence?.contentHashCode() ?: 0)
        h = 31 * h + K.hashCode()
        h = 31 * h + worldFromCam.hashCode()
        h = 31 * h + source.hashCode()
        h = 31 * h + (pixelSource?.contentHashCode() ?: 0)
        return h
    }
}

/** 추적 중인 장애물 하나. */
data class Obstacle(
    val id: Int,
    /** 설정에서 선택한 방식의 대표점(월드). */
    val repPointW: Vec3,
    /** 세 방식 모두의 대표점(디버그·비교용). */
    val repCandidatesW: Map<RepStrategy, Vec3>,
    val aabbMinW: Vec3,
    val aabbMaxW: Vec3,
    val heightClass: HeightClass,
    val inCorridor: Boolean,
    val confidence: Float,
    val lastSeenNs: Long,
    val nObservations: Int,
    /** 수평 속도(m/s, M48 `track.motion` KALMAN). 칼만이 없으면 null. */
    val velocityW: Vec3? = null,
    /** 칼만 위치(이번 장 대표점을 거른 값, M48). */
    val motionRepW: Vec3? = null,
    /** 움직임 판정(M48 설계 3.3절). true면 [repPointW]는 물체 좌표 HITS 점유 칸의 대표점이다. */
    val moving: Boolean = false,
    /** 위치·속도 표준편차(공분산 대각 평균의 제곱근). 칼만이 없으면 NaN. */
    val positionSigmaM: Float = Float.NaN,
    val velocitySigmaMps: Float = Float.NaN,
    /** Current-depth near STOP candidate; independent of persistent map occupancy/track identity. */
    val earlyStop: Boolean = false,
)

/** 느린 경로의 출력. */
data class ObstacleSnapshot(
    /** 이 스냅샷을 만든 깊이의 촬영 시각. 정보 나이의 기준이다. */
    val tCaptureNs: Long,
    val obstacles: List<Obstacle>,
    val floorY: Float?,
    val mapHealth: MapHealth,
)

/** 음원 하나에 대한 렌더링 명령. */
data class AudioCmd(
    val obstacleId: Int,
    /** 머리 기준 방위각, 오른쪽 +. */
    val azimuthDeg: Float,
    val distanceM: Float,
    val band: Band,
    val sound: SoundKind,
    val infoAgeMs: Float,
    /** 진행 통로 안의 물체인지. 기존 생성 코드와 호환되도록 기본값 true. */
    val inCorridor: Boolean = true,
    /** 대표점의 월드 Y - 머리 월드 Y(m). 위가 +. 기존 호출은 같은 높이(0m)로 취급. */
    val heightDeltaM: Float = 0f,
)

/** 오디오 블록마다 계산하는 빠른 경로의 출력. */
data class GuidanceOutput(
    val tBlockNs: Long,
    val state: GuidanceState,
    val commands: List<AudioCmd>,
    val headingDeg: Float,
    /** 상태 전이 시에만 값이 있다(1회 알림). */
    val alert: AlertKind?,
    /** 안내 도중 확인 불가의 단계(화면이 짧은 끊김과 긴 끊김을 다르게 보인다). */
    val loss: LossLevel = LossLevel.NONE,
)

