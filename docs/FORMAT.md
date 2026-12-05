# 녹화 세션 형식과 스파이크 결과

MVP_SPEC §8. 형식 **v0**은 M1 스파이크용 초안이었고, F1~F7 결과로 G1에서 **v1**을 확정했다(F8은 M7).
형식 정의 코드는 `core/session/SessionFormat.kt`, `SessionMeta.kt`, `Png16.kt`에 있고, 앱과 PC에서 같은 코드를 쓴다.

## 형식 v1 (G1 확정, 현재)

v0에서 스파이크 결과(F1~F7)를 반영해 바꾼 것만 적는다. 나머지(폴더 구조, 파일 이름, 저장 규칙)는 아래 v0과 같다.
F8(재생 모드)은 M7에서 확인했다(아래 스파이크 결과 F8).

| 변경 | 내용 | 근거 |
|---|---|---|
| 제거 | `frames.csv`의 `dtx..dqw`(화면 기준 자세) | F2: `getPose()`와 항상 카메라 Z축 90° 차이, 위치 동일 |
| 추가 | `meta.json`의 `depth.intrinsics` {fx, fy, cx, cy, width, height} = 텍스처 K × (깊이 크기 / 텍스처 크기) | F4: 깊이 160x90 = 텍스처 16:9, 척도 편향 없음 |
| 유지 | `frames.csv`의 `sysElapsedNs` | F5: 촬영→앱 수신 지연(a0) 측정. `Frame.getTimestamp()`는 `elapsedRealtime` 기준 |
| 유지 | `meta.json`의 `elapsedMinusMonotonicNs` | F5 판별 근거 보존 |
| 유지 | `depth/`, `raw_depth/`, `depth_conf/` 모두 저장 | F6: 느린 경로 입력(일반 vs 원시+신뢰도)은 M3에서 비교 후 결정 |
| 유지 | 저장 간격 `record.depthEveryN` 1, `rgbEveryN` 3 | F7: 8.5분에 건너뜀 2%, 쓰기 오류 0 |
| 추가(M41) | `meta.json`의 `gitHash`: 녹화한 앱 빌드의 코드 판(git 커밋 짧은 해시, 작업 트리가 바뀐 빌드면 `-dirty`, git이 없으면 `unknown`). 없는 옛 세션은 null로 읽는다(형식 버전은 그대로 v1) | 녹화와 코드 판을 잇는다(A1 MA10) |

- `meta.formatVersion` = `"v1"`. `frames.csv` 헤더:
  `frameIndex,tNs,sysElapsedNs,tracking,trackingFailure,tx,ty,tz,qx,qy,qz,qw,depthTNs,depthFile,rawDepthTNs,rawDepthFile,confFile,rgbFile`
- 깊이의 `tCaptureNs`는 `depthTNs`/`rawDepthTNs`(이미지 자체 시각, 명세 §6). 깊이 시각의 자세는 도착 프레임까지 받은 자세 중 가장 가까운 것(DECISIONS 2026-09-28).
- **v0 세션도 계속 읽는다**(`SessionReader`): 화면 기준 자세 열은 무시하고, 깊이 K는 같은 규칙으로 텍스처 K에서 환산한다.

### G1 확인 (2026-09-28)

- 앱 v1 녹화 `20260928_102615_S01`(10 s, 296프레임, 쓰기 오류 0): 헤더·`meta.depth.intrinsics` 정상, `SessionReader`로 읽기 성공.
- 기존 v0 세션 13개도 같은 `SessionReader`로 모두 읽힘(경고 0).
- **카메라 K는 세션마다 다르다**: 텍스처 fx 1483.1(9/26~9/28 오전) vs 1514.0(9/28 10시 이후, +2%). 세션마다 K를 기록하는 v1이 필요한 이유.
- 이번 v1 녹화(폰 고정)에서는 원시 깊이도 30 Hz, 깊이 시각이 프레임보다 0.2 ms 뒤였다(이전: 원시 10 Hz, 0.3 ms 앞). 두 경우 모두 자세 선택 규칙으로 처리된다. 원시 깊이 갱신 빈도는 움직임에 따라 달라질 수 있다 — M3에서 입력 선택 시 고려.

