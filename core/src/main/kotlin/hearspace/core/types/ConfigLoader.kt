package hearspace.core.types

import hearspace.core.geometry.Vec3

/**
 * JSON 텍스트 → [Config]. 기본 키가 반드시 있어야 하고(chestMount 미지정은 이전 세션 호환을 위해 OFF), 모르는 키·타입 불일치·범위 위반은 [ConfigException].
 * 실험 패널의 덮어쓰기는 부분 JSON을 기본 JSON에 깊게 병합한 뒤 같은 규칙으로 다시 검증한다.
 */
object ConfigLoader {

    /** 기준 보행 속도(MVP_SPEC §2.1 "초속 약 1 m"). 정보 나이 상한 검사에만 쓴다: 이 속도로 정보 나이 동안 STOP 거리를 다 걸으면 안 된다. */
    private const val REFERENCE_WALK_SPEED_MPS = 1.0f

    /** 16비트 출력 한 단계 20·log10(2⁻¹⁵) ≈ −90.3 dB. 주 음량이 이보다 작으면 모든 소리가 사라진다(확실한 무음만 막는 하한). */
    private const val MIN_AUDIBLE_GAIN_DB = -90.3f

    /** [baseJson]을 읽고, [overrideJson]이 있으면 그 값을 덮어쓴 설정을 만든다. */
    fun load(baseJson: String, overrideJson: String? = null): Config = load(baseJson, listOfNotNull(overrideJson))

