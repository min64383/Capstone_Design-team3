package hearspace.core.types

import hearspace.core.geometry.Vec3

// 설정 (MVP_SPEC §12). 기본값은 코드에 두지 않는다. 유일한 원본은 app/src/main/assets/config/default.json이다.

/** 전체 설정. [ConfigLoader]로만 만든다. */
data class Config(
    val head: HeadConfig,
    val heading: HeadingConfig,
    val corridor: CorridorConfig,
    val depth: DepthConfig,
    val frontend: FrontendConfig,
    val map: MapConfig,
    val floor: FloorConfig,
    val cluster: ClusterConfig,
    val geometry: GeometryConfig,
    val falsePositiveFilter: FalsePositiveFilterConfig,
    val track: TrackConfig,
    val repPoint: RepPointConfig,
    val policy: PolicyConfig,
    val state: StateConfig,
    val audio: AudioConfig,
    val haptics: HapticsConfig,
    val record: RecordConfig,
    val align: AlignConfig,
    val sonify: SonifyConfig,
    val slowPath: SlowPathConfig,
    val vision: VisionConfig,
    val situation: SituationConfig,
    val signal: SignalConfig,
) {
    /** All live/replay/viewer geometry uses the same measured chest offset when enabled. */
    val headOffsetFromCameraM: Vec3 get() = heading.chestMount?.headOffsetBodyM ?: head.offsetFromCameraM
}

/** 머리 좌표계 설정. */
data class HeadConfig(
    /** 카메라 → 머리 원점 오프셋(월드 수평 기준, 미터). 기준 파지에서 실측. */
    val offsetFromCameraM: Vec3,
)

/** 진행 방향 추정 설정. */
data class HeadingConfig(
    val windowS: Float,
    val minTravelM: Float,
    /** 걷는 중 카메라 옆 흔들림의 표준편차(m). 가중 결합에서 창 이동 방향의 오차 √2·swayM/d를 낸다(M42, 실측 1.4826·MAD). */
    val swayM: Float = 0f,
    /**
     * 카메라 정면(수평)과 걷는 방향 차의 표준편차(°). 0보다 크면(M42) 창 이동 방향과 카메라 정면을 각 오차 분산의 역수로 가중해 더한다
     * (최소 분산 결합). 0 = 끔(기준선: 이동이 [minTravelM] 미만이면 직전 값 유지).
     */
    val cameraSigmaDeg: Float = 0f,
    /** null = existing motion/fusion rule; non-null = rigid chest mount with measured geometry. */
    val chestMount: ChestMountConfig? = null,
)

/** Camera and head must remain rigidly mounted relative to an upright body; independent head yaw is not measured. */
data class ChestMountConfig(
    /** Camera horizontal forward yaw relative to body forward: right is positive, degrees. */
    val yawOffsetDeg: Float,
    /** Camera → head, in body right/up/forward coordinates, meters. Measured together with yaw. */
    val headOffsetBodyM: Vec3,
    /** Reject nearly vertical direction projections; experiment parameter supplied in JSON. */
    val minHorizontalNorm: Float,
)

/** 통로 치수와 가장자리 구조물 판정. */
data class CorridorConfig(
    val widthM: Float,
    val heightM: Float,
    val lengthM: Float,
    val behindM: Float,
    /** 물체의 모든 점이 |좌우| ≥ 이 값인 한쪽 가장자리에 있고 */
    val edgeInnerM: Float,
    /** 진행 방향으로 이 길이 이상 이어지면 나란한 가장자리 구조물(벽·담장·난간)로 보고 안내하지 않는다(v0.2.5). */
    val edgeMinLengthM: Float,
    /**
     * 가장자리 구조물의 길이를 잴 때 통로 밖으로 더 보는 폭(M22 W). 0 = 통로 안 칸만(기준선). 0보다 크면 통로 밖 이 폭까지의 칸과 함께 묶어
     * [edgeMinLengthM] 이상 이어진 묶음의 칸 중 통로 경계에서 한 칸(`map.voxelSizeM`) 안의 칸을 더 뺀다. 통로 경계가 벽면을 가로질러
     * 경계 안 몇 칸만 짧은 조각으로 남아 STOP을 내던 문제(S02 130834·S07 131003). 쓰는 값은 `cluster.epsM`(군집이 이을 거리).
     */
    val edgeOutsideM: Float,
    /**
     * 통로 끝에 잘린 구조물 조각을 군집에서 뺀다(M25 E). 무음 거리(`policy.silentMaxM`)부터 끝 + `cluster.epsM`까지 묶어 끝 너머와 이어진 칸을 뺀다.
     * false = 기준선.
     */
    val cutEnd: Boolean,
    /**
     * 벽 방향 맞춤(M42 C): 통로 방향을 진행 방향 ±α 안에서 주변 점유 칸이 가장 길게 나란히 이어지는 방향으로 맞춘다([wallAlignedHeading]).
     * α = asin((widthM/2 − edgeInnerM)/edgeMinLengthM): 가장자리 구조물 규칙이 이미 "나란한 벽"으로 보는 각. false = 기준선.
     */
    val wallAlign: Boolean = false,
    /** 통로 판정 방식([CorridorJudgeMode], M44). BOX = 기준선. */
    val judge: CorridorJudgeMode = CorridorJudgeMode.BOX,
)

/** 깊이 입력·역투영 설정. */
data class DepthConfig(
    /** 역투영 픽셀 간격(1 = 모든 픽셀). */
    val subsample: Int,
    /** 느린 경로 입력 깊이 종류(F6, M3 비교로 결정). */
    val source: DepthSource,
    /** 원시 깊이 신뢰도(0~255)가 이보다 낮은 픽셀은 무효로 본다. 일반 깊이에는 적용하지 않는다. */
    val minConfidence: Int,
    /**
     * 깊이 점 위치 오차 σ(Z) = σ₀ + k·Z²(카메라 깊이 Z, m)의 계수(M32 TRISTATE 지도의 관측 가중·빈 곳 여유·바닥 띠). M31 오차 모델에서 교차
     * 검사를 통과한 벽 맞춤 값: 원시 σ₀ 0.0057·k 0.0091, 평활 σ₀ −0.0020·k 0.0101(data/sweeps/m31/depth_model). 신뢰도별 k가 단조롭지 않아
     * 신뢰도로는 나누지 않는다(M32 설계 2.1절).
     */
    val rawSigma0M: Float,
    val rawSigmaPerM2: Float,
    val smoothedSigma0M: Float,
    val smoothedSigmaPerM2: Float,
    /**
     * 화소 깊이 오차의 입사각 항(M33, `map.triWeight` SIGMA_INCIDENCE): σ(Z, θ) = √(σ(Z)² + (c·Z·tan θ / f<sub>x</sub>)²). 비스듬한 면에서 한 화소가 덮는
     * 깊이 폭이 Z·tan θ / f<sub>x</sub>다(c = 그 폭에 대한 오차 비율, 화소 안 균일이면 1/√12). 계수는 M33 픽셀 깊이 오차 측정(`depth_error.py --pixel`).
     */
    val rawIncidenceK: Float,
    val smoothedIncidenceK: Float,
    /** 화소 깊이 편향 b(Z) = b₀ + b₁·Z(m, + = 실제보다 가깝게)(M33 `map.triBiasMargin`). 계수는 M33 픽셀 깊이 오차 측정. */
    val rawBias0M: Float,
    val rawBiasPerM: Float,
    val smoothedBias0M: Float,
    val smoothedBiasPerM: Float,
    /**
     * 학습형 깊이 화소의 σ(Z) = σ₀ + k·Z²(M37, 재생 전용 `-PdepthFrom`). 변형마다 원시 σ와 같은 절차(`depth_error.py --model`)로 재서 재생
     * 덮어쓰기로 준다. 기본 0·0은 "재지 않음"이라 학습형 화소가 들어오면 지도가 멈춘다(재지 않은 값을 쓰지 않게).
     */
    val learnedSigma0M: Float = 0f,
    val learnedSigmaPerM2: Float = 0f,
    /** ARCore 카메라 설정의 깊이 센서 사용(M47 ToF 확인). 앱 세션 생성에만 쓴다. */
    val sensorUsage: DepthSensorUsage = DepthSensorUsage.AUTO,
    /**
     * 원시 신뢰도 구간의 아래 끝(M54): [1, 30, 128]이면 구간은 원시 없음(신뢰도 0·깊이 0·영상 밖·`vision.maxLabelAgeMs`보다 오래된 장), 1~29, 30~127, 128 이상.
     */
    val confidenceEdges: List<Int> = listOf(1, 30, 128),
    /**
     * 신뢰도 구간마다 지도 표의 무게(`map.hitWeighting` CONFIDENCE, 원시 없음부터 차례로). M54 0단계 정답 비교(실내 K01·실외 O01·받침대, 1~5 m 합친 σ)의
     * (σ(≥ 128) / σ(구간))²를 [(`map.weightRefM` / `map.radiusM`)², 1]로 자른 값(DECISIONS 2026-11-06, data/sweeps/m54/sigma_table.json).
     */
    val mapConfidenceWeights: List<Float> = listOf(0.37f, 0.16f, 0.57f, 1f),
    /** 신뢰도 구간마다 바닥 히스토그램의 점 무게(`floor.weighting` CONFIDENCE). 같은 방식으로 T 7세션 바닥(RGB·클릭 바닥)에서. */
    val floorConfidenceWeights: List<Float> = listOf(0.16f, 0.18f, 0.16f, 1f),
) {
    /** 원시 신뢰도 [conf](0~255, 원시 없음이면 0) → 구간 번호(0 = 원시 없음). */
    fun confidenceClass(conf: Int): Int {
        var c = 0
        for (e in confidenceEdges) if (conf >= e) c++
        return c
    }

    /** [learnedSigma0M]·[learnedSigmaPerM2]가 재서 주어졌는지. */
    val learnedSigmaSet: Boolean get() = learnedSigma0M != 0f || learnedSigmaPerM2 != 0f

    /**
     * 화소 출처([DepthFrame.pixelSource])별 σ(Z)(M37). 측정 화소는 설정 원천([raw]), 평활 채움은 평활 계수, 학습형은 학습형 계수(입사각 항 없음:
     * 재지 않았다).
     */
    fun sigmaM(raw: Boolean, zM: Float, pixelSource: Int, tanTheta: Float?, fxPx: Float): Float = when (pixelSource) {
        DepthFrame.PIXEL_LEARNED -> (learnedSigma0M + learnedSigmaPerM2 * zM * zM).coerceAtLeast(0f)
        DepthFrame.PIXEL_SMOOTHED_FILL -> if (tanTheta == null) sigmaM(false, zM) else sigmaM(false, zM, tanTheta, fxPx)
        else -> if (tanTheta == null) sigmaM(raw, zM) else sigmaM(raw, zM, tanTheta, fxPx)
    }

    /** 화소 출처별 편향 b(Z)(M37). 학습형 편향은 재지 않아 0. */
    fun biasM(raw: Boolean, zM: Float, pixelSource: Int): Float = when (pixelSource) {
        DepthFrame.PIXEL_LEARNED -> 0f
        DepthFrame.PIXEL_SMOOTHED_FILL -> biasM(false, zM)
        else -> biasM(raw, zM)
    }

    /** 깊이 Z(m)에서 점 위치 오차 σ(m). [raw]면 원시 깊이 계수. 음수가 되는 가까운 거리는 0. */
    fun sigmaM(raw: Boolean, zM: Float): Float =
        (if (raw) rawSigma0M + rawSigmaPerM2 * zM * zM else smoothedSigma0M + smoothedSigmaPerM2 * zM * zM).coerceAtLeast(0f)

    /** 입사각 θ의 tan을 넣은 σ(Z, θ)(M33). [fxPx]는 깊이 영상 초점 거리(화소). */
    fun sigmaM(raw: Boolean, zM: Float, tanTheta: Float, fxPx: Float): Float {
        val s = sigmaM(raw, zM)
        val f = (if (raw) rawIncidenceK else smoothedIncidenceK) * zM * tanTheta / fxPx
        return kotlin.math.sqrt(s * s + f * f)
    }

    /** 깊이 Z(m)의 편향 b(Z)(M33). */
    fun biasM(raw: Boolean, zM: Float): Float = if (raw) rawBias0M + rawBiasPerM * zM else smoothedBias0M + smoothedBiasPerM * zM
}