## 정답 `annotations/obstacles.json` (M8, 명세 §10.3 · v2: M11, IMPROVE_SPEC §9.1)

사람이 PC에서 작성한다(합성 세션은 `SyntheticSessionWriter`가 자동 작성). 좌표는 **정답 좌표**:
원점 = 시작 시 머리 아래 바닥(시작 표시), +z = 보행선 앞, +x = 오른쪽, +y = 위(바닥 0), 미터.

```json
{
  "version": 1,
  "estimated": false,
  "note": "선택: 측정 방법 등",
  "obstacles": [
    { "name": "suitcase", "type": "FLOOR", "min": [-0.21, 0.0, 1.95], "max": [0.21, 0.66, 2.21] }
  ]
}
```

- `type`: 기대 높이 분류(`FLOOR` 바닥에서 시작, `BODY`, `HEAD` 머리 높이 돌출). `min`/`max`: 축 정렬 상자.
- `estimated: true`면 줄자 실측이 아닌 추정치. 보고서에 표시되고, 방향·거리 지표는 참고용.
- 선택: `removeAtS`(그 시각부터 없음, 합성 SC-04).
- 정렬은 `tools/analysis/align.py`가 궤적과 `head.offsetFromCameraM`으로 계산한다(`align.json`). Kotlin `hearspace.core.truth.Alignment`도 같은 계산(평가 GUI용, M11 실제 세션 9개에서 차이 < 1e-7).

**v2 추가 항목**(v1 파일도 그대로 읽힌다. 읽는 곳: Python `metrics.load_truth`, Kotlin `GroundTruth`):
- `scene`: 장면 ID. 폴더 이름의 장면 ID보다 우선한다(M10 녹화는 폴더가 모두 `_S01`).
- `distanceFrom`: `"start"`(기본, 시작 표시 = 머리 아래에서 잼) 또는 `"camera"`(시작 때 폰 카메라에서 잼). `"camera"`면 읽는 쪽이 `head.offsetFromCameraM`만큼 옮긴다(현재 설정이면 z + 0.39 m).
- `kind`: `"object"`(기본) 또는 `"structure"`(벽·문 같은 큰 평면). 구조물은 물체 탐지율 분모에서 빠지고 `structureCommandFraction`(구조물을 물체처럼 경고한 비율)로 따로 잰다.
- 천장(M31): `kind: "structure"`, 이름 `ceiling`, 아랫면 = 실측 천장 높이, 두께 0.10 m. 장면 지표는 2.0 m 위의 얇은(높이 < 0.5 m) 구조물을 천장 요소로 본다(`SceneEval.element`). 벽 상자의 `max.y`는 실측 천장 높이로 둔다.

## 형식 v0 (M1 스파이크, 읽기만 지원)

```
<getExternalFilesDir>/sessions/<yyyyMMdd_HHmmss>_<장면ID>/
├── meta.json        기기·ARCore 버전·깊이 지원·내부 파라미터·규약·파지 오프셋·통계(종료 시)
├── arcore.mp4       ARCore Recording API 출력 (재생 모드 입력)
├── frames.csv       ARCore 프레임마다 1행 (저장이 밀려도 행은 빠지지 않음)
├── device.csv       발열·배터리 (record.deviceLogIntervalS 간격; 열 tNs, thermalStatus, batteryPct, audioOutputLatencyMs, batteryTempC, thermalHeadroom, heapMb — 뒤 셋은 M63에서 더함, 옛 파일은 앞 4열)
├── depth/NNNNNN.png       일반 깊이 uint16 mm, 16비트 흑백 PNG, 0 = 무효
├── raw_depth/NNNNNN.png   원시 깊이 uint16 mm (v0 추가, F6 비교용)
├── depth_conf/NNNNNN.png  원시 깊이 신뢰도 uint8 (원시 깊이와 같은 프레임)
└── rgb/NNNNNN.jpg         CPU 이미지(센서 방향, 회전 안 함) JPEG
```

`NNNNNN` = `frameIndex`(녹화 시작 후 ARCore 프레임 순번, 6자리 0 채움).