    /** [baseJson]에 [overrideJsons]를 차례로 덮어쓴 설정(앱: 연속음 선택 → 기기의 실험용 덮어쓰기). */
    fun load(baseJson: String, overrideJsons: List<String>): Config {
        var merged = rootObject(baseJson, "base")
        for ((i, o) in overrideJsons.withIndex()) merged = merge(merged, rootObject(o, "override${if (i == 0) "" else "#$i"}"), "")
        return build(Section(merged, ""))
    }

    private fun rootObject(text: String, name: String): JsonObject {
        val v = try {
            MiniJson.parse(text)
        } catch (e: JsonParseException) {
            throw ConfigException("<$name>", "invalid JSON: ${e.message}")
        }
        return v as? JsonObject ?: throw ConfigException("<$name>", "top level must be an object")
    }

    /** 객체끼리는 재귀 병합, 그 외는 덮어쓰기. 기본에 없는 키는 [build]에서 미지의 키로 걸린다. */
    private fun merge(base: JsonObject, over: JsonObject, prefix: String): JsonObject {
        val out = LinkedHashMap(base.fields)
        for ((k, v) in over.fields) {
            val b = out[k]
            out[k] = if (b is JsonObject && v is JsonObject) merge(b, v, "$prefix$k.") else v
        }
        return JsonObject(out)
    }

    private fun build(root: Section): Config {
        val config = Config(
            head = root.section("head") { HeadConfig(offsetFromCameraM = vec3("offsetFromCameraM")) },
            heading = root.section("heading") {
                HeadingConfig(windowS = positive("windowS"), minTravelM = nonNegative("minTravelM"), swayM = nonNegative("swayM"), cameraSigmaDeg = nonNegative("cameraSigmaDeg"),
                    chestMount = nullableSection("chestMount") {
                        ChestMountConfig(float("yawOffsetDeg"), vec3("headOffsetBodyM"), positive("minHorizontalNorm"))
                    })
            },
            corridor = root.section("corridor") {
                CorridorConfig(
                    widthM = positive("widthM"),
                    heightM = positive("heightM"),
                    lengthM = positive("lengthM"),
                    behindM = nonNegative("behindM"),
                    edgeInnerM = nonNegative("edgeInnerM"),
                    edgeMinLengthM = positive("edgeMinLengthM"),
                    edgeOutsideM = nonNegative("edgeOutsideM"),
                    cutEnd = boolean("cutEnd"),
                    wallAlign = boolean("wallAlign"),
                    judge = enumValue<CorridorJudgeMode>("judge"),
                )
            },
            depth = root.section("depth") {
                DepthConfig(
                    subsample = atLeast1("subsample"),
                    source = enumValue<DepthSource>("source"),
                    minConfidence = intIn("minConfidence", 0, 255),
                    rawSigma0M = float("rawSigma0M"),
                    rawSigmaPerM2 = nonNegative("rawSigmaPerM2"),
                    smoothedSigma0M = float("smoothedSigma0M"),
                    smoothedSigmaPerM2 = nonNegative("smoothedSigmaPerM2"),
                    rawIncidenceK = nonNegative("rawIncidenceK"),
                    smoothedIncidenceK = nonNegative("smoothedIncidenceK"),
                    rawBias0M = float("rawBias0M"),
                    rawBiasPerM = float("rawBiasPerM"),
                    smoothedBias0M = float("smoothedBias0M"),
                    smoothedBiasPerM = float("smoothedBiasPerM"),
                    learnedSigma0M = float("learnedSigma0M"),
                    learnedSigmaPerM2 = nonNegative("learnedSigmaPerM2"),
                    sensorUsage = enumValue<DepthSensorUsage>("sensorUsage"),
                    confidenceEdges = intList("confidenceEdges"),
                    mapConfidenceWeights = floatList("mapConfidenceWeights"),
                    floorConfidenceWeights = floatList("floorConfidenceWeights"),
                ).also { d ->
                    if (d.confidenceEdges.zipWithNext().any { (a, b) -> a >= b } || d.confidenceEdges.any { it !in 1..255 }) {
                        throw ConfigException("depth.confidenceEdges", "must be increasing within 1..255")
                    }
                    for ((k, w) in listOf("mapConfidenceWeights" to d.mapConfidenceWeights, "floorConfidenceWeights" to d.floorConfidenceWeights)) {
                        if (w.size != d.confidenceEdges.size + 1 || w.any { it <= 0f || it > 1f }) throw ConfigException("depth.$k", "needs confidenceEdges.size + 1 values in (0, 1]")
                    }
                }
            },
            frontend = root.section("frontend") {
                FrontendConfig(
                    enabled = boolean("enabled"),
                    edgeMaxRampPx = atLeast1("edgeMaxRampPx"),
                    edgeMinStepRatio = positive("edgeMinStepRatio"),
                    edgeSteepRatio = positive("edgeSteepRatio"),
                    edgeFitTolRatio = positive("edgeFitTolRatio"),
                    levelMaxSlope = nonNegative("levelMaxSlope"),
                    levelTolM = nonNegative("levelTolM"),
                    levelMinBelowCameraM = nonNegative("levelMinBelowCameraM"),
                    planes = enumValue<PlaneMode>("planes"),
                    planeTolM = positive("planeTolM"),
                    planeTolPerM = nonNegative("planeTolPerM"),
                    floorTolPerM = nonNegative("floorTolPerM"),
                    planeFloorMinBelowM = nonNegative("planeFloorMinBelowM"),
                    floorMinPoints = atLeast1("floorMinPoints"),
                    floorMinSpreadM = positive("floorMinSpreadM"),
                    floorMinSpanM = positive("floorMinSpanM"),
                    floorMaxDistM = positive("floorMaxDistM"),
                    floorMinLiftPerM = float("floorMinLiftPerM"),
                    floorMaxLiftPerM = nonNegative("floorMaxLiftPerM"),
                    floorUnderM = positive("floorUnderM"),
                    floorUnderFraction = nonNegative("floorUnderFraction"),
                    floorMinDropM = positive("floorMinDropM"),
                    floorMaxDropM = positive("floorMaxDropM"),
                    wallBandBelowM = nonNegative("wallBandBelowM"),
                    wallBandAboveM = nonNegative("wallBandAboveM"),
                    wallMinPoints = atLeast1("wallMinPoints"),
                    wallMinLengthM = positive("wallMinLengthM"),
                    wallMaxGapM = positive("wallMaxGapM"),
                    wallMinHeightM = positive("wallMinHeightM"),
                    wallMaxPlanes = atLeast1("wallMaxPlanes"),
                    planeIterations = atLeast1("planeIterations"),
                    rgbGuide = enumValue<RgbGuideMode>("rgbGuide"),
                    rgbGuideRadiusPx = atLeast1("rgbGuideRadiusPx"),
                    rgbGuideLumaSigma = positive("rgbGuideLumaSigma"),
                    rgbMaxAgeMs = nonNegative("rgbMaxAgeMs"),
                    rgbMarginMaxPx = atLeast1("rgbMarginMaxPx"),
                    segment = enumValue<SegmentMode>("segment"),
                    labelBandPx = intIn("labelBandPx", 0, 64),
                    bandDepthEdgeSigmas = nonNegative("bandDepthEdgeSigmas"),
                    bandWidthM = nonNegative("bandWidthM"),
                    bandMinPx = intIn("bandMinPx", 0, 64),
                    bandNearM = nonNegative("bandNearM"),
                    bandFarPx = intIn("bandFarPx", 0, 64),
                    bandLabels = enumList<SemanticLabel>("bandLabels").toSet(),
                )
            },
            map = root.section("map") {
                MapConfig(
                    voxelSizeM = positive("voxelSizeM"),
                    hitGain = unit("hitGain"),
                    minHits = atLeast1("minHits"),
                    minScore = unit("minScore"),
                    freeMarginM = nonNegative("freeMarginM"),
                    decayPerObservation = unit("decayPerObservation"),
                    passedMarginM = nonNegative("passedMarginM"),
                    maxUnseenS = positive("maxUnseenS"),
                    radiusM = positive("radiusM"),
                    mode = enumValue<MapMode>("mode"),
                    logHit = positive("logHit"),
                    logMiss = float("logMiss").also { if (it >= 0f) throw ConfigException(path("logMiss"), "must be < 0, got $it") },
                    logMin = float("logMin"),
                    logMax = positive("logMax"),
                    logOccupied = float("logOccupied"),
                    weightRefM = positive("weightRefM"),
                    freeMarginRatio = nonNegative("freeMarginRatio"),
                    hitWeighting = enumValue<HitWeighting>("hitWeighting"),
                    decayWeighting = enumValue<DecayWeighting>("decayWeighting"),
                    weightedMinHits = positive("weightedMinHits"),
                    weightedFrameMinHits = positive("weightedFrameMinHits"),
                    weightedUndecidedAsFrame = boolean("weightedUndecidedAsFrame"),
                    tsdfTruncMinM = positive("tsdfTruncMinM"),
                    tsdfTruncPerM = nonNegative("tsdfTruncPerM"),
                    tsdfMaxWeight = positive("tsdfMaxWeight"),
                    tsdfMinCosIncidence = unit("tsdfMinCosIncidence"),
                    instances = boolean("instances"),
                    freeEvidenceDecay = nonNegative("freeEvidenceDecay"),
                    decayBehind = boolean("decayBehind"),
                    sigmaMultiple = positive("sigmaMultiple"),
                    minPrecision = positive("minPrecision"),
                    triSameFrame = boolean("triSameFrame"),
                    triWeight = enumValue<TriWeight>("triWeight"),
                    triMargin = boolean("triMargin"),
                    triDecayS = nonNegative("triDecayS"),
                    triClamp = nonNegative("triClamp"),
                    triFree = enumValue<TriFree>("triFree"),
                    prunePassed = boolean("prunePassed"),
                    triFreeRule = enumValue<TriFreeRule>("triFreeRule"),
                    triViewRho = unit("triViewRho"),
                    triViewRangeLn = positive("triViewRangeLn"),
                    triViewAngleDeg = positive("triViewAngleDeg"),
                ).also { m ->
                    if (m.triViewRho > 0f && m.triClamp > 0f) throw ConfigException("map", "triViewRho and triClamp cannot both be on")
                    if (!(m.logMin < m.logOccupied && m.logOccupied < m.logMax)) {
                        throw ConfigException("map", "must satisfy logMin < logOccupied < logMax")
                    }
                }
            },
            floor = root.section("floor") {
                FloorConfig(
                    searchBandM = positive("searchBandM"),
                    toleranceM = positive("toleranceM"),
                    tolerancePerM = nonNegative("tolerancePerM"),
                    binM = positive("binM"),
                    emaAlpha = unit("emaAlpha"),
                    minPoints = atLeast1("minPoints"),
                    belowMarginM = positive("belowMarginM"),
                    lostFrames = atLeast1("lostFrames"),
                    minBelowCameraM = nonNegative("minBelowCameraM"),
                    source = enumValue<FloorSource>("source"),
                    holdWhenLost = boolean("holdWhenLost"),
                    decompose = enumValue<FloorDecompose>("decompose"),
                    regionM = positive("regionM"),
                    mode = enumValue<FloorMode>("mode"),
                    weighting = enumValue<FloorWeighting>("weighting"),
                    model = enumValue<FloorModel>("model"),
                    planeMinConfidence = intIn("planeMinConfidence", 0, 255),
                    planeMaxTiltDeg = positive("planeMaxTiltDeg"),
                    planeIterations = atLeast1("planeIterations"),
                    planeWindowS = positive("planeWindowS"),
                    histogramMinDistM = nonNegative("histogramMinDistM"),
                    histogramMaxDistM = nonNegative("histogramMaxDistM"),
                )
            },
            cluster = root.section("cluster") {
                ClusterConfig(
                    epsM = positive("epsM"),
                    minSamples = atLeast1("minSamples"),
                    headMinM = positive("headMinM"),
                    bodyMinM = positive("bodyMinM"),
                    separateWalls = boolean("separateWalls"),
                    wallFraction = unit("wallFraction"),
                    coreEvidenceMultiplier = positive("coreEvidenceMultiplier"),
                    sameLabelEpsM = nonNegative("sameLabelEpsM"),
                    sameLabels = enumList<SemanticLabel>("sameLabels").toSet(),
                )
            },
            geometry = root.section("geometry") {
                GeometryConfig(
                    enabled = boolean("enabled"),
                    profileBinM = positive("profileBinM"),
                    minBinPoints = atLeast1("minBinPoints"),
                    stepHeightM = positive("stepHeightM"),
                    stairMinSteps = atLeast1("stairMinSteps"),
                    slopeMinDeg = positive("slopeMinDeg"),
                    floorLossMinGapM = positive("floorLossMinGapM"),
                    narrowPassageM = positive("narrowPassageM"),
                    maxDistanceM = positive("maxDistanceM"),
                    groundHeightRangeM = positive("groundHeightRangeM"),
                    histogramMinBinM = positive("histogramMinBinM"),
                    obstacleMinHeightM = nonNegative("obstacleMinHeightM"),
                    openingWidthFactor = positive("openingWidthFactor"),
                    maxStepGapBins = atLeast1("maxStepGapBins"),
                    minSlopeBins = atLeast1("minSlopeBins"),
                    unknownConfidence = unit("unknownConfidence"),
                    stepConfidence = unit("stepConfidence"),
                    flatConfidence = unit("flatConfidence"),
                    maxConfidence = unit("maxConfidence"),
                    stairConfidenceBase = unit("stairConfidenceBase"),
                    stairConfidenceIncrement = unit("stairConfidenceIncrement"),
                    slopeConfidenceBase = unit("slopeConfidenceBase"),
                    slopeConfidenceIncrementMax = unit("slopeConfidenceIncrementMax"),
                    slopeConfidenceScaleDeg = positive("slopeConfidenceScaleDeg"),
                    floorLossConfidenceBase = unit("floorLossConfidenceBase"),
                    floorLossConfidencePerBin = unit("floorLossConfidencePerBin"),
                    floorLossConfidenceMax = unit("floorLossConfidenceMax"),
                    occupiedConfidenceBase = unit("occupiedConfidenceBase"),
                    structureConfidenceBase = unit("structureConfidenceBase"),
                    occupiedConfidenceCount = positive("occupiedConfidenceCount"),
                    wallConfidenceCount = positive("wallConfidenceCount"),
                    narrowConfidenceMin = unit("narrowConfidenceMin"),
                    openingConfidence = unit("openingConfidence"),

                )
            },
            falsePositiveFilter = root.section("falsePositiveFilter") {
                FalsePositiveFilterConfig(
                    enabled = boolean("enabled"),
                    minVoxels = atLeast1("minVoxels"),
                    minLateralSpanM = positive("minLateralSpanM"),
                    minAlongSpanM = positive("minAlongSpanM"),
                    minAlongMinM = nonNegative("minAlongMinM"),
                    minHeightSpanM = positive("minHeightSpanM"),
                    maxHeightMinM = nonNegative("maxHeightMinM"),
                    minHeightMaxM = positive("minHeightMaxM"),
                )
            },
            track = root.section("track") {
                TrackConfig(
                    matchRadiusM = positive("matchRadiusM"),
                    emaAlpha = unit("emaAlpha"),
                    minConfirmObservations = atLeast1("minConfirmObservations"),
                    maxMissedUpdates = intIn("maxMissedUpdates", 0, Int.MAX_VALUE),
                    suspiciousConfirmObservations = atLeast1("suspiciousConfirmObservations"),
                    minConfirmConfidence = unit("minConfirmConfidence"),
                    maxConfirmCentroidJumpM = positive("maxConfirmCentroidJumpM"),
                    matchByOverlap = boolean("matchByOverlap"),
                    reidLost = boolean("reidLost"),
                    smallClusterVoxels = intIn("smallClusterVoxels", 0, Int.MAX_VALUE),
                    motion = enumValue<MotionMode>("motion"),
                    accelSigmaMps2 = positive("accelSigmaMps2"),
                    measSigma0M = nonNegative("measSigma0M"),
                    measSigmaPerM2 = nonNegative("measSigmaPerM2"),
                    minMovingMps = nonNegative("minMovingMps"),
                    movingChi2 = positive("movingChi2"),
                    validationChi2 = positive("validationChi2"),
                    userVelocityS = positive("userVelocityS"),
                    measureWeight = enumValue<MeasureWeight>("measureWeight"),
                    depthLagMs = nonNegative("depthLagMs"),
                    initMaxSpeedMps = nonNegative("initMaxSpeedMps"),
                    initGateSigmas = positive("initGateSigmas"),
                    measureFrom = enumValue<MeasureFrom>("measureFrom"),
                    rawMinConfidence = intIn("rawMinConfidence", 0, 255),
                    holdLabelPending = boolean("holdLabelPending"),
                    motionMap = enumValue<MotionMap>("motionMap"),
                    gateLagS = nonNegative("gateLagS"),
                    shadowDepthM = nonNegative("shadowDepthM"),
                    freeSpaceRecord = boolean("freeSpaceRecord"),
                    freeSpaceMinConfidence = intIn("freeSpaceMinConfidence", 0, 255),
                    freeSpaceZEdgesM = floatList("freeSpaceZEdgesM"),
                    freeSpaceLagFrames = intList("freeSpaceLagFrames"),
                    freeSpaceMarginM = floatList("freeSpaceMarginM"),
                    freeSpaceFrameS = positive("freeSpaceFrameS"),
                    motionEvidence = enumValue<MotionEvidence>("motionEvidence"),
                    freeSpaceWindow = intIn("freeSpaceWindow", 1, 100),
                    freeSpaceThreshold = nonNegative("freeSpaceThreshold"),
                    freeSpaceMinCompared = intIn("freeSpaceMinCompared", 0, 1_000_000),
                    freeSpaceMaxRotDegS = positive("freeSpaceMaxRotDegS"),
                    freeSpaceConvergeS = nonNegative("freeSpaceConvergeS"),
                    freeSpacePersistFrames = intIn("freeSpacePersistFrames", 1, 1000),
                    objectMinHits = nonNegative("objectMinHits"),
                    candidateOutput = boolean("candidateOutput"),
                    measureLabels = boolean("measureLabels"),
                    existFrom = enumValue<ExistFrom>("existFrom"),
                    rawAssociation = enumValue<RawAssociation>("rawAssociation"),
                    rawGateChi2 = positive("rawGateChi2"),
                    maxGateRadiusM = positive("maxGateRadiusM"),
                    mergeVelChi2 = positive("mergeVelChi2"),
                    maxUnmeasuredMs = positive("maxUnmeasuredMs"),
                )
            },
            repPoint = root.section("repPoint") {
                RepPointConfig(strategy = enumValue<RepStrategy>("strategy"), bandM = positive("bandM"), stableTies = boolean("stableTies"))
            },
            policy = root.section("policy") {
                PolicyConfig(
                    stopM = positive("stopM"),
                    warnMaxM = positive("warnMaxM"),
                    silentMaxM = positive("silentMaxM"),
                    hysteresisM = nonNegative("hysteresisM"),
                    maxSources = atLeast1("maxSources"),
                    maxInfoAgeMs = positive("maxInfoAgeMs"),
                    prioritizeStop = boolean("prioritizeStop"),
                    ttcStopS = positive("ttcStopS"),
                    motionSigmaMultiple = nonNegative("motionSigmaMultiple"),
                    nearStop = nullableSection("nearStop") {
                        NearStopConfig(atLeast1("minVoxels"), positive("minHeightSpanM"), positive("minLateralSpanM"),
                            positive("minAboveFloorM"), atLeast1("confirmFrames"), positive("maxGapMs"), positive("maxAgeMs"),
                            positiveOr("confirmMinLateralSpanM", positive("minLateralSpanM")))
                    },
                )
            },
            state = root.section("state") {
                StateConfig(
                    recoverFrames = atLeast1("recoverFrames"),
                    recoverScoreScale = unit("recoverScoreScale"),
                    unknownRepeatS = positive("unknownRepeatS"),
                    maxSpeedMps = positive("maxSpeedMps"),
                    maxAngularSpeedDps = positive("maxAngularSpeedDps"),
                    checkingS = nonNegative("checkingS"),
                    checkingTickS = positive("checkingTickS"),
                )
            },
            audio = root.section("audio") {
                AudioConfig(
                    sampleRate = atLeast1("sampleRate"),
                    blockSize = atLeast1("blockSize"),
                    masterGainDb = float("masterGainDb"),
                    toneHz = positive("toneHz"),
                    beepOnMs = positive("beepOnMs"),
                    nearPeriodMs = positive("nearPeriodMs"),
                    farPeriodMs = positive("farPeriodMs"),
                    rearToneHz = positive("rearToneHz"),
                    maxItdMs = nonNegative("maxItdMs"),
                    pulseMs = positive("pulseMs"),
                    warnFarPeriodMs = positive("warnFarPeriodMs"),
                    warnNearPeriodMs = positive("warnNearPeriodMs"),
                    stopPeriodMs = positive("stopPeriodMs"),
                    stopGainDb = float("stopGainDb"),
                    headToneHz = positive("headToneHz"),
                    alertGainDb = float("alertGainDb"),
                    limiterCeiling = unit("limiterCeiling"),
                    bufferBlocks = atLeast1("bufferBlocks"),
                    ttsVolume = unitOrUnity("ttsVolume"),
                    ttsObstacleGain = unitOrUnity("ttsObstacleGain"),
                )
            },
            haptics = root.section("haptics") {
                HapticsConfig(
                    readyMs = atLeast1("readyMs"),
                    pauseMs = atLeast1("pauseMs"),
                    pauseGapMs = atLeast1("pauseGapMs"),
                    unknownMs = atLeast1("unknownMs"),
                    exitMs = atLeast1("exitMs"),
                )
            },
            record = root.section("record") {
                RecordConfig(
                    depthEveryN = atLeast1("depthEveryN"),
                    rgbEveryN = atLeast1("rgbEveryN"),
                    deviceLogIntervalS = positive("deviceLogIntervalS"),
                    maxRuns = atLeast1("maxRuns"),
                )
            },
            align = root.section("align") {
                AlignConfig(fitLengthM = positive("fitLengthM"), minTravelM = positive("minTravelM"), headingWindowS = positive("headingWindowS"))
            },
            slowPath = root.section("slowPath") { SlowPathConfig(maxRateHz = nonNegative("maxRateHz")) },
            vision = root.section("vision") {
                VisionConfig(
                    semantics = boolean("semantics"),
                    label = enumValue<VisionLabelSource>("label"),
                    movingLabels = enumList<SemanticLabel>("movingLabels").toSet(),
                    maxLabelAgeMs = atLeast1("maxLabelAgeMs"),
                    maxSpeedMps = (raw("maxSpeedMps") as? JsonObject ?: throw ConfigException(path("maxSpeedMps"), "must be an object")).fields.map { (k, v) ->
                        val label = enumValues<SemanticLabel>().firstOrNull { it.name == k } ?: throw ConfigException(path("maxSpeedMps.$k"), "unknown label")
                        val mps = (v as? JsonNumber)?.value?.toFloat()?.takeIf { it > 0f && it.isFinite() } ?: throw ConfigException(path("maxSpeedMps.$k"), "must be > 0")
                        label to mps
                    }.toMap(),
                    movableDepth = enumValue<MovableDepth>("movableDepth"),
                    movableRawMinConfidence = intIn("movableRawMinConfidence", 1, 255),
                    obstacleDepth = enumValue<MovableDepth>("obstacleDepth"),
                    obstacleLabels = enumList<SemanticLabel>("obstacleLabels").toSet(),
                    obstacleRawWeight = positive("obstacleRawWeight"),
                    obstacleFill = enumValue<ObstacleFill>("obstacleFill"),
                    voxelLabels = boolean("voxelLabels"),
                    floorishLabels = enumList<SemanticLabel>("floorishLabels").toSet(),
                    footContact = boolean("footContact"),
                    footEdgePx = intIn("footEdgePx", 0, 1000),
                    footMinPx = intIn("footMinPx", 1, 1_000_000),
                    footMaxDistM = positive("footMaxDistM"),
                    footSigma0M = nonNegative("footSigma0M"),
                    footSigmaPx = nonNegative("footSigmaPx"),
                    footFloorSigmaM = nonNegative("footFloorSigmaM"),
                    footHeightWindowS = positive("footHeightWindowS"),
                    footBodyHeightM = positive("footBodyHeightM"),
                )
            },
            situation = root.section("situation") {
                SituationConfig(
                    enabled = boolean("enabled"),
                    surfaceDelayMs = intIn("surfaceDelayMs", 0, 5000),
                    surfaceIntervalMs = intIn("surfaceIntervalMs", 1, 5000),
                    surfaceCropTop = unit("surfaceCropTop"),
                    surfaceInputW = atLeast1("surfaceInputW"),
                    surfaceInputH = atLeast1("surfaceInputH"),
                    surfaceOutW = atLeast1("surfaceOutW"),
                    surfaceOutH = atLeast1("surfaceOutH"),
                    surfaceSaveS = nonNegative("surfaceSaveS"),
                    stepIntervalMs = intIn("stepIntervalMs", 0, 5000),
                    surfaceMaxAgeMs = intIn("surfaceMaxAgeMs", 1, 60000),
                    gridCellM = positive("gridCellM"),
                    gridMemoryS = positive("gridMemoryS"),
                    gridMaxDistM = positive("gridMaxDistM"),
                    envAheadMinM = nonNegative("envAheadMinM"),
                    envAheadMaxM = positive("envAheadMaxM"),
                    envHalfWidthM = positive("envHalfWidthM"),
                    envWindowS = positive("envWindowS"),
                    envHoldS = nonNegative("envHoldS"),
                    envMajority = unit("envMajority"),
                    envMinAreaM2 = positive("envMinAreaM2"),
                    lineInlierM = positive("lineInlierM"),
                    lineMinLengthM = positive("lineMinLengthM"),
                    lineMaxAngleDeg = positive("lineMaxAngleDeg"),
                    driftOnM = positive("driftOnM"),
                    driftOffM = nonNegative("driftOffM"),
                    driftHoldS = nonNegative("driftHoldS"),
                    onBlockBandM = positive("onBlockBandM"),
                    endMinM = nonNegative("endMinM"),
                    endMaxM = positive("endMaxM"),
                    endBeyondM = positive("endBeyondM"),
                    turnJoinM = positive("turnJoinM"),
                    turnMinDeg = positive("turnMinDeg"),
                    junctionMergeM = positive("junctionMergeM"),
                    confirmFrames = atLeast1("confirmFrames"),
                    stairsBeyondM = nonNegative("stairsBeyondM"),
                    stairsDepthExcessM = nonNegative("stairsDepthExcessM"),
                    stairsDepthFraction = unit("stairsDepthFraction"),
                    stairsMinPoints = atLeast1("stairsMinPoints"),
                    dropMinM = positive("dropMinM"),
                    dropEnabled = boolean("dropEnabled"),
                    ceilingMaxTiltDeg = positive("ceilingMaxTiltDeg"),
                    vehicleApproachMps = positive("vehicleApproachMps"),
                    repeatS = nonNegative("repeatS"),
                    gapS = nonNegative("gapS"),
                    syllablesPerS = positive("syllablesPerS"),
                    infoSpeech = boolean("infoSpeech"),
                    envSpeech = boolean("envSpeech"),
                    bumpSpeech = boolean("bumpSpeech"),
                    blockMethod = enumValue<BlockMethod>("blockMethod"),
                    gridRecentK = intIn("gridRecentK", 0, 100),
                    gridStride = intIn("gridStride", 1, 16),
                    pointStride = intIn("pointStride", 0, 16),
                    armMinM = positive("armMinM"),
                    armEdgeM = nonNegative("armEdgeM"),
                    armGapM = nonNegative("armGapM"),
                    armStepDeg = positive("armStepDeg"),
                    armCenterStepM = positive("armCenterStepM"),
                    armMaxSpreadDeg = positive("armMaxSpreadDeg"),
                    armAxisTolDeg = positive("armAxisTolDeg"),
                    armSideMinDeg = positive("armSideMinDeg"),
                    armDecideMaxM = positive("armDecideMaxM"),
                    beyondFromM = nonNegative("beyondFromM"),
                    beyondToM = positive("beyondToM"),
                    beyondHalfWidthM = positive("beyondHalfWidthM"),
                    beyondSeenFrac = unit("beyondSeenFrac"),
                    beyondWalkFrac = unit("beyondWalkFrac"),
                    sideFromM = nonNegative("sideFromM"),
                    floorTolM = positive("floorTolM"),
                    floorLowFrac = unit("floorLowFrac"),
                    beyondRowFrac = unit("beyondRowFrac"),
                    armMaxWidthM = positive("armMaxWidthM"),
                    rowMinCells = intIn("rowMinCells", 1, 13),
                    rowRaiseM = positive("rowRaiseM"),
                    rowMaxM = positive("rowMaxM"),
                    stairsDownRule = enumValue<StairsDownRule>("stairsDownRule"),
                    guideEnterM = nonNegative("guideEnterM"),
                    guideExitS = nonNegative("guideExitS"),
                ).also {
                    if (it.envAheadMaxM <= it.envAheadMinM) throw ConfigException("situation.envAheadMaxM", "must be > envAheadMinM")
                    if (it.driftOffM >= it.driftOnM) throw ConfigException("situation.driftOffM", "must be < driftOnM")
                    if (it.endMaxM <= it.endMinM) throw ConfigException("situation.endMaxM", "must be > endMinM")
                }
            },
            signal = root.section("signal") {
                SignalConfig(
                    enabled = boolean("enabled"),
                    intervalMs = intIn("intervalMs", 1, 5000),
                    bandMinDeg = float("bandMinDeg"),
                    bandMaxDeg = positive("bandMaxDeg"),
                    bandHalfWidthDeg = positive("bandHalfWidthDeg"),
                    redHueDeg = positive("redHueDeg"),
                    greenHueMinDeg = nonNegative("greenHueMinDeg"),
                    greenHueMaxDeg = positive("greenHueMaxDeg"),
                    minSaturation = unit("minSaturation"),
                    minValue = unit("minValue"),
                    minWidthPx = positive("minWidthPx"),
                    minAspect = positive("minAspect"),
                    pairRatio = positive("pairRatio"),
                    darkMaxLuma = positive("darkMaxLuma"),
                    trackGateDeg = positive("trackGateDeg"),
                    trackKeepS = positive("trackKeepS"),
                    confirmS = positive("confirmS"),
                    redFraction = unit("redFraction"),
                    switchGapS = positive("switchGapS"),
                    greenWindowS = positive("greenWindowS"),
                    greenFrames = atLeast1("greenFrames"),
                    greenEndS = positive("greenEndS"),
                    speakWithinS = positive("speakWithinS"),
                    stillSpeedMps = positive("stillSpeedMps"),
                    stillS = positive("stillS"),
                ).also {
                    if (it.bandMaxDeg <= it.bandMinDeg) throw ConfigException("signal.bandMaxDeg", "must be > bandMinDeg")
                    if (it.greenHueMaxDeg <= it.greenHueMinDeg) throw ConfigException("signal.greenHueMaxDeg", "must be > greenHueMinDeg")
                }
            },
            sonify = root.section("sonify") {
                SonifyConfig(
                    mode = enumValue<SonifyMode>("mode"),
                    historyS = positive("historyS"),
                    minHistoryS = positive("minHistoryS"),
                    approachOnMps = positive("approachOnMps"),
                    approachOffMps = nonNegative("approachOffMps"),
                    onceS = positive("onceS"),
                    nearM = positive("nearM"),
                    farM = positive("farM"),
                    minHz = positive("minHz"),
                    maxHz = positive("maxHz"),
                    minGain = unit("minGain"),
                    maxGain = unit("maxGain"),
                    ttcHorizonS = positive("ttcHorizonS"),
                    ttcWeight = unit("ttcWeight"),
                    minSecondHarmonic = nonNegative("minSecondHarmonic"),
                    maxSecondHarmonic = nonNegative("maxSecondHarmonic"),
                    thirdHarmonic = nonNegative("thirdHarmonic"),
                    headPitchRatio = positive("headPitchRatio"),
                    attackS = positive("attackS"),
                    releaseS = positive("releaseS"),
                    pitchSmoothS = positive("pitchSmoothS"),
                    prototypeGain = unit("prototypeGain"),
                    duckDb = float("duckDb"),
                    mapping = enumValue<SonifyMapping>("mapping"),
                    heightLowM = float("heightLowM"),
                    heightHighM = float("heightHighM"),
                )
            },
        )
        root.rejectUnknown()
        crossCheck(config)
        return config
    }

    /** 여러 키에 걸친 일관성 검사. */
    private fun crossCheck(c: Config) {
        c.policy.nearStop?.let { n ->
            if (c.heading.chestMount == null) throw ConfigException("policy.nearStop", "requires paired chest mounting calibration")
            if (c.map.mode != MapMode.HITS) throw ConfigException("policy.nearStop", "requires map.mode = HITS")
            if (!c.policy.prioritizeStop) throw ConfigException("policy.nearStop", "requires prioritizeStop to protect existing confirmed STOPs")
            if (n.confirmMinLateralSpanM > n.minLateralSpanM)
                throw ConfigException("policy.nearStop.confirmMinLateralSpanM", "must not exceed minLateralSpanM")
            if (n.confirmFrames < 2) throw ConfigException("policy.nearStop.confirmFrames", "must be at least 2 distinct depth frames")
            if (n.minVoxels < c.cluster.minSamples) throw ConfigException("policy.nearStop.minVoxels", "must be >= cluster.minSamples")
            if (!listOf(n.minHeightSpanM, n.minLateralSpanM, n.minAboveFloorM, n.maxGapMs, n.maxAgeMs).all { it.isFinite() })
                throw ConfigException("policy.nearStop", "parameters must be finite")
            if (n.maxAgeMs > c.policy.maxInfoAgeMs || n.maxGapMs > c.policy.maxInfoAgeMs)
                throw ConfigException("policy.nearStop", "maxAgeMs and maxGapMs must not exceed maxInfoAgeMs")
            if (n.minHeightSpanM >= c.corridor.heightM || n.minAboveFloorM >= c.corridor.heightM || n.minLateralSpanM >= c.corridor.widthM)
                throw ConfigException("policy.nearStop", "support thresholds must fit inside the corridor")
        }
        c.heading.chestMount?.let { m ->
            if (!m.yawOffsetDeg.isFinite() || kotlin.math.abs(m.yawOffsetDeg) > 180f)
                throw ConfigException("heading.chestMount.yawOffsetDeg", "must be finite and in [-180, 180]")
            if (!m.minHorizontalNorm.isFinite() || m.minHorizontalNorm > 1f)
                throw ConfigException("heading.chestMount.minHorizontalNorm", "must be finite and in (0, 1]")
            val p = m.headOffsetBodyM
            if (!p.x.isFinite() || !p.y.isFinite() || !p.z.isFinite() || p.y <= 0f)
                throw ConfigException("heading.chestMount.headOffsetBodyM", "must be finite; head must be above chest camera (y > 0)")
            if (c.heading.cameraSigmaDeg > 0f)
                throw ConfigException("heading.cameraSigmaDeg", "must be 0 with chestMount; choose one heading method")
        }
        c.vision.movingLabels.firstOrNull { it !in c.vision.maxSpeedMps }?.let { throw ConfigException("vision.maxSpeedMps", "missing moving label $it") }
        if (c.corridor.judge == CorridorJudgeMode.LABEL && !c.vision.voxelLabels) throw ConfigException("corridor.judge", "LABEL requires vision.voxelLabels")
        if (c.map.decayWeighting == DecayWeighting.CONFIDENCE && c.map.hitWeighting != HitWeighting.CONFIDENCE) {
            throw ConfigException("map.decayWeighting", "CONFIDENCE requires map.hitWeighting CONFIDENCE")
        }
        val p = c.policy
        val s = c.sonify
        if (s.minHistoryS > s.historyS) throw ConfigException("sonify", "minHistoryS must be <= historyS")
        if (s.approachOffMps >= s.approachOnMps) throw ConfigException("sonify", "approachOffMps must be < approachOnMps")
        if (s.nearM >= s.farM) throw ConfigException("sonify", "nearM must be < farM")
        if (s.minHz > s.maxHz || 3f * s.maxHz * maxOf(1f, s.headPitchRatio) >= c.audio.sampleRate / 2f)
            throw ConfigException("sonify", "pitch including harmonics must remain below Nyquist")
        if (s.minGain > s.maxGain || s.minSecondHarmonic > s.maxSecondHarmonic)
            throw ConfigException("sonify", "minimum must be <= maximum")
        if (!s.heightLowM.isFinite() || !s.heightHighM.isFinite() ||
            !(s.heightHighM - s.heightLowM).isFinite() || s.heightLowM >= s.heightHighM)
            throw ConfigException("sonify", "heightLowM and heightHighM must be finite and low < high")
        if (s.duckDb > 0f) throw ConfigException("sonify.duckDb", "must be <= 0")
        if (s.historyS * c.audio.sampleRate / c.audio.blockSize > 1_000_000f)
            throw ConfigException("sonify.historyS", "history window is too large")
        if (!(p.stopM < p.warnMaxM && p.warnMaxM < p.silentMaxM)) {
            throw ConfigException("policy", "must satisfy stopM < warnMaxM < silentMaxM")
        }
        // 안전 키(M40, A1 TR4): 덮어쓰기 파일이 안내를 조용히 끄거나 오래된 정보를 허용하지 못하게 한다
        if (p.maxInfoAgeMs / 1000f * REFERENCE_WALK_SPEED_MPS >= p.stopM) {
            throw ConfigException("policy.maxInfoAgeMs", "must satisfy maxInfoAgeMs × $REFERENCE_WALK_SPEED_MPS m/s < stopM (walking past STOP on stale information)")
        }
        val rate = c.slowPath.maxRateHz
        if (rate > 0f && 1000f / rate >= p.maxInfoAgeMs) {
            throw ConfigException("slowPath.maxRateHz", "must satisfy 1/maxRateHz < policy.maxInfoAgeMs (guidance would stay UNKNOWN)")
        }
        if (c.audio.limiterCeiling <= 0f) throw ConfigException("audio.limiterCeiling", "must be > 0 (0 silences all output)")
        if (c.audio.masterGainDb < MIN_AUDIBLE_GAIN_DB) {
            throw ConfigException("audio.masterGainDb", "must be >= $MIN_AUDIBLE_GAIN_DB dB (below one 16-bit step, silent)")
        }
        if (c.corridor.edgeInnerM >= c.corridor.widthM / 2) {
            throw ConfigException("corridor", "must satisfy edgeInnerM < widthM / 2")
        }
        if (c.floor.belowMarginM <= c.floor.toleranceM) {
            throw ConfigException("floor", "must satisfy toleranceM < belowMarginM")
        }
        if (c.geometry.enabled && c.floor.mode == FloorMode.SINGLE) {
            throw ConfigException("geometry.enabled", "legacy flag requires floor.mode = ELEVATION; use floor.mode to activate diagnostics")
        }
        if (c.geometry.minSlopeBins < 3) throw ConfigException("geometry.minSlopeBins", "must be at least 3")
        if (c.geometry.narrowConfidenceMin > c.geometry.maxConfidence) throw ConfigException("geometry.narrowConfidenceMin", "must not exceed maxConfidence")
        if (c.cluster.bodyMinM >= c.cluster.headMinM) {
            throw ConfigException("cluster", "must satisfy bodyMinM < headMinM")
        }
        if (c.track.suspiciousConfirmObservations < c.track.minConfirmObservations) {
            throw ConfigException("track", "must satisfy minConfirmObservations <= suspiciousConfirmObservations")
        }
        if (c.track.motion == MotionMode.KALMAN && c.map.mode != MapMode.HITS) {
            throw ConfigException("track.motion", "KALMAN requires map.mode = HITS (물체 좌표 칸이 HITS 산술을 쓴다)")
        }
        if (c.track.maxConfirmCentroidJumpM > c.track.matchRadiusM) {
            throw ConfigException("track", "must satisfy maxConfirmCentroidJumpM <= matchRadiusM")
        }
        if (c.floor.source == FloorSource.PLANE && c.frontend.planes != PlaneMode.RANSAC) {
            throw ConfigException("floor.source", "PLANE requires frontend.planes = RANSAC")
        }
        if (c.map.instances && c.frontend.segment != SegmentMode.REGION) {
            throw ConfigException("map.instances", "requires frontend.segment = REGION")
        }
        if (c.cluster.separateWalls && c.frontend.planes != PlaneMode.RANSAC) {
            throw ConfigException("cluster.separateWalls", "requires frontend.planes = RANSAC")
        }
        if (c.audio.beepOnMs >= c.audio.nearPeriodMs) {
            throw ConfigException(
                "audio",
                "must satisfy beepOnMs < nearPeriodMs"
            )
        }

        if (c.audio.nearPeriodMs > c.audio.farPeriodMs) {
            throw ConfigException(
                "audio",
                "must satisfy nearPeriodMs <= farPeriodMs"
            )
        }
    }

    /** 한 JSON 객체를 읽는 도우미. 읽은 키를 기록해 두었다가 [rejectUnknown]에서 나머지를 오류로 만든다. */
    private class Section(private val obj: JsonObject, private val prefix: String) {
        private val used = HashSet<String>()

        fun path(key: String) = prefix + key

        fun raw(key: String): JsonValue {
            used += key
            return obj.fields[key] ?: throw ConfigException(path(key), "missing")
        }

        fun <T> section(key: String, block: Section.() -> T): T {
            val v = raw(key) as? JsonObject ?: throw ConfigException(path(key), "must be an object")
            val s = Section(v, path(key) + ".")
            val result = s.block()
            s.rejectUnknown()
            return result
        }

        /** Missing is also off, so old session base configurations remain readable. */
        fun <T> nullableSection(key: String, block: Section.() -> T): T? {
            if (key !in obj.fields || raw(key) == JsonNull) return null
            return section(key, block)
        }

        fun rejectUnknown() {
            val extra = obj.fields.keys - used
            if (extra.isNotEmpty()) throw ConfigException(path(extra.first()), "unknown key")
        }

        private fun number(key: String): Double {
            val v = raw(key) as? JsonNumber ?: throw ConfigException(path(key), "must be a number")
            if (!v.value.isFinite()) throw ConfigException(path(key), "must be finite")
            return v.value
        }

        fun float(key: String): Float = number(key).toFloat()

        fun boolean(key: String): Boolean {
            val v = raw(key) as? JsonBool ?: throw ConfigException(path(key), "must be a boolean")
            return v.value
        }

        fun positiveOr(key: String, fallback: Float): Float =
            if (key in obj.fields) positive(key) else fallback

        fun positive(key: String): Float =
            float(key).also { if (it <= 0f) throw ConfigException(path(key), "must be > 0, got $it") }

        fun nonNegative(key: String): Float =
            float(key).also { if (it < 0f) throw ConfigException(path(key), "must be >= 0, got $it") }

        // TTS 키가 없던 녹화 설정은 소리의 원래 이득(1)으로 읽는다.
        fun unitOrUnity(key: String): Float = if (key in obj.fields) unit(key) else 1f

        fun unit(key: String): Float =
            float(key).also { if (it < 0f || it > 1f) throw ConfigException(path(key), "must be in [0, 1], got $it") }

        fun atLeast1(key: String): Int = intIn(key, 1, Int.MAX_VALUE)

        fun intIn(key: String, lo: Int, hi: Int): Int {
            val d = number(key)
            if (d != Math.rint(d) || d > Int.MAX_VALUE || d < Int.MIN_VALUE) {
                throw ConfigException(path(key), "must be an integer, got $d")
            }
            if (d < lo || d > hi) {
                throw ConfigException(path(key), if (hi == Int.MAX_VALUE) "must be >= $lo, got ${d.toInt()}" else "must be in [$lo, $hi], got ${d.toInt()}")
            }
            return d.toInt()
        }

        fun vec3(key: String): Vec3 {
            val arr = raw(key) as? JsonArray ?: throw ConfigException(path(key), "must be an array of 3 numbers")
            val xs = arr.items.map {
                ((it as? JsonNumber)?.value ?: throw ConfigException(path(key), "must be an array of 3 numbers")).toFloat()
            }
            if (xs.size != 3) throw ConfigException(path(key), "must have 3 elements, got ${xs.size}")
            return Vec3(xs[0], xs[1], xs[2])
        }

        fun floatList(key: String): List<Float> {
            val arr = raw(key) as? JsonArray ?: throw ConfigException(path(key), "must be an array of numbers")
            return arr.items.map { (it as? JsonNumber)?.value?.toFloat()?.takeIf { f -> f.isFinite() } ?: throw ConfigException(path(key), "must be an array of numbers") }
        }

        fun intList(key: String): List<Int> = floatList(key).map { f ->
            f.toInt().also { if (it.toFloat() != f) throw ConfigException(path(key), "must be integers") }
        }

        inline fun <reified E : Enum<E>> enumList(key: String): List<E> {
            val arr = raw(key) as? JsonArray ?: throw ConfigException(path(key), "must be an array of strings")
            return arr.items.map { v ->
                val str = (v as? JsonString)?.value ?: throw ConfigException(path(key), "must be an array of strings")
                enumValues<E>().firstOrNull { it.name == str }
                    ?: throw ConfigException(path(key), "must be one of ${enumValues<E>().joinToString { it.name }}, got '$str'")
            }
        }

        inline fun <reified E : Enum<E>> enumValue(key: String): E {
            val s = (raw(key) as? JsonString)?.value ?: throw ConfigException(path(key), "must be a string")
            return enumValues<E>().firstOrNull { it.name == s }
                ?: throw ConfigException(path(key), "must be one of ${enumValues<E>().joinToString { it.name }}, got '$s'")
        }
    }
}