/**
 * 깊이 영상 앞단(IMPROVE_SPEC §6.1.1 M13.1). ① 경계 판정: 주사선을 선형 조각으로 나눠, 긴 조각 둘 사이를 짧은 경사로 잇는
 * 픽셀(막)을 지도·바닥 추정에 넣지 않는다. [enabled]가 false면 기준선(바이트 동일).
 */
data class FrontendConfig(
    val enabled: Boolean,
    /** 경계로 볼 경사의 최대 길이(픽셀). 이보다 긴 조각은 실제 표면(비스듬한 벽 등)으로 본다. M12.0 실측 막 경사 p90 3~5픽셀. */
    val edgeMaxRampPx: Int,
    /** 경사 양쪽 표면의 맞닿는 끝 깊이 차가 가까운 쪽 깊이의 이 비율을 넘어야 불연속(작은 단차는 경계가 아님). */
    val edgeMinStepRatio: Float,
    /** 픽셀당 깊이 변화가 깊이의 이 비율을 넘는 조각은 경사(막) 후보, 아니면 표면(M13.1a 실측: 막 9~25%, 뒤 배경 끌림 1~3%). */
    val edgeSteepRatio: Float,
    /** 선형 조각 맞춤 허용 오차(깊이에 대한 비율). 양쪽 조각 직선에서 이만큼 안인 경사 픽셀은 표면 끝으로 보고 남긴다. */
    val edgeFitTolRatio: Float,
    /** 수평면 예외(다가가며 보이는 상자 윗면, SC-23): 경사 픽셀들의 높이(중력 방향) 변화가 깊이 변화의 이 배 이하. */
    val levelMaxSlope: Float,
    /** 수평면 예외의 높이 잡음 허용(m). */
    val levelTolM: Float,
    /** 수평면 예외는 카메라보다 이만큼 이상 낮을 때만(카메라 높이의 막은 높이가 같아 보이므로, m). */
    val levelMinBelowCameraM: Float,
    /** ③ 평면 추출(M13.1c). NONE = 안 함(기준선). 아래 값은 RANSAC에서만 쓴다. */
    val planes: PlaneMode,
    /** 평면 허용 오차 = planeTolM + planeTolPerM × 카메라에서 수평거리(깊이 오차가 거리에 비례, m). */
    val planeTolM: Float,
    val planeTolPerM: Float,
    /** 바닥 허용 오차의 거리 비례분(m/m): 평활 깊이의 바닥은 곡선이라 벽보다 크다(M3 실측 0.08, `floor.tolerancePerM`과 같은 값). */
    val floorTolPerM: Float,
    /** 바닥 후보는 카메라보다 이만큼 이상 낮은 점만(m). 가까운 물체 윗면·카메라 앞 잡음 제외. */
    val planeFloorMinBelowM: Float,
    /** 바닥에 필요한 점 수. */
    val floorMinPoints: Int,
    /**
     * 바닥 점의 수평 퍼짐(작은 주축 표준편차) 하한(m). 수직 벽의 점은 수평으로 벽 두께만큼(평활 깊이 잡음 포함 0.05 m 안팎)만
     * 퍼지므로 이보다 작다. 바닥이 시야의 좁은 띠(가까운 1~2 m)에만 보여도(퍼짐 0.25 안팎) 통과해야 한다.
     */
    val floorMinSpreadM: Float,
    /** 바닥 점의 거리 방향 폭(5~95%) 하한(m). 작은 물체 윗면은 이보다 좁다. */
    val floorMinSpanM: Float,
    /** 바닥 추정에 쓰는 점의 수평거리 상한(m). 평활 깊이의 먼 바닥은 비선형으로 위로 휘어 쓰지 않는다. */
    val floorMaxDistM: Float,
    /** 바닥 기울기 하한(m/m, 음수 = 잡음 허용: 깊이 잡음으로 완전한 평면의 기울기가 0 아래로 조금 나온다). */
    val floorMinLiftPerM: Float,
    /** 거리에 따라 들리는 바닥 기울기 상한(m/m). 평활 깊이의 바닥은 멀수록 위로 들려 보인다(M3 실측 약 0.08). */
    val floorMaxLiftPerM: Float,
    /** 바닥 아래 검사: 바닥 선보다 이만큼(m) 넘게 아래인 후보 점이 바닥 점 수의 이 비율을 넘으면 바닥이 아니다(벽 띠·물체 면). */
    val floorUnderM: Float,
    val floorUnderFraction: Float,
    /** 바닥은 카메라보다 이 범위(m)만큼 아래(손에 든 폰 높이의 합리적 범위). */
    val floorMinDropM: Float,
    val floorMaxDropM: Float,
    /** 벽 후보 점의 높이 띠: 카메라보다 이만큼 아래부터(m), 이만큼 위까지(m). 바닥·천장을 뺀다. */
    val wallBandBelowM: Float,
    val wallBandAboveM: Float,
    /** 벽 직선의 최소 점 수·길이(m)·높이 범위(m), 한 장에서 찾을 최대 개수, RANSAC 시도 횟수. */
    val wallMinPoints: Int,
    val wallMinLengthM: Float,
    /**
     * 벽 직선 위 점을 따라가며 간격이 이보다 벌어지면 끊고 가장 긴 연속 구간만 벽으로 본다(m). 연속성 검사가 없으면 상자 앞면과 양쪽 옆 벽의
     * 같은 거리 점이 한 직선으로 이어져 가짜 벽이 됐다(합성 C2 장면). 처리 해상도(`depth.subsample` 2)의 이웃 점 간격은 반경 5 m에서
     * 약 0.08 m라 그 두 배 남짓.
     */
    val wallMaxGapM: Float,
    val wallMinHeightM: Float,
    val wallMaxPlanes: Int,
    val planeIterations: Int,
    /** RGB 안내 깊이 보정(M13.7, [RgbGuideMode]). */
    val rgbGuide: RgbGuideMode,
    /** 보정 창 반경(깊이 픽셀). 실측 막 경사 폭 p50 2~4·p90 3~5픽셀(M13.0)을 덮는 3. */
    val rgbGuideRadiusPx: Int,
    /** 밝기 유사도 σ(0~255). 정지 세션 RGB의 장 간 밝기 잡음 p90 약 4(E01h 151747, 평평한 픽셀)의 3배. */
    val rgbGuideLumaSigma: Float,
    /** 깊이보다 이만큼 이전(ms)의 RGB까지만 쓴다(과거만). 1 m/s·2 m에서 깊이 한 픽셀(약 1.5 cm)이 약 15 ms라 같은 장만 쓰는 20. */
    val rgbMaxAgeMs: Float,
    /** 배경 당김을 옮기는 최대 폭(깊이 화소, `rgbGuide` EDGE_MARGIN). M13 실측 당김 범위(조정용 E01h, 경계에서 약 25화소 안). */
    val rgbMarginMaxPx: Int,
    /**
     * 깊이 영상 영역 분할(C3a, [SegmentMode]). 이웃 깊이 차 기준은 `edgeMinStepRatio`(경계 판정의 단차 기준), 최소 영역 크기는
     * `cluster.minSamples`(격자 픽셀)를 쓴다(새 수치 없음).
     */
    val segment: SegmentMode,
    /**
     * 라벨 경계 띠(M54, 화소): 장애물 역할 라벨(라벨 없음·하늘·나무·구조물·물체·차량·사람·물) 영역의 경계에서 이 거리(깊이 영상 화소) 안의 화소를 원시 유무와
     * 상관없이 무효로 한다. 영역 안쪽은 영역 안쪽 반지름의 절반까지만. 프레임 라벨끼리의 경계는 보지 않는다. 0 = 끔(기준선). 값은 0단계 측정(b = 6).
     */
    val labelBandPx: Int = 0,
    /**
     * 깊이 경계 띠(M56): 0보다 크면 라벨 경계 띠를 깊이 경계 근처(평활 4이웃 차 > 이 배수 × σ_평활(Z) 화소에서 `labelBandPx` 안)에서만 둔다.
     * 0 = 끔(라벨 경계 어디서나, M54). 2 = 프로젝트의 2σ 배수(M32·M33·M54).
     */
    val bandDepthEdgeSigmas: Float = 0f,
    /**
     * 거리 비례 띠(M56, 사용자 제안 "거리 상관없이 5cm 정도"): 0보다 크면 띠 폭(화소) = 이 실제 폭을 경계 옆 가장 가까운 깊이에서 화소로 바꾼 값을
     * [bandMinPx]~`labelBandPx`로 자른 값. 0 = 끔(고정 `labelBandPx`). 근거: M56 0-5 막 반폭 3.5 m 안 3~5 cm, 밖 2~3화소.
     */
    val bandWidthM: Float = 0f,
    /** 거리 비례 띠의 가장 얇은 폭(화소). M56 0-5 먼 곳(3.5~5 m) 막 반폭 2~3화소. */
    val bandMinPx: Int = 0,
    /**
     * 계단 띠(M56, 사용자 "거리 비례 화소를 적게 세는 라벨 띠 규칙을 똑바로"): 0보다 크면 경계 옆 가장 가까운 깊이가 이 거리(m)보다 가까우면
     * `labelBandPx`, 아니면 [bandFarPx]. 0 = 끔. 근거: M56 0-5 막 전체 폭(1.5 m 안 6화소 넘음, 밖 2~3화소). [bandWidthM]보다 먼저 본다.
     */
    val bandNearM: Float = 0f,
    /** 계단 띠의 먼 쪽 폭(화소). */
    val bandFarPx: Int = 0,
    /** 경계 띠의 장애물 역할 라벨(M54 기본: 라벨 없음·하늘·나무·구조물·물체·차량·사람·물). M55 O 조합은 하늘·물을 뺀다(사용자 결정). */
    val bandLabels: Set<SemanticLabel> = setOf(
        SemanticLabel.UNLABELED, SemanticLabel.SKY, SemanticLabel.TREE, SemanticLabel.STRUCTURE, SemanticLabel.OBJECT,
        SemanticLabel.VEHICLE, SemanticLabel.PERSON, SemanticLabel.WATER,
    ),
)