PC에서 만드는 파생 폴더(앱은 쓰지 않음, M19): `rgb_mp4/NNNNNN.jpg`는 `tools/analysis/mp4_rgb.py`가 `arcore.mp4`의 640×480 영상
트랙에서 꺼낸 매 프레임 밝기(Y 평면, 회색조 JPEG)이고, `rgb_mp4/index.csv`(frameIndex, tNs, mp4Sample, dtMs)가 짝, `extract.json`이
검사 결과다. 짝은 영상 트랙 바로 뒤 메타데이터 트랙의 protobuf 필드 2.5(카메라 시각, frames.csv `tNs`와 ±1 ms)로 짓는다(형식 비공개, 실측).
`floor_rgb.json`(M26)은 `tools/analysis/floor_rgb.py`가 `rgb_mp4/`와 포즈로 잰 바닥이다: `pairs[]`(frameA·frameB·tNs = A 장 카메라 시각,
moveM, depthFloorY = core 규칙의 깊이 바닥, floorY = RGB·포즈 바닥(월드 y, m), offsetM = floorY − depthFloorY, ncc, sharpness, nPixels,
accepted), 요약 floorY·offsetP50M·offsetIqrM·noiseM(받아들인 짝 5개 미만이면 null), excludeTruth(정답 상자 둘레를 뺐는지).

### 파일별 내용

| 파일 | 형식 | 내용 |
|---|---|---|
| `meta.json` | JSON (UTF-8) | `formatVersion`, `sessionId`, `sceneId`, `createdAt`(ISO-8601)<br>`device`: 제조사·모델·SoC·Android 버전<br>`arcore`: 빌드에 쓴 SDK 버전, 기기의 ARCore APK 버전<br>`depth`: AUTOMATIC/RAW_DEPTH_ONLY 지원 여부, 사용 모드, 깊이 해상도<br>`camera`: CPU 이미지와 GPU 텍스처의 내부 파라미터(fx, fy, cx, cy, 크기; **센서 방향, 회전 안 함**), 화면 회전, fps 범위<br>`gripOffsetM`, `elapsedMinusMonotonicNs`(시계 기준 판별용), `depthEveryN`, `rgbEveryN`<br>`conventions`: 각 값의 출처 API와 좌표·시간 규약 설명<br>`stats`: 프레임 수, 저장 수, 건너뜀, 쓰기 오류, 길이(초). **녹화가 정상 종료되어야 채워진다**(`null`이면 중단된 세션) |
| `arcore.mp4` | MP4 | ARCore Recording API(`Session.startRecording`)가 쓰는 데이터셋. ARCore 공식 문서 기준으로 카메라 영상과 IMU 등 ARCore가 세션을 다시 돌리는 데 필요한 센서 데이터가 들어 있다. 재생 모드(M7)가 이 파일을 ARCore에 넣어 실시간처럼 다시 돌린다(F8에서 확인) |
| `frames.csv` | CSV, 헤더 1행 | 아래 열 표 참고(v1은 `dtx..dqw`가 없다). **저장이 밀려도 자세 행은 모든 프레임에 대해 기록** |
| `device.csv` | CSV | `tNs`(`elapsedRealtimeNanos`), `thermalStatus`(`PowerManager` 발열 단계 0~6), `batteryPct`, `audioOutputLatencyMs`(M7부터). M63에서 더한 열은 위 폴더 구조 참고 |
| `depth/NNNNNN.png` | 16비트 흑백 PNG, 160×90 | `Frame.acquireDepthImage16Bits()`. 픽셀 값 = 거리 **mm (uint16)**, 0 = 무효. **새 시각의 깊이만** 저장(같은 깊이의 재투영 반복은 제외). `record.depthEveryN`개마다 1개 |
| `raw_depth/NNNNNN.png` | 16비트 흑백 PNG | `Frame.acquireRawDepthImage16Bits()`. 보정·채움 전 측정값(약 10 Hz). v0에서 F6 비교용으로 더했고 v1도 저장한다 |
| `depth_conf/NNNNNN.png` | 8비트 흑백 PNG | `Frame.acquireRawDepthConfidenceImage()`. 원시 깊이 픽셀별 신뢰도 0~255, 원시 깊이와 같은 프레임 |
| `rgb/NNNNNN.jpg` | JPEG, 640×480 | `Frame.acquireCameraImage()`(YUV_420_888 → JPEG). **센서 방향 그대로**(세로로 들면 장면이 90° 돌아간 가로 영상). `record.rgbEveryN`(기본 3) 프레임마다 |

