package hearspace.app

import android.content.Context
import hearspace.core.types.Config
import hearspace.core.types.ConfigException
import hearspace.core.types.ConfigLoader

/**
 * 기본 설정과 연속음 선택 설정을 병합해 한 번 읽어 둔다. 앱 전용 외부 폴더에 [DEVICE_OVERRIDE_FILE]이 있으면 그 위에 덮어쓴다
 * (M13.4 기기 측정·녹화 설정을 다시 설치 없이 `adb push`로 바꾸기 위해. 팀 기본값은 그대로).
 * 덮어쓰기는 **개발 도구 빌드(debug·bench, M61)에서만** 읽는다(사용자 결정 2026-10-31, A1 감사 G2): 배포 빌드를 쓰는 사용자 폰은 측정에서 남은 파일이 있어도
 * 정확히 기본 설정으로 안내한다. 기기 측정은 개발자가 설치한 디버그 빌드로 한다.
 */
object AppConfig {
    private const val CONFIG_ASSET = "config/default.json"
    private const val SONIFY_OVERRIDE_ASSET = "config/risk-continuous.override.json"
    /** 하네스 착용 실측(M61, 사용자 줄자 2026-11-17: 카메라가 머리 중심보다 앞 0.10·아래 0.20 m). PC 재생 기준선(default.json, 손 파지 실측)은 그대로. */
    private const val HARNESS_OVERRIDE_ASSET = "config/harness.override.json"
    /** 앱에서만 상황 판단(M50 보행상황 말)을 켠다(M65). PC 재생 기준선(default.json)은 꺼진 채. 노면 모델 파일이 없으면 노면 말은 나지 않는다. 보행 신호 판단(M71)은 판정을 넘었지만 앱에서는 꺼 둔다(사용자 결정 2026-11-24). 블록 말은 새 방식(팔 세기 ARMS + 노면 입력 480×384, M69, 사용자 결정 2026-11-25). */
    private const val SITUATION_OVERRIDE_ASSET = "config/situation.override.json"
    /** 데모·앱 기본 안내 = 조합 C(뷰어 변형 44 + ARCore 의미 모드, M51 사용자 결정 2026-11-22; 같은 날 신뢰도 무게를 뺀 판, 뷰어 변형 50·51). PC 재생 기준선(default.json)은 그대로. */
    private const val COMBO_OVERRIDE_ASSET = "config/semantic-combo.override.json"
    /** `/sdcard/Android/data/<패키지>/files/config.override.json`. */
    const val DEVICE_OVERRIDE_FILE = "config.override.json"

    /** 기기 덮어쓰기 파일을 읽는 빌드인지(개발 도구가 있는 debug·bench, M61). */
    val deviceOverrideAllowed: Boolean get() = BuildConfig.DEV_TOOLS

    /** 기기 덮어쓰기를 쓴 설정(true)과 앱 자산만의 설정(false), 그리고 합친 층 글. */
    private val cached = HashMap<Boolean, Pair<List<String>, Config>>()

    /**
     * 설정을 읽는다. 형식 오류는 [hearspace.core.types.ConfigException].
     * [deviceOverride]가 false면 기기 파일을 읽지 않는다(사용자 모드: 기기 파일이 잘못됐을 때 앱 기본 설정으로 안내, A1 FA2).
     */
    fun get(context: Context, deviceOverride: Boolean = true): Config = load(context, deviceOverride).second

    /** [get]이 합친 설정 층 글(기본이 먼저). 데모 중계가 서버에 같은 설정을 보내는 데 쓴다(M67). */
    fun layers(context: Context, deviceOverride: Boolean = true): List<String> = load(context, deviceOverride).first

    private fun load(context: Context, deviceOverride: Boolean): Pair<List<String>, Config> = synchronized(this) {
        cached.getOrPut(deviceOverride) {
            fun asset(name: String) = context.assets.open(name).bufferedReader().use { it.readText() }
            val device = if (deviceOverride && deviceOverrideAllowed) deviceOverrideFile(context)?.takeIf { it.isFile }?.readText() else null
            if (device != null) android.util.Log.i(TAG, "device config override: $device")
            val layers = listOfNotNull(asset(CONFIG_ASSET), asset(SONIFY_OVERRIDE_ASSET), asset(HARNESS_OVERRIDE_ASSET),
                asset(SITUATION_OVERRIDE_ASSET), asset(COMBO_OVERRIDE_ASSET), device)
            layers to ConfigLoader.load(layers.first(), layers.drop(1))
        }
    }

    /** 기기 덮어쓰기 파일 경로(없을 수도 있다). */
    fun deviceOverrideFile(context: Context): java.io.File? = context.getExternalFilesDir(null)?.let { java.io.File(it, DEVICE_OVERRIDE_FILE) }

    /** 사용자에게 알릴 기기 덮어쓰기 상태(A1 TR4: 작동 화면·설정에 같은 문장). 덮어쓰기가 없으면 null. */
    fun overrideNotice(context: Context): String? = if (!deviceOverrideAllowed) null else try {
        get(context)
        if (deviceOverrideFile(context)?.isFile == true) "기기 설정 덮어쓰기 적용 중" else null
    } catch (e: ConfigException) {
        "기기 설정 파일 오류: 기본 설정으로 안내합니다"
    }
}

/** 앱 자산의 HRIR(SADIE II D1, M6). */
fun loadHrtf(context: Context): hearspace.core.audio.Hrtf =
    context.assets.open("hrtf/sadie2_d1_48k.hrir").use { hearspace.core.audio.Hrtf.parse(it.readBytes()) }

/** Logcat 태그. `adb logcat -s HEARSPACE`. */
const val TAG = "HEARSPACE"