/** 로컬 복셀 맵 설정. */
data class MapConfig(
    val voxelSizeM: Float,
    /** 관측 1회(깊이 1장)당 score 증가량. */
    val hitGain: Float,
    val minHits: Int,
    val minScore: Float,
    val freeMarginM: Float,
    val decayPerObservation: Float,
    val passedMarginM: Float,
    val maxUnseenS: Float,
    val radiusM: Float,
    /** 갱신 규칙. 아래 log·weight·freeMarginRatio 값은 [MapMode.LOG_ODDS]에서만 쓴다(HITS는 위 값만, 기준선 바이트 동일). */
    val mode: MapMode,
    /** 점이 든 칸의 로그 오즈 증가. 기본값은 OctoMap(Hornung 2013) 적중 확률 0.7 = ln(0.7/0.3). */
    val logHit: Float,
    /** 시야 안에서 칸을 지나 더 멀리 보였을 때 증가(음수). OctoMap 빈 칸 확률 0.4 = ln(0.4/0.6). */
    val logMiss: Float,
    /** 로그 오즈 하·상한(OctoMap 0.12·0.97). 상한이 있어 오래 쌓인 칸도 바뀐 관측에 다시 반응한다. 하한에 닿은 칸은 지운다. */
    val logMin: Float,
    val logMax: Float,
    /**
     * 이 값 이상이면 점유. OctoMap 기본(확률 0.5 = 0)은 한 번 맞은 칸도 점유라 상자 둘레의 한 번짜리 점이 대표점을 밀고(SC-09)
     * 물체를 가르고(SC-23) 막을 남겼다(SC-21). 기존 SC를 모두 통과하는 가장 낮은 후보 1.7(약 두 번 연속 관측, 확률 0.85)을 쓴다.
     * 실제 세션이 아니라 합성 장면만으로 골랐다(M13.2, 과적합 방지).
     */
    val logOccupied: Float,
    /** 관측 가중치 = min(1, (weightRefM / 거리)²): 깊이 오차가 거리 제곱으로 커지므로 먼 관측일수록 약하게(m). */
    val weightRefM: Float,
    /** 빈 칸 판정 여유 = max(복셀 크기, 이 비율 × 칸까지 깊이). 고정 여유(`freeMarginM`) 대신 깊이 오차에 비례. */
    val freeMarginRatio: Float,
    /** HITS의 표 세기([HitWeighting]). DISTANCE면 점유 문턱 `minHits`를 표의 가중합에 적용하고 score 증가에도 같은 가중치를 곱한다. */
    val hitWeighting: HitWeighting,
    /**
     * TSDF(M13.6) 잘림 폭 = max(`tsdfTruncMinM`, `tsdfTruncPerM` × 칸 깊이)(m). 최소는 복셀 두 칸(Voxblox 기본 2~4칸), 거리 비례는 조정용
     * 세션의 깊이 한 장 앞면 퍼짐(캐리어 앞면 p90 − p10 0.06~0.17 m @ 1.5~2.5 m, σ 약 0.02~0.03 × 깊이)의 약 2σ.
     */
    val tsdfTruncMinM: Float,
    val tsdfTruncPerM: Float,
    /**
     * TSDF 가중치 상한. 평균은 최근 관측 이만큼까지만 기억하고, 확실한 빈 곳 관측은 가중치를 `decayPerObservation` / `hitGain`(HITS의
     * 감쇠·증가 비율, 1.5)씩 깎아 0이면 지운다. `minHits`의 두 배(12): 치운 물체가 약 8장(0.27 s) 만에 지워진다(SC-04, HITS는 4장).
     */
    val tsdfMaxWeight: Float,
    /**
     * TSDF 거리 보정의 cos(입사각) 하한. 시선 방향 거리(측정 깊이 − 칸 깊이)를 깊이 영상의 이웃 픽셀로 구한 면 법선과 시선의 cos로 곱해
     * 면에 수직인 거리로 바꾼다(점–평면 거리). 보정 없이는 비스듬한 면(옆 벽·머리 높이 판 아래면)의 칸이 1/cos배 멀게 재져 지워졌다
     * (SC-03·SC-06·SC-22). 하한 0.1 = 복도 반폭 0.5 m를 반경 5 m에서 보는 각(sin ≈ 0.1).
     */
    val tsdfMinCosIncidence: Float,
    /**
     * 인스턴스 지도(IMPROVE_SPEC §6 C3b, M13.3): 깊이 영상 영역(`frontend.segment` REGION 필요)을 지도 물체 번호와 복셀 겹침 투표로
     * 잇고 복셀에 번호를 남긴다. 군집은 같은 번호끼리, 번호 없는 칸은 따로 DBSCAN. 추적은 같은 번호를 먼저 짝짓는다. false = 기준선.
     */
    val instances: Boolean,
    /** HITS 모드에서 현재 점유 증거(hit-equivalent)를 빈 공간 관측 한 번에 얼마나 깎을지. 0이면 기존 누적 hits 동작. */
    val freeEvidenceDecay: Float,
    /**
     * 앞면 뒤 감쇠(M24): 이번 장에 맞지 않았고 투영 화소의 깊이가 칸보다 빈 공간 여유보다 더 가까운 칸(그 시선이 칸 앞에서 면에 닿음)도
     * 빈 공간과 같은 양만큼 감쇠한다. 막·당김 점이 앞면 뒤에 만든 칸은 앞면이 보이는 동안 지워지지 않았다(M23 결과, M24 설계). false = 기준선.
     */
    val decayBehind: Boolean,
    /**
     * TRISTATE(M32): 빈 곳 여유와 안내 대상에서 뺄 바닥 띠의 σ(Z) 배수. 광선은 측정점 앞 max(τ, 배수 × σ)에서 멈추고, 바닥 추정값에서
     * 배수 × σ 안이거나 그보다 낮은 칸은 안내 대상이 아니다(지도에는 남는다, 요소 분해 M35까지의 임시 규칙). 2 = 약 95%.
     */
    val sigmaMultiple: Float,
    /**
     * TRISTATE 점유 문턱: 맞은 증거 H(관측 가중 w = min(1, (반 칸 / σ)²)의 합)가 이 값 이상이고 빈 증거 F 이하가 아니면 점유. 1 = 칸에 든 관측의
     * 위치 정밀도를 합하면 반 칸 하나(깊이 주기와 무관).
     */
    val minPrecision: Float,
    /**
     * TRISTATE 한 장 갱신을 점유 격자 모형에 맞춘다(M33 성질 ①): 그 장에서 맞은 칸은 빈 증거를 받지 않고, 칸마다 맞은·빈 증거를 그 장의 가장
     * 큰 가중으로 한 번씩 더한다(화소 순서와 무관, OctoMap computeUpdate). 아래 tri* 설정은 이것이 켜졌을 때만 쓴다. false = M32.
     */
    val triSameFrame: Boolean,
    /** 관측 가중 곡선(M33 성질 ②). SIGMA = M32 σ(Z), SIGMA_INCIDENCE = σ(Z, θ), DISTANCE = 비교 줄 min(1, (`weightRefM` / 거리)²). */
    val triWeight: TriWeight,
    /**
     * 빈 곳 여유를 칸의 광선 방향 두께와 측정 불확실성으로(M33 성질 ③): max(τ / cos θ, |b(Z)| + 배수 × σ). θ는 그 화소의 면 입사각(하한
     * `tsdfMinCosIncidence`). 비스듬한 면에서는 표면이 칸을 지나도 칸 중심을 지나는 화소 광선이 표면을 τ / cos θ만큼 더 가서 만난다(M13.6 TSDF와
     * 같은 이유). false = M32 max(τ, 배수 × σ).
     */
    val triMargin: Boolean,
    /** 관측이 닿은 칸만 갱신 직전에 H·F에 exp(−Δt / T)를 곱하는 T(s, M33 성질 ⑤). 0 = 끔. */
    val triDecayS: Float,
    /** 비교 줄: H·F 상한(OctoMap clamping의 맞은 관측 수 환산). 0 = 끔. */
    val triClamp: Float,
    /** 빈 증거 판정(M33 성질 ④). RAY = 광선이 지난 칸, PROJECTION = 칸이 투영된 화소의 깊이로. */
    val triFree: TriFree,
    /** 사용자 뒤로 `passedMarginM` 넘게 지나간 칸을 지운다(MVP §7.3). false면 반경·안 보인 시간으로만 지운다(M33 3.8절). */
    val prunePassed: Boolean,
    /** 빈 곳 판정 규칙([TriFreeRule], M33 구현 중 성질로 추가). 복셀 지도의 갱신·점유는 바꾸지 않고 칸 상태 읽기만 바꾼다(평가·M39용). */
    val triFreeRule: TriFreeRule,
    /**
     * 시점 묶음 규칙 RV(M39): 칸마다 시점 묶음을 두고, 묶음 안 n장을 상관 ρ인 등상관 관측으로 보아 맞은·빈 가중 합을 1 + (n − 1)ρ로 나눈다.
     * 묶음끼리는 독립으로 더한다. 0 = 모든 장이 독립(M33 RM). `triSameFrame`일 때만 쓴다. ρ 0.5는 같은 시점 쌍의 표면 오차 상관 0.51(M39 측정).
     */
    val triViewRho: Float,
    /** RV 묶음 경계 거리비 β: 칸까지 거리가 묶음 첫 관측 거리 r₀에서 |ln(r / r₀)| ≥ β이면 새 묶음. 0.25 = 표면 오차 상관이 0.1 아래로 떨어지는 첫 구간(M39 측정). */
    val triViewRangeLn: Float,
    /** RV 묶음 경계 시선각 α(도): 칸에서 본 시선 방향이 묶음 첫 관측과 이만큼 이상 다르면 새 묶음. 40° = 상관이 0 근처인 것을 확인한 각(M39, 작은 각은 측정 부족). */
    val triViewAngleDeg: Float,
    /** 빈 곳 감쇠 세기([DecayWeighting], M54). */
    val decayWeighting: DecayWeighting = DecayWeighting.NONE,
    /**
     * 신뢰도 지도 무게(`hitWeighting` CONFIDENCE)일 때 칸 점유 문턱(가중 표 합, M55). 무게가 구간마다 1 이하라 무게 없는 표로 정한 `minHits`를 그대로 쓰면
     * 신뢰도 중간 화소의 낮은 물체를 놓친다(M54 131039). 값은 낮은 물체 STOP이 `policy.stopM` 전에 나오는 가장 큰 정수에서 정한다(M55 결과).
     * 움직이는 track의 물체 표·칸 라벨 표는 `minHits` 그대로다.
     */
    val weightedMinHits: Float = 6f,
    /** 신뢰도 지도 무게에서 칸 라벨 표가 프레임 역할(건물·`vision.floorishLabels`)인 칸의 점유 문턱(M55 라벨 역할별 문턱). 기본 6. */
    val weightedFrameMinHits: Float = 6f,
    /** true면 라벨 표로 장애물 역할이 정해지지 않은 칸(라벨 표 없음·표 모자람)도 [weightedFrameMinHits]를 쓴다(M55 라벨 시험). false = 장애물 문턱. */
    val weightedUndecidedAsFrame: Boolean = false,
) {
    /** 칸 점유에 쓰는 표 문턱: 신뢰도 지도 무게면 [weightedMinHits], 아니면 [minHits]. */
    val occupiedEvidence: Float get() = if (hitWeighting == HitWeighting.CONFIDENCE) weightedMinHits else minHits.toFloat()
}