`NNNNNN`은 `frameIndex`(녹화 시작 후 ARCore 프레임 순번, 6자리)라서 파일과 `frames.csv`의 행이 1:1로 이어진다.

### frames.csv 열

| 열 | 내용 |
|---|---|
| `frameIndex` | 0부터 증가 |
| `tNs` | `Frame.getTimestamp()` (ns). 시간 기준은 ARCore가 정의하지 않음 → F5 |
| `sysElapsedNs` | GL 스레드가 프레임을 받은 시각 `SystemClock.elapsedRealtimeNanos()`. `sysElapsedNs − tNs`로 처리 지연을 추정 (v0 추가) |
| `tracking`, `trackingFailure` | `TRACKING`/`PAUSED`/`STOPPED`, 실패 사유(`NONE`, `INSUFFICIENT_LIGHT`, `EXCESSIVE_MOTION` 등) |
| `tx, ty, tz, qx, qy, qz, qw` | `Camera.getPose()` 원본: **물리 카메라** 자세, ARCore GL 규약(카메라 +X 오른쪽, +Y 위, −Z 시선; 월드 +Y 위). 위치는 m, 회전은 쿼터니언 |
| `dtx … dqw` | `Camera.getDisplayOrientedPose()` 원본: 화면 방향에 맞춰 카메라 Z축으로 돌린 자세(v0, F2 확인용) |
| `depthTNs`, `depthFile` | 이 프레임에서 얻은 일반 깊이의 시각(저장하지 않았어도 기록), 저장했으면 상대 경로 |
| `rawDepthTNs`, `rawDepthFile`, `confFile` | 원시 깊이의 시각·파일, 신뢰도 파일 |
| `rgbFile` | 저장했으면 상대 경로 |

- 일반 깊이는 **새 시각의 이미지만** 저장한다(같은 깊이의 재투영 반복 제외). `record.depthEveryN`은 새 깊이 N개마다 1개.
- 원시 깊이는 새 시각마다 저장한다. RGB는 `record.rgbEveryN` 프레임마다.
- 파일 작업은 슬롯 1개로 저장 스레드에 넘긴다. 슬롯이 차 있으면 그 프레임의 파일은 건너뛰고 행에 파일 이름을 쓰지 않는다. **행에 적힌 파일은 쓰기 오류가 없으면 모두 있다.** 행은 파일을 쓰기 전에 만들므로 쓰기에 실패한 파일(저장 공간 부족 등)은 행에 이름이 있어도 없다: 그 수는 `stats.nWriteErrors`에 세고, 읽는 쪽은 없는 파일을 경고로 넘긴다. `frames.csv`·`device.csv` 쓰기가 실패하면 그 뒤 행은 버리고(오류 1회로 셈) 정지 때 `meta.json`은 마저 쓴다(M40).
- 자세는 **ARCore 규약 원본**으로 저장하고, 좌표 변환은 읽는 쪽(`core`)에서 한다(MVP_SPEC §5).
- 모든 시각은 ns 정수다. 깊이 시각(`depthTNs`)은 프레임 시각(`tNs`)보다 과거일 수 있다(원시 깊이는 중앙값 31 ms 과거, F5).

### 의미 영상 `semantic/` (M49, 선택)

ARCore Scene Semantics 의미 영상. 설정 `vision.semantics`가 켜지고 기기가 지원할 때만 생긴다(`tools/device/m49_semantics.json`). 녹화 모드가 쓰고, 이미 찍은 세션은 개발 화면의 재생 모드가 녹화 MP4를 재생하며 같은 형식으로 쓴다(같은 세션을 다시 재생하면 덮어씀).

| 파일 | 내용 |
|---|---|
| `semantic/index.csv` | `frameTNs,imageTNs,width,height,file,confFile`: 그 영상을 처음 받은 프레임 시각, 영상 촬영 시각(`Image.getTimestamp()`), 크기, 파일 |
| `semantic/<imageTNs>.png` | 8비트 라벨. 화소 값 = `SemanticLabel` 번호, NDK 순서(UNLABELED 0 … WATER 11). M49 0단계에서 `getSemanticLabelFraction`과 맞춰 확인(DECISIONS 2026-11-06) |
| `semantic/<imageTNs>_conf.png` | 8비트 신뢰도(0~255), 라벨과 같은 크기 |
| `semantic/fractions.csv` | 처음 30장의 `getSemanticLabelFraction` 라벨별 비율: 화소 값 ↔ 라벨 대응 확인용 |

