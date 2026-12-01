package hearspace.core.guidance

import hearspace.core.types.AlertKind
import hearspace.core.types.GuidanceState
import hearspace.core.types.LossLevel
import hearspace.core.types.MapHealth
import hearspace.core.types.StateConfig
import hearspace.core.types.TrackingState

/** 느린 경로 맵에 대한 명령(§7.5 복귀·자세 불연속). */
enum class MapAction { NONE, SCALE, RESET }

/** 상태 기계 한 번의 결과. */
data class StateStep(val state: GuidanceState, val alert: AlertKind?, val mapAction: MapAction, val loss: LossLevel = LossLevel.NONE)

/**
 * 안내 상태 기계 (§7.5).
 * - 확인 불가(추적 아님·자세 불연속·정보 없음/만료) → `UNKNOWN`: 음원 중단. 자세 불연속이면 즉시 맵 초기화(RESET).
 * - 안내 도중 확인 불가는 두 단계(2026-12-01, [LossLevel]): 들어간 뒤 `checkingS`까지는 `checkingTickS`마다 대기음(WAITING)만
 *   (짧은 끊김, 진동·문장 없음, 끊긴 동안 계속 들려 무음 ≠ 안전), 그 뒤 경고(UNKNOWN 알림) 후 `unknownRepeatS` 간격 반복.
 *   자세 불연속은 지도가 비므로 바로 경고한다.
 * - 복귀: 좋은 프레임(추적 + 정보 정상)이 `recoverFrames` 연속 → `NORMAL`. READY는 경고를 낸 끊김과 시작·재개 대기에서만
 *   (짧은 끊김은 대기음이 멈추고 음원이 다시 나는 것이 복귀). 맵은 초기화한 경우가 아니면 SCALE.
 * - 시작 직후와 일시정지 해제 뒤에도 같은 복귀 규칙으로 기다린다(이때는 UNKNOWN 알림을 내지 않는다: 아직 안내 전).
 *   대신 기다리는 동안 `unknownRepeatS` 간격으로 대기음(WAITING)을 낸다(§11.2 "추적 준비 중 대기음", M9).
 * - `DEGRADED`: 정보 나이 > 허용치의 50%, 또는 맵 상태 DEGRADED. 음원은 유지.
 * - 바닥 모름(맵 상태 DEGRADED: 맵을 갱신하지 않고 스냅샷에 물체가 없다)은 장애물을 볼 수 없는 상태다(M40, §2.2-5 무음 ≠ 안전).
 *   복귀(준비 완료)는 바닥을 안 뒤에만 하고 그동안은 위의 대기음·확인 불가 반복을 그대로 낸다.
 *   안내 중에 바닥을 잃으면 상태는 DEGRADED 그대로(문턱 변경 없음, C1) 두고 들어갈 때와 `unknownRepeatS`마다 대기음을 낸다.
 */
class StateMachine(private val cfg: StateConfig, private val maxInfoAgeMs: Float) {

    /** 현재 상태. */
    var state: GuidanceState = GuidanceState.UNKNOWN
        private set

    private var goodFrames = 0
    private var lostSinceNs: Long? = null // 안내 도중 확인 불가로 들어온 시각(시작·재개 대기는 null)
    private var escalated = false // 그 끊김에서 경고(UNKNOWN 알림)를 냈는지
    private var lastTickNs = 0L
    private var lastUnknownAlertNs = 0L
    private var resetSinceLoss = false
    private var lastWaitingAlertNs: Long? = null // 준비 대기 중(시작·재개 뒤) 대기음 기준 시각
    private var lastFloorAlertNs: Long? = null // 안내 중 바닥 모름 대기음 기준 시각