/** 바닥 추정 설정. */
data class FloorConfig(
    /** 바닥을 한 번 찾은 뒤에는 직전 바닥 ± 이 범위에서만 찾는다(첫 추정은 카메라보다 낮은 점 전체). */
    val searchBandM: Float,
    /** 바닥 점 판정: |y − floorY| < toleranceM + tolerancePerM × 수평거리. */
    val toleranceM: Float,
    /** 수평거리 1 m당 바닥 허용 오차 증가(실제 깊이는 멀수록 바닥이 위로 퍼져 보인다, M3 실측). */
    val tolerancePerM: Float,
    /** 높이 히스토그램 칸 크기. */
    val binM: Float,
    /** 바닥 높이 지수 평활 계수(새 추정의 비중). */
    val emaAlpha: Float,
    /** 추정에 필요한 최소 후보 점 수. */
    val minPoints: Int,
    /** 바닥보다 이만큼 이상 낮은 점은 내려가는 단차 후보(개수만 기록). */
    val belowMarginM: Float,
    /** 직전 바닥 근처 후보가 모자란 깊이가 이만큼 이어지면 바닥을 잊고 다시 찾는다(v0.2.7). */
    val lostFrames: Int,
    /**
     * 바닥 후보는 카메라보다 이만큼 이상 낮은 점만(M12.1): 손에 든 폰은 가슴 높이라 바닥은 카메라 아래 약 1~1.3 m다.
     * 가까운 물체 윗면이나 벽 면이 보이는 바닥보다 점이 많을 때 바닥이 그리로 올라가는 것을 막는다. M13 1차 시도 실측: 캐리어
     * 윗면(카메라 아래 약 0.5 m)으로 올라가 캐리어 점이 "바닥 아래"로 버려짐. M12.0 실측: 끝 벽 1 m 앞에서 바닥이 시야에서
     * 빠지면 후보가 벽 면뿐이라 탐색 폭 안에서 벽을 타고 약 1 m 올라감. 0이면 카메라보다 낮은 점 전부(기준선).
     */
    val minBelowCameraM: Float,
    /** 바닥 추정 원천(M13.1c). PLANE이면 `frontend.planes`가 RANSAC이어야 한다. */
    val source: FloorSource,
    /**
     * 후보가 모자란 깊이가 `lostFrames`장 이어져도 바닥을 잊지 않는다(M18): 마지막 값을 쓰면서 다음 깊이부터 탐색 폭 없이 다시 찾는다.
     * M12.3 실측: 벽·문 1 m 앞에서 바닥이 시야에서 빠져 잊히면 지도가 멈추고 스냅샷이 비어 2.2~6.8 s 무음(S01 문은 STOP 구간 안).
     * false면 잊는다(v0.2.7 기준선). 기본 true(M18 결과 검토, 2026-10-10).
     */
    val holdWhenLost: Boolean = false,
    /** 요소 분해의 바닥 칸 가르기([FloorDecompose], M35). BAND = 기준선. */
    val decompose: FloorDecompose = FloorDecompose.BAND,
    /**
     * REGION_PLANE의 영역 한 변(m). 원시 깊이 바닥 점의 평면 잔차가 깊이 잡음 σ(Z) 수준(0.044 대 0.045 m)인 가장 큰 크기 2 m
     * (1 m 0.040, 전체 하나 0.054, M35 설계 표 2a).
     */
    val regionM: Float = 2f,
    val mode: FloorMode = FloorMode.SINGLE,
    /** 바닥 높이 히스토그램의 점 무게(M54). NONE = 기준선. 최소 점 수 검사는 무게와 상관없이 점 수로 한다. */
    val weighting: FloorWeighting = FloorWeighting.NONE,
    /** 바닥 모형(M55). LEVEL = 수평 바닥 하나(기준선), PLANE_RAW = 원시 깊이 바닥 점으로 맞춘 기울 수 있는 평면(점을 지도에 넣을지 가를 때만). */
    val model: FloorModel = FloorModel.LEVEL,
    /** PLANE_RAW 후보 원시 점의 신뢰도 하한(M54 정답 비교: 1~29는 틀리고 30 이상은 맞음, `vision.movableRawMinConfidence`와 같은 값). */
    val planeMinConfidence: Int = 30,
    /** PLANE_RAW 평면 기울기 상한(도). 150159 약 10°를 받고 벽·경사로를 바닥으로 잡지 않게(자체 선택). */
    val planeMaxTiltDeg: Float = 15f,
    /** PLANE_RAW RANSAC 반복 수(`frontend.planeIterations`와 같은 값). */
    val planeIterations: Int = 120,
    /**
     * 바닥 높이 히스토그램 후보의 카메라 수평 거리 범위(m, M55). 0·0 = 하한 없음·`map.radiusM`(기준선). 150159처럼 월드가 기울면 먼 바닥이 많아
     * 바닥이 낮게 잡히고 가까운 바닥 점이 띠 위로 올라온다. 가까운 점으로 재면 사용자 앞 바닥에 맞춰진다. 후보 값 1~2 m는 M32 정렬 바닥과 같은 거리.
     */
    val histogramMinDistM: Float = 0f,
    val histogramMaxDistM: Float = 0f,
    /** PLANE_RAW 평면을 맞출 원시 바닥 점을 모으는 시간(s). 월드 기울기는 천천히 변하는 성질이고 물체는 바닥보다 좁아, 모을수록 바닥이 이긴다(자체 선택). */
    val planeWindowS: Float = 3f,
)

/** 바닥 모형(M55). */
enum class FloorModel { LEVEL, PLANE_RAW }

/** 군집·높이 분류 설정. */
data class ClusterConfig(
    val epsM: Float,
    val minSamples: Int,
    val headMinM: Float,
    val bodyMinM: Float,
    /**
     * 벽 칸과 나머지 칸을 따로 군집한다(IMPROVE_SPEC §6 C2, M13.5 뒤). 벽 칸 = 평면 추출(`frontend.planes` RANSAC 필요)의 벽 표가
     * 맞은 장 수의 [wallFraction] 이상. 벽을 빼지 않고 따로 묶으므로 진행 방향의 벽은 그대로 장애물이다(무음 ≠ 장애물 없음).
     * 물체가 막·벽 밑동 칸을 거쳐 벽과 한 덩어리가 되는 것을 막는다. false = 기준선.
     */
    val separateWalls: Boolean,
    val wallFraction: Float,
    /** 1보다 크면 점유 문턱보다 이 배 이상 강한 복셀만 DBSCAN core로 확장하고 약한 복셀은 border로만 붙인다. */
    val coreEvidenceMultiplier: Float,
    /**
     * 같은 라벨 이웃 반경(M56 3.3절, m). [epsM]보다 크면 두 칸의 과반 라벨(`vision.voxelLabels`)이 같을 때(라벨 없음·과반 없음 제외) 이 거리까지
     * 이웃으로 본다. 0 = 끔. 0.30 = 다른 두 물체 사이 같은 라벨 틈(실내 캐리어–종이 상자 0.32 m)보다 작은 가장 큰 5 cm 격자값(사용자 결정).
     */
    val sameLabelEpsM: Float = 0f,
    /**
     * 같은 라벨 연결을 주는 라벨(M56, 사용자 결정): 셀 수 있는 물체 라벨(장애물 묶음에서 라벨 없음을 뺌). 보도·도로·지면·건물·하늘·물은 펼쳐진 면이라
     * 같은 라벨이어도 한 물체라는 근거가 없다(모든 라벨에 주었더니 150159 바닥 결함의 보도 칸이 군집이 되어 실외 경고 6.66 s).
     */
    val sameLabels: Set<SemanticLabel> = setOf(SemanticLabel.TREE, SemanticLabel.STRUCTURE, SemanticLabel.OBJECT, SemanticLabel.VEHICLE, SemanticLabel.PERSON),
)

/** Depth/복셀 기하만으로 실내 보행 형태를 분기하는 실험 모듈 설정. */
data class GeometryConfig(
    /** Legacy field retained for old configs. Activation is floor.mode, not this flag. */
    val enabled: Boolean,
    /** 진행방향 지면 프로파일의 거리 bin 크기(m). */
    val profileBinM: Float,
    /** 한 bin을 유효 지면으로 볼 최소 점 수. */
    val minBinPoints: Int,
    /** 단차로 볼 인접 지면 높이 차(m). */
    val stepHeightM: Float,
    /** 계단으로 볼 같은 방향 단차의 최소 반복 횟수. */
    val stairMinSteps: Int,
    /** 경사로로 볼 최소 절대 경사각(deg). */
    val slopeMinDeg: Float,
    /** 노면 소실 후보의 최소 연속 길이(m). */
    val floorLossMinGapM: Float,
    /** 통로 유효 폭이 이보다 작으면 좁은 통로(m). */
    val narrowPassageM: Float,
    val maxDistanceM: Float = 2.0f,
    val groundHeightRangeM: Float = 0.65f,
    val histogramMinBinM: Float = 0.02f,
    val obstacleMinHeightM: Float = 0.1f,
    val openingWidthFactor: Float = 1.35f,
    val maxStepGapBins: Int = 2,
    val minSlopeBins: Int = 3,
    val unknownConfidence: Float = 0.2f,
    val stepConfidence: Float = 0.75f,
    val flatConfidence: Float = 0.7f,
    val maxConfidence: Float = 0.95f,
    val stairConfidenceBase: Float = 0.65f,
    val stairConfidenceIncrement: Float = 0.1f,
    val slopeConfidenceBase: Float = 0.6f,
    val slopeConfidenceIncrementMax: Float = 0.35f,
    val slopeConfidenceScaleDeg: Float = 30.0f,
    val floorLossConfidenceBase: Float = 0.55f,
    val floorLossConfidencePerBin: Float = 0.08f,
    val floorLossConfidenceMax: Float = 0.9f,
    val occupiedConfidenceBase: Float = 0.5f,
    val structureConfidenceBase: Float = 0.55f,
    val occupiedConfidenceCount: Float = 100.0f,
    val wallConfidenceCount: Float = 120.0f,
    val narrowConfidenceMin: Float = 0.55f,
    val openingConfidence: Float = 0.6f,
)

/** 실측에서 반복된 '통로 전체를 채우는 깊이 sheet' 오인식 실험 필터. 기본은 꺼 둔다. */
data class FalsePositiveFilterConfig(
    val enabled: Boolean,
    val minVoxels: Int,
    val minLateralSpanM: Float,
    val minAlongSpanM: Float,
    /** depth sheet의 가장 가까운 앞쪽 경계. 이보다 가까운 군집은 안전상 필터하지 않는다. */
    val minAlongMinM: Float,
    val minHeightSpanM: Float,
    val maxHeightMinM: Float,
    val minHeightMaxM: Float,
)