- 새 촬영 시각의 영상만 저장한다. 쓰기 슬롯이 차 있으면 그 영상은 건너뛰고 세며, 목록에 없는 영상은 저장되지 않은 것이다.
- 영상의 시야는 16:9 텍스처(CPU 영상의 가운데 띠, 양옆 24.6%는 라벨 밖)이고 방향은 RGB와 같다. API 문서에는 없어 M49 0단계에서 RGB 경계와 겹쳐 확인했다(DECISIONS 2026-11-06).

### PC 재생 출력 (`:core:replay`, M41)

실행 로그(MVP §10.1)와 함께 `replay_info.json`(세션 경로·느린 경로 시간·`rgbSource`·`gitHash` = 재생한 코드 판·설정 덮어쓰기·정답 대입)을
쓰고, 모든 출력(정답이 있으면 `map_eval.json`·`scene_eval.json`·`map_check.json` 등까지)을 쓴 뒤에 빈 파일 `replay_done`을 남긴다.
예외로 끝난 재생은 기록 파일은 닫히지만 `replay_done`이 없다. `metrics.py`는 `gitHash`가 있는(M41 이후) 재생에 `replay_done`이 없으면 멈춘다.

### PC로 가져오기

```powershell
adb pull /storage/emulated/0/Android/data/hearspace.app/files/sessions/<세션ID> data/sessions/
.venv\Scripts\python.exe tools/analysis/spike_check.py data/sessions/<세션ID>
```

## 스모크 테스트에서 발견·수정한 것 (2026-09-26)

- 어두운 방(추적 `INSUFFICIENT_LIGHT`)에서 10초 녹화 3회: 저장 경로, `adb pull`, `spike_check.py`까지 동작 확인. 깊이 경로는 추적이 안 되어 **아직 기기에서 검증하지 못함**.
- 녹화 중 fps가 8~17로 떨어짐 → GL 스레드 계측(`gl timing` 로그) 결과 CPU 이미지 NV21 복사가 픽셀 단위 `ByteBuffer.get`으로 최대 150~190 ms. 행 단위 일괄 복사로 바꿔 녹화 처리 평균 2.5 ms, 29.5 fps 유지.
- MP4 크기 약 2 MB/s(10초 20 MB) → 10분이면 약 1.2 GB. F7에서 확인.

## 촬영 중 발견한 이상 현상 (2026-09-28)

1. **깊이 정지 (084338_S01)**: 폰이 잠든 뒤 첫 녹화에서 일반 깊이가 녹화 내내 같은 이미지(녹화 시작 약 29 s 전 시각), 원시 깊이도 11장 후 정지. 추적은 계속 TRACKING이고 ARCore는 예외 없이 오래된 이미지를 돌려줌. 다음 녹화부터 정상. 원인 미확인(해당 시점 logcat 소실).
   → 깊이의 나이는 반드시 **이미지 자체의 타임스탬프**로 계산해야 한다(프레임 시각 사용 금지). 정보 만료 원칙(§2.2-4)으로 걸러진다.
2. **추적 중 자세 순간 이동 (084857_S02)**: 추적 상태가 TRACKING인데 한 프레임 사이에 8.74 m 이동·146° 회전·높이 −0.55 m. ARCore가 지도를 재정렬한 것으로 보임(logcat에 VIO 재설정 경고). T01에서도 0.2~0.3 m 점프 7회.
   → 월드 좌표에 고정한 복셀 맵이 통째로 어긋나므로, 추적 상태만으로는 확인 불가 상태를 감지할 수 없다.

## M2 확인 (2026-09-28)

- `SessionReader`로 실제 세션 12개 전부 읽기 성공(경고 0). 깊이 정지 세션(084338_S01)은 일반 깊이 사건 1개로 줄어듦.
- 실제 깊이를 규약 변환(§5) + 깊이 K 후보로 월드 역투영하면 바닥 기준 카메라 높이 ≈ 1.07 m(복도)·1.0 m(방)로 촬영 조건(약 1 m)과 맞음. 변환을 빼면 0.35 m 또는 바닥이 카메라 위로 나오는 등 비물리적. → 규약 변환 타당(방증). CPU K 환산과 텍스처 K 환산은 이 방법으로 구분되지 않음 → F4는 여전히 줄자 재촬영 필요.