    /**
     * 한 번 진행. [infoAgeMs]는 스냅샷이 없으면 null. [newFrame]은 이번 자세가 새 ARCore 프레임인지:
     * 오디오 블록마다 같은 자세로 불려도 복귀용 좋은 프레임은 새 프레임일 때만 센다(M7).
     */
    fun step(
        nowNs: Long,
        newFrame: Boolean,
        tracking: TrackingState,
        discontinuity: Boolean,
        infoAgeMs: Float?,
        mapHealth: MapHealth?,
        paused: Boolean,
    ): StateStep {
        if (paused) {
            val alert = if (state != GuidanceState.PAUSED) AlertKind.PAUSE else null
            state = GuidanceState.PAUSED
            goodFrames = 0
            lostSinceNs = null
            escalated = false
            lastWaitingAlertNs = null
            return StateStep(state, alert, MapAction.NONE)
        }
        if (state == GuidanceState.PAUSED) state = GuidanceState.UNKNOWN // 해제: 복귀 규칙으로 대기
        if (state == GuidanceState.UNKNOWN && lostSinceNs == null && lastWaitingAlertNs == null) lastWaitingAlertNs = nowNs

        val good = tracking == TrackingState.TRACKING && !discontinuity && infoAgeMs != null && infoAgeMs <= maxInfoAgeMs
        val floorUnknown = mapHealth == MapHealth.DEGRADED
        // 준비 전(UNKNOWN)에는 바닥 모름도 좋은 프레임이 아니다: 볼 수 없는데 준비 완료를 내지 않는다
        if (!good || (state == GuidanceState.UNKNOWN && floorUnknown)) {
            goodFrames = 0
            var action = MapAction.NONE
            if (discontinuity) {
                action = MapAction.RESET
                resetSinceLoss = true
            }
            val alert = if (state == GuidanceState.NORMAL || state == GuidanceState.DEGRADED) {
                lostSinceNs = nowNs
                lastTickNs = nowNs
                if (discontinuity || cfg.checkingS <= 0f) escalate(nowNs) else AlertKind.WAITING
            } else if (discontinuity && lostSinceNs != null && !escalated) {
                escalate(nowNs) // 짧은 끊김 중 지도 초기화: 돌아와도 지도가 비어 바로 경고
            } else {
                lossAlert(nowNs) ?: waitingAlert(nowNs)
            }
            state = GuidanceState.UNKNOWN
            return StateStep(state, alert, action, loss())
        }

        if (state == GuidanceState.UNKNOWN) {
            if (newFrame) goodFrames++
            if (goodFrames < cfg.recoverFrames) return StateStep(state, lossAlert(nowNs) ?: waitingAlert(nowNs), MapAction.NONE, loss())
            lastWaitingAlertNs = null
            val action = if (resetSinceLoss) MapAction.NONE else MapAction.SCALE
            resetSinceLoss = false
            val alert = if (lostSinceNs == null || escalated) AlertKind.READY else null
            lostSinceNs = null
            escalated = false
            state = GuidanceState.NORMAL
            return StateStep(degradedOrNormal(infoAgeMs, mapHealth), alert, action)
        }
        return StateStep(degradedOrNormal(infoAgeMs, mapHealth), floorAlert(nowNs, floorUnknown), MapAction.NONE)
    }

    /** 안내 중 바닥을 모르면 들어갈 때와 `unknownRepeatS`마다 WAITING. 바닥을 알면 기준 시각을 지운다. */
    private fun floorAlert(nowNs: Long, floorUnknown: Boolean): AlertKind? {
        if (!floorUnknown) {
            lastFloorAlertNs = null
            return null
        }
        val last = lastFloorAlertNs
        if (last != null && nowNs - last < (cfg.unknownRepeatS * 1e9).toLong()) return null
        lastFloorAlertNs = nowNs
        return AlertKind.WAITING
    }

    /** 경고(UNKNOWN 알림)를 내고 반복 기준 시각을 둔다. */
    private fun escalate(nowNs: Long): AlertKind {
        escalated = true
        lastUnknownAlertNs = nowNs
        return AlertKind.UNKNOWN
    }

    /** 안내 도중 확인 불가: `checkingS` 전에는 `checkingTickS`마다 WAITING, 그때 경고, 그 뒤 `unknownRepeatS`마다 경고. 아니면 null. */
    private fun lossAlert(nowNs: Long): AlertKind? {
        val since = lostSinceNs ?: return null
        if (escalated) {
            if (nowNs - lastUnknownAlertNs < (cfg.unknownRepeatS * 1e9).toLong()) return null
            lastUnknownAlertNs = nowNs
            return AlertKind.UNKNOWN // 짧은 반복 알림
        }
        if (nowNs - since >= (cfg.checkingS * 1e9).toLong()) return escalate(nowNs)
        if (nowNs - lastTickNs < (cfg.checkingTickS * 1e9).toLong()) return null
        lastTickNs = nowNs
        return AlertKind.WAITING
    }

    /** 지금 확인 불가 단계. */
    private fun loss(): LossLevel = when {
        state != GuidanceState.UNKNOWN || lostSinceNs == null -> LossLevel.NONE
        escalated -> LossLevel.LOST
        else -> LossLevel.CHECKING
    }

    /** 준비 대기 중이면 `unknownRepeatS`마다 WAITING. 안내 도중 확인 불가([lossAlert] 대상)에는 내지 않는다. */
    private fun waitingAlert(nowNs: Long): AlertKind? {
        val since = lastWaitingAlertNs ?: return null
        if (lostSinceNs != null || nowNs - since < (cfg.unknownRepeatS * 1e9).toLong()) return null
        lastWaitingAlertNs = nowNs
        return AlertKind.WAITING
    }

    private fun degradedOrNormal(infoAgeMs: Float?, mapHealth: MapHealth?): GuidanceState {
        state = if ((infoAgeMs ?: 0f) > 0.5f * maxInfoAgeMs || mapHealth == MapHealth.DEGRADED) {
            GuidanceState.DEGRADED
        } else {
            GuidanceState.NORMAL
        }
        return state
    }
}