/** 추적 설정. */
data class TrackConfig(
    val matchRadiusM: Float,
    val emaAlpha: Float,
    /** 새 군집을 실제 물체로 내보내기 전에 연속해서 관측해야 하는 횟수. */
    val minConfirmObservations: Int,
    /** 군집이 잠깐 빠져도 같은 id를 복구할 수 있도록 내부 track을 유지하는 느린 경로 갱신 횟수. */
    val maxMissedUpdates: Int,
    /** depth sheet 모양([FalsePositiveFilterConfig] 조건)인 군집의 확인 횟수. 지우지 않고 더 오래 확인한다. */
    val suspiciousConfirmObservations: Int,
    /** 확인 횟수로 세는 관측의 최소 confidence(군집 복셀 score 평균). 0이면 모두 센다. */
    val minConfirmConfidence: Float,
    /** 확인 중 이전 중심점(EMA)에서 이보다 멀리 튄 관측은 연속 횟수를 1부터 다시 센다. `matchRadiusM`이면 끈 것과 같다. */
    val maxConfirmCentroidJumpM: Float,
    /**
     * 중심이 `matchRadiusM` 밖으로 튀어도 위에서 본 상자(AABB)가 작은 쪽 면적의 과반 넘게 겹치면 같은 물체로 짝짓는다(M13.3 T1,
     * SORT·AB3DMOT의 겹침 연결). 물체가 하나뿐인 세션에서도 뒤 문 쪽 칸이 붙었다 떨어지며 중심이 튀어 id가 바뀌었다(S02 id 1 → 5 → 7 …).
     * false = 기준선.
     */
    val matchByOverlap: Boolean,
    /**
     * 놓친 track을 다시 잡으면 같은 id로 잇는다(M22 R). 출력된 적 있는 track이 [maxMissedUpdates]를 넘겨 지워질 때 id·마지막 상자·시각을
     * `map.maxUnseenS` 동안 기억하고, 새 track의 상자가 그 상자와 과반 겹치면 그 id를 쓴다. id만 잇고 위치·평활·확인 횟수는 새로 시작한다.
     * false = 기준선.
     */
    val reidLost: Boolean,
    /**
     * 칸 수가 이보다 적은 군집은 의심 군집처럼 `suspiciousConfirmObservations`회 확인 뒤 출력한다(M25 S). 칸 하나가 들고 날 때 생겼다 없어지는
     * 작은 군집의 깜빡임 대응. 0 = 끔(기준선). 쓰는 값은 2 × `cluster.minSamples`.
     */
    val smallClusterVoxels: Int,
    /**
     * 움직이는 장애물(M48, IMPROVE_SPEC §13): NONE = 지금 동작(기준선). KALMAN = track마다 월드 좌표 등속 칼만(측정 = 이번 장 칸),
     * 정지·움직임 분해(움직이는 track의 창 안 점은 정지 지도 대신 물체 좌표 HITS 칸으로), 이번 장 칸 묶음에서 후보 track.
     */
    val motion: MotionMode = MotionMode.NONE,
    /** 칼만 과정 잡음: 이산 백색 가속 표준편차(m/s²). T 클릭 정답 사람 가속 a_M(M48 설계 5.2절). */
    val accelSigmaMps2: Float = 1.13f,
    /** 칼만 측정 잡음 σ_m(Z) = measSigma0M + measSigmaPerM2 × Z²(Z = 카메라에서 측정점까지 m). 정지 물체 이번 장 대표점의 흔들림. */
    val measSigma0M: Float = 0.032f,
    val measSigmaPerM2: Float = 0.0024f,
    /** 움직임 판정 속도 문턱(m/s): 정지 물체 칼만 속도 p99. */
    val minMovingMps: Float = 0.3f,
    /** 움직임 판정 χ² 문턱(자유도 2): 9.21 = 99%. */
    val movingChi2: Float = 9.21f,
    /**
     * 칼만 검증 게이트(자유도 2): 혁신 χ²가 이보다 크면 그 장 측정을 버린다(Bar-Shalom 외 2001, 99% = 9.21). 기본 1e6 = 끔: M48 값 재기에서
     * 9.21로 켜면 정지 장면 측정의 26%를 버리고 그 사이 예측이 흘러 속도가 발산했다(1 s 넘은 track p90 3.96 m/s).
     */
    val validationChi2: Float = 1_000_000f,
    /** 사용자 속도 창(s): 지난 이만큼의 머리 이동(TTC의 다가오는 속도). */
    val userVelocityS: Float = 0.5f,
    /**
     * 칼만 측정점(가까운 면 점)의 방위 중앙값·거리 아래 사분위를 세는 단위(M52 설계 3.3절). CELLS = 이번 장 칸마다 한 번(M48, 기준선).
     * POINTS = 칸마다 그 장에 든 깊이 점 수만큼: 점 하나가 표면 관측 하나다(지도 표와 같은 원리). 칸으로 세면 앞뒤로 길게 퍼진 막이 점 수보다
     * 큰 몫을 가져 사분위가 뒤로 밀렸다(T 접근 3세션 측정점이 몸통 깊이보다 0.12~0.22 m 뒤).
     */
    val measureWeight: MeasureWeight = MeasureWeight.CELLS,
    /**
     * 평활 깊이 뒤처짐(ms, M52 설계 3.4절): `depth.source` SMOOTHED일 때 칼만에 측정을 촬영 시각 − 이 값으로 넣고, 출력은 촬영 시각으로
     * 예측해 낸다(1차 저역 통과의 경사 응답 지연을 되돌림, 과거 값만). 0 = 끔(기준선). 값은 `motion_stats.py ray` P4.
     */
    val depthLagMs: Float = 0f,
    /**
     * track 시작 최대 속도(m/s, M52 설계 3.5절): 필터가 측정을 `map.minHits`개 받기 전에 지난 측정과의 거리가
     * v·Δt + [initGateSigmas]·√(σ_m(이전)² + σ_m(지금)²)을 넘으면 다른 대상과 짝지은 측정으로 보고 그 측정에서 필터·표를 다시 시작한다.
     * 0 = 끔(기준선). 2.5 = 가장 빠른 집단의 최대 보행 속도(Bohannon 1997, 20대 남성 2.53 m/s).
     */
    val initMaxSpeedMps: Float = 0f,
    /** 시작 게이트의 측정 잡음 배수(관례: 2차원 99%에 가까운 3). */
    val initGateSigmas: Float = 3f,
    /**
     * 움직이는 track·후보의 칼만 측정(M49 설계 3.4절). CELLS = 이번 장 평활 칸(기준선). RAW_MASK = 새 원시 깊이 장에서 신뢰도 ≥
     * [rawMinConfidence]이고 의미 영상 라벨이 `vision.movingLabels`이며 창 안인 점의 가까운 면 점, 원시 장의 촬영 시각으로(평활과 섞지 않음).
     * 표·점수(물체가 있는지)는 그대로 평활 칸으로 센다(출력 시점이 원시 10 Hz에 묶이지 않게).
     */
    val measureFrom: MeasureFrom = MeasureFrom.CELLS,
    /** RAW_MASK 원시 점의 신뢰도 하한(M39 원시 규칙: 0인 화소 버림). */
    val rawMinConfidence: Int = 1,
    /**
     * 라벨 판정 중인 후보를 정지 지도로 넘기지 않는다(M55 ②). 후보는 표 6(거리 무게, 평활 30 Hz)이 모였는데 움직임 판정이 안 났으면 "정지 지도가
     * 맡는다"며 지워진다. 라벨 판정은 라벨 영상 6장(16 Hz에서 0.31 s 이상)이 필요한데 가까운 후보의 표 6은 약 0.17 s에 모여, 라벨 모드의 후보는
     * 늘 판정 전에 넘겨진다. 사람 원천(`vision.movableDepth` RAW)은 움직일 수 있는 라벨 평활 점을 정지 지도에 넣지 않아 넘겨받을 곳이 없다
     * (T 150159 P+B+W5: 사람 2 m 안 장의 48%가 빔, 후보가 100~300 ms마다 새로 생겼다 사라짐). true면 라벨 표 점수 > 0이거나 창 안 움직일 수
     * 있는 라벨 원시 점이 `cluster.minSamples` 이상인 후보는 넘기지 않고 라벨 판정을 기다린다(놓침·점수 규칙은 그대로).
     */
    val holdLabelPending: Boolean = false,
    /**
     * 움직이는 물체를 어디에 두는가(M57 설계 3.2절). EXCLUDE = 움직이는 track 창 안 점을 복셀 지도에 넣지 않고 track이 모양 칸을 따로 가짐(기준선,
     * 두 지도). OWNED = 모든 점을 복셀 지도에 넣고, 지난 장 track 창 안에 새로 생긴 칸에 그 track 번호(소유)를 적는다. 움직이는 track이 소유한 칸은
     * 움직이는 칸(칸 군집에서 빠짐, 그 track이 측정한 장에 맞지 않으면 지움)이고, 판정 순간 소유 칸 중 track 다수 라벨과 같거나 라벨 없는 칸이
     * 움직이는 칸이 되며(take 대신), 멈추면 움직이는 칸이 물체 표로 보통 칸이 된다(seed 대신).
     */
    val motionMap: MotionMap = MotionMap.EXCLUDE,
    /**
     * 움직이는 track·후보 창을 속도 반대쪽으로 [gateLagS]·|v|만큼 늘린다(M57 설계 3.2절 규칙 2, 평활 깊이 뒤처짐 M52 0.345 s: 사람 뒤에 남는 평활 점이
     * 창 밖에 떨어져 정지 칸이 됐다). 0 = 끔.
     */
    val gateLagS: Float = 0f,
    /**
     * 시선 그늘(M57 A-1, OWNED만): 움직이는 track마다 매 장 지금 카메라에서 본 그 track 뒤(움직이는 칸의 방위·높이 범위 안, 가까운 면(움직이는 칸 거리의 아래 사분위)에서
     * 뒤로 [shadowDepthM]까지)의 칸 중 칸 라벨이 track 다수 라벨과 같은 칸을 그 track의 움직이는 칸으로 가져온다(깊이 수렴 전 시선 뒤 메아리). 0 = 끔.
     */
    val shadowDepthM: Float = 0f,
    /** 빈 곳 위반을 track마다 새 원시 장마다 세어 `motion_evidence.csv`로 기록만 한다(M57 2단계 값 유도, 판정은 바꾸지 않음). */
    val freeSpaceRecord: Boolean = false,
    /** 빈 곳 위반에 쓰는 원시 화소 신뢰도 하한(지금 점·지난 화소 모두, M56 0-1). */
    val freeSpaceMinConfidence: Int = 30,
    /** 거리 구간 경계(m, 지금 원시 카메라 깊이): 구간 밖 점은 첫·끝 구간으로(M56 0-1 표). */
    val freeSpaceZEdgesM: List<Float> = listOf(0.5f, 1.0f, 1.5f, 2.0f, 2.5f, 3.0f, 3.5f, 4.0f, 4.5f, 5.0f),
    /** 구간마다 되돌아볼 장 수(× [freeSpaceFrameS]): L·Δ ≥ 여유 / v_min인 가장 작은 장 수, 위 끝 12(M57 표 4). */
    val freeSpaceLagFrames: List<Int> = emptyList(),
    /** 구간마다 위반 여유(m): 정지 원시끼리 깊이 차의 묶음별 97.7% 분위수 최댓값(M56 0-2 규칙). */
    val freeSpaceMarginM: List<Float> = emptyList(),
    /** 되돌아보기 한 장의 시간(s): 원시 깊이 간격(M56 0-1, 중앙값 0.1 s). */
    val freeSpaceFrameS: Float = 0.1f,
    /**
     * 움직임 판정의 증거(M57 설계 3.4절). LABEL = track 라벨 표(M49, `vision.label` SEMANTICS일 때, 기준선). FREE_SPACE = 빈 곳 위반 창 S로:
     * 라벨 길(창 칸 다수 라벨이 `vision.movingLabels`이고 S > [freeSpaceThreshold]) 또는 기하 길(나이 ≥ [freeSpaceConvergeS]이고 S > 문턱이
     * [freeSpacePersistFrames] 원시 장 연속), 정지 복귀는 보류 아닌 창에서 S ≤ 문턱이 [freeSpaceWindow]장 연속. 창 비교 합 < [freeSpaceMinCompared]
     * 이거나 창 안 회전 > [freeSpaceMaxRotDegS]면 판정을 미룬다.
     */
    val motionEvidence: MotionEvidence = MotionEvidence.LABEL,
    /** 빈 곳 위반 창의 최대 원시 장 수 W(가장 빠듯한 접근 마감 안의 장 수, M57 2단계 5). */
    val freeSpaceWindow: Int = 5,
    /** 위반 비율 문턱 q_ref(나이 ≥ T_수렴 보류 아닌 정지 창 S의 99% 분위수, M57 2단계 0.112). */
    val freeSpaceThreshold: Float = 1f,
    /** 판정 보류 창 비교 합 하한 N_min(M57 2단계 50). */
    val freeSpaceMinCompared: Int = 50,
    /** 판정 보류 창 안 회전 상한 ω_max(°/s, M57 2단계 100). */
    val freeSpaceMaxRotDegS: Float = 100f,
    /** 새 면 수렴 시간 T_수렴(s): 기하 길은 track 나이가 이만큼 지난 뒤(M57 A-0·2단계 1.5). */
    val freeSpaceConvergeS: Float = 1.5f,
    /** 기하 길 이어짐 원시 장 수 K·W(정지 거짓 판정 ≤ 1/시간 요구, M57 2단계 30). */
    val freeSpacePersistFrames: Int = 30,
    /** 후보·움직이는 track의 물체 단위 점유 문턱(표). 0 = `map.minHits`(기준선). M57: `map.weightedMinHits`와 같게(0-4 문턱 불일치). */
    val objectMinHits: Float = 0f,
    /** 점유한 후보를 판정 전에도 속도 없이 낸다(M57 설계 3.5절). */
    val candidateOutput: Boolean = false,
    /** RAW_MASK 칼만 측정을 움직일 수 있는 라벨 원시 점으로만(기준선 true). false = 창 안 원시 점 중 그 track 소유가 아닌 정지 점유 칸의 점만 뺌(M57). */
    val measureLabels: Boolean = true,
    /**
     * 움직이는 track의 존재 증거(M58 설계 3.1~3.3절). SMOOTHED = 평활 장마다 창 안 평활 칸 군집(기준선). RAW = 칼만이 원시 장으로 갱신되는
     * 움직이는 track은 새 원시 장에서만 센다: 받아들인 원시 측정 = 표·점수 +, 측정 없고 원시 깊이로 예측 자리가 빈 곳 = 점수 − decay, 원시 장
     * 없는 평활 장 = 그대로. 출력 모양은 원시 측정과 평활 칸 중 더 최근 측정에서.
     */
    val existFrom: ExistFrom = ExistFrom.SMOOTHED,
    /**
     * 원시 측정 짝짓기(M59 설계 3.1~3.6절). ALL = 창 안 라벨 원시 점 전부가 측정 하나, 게이트 꺼짐(기준선). GATE(M59 조합) = 측정은 ALL 그대로,
     * 칼만 혁신 χ² ≤ [rawGateChi2]일 때만 갱신(규칙 3), 99% 게이트 반지름이 [maxGateRadiusM]을 넘은 움직이는 track 지우기(규칙 4), 합치기 속도
     * 검정(규칙 6). NEAREST_BLOB(꺼진 옵션) = GATE에 더해 창 안 점을 수평 DBSCAN 덩어리로 나눠 한 덩어리는 한 track만(규칙 1·2·5): 판정·칸 소유가
     * 창 단위라 B-2에서 흔적·중복 출력·정지 거짓 판정이 늘었다(T 150159·150338·150439).
     */
    val rawAssociation: RawAssociation = RawAssociation.ALL,
    /** GATE·NEAREST_BLOB 검증 게이트(자유도 2 χ², 99% = 9.21, Bar-Shalom 외 2001). 깨끗한 짝 89개 최대 6.73(M59 설계 표 3, ALL 측정으로 잼). */
    val rawGateChi2: Float = 9.21f,
    /** GATE·NEAREST_BLOB 지우기: 측정 없이 예측만 하는 움직이는 track의 게이트 반지름 상한(m). 정답 원기둥 반지름 0.2 × 2(두 사람 중심 최소 거리). */
    val maxGateRadiusM: Float = 0.4f,
    /**
     * 합치기 속도 검정(M59 설계 3.5절, 꺼진 옵션): 0.3 m 안 두 track도 속도 차 χ²(자유도 2)가 이를 넘으면 다른 물체. 기본 1e6 = 끔: 9.21로 켜면
     * 후보 칼만이 창 안 섞인 측정으로 확신하며 틀린 속도를 내(T 150439 (0, 1.48) ± 0.19 m/s) 같은 사람의 중복을 남겨 정지 거짓 판정이 났다(M59 B-2).
     */
    val mergeVelChi2: Float = 1_000_000f,
    /**
     * 측정 없이 예측만으로 움직이는 track을 내는 최대 시간(ms): 마지막으로 받아들인 측정의 촬영 시각부터(M58 `existFrom` RAW의 출력 조건, [FarTracker] 지우기).
     * 2026-12-01 전에는 `policy.maxInfoAgeMs`를 같이 썼다. 그 한도를 900 ms로 올릴 때(기기 발열로 스냅샷 나이가 늘어 확인 불가가 잦음) 추적 동작은 바꾸지 않으려고
     * 나눴다. 값 500은 그때까지의 한도(M58 판정이 이 값으로 됨).
     */
    val maxUnmeasuredMs: Float = 500f,
)