## M3 정답 녹화 비교와 결정 (2026-09-28)

정답 녹화: `20260928_190833_S01`(빈 복도 4.1 m, 끝에 문 — 시작점에서 4.89 m), `20260928_190936_S01`(시작점 1.30 m 오른쪽 앞 종이 상자, 2.0 m 캐리어, 1.52 m 걸어 0.5 m 앞 정지 — 정지 시 캐리어는 아래 사각지대).
평가: 카메라 정면(수평) 기준 통로 좌우 ±0.3 m, 앞 0~3.5 m, 바닥 위 0.05 m 이상. 빈 복도는 문 0.3 m 앞까지만.

| 입력 | 바닥 판정 | minHits | 빈 복도 낮은(<0.3 m) 거짓 경보 | 상자→캐리어 |오차| p90 | 먼저 울림 |
|---|---|---|---|---|---|
| 일반 | ±5 cm | 3 | 38~55% | 0.48 m | 20% |
| **일반** | **±(5 cm + 0.08 × 거리)** | **6** | **0%** | **0.19 m** | **6%** |
| 원시(+신뢰도 30) | 거리 비례 | 6 | 41~58% | 0.34~0.67 m | 19~91% |

(Python 재현 36개 조합 → 채택안을 Kotlin `LocalMap`으로 재확인, 같은 수치.)
- 남은 거짓 경보는 전부 먼 곳의 높은 구조물(천장·문 위)이 가깝고 낮게(1.6~2.0 m) 측정되는 현상. 처음 약 4~5 m에서 본 복셀이며, 가까이 가서 그 너머가 보이면 빈 공간 감쇠로 사라진다. M4/M5에서 별도 처리.

## M3 실제 데이터 관찰 (2026-09-28, 위 결정으로 해결)

합성 장면에서는 바닥 ±`floor.toleranceM`(5 cm)로 바닥 점이 모두 걸러지지만, 실제 ARCore 깊이에서는 바닥 점이 새어 장애물 복셀로 쌓인다.
- 084542_S02(복도, 의자): 월드 수평면 하나 ±5 cm 안의 바닥 점 비율 — 0.8~1.2 m 68%, 1.6~2.0 m 32%, 2.5~3.0 m 17%(일반 깊이). 거리에 따라 바닥이 올라가 보임(2 m +8 cm, 3~4 m +23 cm). 단, 통로 밖 벽 아랫부분·의자가 섞인 수치.
- 통로 안(좌우 0.35 m)·의자 앞으로 제한하면 1.0~1.4 m: 중앙값 0 cm, IQR 5 cm, ±5 cm 안 76%, p95 +20 cm. 0.5~1.0 m에는 바닥 위 +27~40 cm 점(사용자 다리로 추정)이 있음.
- 원시 깊이는 먼 거리 편향이 작다(+3~13 cm)지만 퍼짐은 비슷. 프레임별 바닥 평면(RANSAC)은 원시 깊이의 편향을 대부분 없앰(기울기 중앙값 2.0°).
- 깊이 K의 fx·cx를 바꿔도 벽 5~6° 기울기는 거의 변하지 않음 → K 오차가 원인은 아님.
- 정답(빈 복도, 줄자로 잰 장애물 위치)이 없어 원인과 대책을 확정할 수 없음 → 위 M3 결정(거리 비례 바닥 허용치, `map.minHits` 6, 명세 v0.2.3)으로 해결.

## 스파이크 결과 (M1)

기기: SM-G977N (Galaxy S10 5G, Exynos 9820, Android 12)

| # | 항목 | 결과 | 근거 세션 |
|---|---|---|---|
| F1 | Depth 모드 지원 | **합격**: `isDepthModeSupported` AUTOMATIC=true, RAW_DEPTH_ONLY=true → AUTOMATIC 사용. ARCore APK 1.56.262080393 (공식 목록: "Depth API 지원, ToF 센서") | 20260926_045547_S01 (스모크) |
| F2 | 자세 규약·종류 | **확정**: `getPose()` = 물리 센서 기준 GL 카메라(세로 파지 시 카메라 +X가 월드 아래). `getDisplayOrientedPose()` = 카메라 Z축으로 정확히 90° 회전한 화면 기준, 위치 동일(8개 세션 전 프레임). 제자리 회전 세션에서 몸 90° 회전(yaw +90°)·앞으로 기울임(pitch −42°)이 기대대로 기록. §5 변환은 `getPose()`에 적용 | 050843_S01, 084857_S02(회전) 외 |
| F3 | CPU 이미지 해상도·방향, 내부 파라미터 | CPU 640x480, **센서 방향(세로 파지 시 장면이 90° 돌아간 가로 영상)**, fx≈fy≈494.4, cx 317.2, cy 234.2. GPU 텍스처 1920x1080(fx≈fy≈1483.1, cx 952.6, cy 523.6). 두 K의 수평 화각 동일(65.8°) → 텍스처 = CPU 이미지의 세로 중앙 16:9 크롭. fps 30 고정 | 20260926_050843_S01 (방, 21 s) |
| F4 | 깊이 해상도·비율, 깊이 내부 파라미터 환산 | **확정(척도)**: 160x90 (16:9) = 텍스처 비율. 줄자로 렌즈–벽 1.00 m → 중앙 1.052 m(+5.2%), 2.00 m → 1.962 m(−1.9%); 일반·원시 깊이 1~5 mm 이내 일치, 오차 방향이 반대라 **체계적 척도 편향 없음**. 벽 평면 잔차 13~19 mm. **깊이 K = 텍스처 K × 1/12** (fx=fy≈123.6, cx≈79.4, cy≈43.6)로 확정 — 근거: 등방(fx=fy), 영상 시야 일치. (CPU K 환산 후보와는 fy만 다르고, 세로 파지에서 fy는 월드 수평 방향이라 벽 수직성으로는 구분 불가.) **미해결**: 벽 법선이 수평에서 5~6° 기울어져 나옴(두 K 모두) — 깊이 K 세로 성분 또는 실제 기울기인지 M3 바닥 평면으로 재확인 | 20260928_101025_S01(1 m), 101053_S01(2 m) |
| F5 | 깊이 타임스탬프·갱신 빈도 | **확정**: `Frame.getTimestamp()`는 `elapsedRealtime`(부팅 시계) 기준 — 부팅−단조 시계 차 126,068 s인 세션에서도 `sysElapsedNs − tNs`가 136~172 ms(중앙값). 즉 **촬영→앱 수신 실제 지연 약 125~170 ms**(어두우면 더 김). 프레임 30 Hz. 일반 깊이 30 Hz(프레임 시각과 0.3~0.4 ms 차: 재투영·전파 값). 원시 깊이 약 10 Hz, 프레임보다 중앙값 31~52 ms 과거 | 084338_S01 외 전 세션 |
| F6 | 일반 vs 원시 깊이 | 일반 깊이는 **항상 100% 채워짐**(원시가 무효인 곳도 값이 있음). 원시 유효 비율: 방 97%, 복도 77~88%, T01 34%. 원시 신뢰도 중앙값: 방 48, 벽 10~36, 복도 6~9, T01 0. 1 m 벽에서 둘의 차 중앙값 2 mm, 복도에서는 143~235 mm, T01 1.8 m. → 일반 깊이는 관측이 없는 곳도 추정값으로 채우므로 "관측 없음"을 구분 못 함. 느린 경로 입력 선택은 G1에서 결정 | 전 세션 |
| F7 | 저장 처리량·발열 | T01 511.6 s(8.5분): 29.6 fps, 깊이 28.8/s·원시 11.0/s·RGB 9.8/s 저장, **건너뜀 301(2%)**, 쓰기 오류 0. 1.69 GB(3.3 MB/s, MP4 1.0 GB). 발열 MODERATE(2)로 시작해 LIGHT(1)로 안정, 배터리 94→87%(약 49%/h). 10분 미만이라 10분 기준은 추정 | 085205_T01 |
| F8 | 재생 모드 동작 | **확인(M7, 2026-09-30)**: 동작하지만 **재현되지 않는다**. ARCore가 재생 중 추적·깊이를 새로 계산한다: 월드 원점이 녹화와 다르고(시작 = 원점), 시작 약 3 s 깊이가 17~28 m 쓰레기(→ 명세 v0.2.7 바닥 재탐색), 프레임 시각은 녹화와 같은 시계축이지만 녹화 `tNs`와 일치하지 않음. 같은 세션 2회(수정 후): 프레임 316/321, 가까운 자세(±17 ms) 정렬 시 구간 일치 95.5%, 상태 일치 77%, 거리 차 중앙값 0.00 m(p95 0.05), **방위각 차 약 10°로 일정**(진행 방향 추정이 재생마다 다름), 첫 WARN 6.15 s vs 5.99 s. → 재생 모드는 시연·통합 확인용. 재현 가능한 비교·지표는 녹화 깊이 PNG를 쓰는 PC 오프라인 재생(M8, §7.9)으로 한다 | 084542_S02 × 4 |
| F9 | 에뮬레이터 재생 (선택) | 하지 않음(개발 종료) | |