/** 원시 측정 짝짓기(M59). */
enum class RawAssociation { ALL, GATE, NEAREST_BLOB }

/** 움직임 판정의 증거(M57). */
enum class MotionEvidence { LABEL, FREE_SPACE }

/** 움직이는 track의 존재 증거 출처(M58). */
enum class ExistFrom { SMOOTHED, RAW }

/** 움직이는 물체를 두는 곳(M57). */
enum class MotionMap { EXCLUDE, OWNED }

/** 움직이는 track 칼만 측정의 원천(M49). */
enum class MeasureFrom { CELLS, RAW_MASK }

/** 움직이는 장애물 처리(M48). */
enum class MotionMode { NONE, KALMAN }

/** 칼만 측정점을 세는 단위(M52). */
enum class MeasureWeight { CELLS, POINTS }

/** 대표점 설정. */
data class RepPointConfig(
    val strategy: RepStrategy,
    /** CORRIDOR_BAND 띠 폭: 가장 앞 칸에서 이만큼 안의 통로 안 칸으로 좌우를 낸다(M21, 실측 꼬리 p90에서). */
    val bandM: Float,
    /** 같은 거리 후보를 통로 좌표로 정렬하는 실험. 높이·피치가 달라지므로 청취 검증 전 기본 꺼짐. */
    val stableTies: Boolean = false,
)

/** 거리 구간·음원 선택 설정. */
data class PolicyConfig(
    val stopM: Float,
    val warnMaxM: Float,
    val silentMaxM: Float,
    val hysteresisM: Float,
    val maxSources: Int,
    val maxInfoAgeMs: Float,
    val prioritizeStop: Boolean = false,
    /** 움직이는 물체 TTC STOP 문턱(s, M48): 성공 기준 ①. */
    val ttcStopS: Float = 1f,
    /** 움직이는 물체를 가깝게 보는 표준편차 배수(M48): 2 = 한쪽 97.7%. */
    val motionSigmaMultiple: Float = 2f,
    /** null = OFF. Fresh near-field support can warn before accumulated map occupancy. */
    val nearStop: NearStopConfig? = null,
)

data class NearStopConfig(
    val minVoxels: Int,
    val minHeightSpanM: Float,
    val minLateralSpanM: Float,
    val minAboveFloorM: Float,
    val confirmFrames: Int,
    val maxGapMs: Float,
    val maxAgeMs: Float,
    val confirmMinLateralSpanM: Float = minLateralSpanM,
)

/** 안내 상태 기계 설정. */
data class StateConfig(
    val recoverFrames: Int,
    val recoverScoreScale: Float,
    val unknownRepeatS: Float,
    /** 연속 자세 사이 이동 속도가 이보다 크면 자세 불연속(월드 좌표 재정렬)으로 본다. */
    val maxSpeedMps: Float,
    /** 연속 자세 사이 회전 각속도가 이보다 크면 자세 불연속으로 본다. */
    val maxAngularSpeedDps: Float,
    /**
     * 안내 도중 확인 불가에서 경고(UNKNOWN 알림)를 내기까지의 시간(s, 2026-12-01). 그 전에는 [checkingTickS]마다 대기음(WAITING)만 낸다.
     * 1.5 = 12-01 리허설 S10 5분 걷기에서 900 ms 한도로 남는 끊김 10번 중 9번(0.4~1.3 s)을 가볍게 넘기는 값(Claude 의견, 사용자 승인).
     * 0이면 예전처럼 들어가자마자 경고. 자세 불연속(지도 초기화)은 이 값과 상관없이 바로 경고한다.
     */
    val checkingS: Float = 1.5f,
    /** 짧은 끊김 동안 대기음 간격(s). 끊긴 동안 계속 들려 무음이 안전으로 들리지 않게(§2.2-5). */
    val checkingTickS: Float = 0.5f,
)

/** 오디오 렌더링 설정. */
data class AudioConfig(
    val sampleRate: Int,
    val blockSize: Int,
    val masterGainDb: Float,

    /** 단순 비프 프로토타입의 음높이. */
    val toneHz: Float,

    /** 한 번 울릴 때 실제 소리가 나는 시간. */
    val beepOnMs: Float,

    /** 가까운 장애물의 비프 반복 주기. */
    val nearPeriodMs: Float,

    /** 먼 장애물의 비프 반복 주기. */
    val farPeriodMs: Float,

    /** 뒤쪽(|방위각| > 90°) 장애물의 음높이. */
    val rearToneHz: Float,

    /** 완전히 옆(±90°)일 때 두 귀 시간차. */
    val maxItdMs: Float,

    // --- HRTF 바이노럴 렌더러 (M6, §7.6). 위 비프 키는 SimpleBeepRenderer 전용 ---

    /** FLOOR_PULSE 버스트 길이(분홍 잡음 + 포락선). */
    val pulseMs: Float,
    /** WARN 구간 반복 주기: 거리 warnMaxM에서 이 값. */
    val warnFarPeriodMs: Float,
    /** WARN 구간 반복 주기: 거리 stopM에서 이 값(사이는 선형). */
    val warnNearPeriodMs: Float,
    /** STOP 구간 반복 주기. */
    val stopPeriodMs: Float,
    /** STOP 구간 음량 상승. */
    val stopGainDb: Float,
    /** HEAD_TONE 버스트의 음높이(고역 강조, 높이는 음색으로 구분). */
    val headToneHz: Float,
    /** 상태 알림음(비공간) 음량. */
    val alertGainDb: Float,
    /** 출력 리미터 상한(선형 진폭, 0~1). */
    val limiterCeiling: Float,
    /** `AudioTrack` 버퍼 크기(블록 수). 작을수록 출력 지연이 짧고 끊김 위험이 크다(M7 S10: 4 → 끊김, 8 → 약 52 ms·끊김 0). */
    val bufferBlocks: Int,
    /** 기기의 안내 음량에 곱할 Android TTS 이득. 옛 설정에는 중립값을 쓴다. */
    val ttsVolume: Float = 1f,
    /** 발화 중 장애물 소리에 곱하는 이득. 옛 설정과 PC 재생은 기존 음량을 유지한다. */
    val ttsObstacleGain: Float = 1f,
)

/** 상태 전이별 진동 길이(ms, §9.3, 가설 — 사용자 평가에서 조정). */
data class HapticsConfig(
    /** 준비 완료: 짧게 1회. */
    val readyMs: Int,
    /** 일시정지: 짧게 2회(각 [pauseMs], 사이 [pauseGapMs]). */
    val pauseMs: Int,
    val pauseGapMs: Int,
    /** 확인 불가: 길게 1회. */
    val unknownMs: Int,
    /** 종료: 길게 1회. */
    val exitMs: Int,
)

/** 녹화 저장 간격 설정. */
data class RecordConfig(
    val depthEveryN: Int,
    val rgbEveryN: Int,
    /** device.csv(발열·배터리) 기록 주기. */
    val deviceLogIntervalS: Float,
    /** 앱이 남길 실시간 실행 로그(`runs/<시각>/`) 수. 새 실행마다 오래된 것부터 지운다(M40, A1 FA4). */
    val maxRuns: Int,
)

/**
 * 느린 경로 주기 상한(IMPROVE_SPEC §6.1.1 M13.4, 발열). [maxRateHz] > 0이면 느린 경로를 시작한 뒤 1/[maxRateHz] 초가 지나야 다음
 * 깊이를 꺼낸다(그동안 온 깊이는 최신 값으로 교체). 0 = 제한 없음(기준선). 선행 시스템은 융합을 카메라보다 낮은 주기로 돌린다.
 */
data class SlowPathConfig(val maxRateHz: Float)

/**
 * ARCore Scene Semantics 의미 영상(M49, IMPROVE_SPEC §13). 화소 값은 [SemanticLabel] 번호다.
 * [semantics]: 앱이 의미 모드를 켠다(지원할 때만). 재생 모드에서는 받은 의미 영상을 세션 `semantic/`에 저장한다.
 * [label]: 움직임 판정 출처. NONE = 지금(깊이 기하 또는 평가 전용 정답). SEMANTICS = track마다 라벨 표를 지도 HITS로 쌓는다.
 * [movingLabels]: 스스로 움직일 수 있는 라벨. 종류마다 규칙을 나누지 않는다.
 * [maxLabelAgeMs]: 깊이 장 시각과 의미 영상 촬영 시각의 차가 이보다 크면 라벨을 "모름"으로 본다(속도 보정 뒤 남는 어긋남에서 유도).
 */
data class VisionConfig(
    val semantics: Boolean,
    val label: VisionLabelSource,
    val movingLabels: Set<SemanticLabel>,
    val maxLabelAgeMs: Int,
    /**
     * 종류별 최대 속도(m/s): RAW_MASK 시작 게이트가 마스크 점의 다수 라벨로 고른다(M49 측정 단계 결과 뒤 사용자 승인). 사람 2.5(Bohannon 1997
     * 최대 보행), 차량 6.9(도로교통법 개인형 이동장치 25 km/h). 하나로 6.9를 쓰면 사람이 원시 깊이에 막 들어오는 첫 부분 측정의 뜀이 통과했다.
     */
    val maxSpeedMps: Map<SemanticLabel, Float>,
    /** 지도에 넣는 움직일 수 있는 라벨 화소의 깊이 원천(M54, [MovableDepth]). SMOOTHED = 기준선. */
    val movableDepth: MovableDepth = MovableDepth.SMOOTHED,
    /**
     * 장애물 원천 O(M55 ②-A, 설계 3.6절). RAW면 [obstacleLabels] 화소는 새 원시 장마다 신뢰도 ≥ [movableRawMinConfidence]인 원시 점으로 지도에 넣고,
     * 그 자리에 원시가 없는(신뢰도 미만) 평활 화소는 평활 점으로 채운다(W 무게). 빈 곳 감쇠와 track에 넘기는 점도 같은 깊이를 쓴다.
     * [movableDepth]보다 앞선다. 사람·차량만 따로 다루지 않는다(사용자 결정).
     */
    val obstacleDepth: MovableDepth = MovableDepth.SMOOTHED,
    /** O의 장애물 묶음(사용자 결정: 나무·구조물·물체·차량·사람·라벨 없음). 프레임(건물·도로·보도·지면)과 하늘·물은 평활. */
    val obstacleLabels: Set<SemanticLabel> = setOf(
        SemanticLabel.UNLABELED, SemanticLabel.TREE, SemanticLabel.STRUCTURE, SemanticLabel.OBJECT, SemanticLabel.VEHICLE, SemanticLabel.PERSON,
    ),
    /** O 원시 점의 표 무게(`map.hitWeighting` CONFIDENCE일 때). M54 P는 1. 낮은 물체 STOP 요구에서 유도한다(설계 표 8). */
    val obstacleRawWeight: Float = 1f,
    /**
     * O에서 원시가 없는 장애물 라벨 화소(M56 설계 3.7절). NONE이면 장애물 라벨 평활 점을 모두 버린다(지도·빈 곳 감쇠·track 점, 맞음과 빈 곳이 같은
     * 센서 모형에서 나오게). SMOOTHED = M55 O.
     */
    val obstacleFill: ObstacleFill = ObstacleFill.SMOOTHED,
    /** [movableDepth] RAW에서 쓰는 원시 점의 신뢰도 하한(M54 정답 비교: 사람 다리 1~29 틀림, 30~127 맞음). */
    val movableRawMinConfidence: Int = 30,
    /** 칸마다 라벨 표와 역할(M54). false = 기준선. */
    val voxelLabels: Boolean = false,
    /** 칸 역할에서 바닥류로 세는 라벨(M54 도로·보도·지형). M55 시험: 실내 누운 캐리어가 보도 87~100%라 보도를 빼면 장애물 역할이 된다. */
    val floorishLabels: Set<SemanticLabel> = setOf(SemanticLabel.ROAD, SemanticLabel.SIDEWALK, SemanticLabel.TERRAIN),
    /**
     * 깊이 밖 사람 거리(M53, IMPROVE_SPEC §13 v0.4.32): 의미 영상의 [movingLabels] 덩어리 땅 쪽 끝(발 접점) ∩ 바닥면으로 재는 발 접점 track을 지금 추적과
     * 따로 돌리고, 깊이의 움직이는 track이 그 사람을 내지 않을 때만 출력한다. false = 기준선.
     */
    val footContact: Boolean = false,
    /** 영상 가장자리 이 화소 수 안에 닿은 덩어리는 버린다(발·몸이 잘림, 자체 선택). */
    val footEdgePx: Int = 2,
    /** 이보다 작은 덩어리는 라벨 점 잡음으로 버린다(설계 측정 foot.py와 같음). */
    val footMinPx: Int = 20,
    /** 카메라에서 이보다 먼 발 접점은 버린다(설계 측정의 가장 먼 정답 7.6 m 위 끝). */
    val footMaxDistM: Float = 8f,
    /** 측정 잡음 상수 항(걷는 발·정답 클릭, 설계 측정 맞춤). */
    val footSigma0M: Float = 0.064f,
    /** 마스크 끝 화소 잡음(px, 설계 측정 맞춤). */
    val footSigmaPx: Float = 1.18f,
    /** 바닥 높이 잡음(m): 카메라 높이 중앙값 바닥의 0.5 s 사이 변화 σ(T 7세션 합친 RMS, M53 0단계). */
    val footFloorSigmaM: Float = 0.019f,
    /** 카메라 높이(카메라 y − 앱 바닥) 중앙값의 과거 창(s, 설계 3.4절). */
    val footHeightWindowS: Float = 8f,
    /** 발 접점 출력 대표점의 바닥 위 높이(m, 몸 가운데, 자체 선택: 높이 분류에만 쓴다). */
    val footBodyHeightM: Float = 0.9f,
)

enum class VisionLabelSource { NONE, SEMANTICS }

/**
 * 보행상황 인지·음성 안내(M50 설계 표 5·6, IMPROVE_SPEC §13 v0.4.36). 지금 소리 경로는 읽기만 하고 말([hearspace.core.situation.Speech])만 더한다.
 * 노면 영상은 노면 분할 모델 출력(화소 값 = [hearspace.core.situation.SurfaceClass] 번호, 255 = 계산 안 함). 거리·폭은 m, 시간은 s.
 * 출처: 블록 0.3 m = 편의증진법 시행규칙 별표 1 표준, 몸 폭 0.8 m = 지금 통로 폭, 22.5° = NavCog3 약간 회전 하한, 30 s = Soundscape 반복 금지,
 * 0.1 m(계단 깊이 초과) ≈ 1.5~2 m 깊이 바닥 σ 3 cm × 3. 그 밖은 설계의 자체 선택.
 */
data class SituationConfig(
    val enabled: Boolean,
    /** 노면 모델 처리 시간(ms): 영상 촬영 시각 + 이 값 ≤ 깊이 장 시각인 영상만 쓴다(과거만, 기기 측정 전 가정). */
    val surfaceDelayMs: Int,
    /** 앱(M65): 노면 영상 사이 최소 간격(ms). PC `tools/surface/infer_sessions.py`의 5 Hz와 같다. */
    val surfaceIntervalMs: Int,
    /**
     * 노면 모델이 학습된 입력·출력 형식(M50, `infer_sessions.py`): 세로로 세운 영상에서 버리는 위쪽 몫, 모델 입력 폭·높이,
     * 센서 방향 노면 영상 폭·높이. 학습한 가중치에 묶인 값이라 바꾸려면 다시 학습해야 한다.
     */
    val surfaceCropTop: Float,
    val surfaceInputW: Int,
    val surfaceInputH: Int,
    val surfaceOutW: Int,
    val surfaceOutH: Int,
    /** 상황 판단 간격(ms, M65): 새 노면 영상이 오면 바로, 아니면 지난 판단에서 깊이 장 시각으로 이만큼 지나야 판단한다. 0 = 처리마다(M50까지). Claude 선택: 블록 위 물체 등 장애물 출력에 기대는 말이 최대 100 ms 늦음. */
    val stepIntervalMs: Int,
    /** 노면 지도에 기대는 말을 내는 마지막 노면 영상의 최대 나이(ms, 깊이 장 시각 기준, M65). 노면 영상 5장을 놓친 정도(Claude 선택). */
    val surfaceMaxAgeMs: Int,
    /** 측정용(M65 E2): 앱이 첫 노면 영상부터 이 시간(s) 동안 노면 영상을 실행 폴더 `surface/`에 저장한다. 0 = 저장 안 함. */
    val surfaceSaveS: Float,
    /** 노면 격자 칸(m)과 기억(s): 이 시간 안에 본 칸만 "관측됨". */
    val gridCellM: Float,
    val gridMemoryS: Float,
    /** 바닥 투영 최대 수평 거리(m). */
    val gridMaxDistM: Float,
    val envAheadMinM: Float,
    val envAheadMaxM: Float,
    val envHalfWidthM: Float,
    val envWindowS: Float,
    val envHoldS: Float,
    /** 가장 많은 노면의 몫이 이보다 커야 환경을 정한다. */
    val envMajority: Float,
    /** 환경을 정하는 데 필요한 관측된 걸을 수 있는 노면 넓이(m², 자체 선택: 칸 몇 개로 정하지 않게). */
    val envMinAreaM2: Float,
    /** 블록 선: RANSAC 안쪽 거리(블록 폭 절반), 관측 길이 하한, 따라가는 블록의 진행 방향과의 각 상한. */
    val lineInlierM: Float,
    val lineMinLengthM: Float,
    val lineMaxAngleDeg: Float,
    /** 1a 벗어남: 횡 거리 > [driftOnM]이 [driftHoldS] 이어지면 말하고 < [driftOffM]이면 푼다. */
    val driftOnM: Float,
    val driftOffM: Float,
    val driftHoldS: Float,
    /**
     * 1c 블록 위 물체: 장애물 출력 상자가 블록 선 중심 ± 이 거리(블록 띠)와 겹침 = 블록 폭 절반(M51 사용자: 블록 타일 위에 놓여 블록을 따라가는 사람을
     * 막는 물체. 처음에는 대표점이 블록 절반 + 몸 절반(0.55 m) 안이었으나 블록 옆 물체까지 블록 위로 말했다, T01 256·273 s).
     */
    val onBlockBandM: Float,
    /** 1d 끝: 먼 끝이 이 거리 구간에서 보이고, 너머 [endBeyondM]이 블록 아닌 노면으로 관측돼야 한다. */
    val endMinM: Float,
    val endMaxM: Float,
    val endBeyondM: Float,
    /** 1d 꺾임·갈림: 끝에서 [turnJoinM] 안에 시작하는 다른 선이 [turnMinDeg] 넘게 꺾임. */
    val turnJoinM: Float,
    val turnMinDeg: Float,
    /**
     * 1d 갈림·꺾임 말 묶기(M51): 두 선의 교점(월드)이 이미 잡은 갈림 자리에서 이 거리 안이면 같은 자리로 보고 되풀이하지 않는다. 자리마다 따로 말한다
     * (자체 선택, 검증 안 함: 다가가며 다시 맞춘 교점의 흔들림보다 크고, T01의 실제 두 갈림 간격 약 10 m보다 작게).
     */
    val junctionMergeM: Float,
    /** 1e 계단·방지턱: 서로 다른 노면 영상 수, 내리막 증거를 볼 계단 화소(가장 가까운 칸보다 이만큼 먼), 깊이 초과(광선 방향, 0이면 라벨 규칙은 내려감을 말하지 않음 = 앱), 화소 몫. */
    val confirmFrames: Int,
    val stairsBeyondM: Float,
    val stairsDepthExcessM: Float,
    val stairsDepthFraction: Float,
    /** 내리막 판정에 필요한 깊이 있는 계단 화소 수 하한(자체 선택). */
    val stairsMinPoints: Int,
    /**
     * 1e 낙차(M50 고침, 2026-11-16, 계단 라벨 없이 깊이만): 통로 안 노면 점이 바닥보다 이만큼 넘게 낮으면 낮은 점. 평평한 바닥 평활 깊이의
     * 가짜 낙차(0.1~0.5 m, 2026-10-08 측정)와 연석(O02 약 0.25 m)보다 크게 잡았다. 몫·점 수 하한은 계단과 같은 값을 쓴다.
     */
    val dropMinM: Float,
    /** 낙차 말을 낼지. 기본 꺼짐: 첫 고침 평가에서 거짓 "내려가는 곳" 33회(지도 바닥 높이가 T01·O04에서 흔들려 바닥면 기준이 틀림, M50 결과). 낙차 앞 거리는 끄더라도 기록한다. */
    val dropEnabled: Boolean,
    /** 실내 고침(M50 설계 5.2절 미리 정한 후보): 통로 높이 위 점의 면 법선이 수직에서 이 각도 안이면 천장(자체 선택). 천장 넓이가 [envMinAreaM2] 이상이면 환경을 모름으로. */
    val ceilingMaxTiltDeg: Float,
    /** 1g: 차량 라벨 움직이는 출력의 다가오는 속도 하한(m/s, M48 움직임 판정 문턱). */
    val vehicleApproachMps: Float,
    /** 같은 말을 되풀이하지 않는 시간, 우선순위 2·3 말 사이 간격, 재생에서 말하는 중을 흉내 낼 초당 음절 수(가정, M61에서 기기 측정). */
    val repeatS: Float,
    val gapS: Float,
    val syllablesPerS: Float,
    /** 우선순위 3(정보) 말을 낼지. */
    val infoSpeech: Boolean,
    /** 환경 말("점자블록 인도"·"골목길, 차 조심" 등)을 낼지. 기본 꺼짐(M50 결과 검토, 사용자 "지금 환경은 말할 필요 없어"). 환경 판정은 끄더라도 기록한다. */
    val envSpeech: Boolean,
    /** "방지턱" 말을 낼지. 기본 꺼짐: 노면 모델이 T01 횡단보도 6곳을 모두 방지턱으로 칠함(M50 결과, 사용자 "권장대로") — M64에서 횡단보도 칠하기를 확인한 뒤 다시 정한다. */
    val bumpSpeech: Boolean,
    /** 블록 갈림·꺾임·끝 판단 방식(M69): LINES = 직선 교점(M50·M51), ARMS = 팔 세기([hearspace.core.situation.BlockArms]). */
    val blockMethod: BlockMethod = BlockMethod.LINES,
    /**
     * 노면 지도 칸 라벨을 최근 이 수만큼의 관측 다수결로(M69, 0 = 지난 [gridMemoryS] 전체 다수결). 걸어가며 같은 칸을 점점 가까이 보므로,
     * 멀리서 인도로 칠한 가는 가로 블록 선을 가까이서 블록으로 본 관측이 이기게 한다. ARMS의 블록 칸·너머 판단에 쓴다.
     */
    val gridRecentK: Int = 0,
    /** 노면 영상을 지도에 넣는 화소 간격(M65까지 2). 원래 크기 노면 영상(640×480, M69)은 4로 예전 320×240·2와 같은 점 수(기기 시간), 4 m 앞 가로 선(약 11화소)은 2~3줄 잡힌다. */
    val gridStride: Int = 2,
    /** 깊이 높이(낙차·계단·너머)에 쓰는 노면 점 화소 간격(0 = [gridStride]와 같음). 원래 크기 노면 영상은 4(점 수를 예전과 같게, 기기 시간). */
    val pointStride: Int = 0,
    /** ARMS(M69 설계 3.1~3.3절): 팔 길이, 팔 안 빈칸 허용, 광선 각 간격, 중심 간격, 넓은 블록 바닥으로 볼 묶음 폭, 앞·뒤 팔 각 허용, 옆 팔 최소 각, 판단 최대 거리. */
    val armMinM: Float = 1.0f,
    /** 팔 길이를 재기 시작하는 띠 가장자리(중심에서, m): 선형블록 폭 0.3 m의 절반(표 3). */
    val armEdgeM: Float = 0f,
    val armGapM: Float = 0.2f,
    val armStepDeg: Float = 5f,
    val armCenterStepM: Float = 0.3f,
    val armMaxSpreadDeg: Float = 60f,
    val armAxisTolDeg: Float = 10f,
    val armSideMinDeg: Float = 40f,
    val armDecideMaxM: Float = 3f,
    /** 너머 띠(따라가는 방향 [beyondFromM]~[beyondToM], 옆 ±[beyondHalfWidthM]), 관측 몫 하한, 걷는 바닥 몫 하한, 옆 확인 시작 거리, 바닥 높이 허용(낮음 절댓값)과 그 넘는 점 몫 상한. */
    val beyondFromM: Float = 0.3f,
    val beyondToM: Float = 1.5f,
    val beyondHalfWidthM: Float = 0.3f,
    val beyondSeenFrac: Float = 0.5f,
    val beyondWalkFrac: Float = 0.8f,
    val sideFromM: Float = 0.45f,
    val floorTolM: Float = 0.2f,
    val floorLowFrac: Float = 0.2f,
    /** 너머 낙차를 계단으로 볼 너머 칸의 블록(계단 앞 가로줄) 몫 하한(2026-11-25: 진짜 계단 0.35~0.61, T01 거짓 낙차 0.01~0.12의 사이, 자체 선택). */
    val beyondRowFrac: Float = 0.2f,
    /** 옆 팔 띠 폭 상한(m): 선형블록 0.3 m·입구 앞 0.6 m(표 3)를 넘는 덩어리(둥근 칠)는 팔로 세지 않는다. */
    val armMaxWidthM: Float = 0.6f,
    /** 앞을 가로지르는 가로줄: 옆 ±0.6 m 13칸 중 블록 칸 하한(자체 선택: 0.8 m 넘게 가로지름). */
    val rowMinCells: Int = 8,
    /** 가로줄 너머 올라감: 낮음 중앙값이 −이 값보다 작음(평평한 바닥 먼 쪽이 높게 보이는 최대 +0.34 m, 2026-10-08 측정보다 크게). */
    val rowRaiseM: Float = 0.4f,
    /** 가로줄을 찾는 최대 앞 거리(m): 사용자 기준 154230 약 3 m·154154 약 2 m(270f)에 말하는 정도(자체 선택 4 m, 5 m면 154230을 31f에 말함). */
    val rowMaxM: Float = 4f,
    /** 계단 "내려가는" 증거(M69 설계 3.4절): EXCESS = 광선 방향 [stairsDepthExcessM] 넘게 먼 몫(M50), MEDIAN = 낮음 중앙값 > [dropMinM]이 두 번 연속. */
    val stairsDownRule: StairsDownRule = StairsDownRule.EXCESS,
    /**
     * 보행 상태(M69, 사용자 2026-11-25): 점자블록 유도보행으로 보는 데 필요한, 1자 블록 위(옆 거리 ≤ [driftOnM], 방향 차 ≤ [lineMaxAngleDeg])에서
     * 블록 방향으로 이어 걸은 거리(m). 블록 말(갈림·꺾임·끝·치우침·블록 위 물체)은 유도보행일 때만. 0이면 늘 유도보행(옛 동작).
     * 자체 선택 2 m: 최소 선 길이 [lineMinLengthM] 1 m보다 길게, 세 걸음 남짓.
     */
    val guideEnterM: Float = 2f,
    /** 유도보행에서 1자 블록을 벗어난 채 이 시간(s)이 지나면 기본 보행. 치우침 말([driftHoldS] 1 s)이 먼저 나오고 돌아올 틈을 두는 자체 선택 3 s. */
    val guideExitS: Float = 3f,
)