### 세션 기록

파지 오프셋은 녹화 화면에 입력하지 않아 `meta.json`에는 0으로 기록됨. 실측값은 아래가 기준이다(원본 데이터는 수정하지 않음).
실측 기준점은 **두 눈 중앙**: 카메라는 눈 중앙보다 아래 50 cm, 앞 30 cm. (HRTF 기준인 두 귀 중앙은 눈보다 약 9 cm 뒤 — M5·SC-09에서 두 귀 중앙을 머리 원점으로 정함: `head.offsetFromCameraM` [0, 0.5, −0.39], DECISIONS 2026-09-29)

| 세션 | 내용 | 파지(카메라 기준 눈 중앙 위치, m) | 비고 |
|---|---|---|---|
| 20260926_050843_S01 | 방 안 이동 (예비) | 미측정 | |
| 20260928_084338_S01 | 복도 직진, 폰이 잠든 뒤 첫 녹화 | 위 0.50, 뒤 0.30 | 깊이 정지 현상 |
| 20260928_084542_S02 | 의자: 시작 표시에서 보행선 2 m | 위 0.50, 뒤 0.30 | 의자 좌우 위치·크기 미측정 |
| 20260928_084857_S02 | F2 제자리 회전 | 위 0.50, 뒤 0.30 | 10.6 s 자세 순간 이동 |
| 20260928_084938_S02 | F4 벽 2 m (발끝, 눈대중) | 위 0.50, 뒤 0.30 | |
| 20260928_084950_S02 | F4 벽 1 m (발끝, 눈대중) | 위 0.50, 뒤 0.30 | |
| 20260928_101025_S01 | F4 벽 1.00 m (줄자, 렌즈 기준) | 위 0.50, 뒤 0.30 | |
| 20260928_101053_S01 | F4 벽 2.00 m (줄자, 렌즈 기준) | 위 0.50, 뒤 0.30 | |
| 20260928_102615_S01 | G1 v1 형식 확인(폰 고정, adb 녹화) | — | 첫 v1 세션 |
| 20260928_085205_T01 | F7 **야외** 동네 한 바퀴(같은 길 반복 없음), 8.5분, 수평 675 m, 높이 변화 6 m | 위 0.50, 뒤 0.30, **왼쪽 0.15** (폰을 오른쪽으로 15 cm) | 실외라 원시 깊이 유효 34%, 신뢰도 중앙값 0 — 명세 기준 시나리오(실내) 밖 |

### 촬영 절차

1. **S01·S02**: 부록 A 공통 조건대로 녹화(시작 전 2~3초 정지). 각 1회 이상.
2. **F2 회전 확인**: 제자리에서 폰을 세로로 든 채 ① 정면 ② 오른쪽으로 90° 몸 회전 ③ 폰을 앞으로 기울임, 각 3초 정지하며 녹화(장면 ID는 S01로 두고 메모).
3. **F4 평면 거리**: 벽에서 줄자로 1.00 m, 2.00 m 떨어져 카메라가 벽에 수직이 되게 각 5초 녹화. `spike_check.py --roi 0.1`의 중앙 깊이와 비교.
4. **F7**: T01로 10분 연속 녹화.