enum class BlockMethod { LINES, ARMS }

enum class StairsDownRule { EXCESS, MEDIAN }

/**
 * 보행 신호 판단(M71 설계 3.3·3.4절, 표 6). 학습 모델 없이 법규 모양(세로 2구, 위 빨강, 켜진 사람 꼴)으로 보고, 확인된 빨강에서 초록으로 바뀌는 것을
 * 직접 본 때만 말한다. 각은 °, 시간은 s. "보정"은 보정용 횡단보도(2026-11-24 왕복 2차선)에서 잰 값이다.
 */
data class SignalConfig(
    /** 기본 꺼짐. 켜도 소리 출력은 그대로이고 말 요청만 더한다(③). 상황 판단(situation.enabled)이 켜져 있어야 돈다. */
    val enabled: Boolean,
    /**
     * 앱이 CPU 영상을 넘기는 최소 간격(ms). 녹화 RGB(30 fps 중 세 장마다 = 10 Hz)와 같은 장 간격이 되게, 세 장째(약 100 ms)를 받도록 100 ms보다 짧게 둔다.
     * PC 재생은 녹화 RGB를 모두 쓴다.
     */
    val intervalMs: Int,
    /** 높이 띠: 수평 위 각 하한·상한(등 아래 끝 2.0 m·35 m 앞, 등틀 위 3.7 m·6 m 앞, 카메라 1.25 m)과 진행 방향(카메라 정면 수평) 좌우 반각. */
    val bandMinDeg: Float,
    val bandMaxDeg: Float,
    val bandHalfWidthDeg: Float,
    /** 켜진 등 색(보정): 빨강은 색상 0° ± [redHueDeg], 초록(청록)은 [greenHueMinDeg]~[greenHueMaxDeg], 채도·밝기(0~1) 하한. */
    val redHueDeg: Float,
    val greenHueMinDeg: Float,
    val greenHueMaxDeg: Float,
    val minSaturation: Float,
    val minValue: Float,
    /** 사람 꼴: 덩어리 폭(화소, 이보다 작으면 비율을 잴 수 없어 버림)과 세로 ÷ 가로 하한(보정: 차량 둥근 등이 넘지 않는 값). */
    val minWidthPx: Float,
    val minAspect: Float,
    /** 세로 짝: 칸 간격 ÷ 덩어리 높이(보정), 꺼진 등 자리 평균 밝기(0~255) 상한(보정). */
    val pairRatio: Float,
    val darkMaxLuma: Float,
    /** 같은 신호로 묶는 등틀 가운데 방향의 각(15 m에서 0.4 m), 켜진 관측이 없으면 track을 지우는 시간(자체 선택). */
    val trackGateDeg: Float,
    val trackKeepS: Float,
    /** 빨강 확인: [confirmS] 동안 빨강이 장의 [redFraction]보다 많고 초록이 한 번도 없음(점멸 한 주기 상한 1.2 s). */
    val confirmS: Float,
    val redFraction: Float,
    /** 전환: 마지막 빨강 뒤 [switchGapS] 안에 초록이 나타나 [greenWindowS] 안에 [greenFrames]장. */
    val switchGapS: Float,
    val greenWindowS: Float,
    val greenFrames: Int,
    /** 초록이 이보다 오래 안 보이면 초록 끝(점멸 꺼진 시간 상한 0.6 s). 기록용. */
    val greenEndS: Float,
    /** "초록불로 바뀜"은 전환(초록 첫 장) 뒤 이 시간 안에만. */
    val speakWithinS: Float,
    /** 멈춤: 지난 [stillS] 동안 카메라가 지금 자리에서 수평으로 [stillSpeedMps] × [stillS] 안에 있었음. 걷는 동안은 track을 비운다. */
    val stillSpeedMps: Float,
    val stillS: Float,
)

/**
 * ARCore `SemanticLabel`과 같은 이름. [pixel]은 의미 영상의 화소 값이다.
 * VERIFY: 화소 값 = NDK `ArSemanticLabel` 번호(UNLABELED 0 … WATER 11)로 보았다. 0단계 재생 저장의 `semantic/fractions.csv`
 * (ARCore `getSemanticLabelFraction`)와 PNG 화소 비율을 맞춰 확인한다.
 */
enum class SemanticLabel(val pixel: Int) {
    UNLABELED(0), SKY(1), BUILDING(2), TREE(3), ROAD(4), SIDEWALK(5), TERRAIN(6), STRUCTURE(7), OBJECT(8), VEHICLE(9), PERSON(10), WATER(11);

    companion object {
        private val byPixel = entries.associateBy { it.pixel }
        fun ofPixel(v: Int): SemanticLabel? = byPixel[v]
    }
}

/**
 * 분석 도구용 정답 정렬 설정. 카메라가 [minTravelM]보다 적게 움직인 세션(정지 녹화)은 궤적 방향이 잡음이라
 * 처음 [headingWindowS]초의 카메라 시선(수평)을 보행선 방향으로 쓴다.
 */
data class AlignConfig(val fitLengthM: Float, val minTravelM: Float, val headingWindowS: Float)

/** 설정 파일의 키 누락·미지의 키·타입 불일치·값 범위 오류. [path]는 `map.voxelSizeM` 같은 점 표기. */
class ConfigException(val path: String, message: String) : IllegalArgumentException("config '$path': $message")


/** 기존 펄스와 접근 연속음 중 선택한다. */
enum class SonifyMode { PULSE, RISK_CONTINUOUS }

/** LEGACY_RISK: 거리→주파수, 위험도→진폭. DISTANCE_HEIGHT: 거리→진폭, 높이→주파수. */
enum class SonifyMapping { LEGACY_RISK, DISTANCE_HEIGHT }

/** 접근 연속음 설정. 수치 원본은 default.json이다. */
data class SonifyConfig(
    val mode: SonifyMode,
    val historyS: Float,
    val minHistoryS: Float,
    val approachOnMps: Float,
    val approachOffMps: Float,
    val onceS: Float,
    val nearM: Float,
    val farM: Float,
    val minHz: Float,
    val maxHz: Float,
    val minGain: Float,
    val maxGain: Float,
    val ttcHorizonS: Float,
    val ttcWeight: Float,
    val minSecondHarmonic: Float,
    val maxSecondHarmonic: Float,
    val thirdHarmonic: Float,
    val headPitchRatio: Float,
    val attackS: Float,
    val releaseS: Float,
    val pitchSmoothS: Float,
    val prototypeGain: Float,
    val duckDb: Float,
    val mapping: SonifyMapping,
    /** 주파수 매핑 양 끝: 사용자 머리 기준 높이 차(m). */
    val heightLowM: Float,
    val heightHighM: Float,
)
