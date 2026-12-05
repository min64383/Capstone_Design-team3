# HEARSPACE 개발 안내

> 개발은 2026-12-04 최종 데모(M74)로 끝났다. 이 문서는 개발할 때 쓴 PC·기기 준비, 녹화, 평가 GUI(viewer) 사용법과 코드·기록·Git 규칙이다. 무엇을 만들었고 결과가 어땠는지는 [README](../README.md)에 있다.
> 2026-12-05까지 README §3~§7이던 내용을 옮겼다. 절 번호는 앞자리만 바뀌었다(옛 §3 → §1, §4 → §2, §5 → §3, §7 → §4. 예: 옛 §4.8 → §2.8).

## 목차

1. [실행해 보기 (재현)](#1-실행해-보기-재현)
2. [개발 안내](#2-개발-안내)
3. [저장소 관리 규칙 (Git)](#3-저장소-관리-규칙-git)
4. [산출물](#4-산출물)

---

## 1. 실행해 보기 (재현)

처음 받은 사람이 PC를 준비하고 → 기기를 준비·연결하고 → 녹화하고 → 녹화 세션을 PC에서 분석하기까지의 순서다. 명령은 **Windows PowerShell**, 저장소 루트 기준이다.

```
1.1 PC 준비 ──────▶ 1.2 기기 준비 ──▶ 1.3 연결·앱 설치 ──▶ 1.4 녹화 ──────▶ 1.6 PC로 가져와 분석
setup-windows.ps1    (폰에서 직접)     check-device.ps1     (폰에서 직접)     pull-sessions.ps1
```

스크립트는 모두 `tools/setup/`에 있다. Windows는 기본적으로 `.ps1` 실행을 막으므로 `powershell -ExecutionPolicy Bypass -File <스크립트>` 형태로 실행한다(이 실행에만 적용되고 시스템 설정은 바꾸지 않는다).

### 1.1 PC 준비 (Windows 11)

> **기기 없이 평가 GUI(viewer)로 알고리즘만 개발한다면** 이 절 대신 `tools\setup\setup-viewer.ps1` 하나만 실행한다([§1.7](#17-기기-없이-개발하기-평가-guiviewer-사용법)). Android Studio·SDK를 설치하지 않는다.

#### 필요한 것

| 항목 | 버전 | 용도 | 스크립트 동작 |
|---|---|---|---|
| Git | 최신 | 저장소 받기 | 없으면 `winget install Git.Git` |
| Android Studio | 최신 안정판 | 내장 JDK(JBR)로 Gradle 실행, 디버깅 | 없으면 `winget install Google.AndroidStudio` |
| JDK | 17 이상 (Android Studio 내장 JBR) | AGP 9.4 빌드 | 버전만 확인 |
| Android SDK cmdline-tools | 최신 | SDK 패키지 설치 | 없으면 Google SDK 저장소에서 받아 체크섬(저장소 목록에 적힌 형식, 지금 SHA-1) 확인 후 설치. 목록에 체크섬이 없으면 설치하지 않고 멈춘다 |
| Android SDK platform-tools | 최신 | `adb` | 없으면 설치 |
| Android SDK Platform | `compileSdk` (현재 37) | 앱 컴파일 | `app/build.gradle.kts`에서 읽어 없으면 설치 |
| uv + Python | Python 3.11 | 분석 도구 `.venv` | 없으면 `winget install astral-sh.uv` → Python 3.11 설치 → `.venv` 생성 → `requirements.txt` 설치 |
| scrcpy (선택) | 최신 | 시연용 화면 미러링 | `-WithScrcpy`일 때만 설치 |

빌드 도구 버전(AGP 9.4.0, Kotlin 2.4.20, Gradle 래퍼 9.8.0, ARCore 1.56.0)은 [`gradle/libs.versions.toml`](../gradle/libs.versions.toml)에 고정되어 있다. Gradle은 래퍼가 내려받으므로 따로 설치하지 않고, SDK build-tools도 첫 빌드 때 AGP가 필요한 버전을 자동으로 받는다.

#### 실행

```powershell
git clone https://github.com/min64383/Capstone_Design-team3.git   # Git이 없으면 GitHub에서 ZIP으로 받아도 된다
cd Capstone_Design-team3

powershell -ExecutionPolicy Bypass -File tools\setup\setup-windows.ps1 -CheckOnly   # 1) 무엇이 없는지 확인만 (아무것도 바꾸지 않음)
powershell -ExecutionPolicy Bypass -File tools\setup\setup-windows.ps1              # 2) 없는 것 설치 + 설정
```

- 여러 번 실행해도 안전하다. 이미 있는 것은 건너뛰고, 끝에 항목별 상태 표를 보여 준다. 준비되지 않은 항목이 남으면 종료 코드 1.
- Android Studio·Git 설치 중 **관리자 권한 확인 창**이 뜨면 허용한다.
- **약관·라이선스 동의**: 스크립트는 설치할 때 사용자를 대신해 winget 패키지·원본 약관(`--accept-package-agreements --accept-source-agreements`: Git, Android Studio, uv, scrcpy)과 Android SDK 라이선스(Android CLI가 설치 중 만드는 라이선스 파일, 없으면 `sdkmanager --licenses`에 모두 `y`)에 동의한다. 동의하지 않으려면 `-CheckOnly`로 확인만 하고 직접 설치한다.
- Android Studio를 기본 위치가 아닌 곳에 설치했다면 `-StudioDir "D:\Android Studio"`, SDK 위치를 바꾸려면 `-SdkRoot <경로>`를 붙인다.
- 끝나면 **새 PowerShell 창**을 열어야 바뀐 환경 변수가 적용된다.

#### 환경 변수 관리

스크립트는 **사용자 범위**(`HKCU\Environment`)에만 쓰고, 바꾸기 전에 기존 값을 `%LOCALAPPDATA%\HEARSPACE\env-backup-<시각>.json`에 백업한다.

| 변수 | 값 | 이유 |
|---|---|---|
| `JAVA_HOME` | `C:\Program Files\Android\Android Studio\jbr` (이미 17 이상 JDK를 가리키는 값이 있으면 그대로 둔다) | `gradlew`가 이 JDK로 실행됨 |
| `ANDROID_HOME` | `%LOCALAPPDATA%\Android\Sdk` | Gradle·도구가 SDK를 찾음 |
| `Path`에 추가 | `<SDK>\platform-tools`, `<SDK>\cmdline-tools\latest\bin` | `adb`, `sdkmanager`를 어디서나 실행 |

- `Path`는 원문(`%VAR%` 포함)을 그대로 보존하고 형식(`REG_EXPAND_SZ`)을 유지한다. 중복 항목과 빈 항목은 정리한다.
- 예전 변수 `ANDROID_SDK_ROOT`가 `ANDROID_HOME`과 다르면 경고한다(두 값이 다르면 Gradle이 오류를 낸다).
- 저장소의 `local.properties`(git 제외)의 `sdk.dir`도 같은 SDK 경로로 맞춘다.
- 되돌리기: `powershell -ExecutionPolicy Bypass -File tools\setup\setup-windows.ps1 -RemoveEnv` — `JAVA_HOME`·`ANDROID_HOME`이 이 스크립트가 쓴 값이면 백업에서 설정 전 값을 찾아 되돌리고(없었으면 지운다), 다른 값이면 그대로 둔다. `Path`의 SDK 항목은 지운다(먼저 백업). 설치 때 `-StudioDir`·`-SdkRoot`를 줬다면 같이 준다. 설치한 프로그램은 지우지 않는다(필요하면 `winget uninstall <ID>`).

#### 확인: core 테스트 (기기 없이)

```powershell
.\gradlew.bat :core:test
```

### 1.2 Android 기기 준비

기준 기기는 **Galaxy S10 5G (SM-G977N, Android 12)**다. 메뉴 이름은 Samsung One UI 기준이며 다른 기기는 조금 다를 수 있다. 기기마다 처음 한 번만 하면 된다.

**① 개발자 옵션 켜기**

1. `설정` → `휴대전화 정보` → `소프트웨어 정보`
2. `빌드번호`를 **7번 연속** 누른다 → 잠금 화면 PIN 입력 → "개발자 모드를 켰습니다"
3. `설정` 맨 아래에 `개발자 옵션` 메뉴가 생긴다

**② USB 디버깅 켜기**

1. `설정` → `개발자 옵션` → `USB 디버깅` 켬 → 확인
2. (권장) 같은 화면의 `화면 켜짐 상태 유지`(충전 중에는 화면이 꺼지지 않음)를 켜면 연결 작업이 편하다

**③ ARCore 설치: Google Play 서비스(AR)**

- Play 스토어에서 **"Google Play 서비스(AR)"**(패키지 `com.google.ar.core`)를 설치하거나 업데이트한다. [Play 스토어 링크](https://play.google.com/store/apps/details?id=com.google.ar.core)
- 미리 설치하지 않아도 앱을 처음 열면 ARCore 설치 화면으로 안내되고, `check-device.ps1`도 없으면 폰에서 Play 스토어 페이지를 연다.
- S10 5G는 [ARCore 지원 기기 목록](https://developers.google.com/ar/devices)에 Depth API 지원 기기로 올라 있다(F1 확인됨, `docs/FORMAT.md`).

**④ 녹화 전 확인**

- 여유 저장 공간 **5 GB 이상**, 배터리 충분히(10분 녹화 T01은 발열·배터리 소모가 크다)
- 카메라 렌즈 청소, 케이스가 카메라를 가리지 않는지

### 1.3 기기 연결과 앱 설치

1. **데이터 전송이 되는 USB 케이블**로 PC와 연결한다(충전 전용 케이블은 `adb`에 보이지 않는다).
2. 폰에 **"USB 디버깅을 허용하시겠습니까?"** 창이 뜨면 `이 컴퓨터에서 항상 허용`을 체크하고 `허용`.
3. 연결 확인 스크립트를 실행한다.

```powershell
powershell -ExecutionPolicy Bypass -File tools\setup\check-device.ps1            # 연결 상태 확인
powershell -ExecutionPolicy Bypass -File tools\setup\check-device.ps1 -Install   # + 앱 빌드·설치, 카메라 권한 부여
powershell -ExecutionPolicy Bypass -File tools\setup\check-device.ps1 -Launch    # + 앱 실행 (개발 모드 홈)
```

`check-device.ps1`이 확인하는 것 (문제가 있으면 원인별 해결 방법을 출력하고 종료 코드 1):

| 단계 | 확인 | 문제일 때 안내 |
|---|---|---|
| adb | PATH, `ANDROID_HOME`, 기본 SDK 위치에서 `adb.exe`를 찾고 서버 시작 | `setup-windows.ps1` 실행 |
| 연결 | `adb devices -l`에 기기가 나타날 때까지 최대 20초(`-WaitSeconds`) 대기 | 기기 없음: 케이블·USB 디버깅·USB 모드 확인, Windows가 폰 자체를 못 보면 [Samsung USB 드라이버](https://developer.samsung.com/android-usb-driver) · `unauthorized`: 폰의 허용 창 · `offline`: 재연결 · 여러 대: `-Serial <시리얼>` |
| 기기 | 모델, Android 버전, SoC | 기준 기기(SM-G977N)가 아니면 경고 |
| ARCore | `com.google.ar.core` 설치 여부와 버전 | 없으면 폰에서 Play 스토어 페이지를 연다 |
| 저장 공간·배터리 | 내부 저장소 여유 공간 5 GB 이상 | 오래된 세션을 PC로 옮긴 뒤 삭제 |
| 앱 | `hearspace.app` 설치 여부·버전, 기기에 쌓인 세션 수 | `-Install` |

`-Install`은 선택된 기기(`ANDROID_SERIAL`)에 `.\gradlew.bat :app:installDebug`를 실행하고 `pm grant`로 카메라 권한을 미리 준다. 직접 할 때:

```powershell
adb devices                      # 목록에 "<시리얼>  device"로 보이면 연결된 것
.\gradlew.bat :app:installDebug
adb logcat -s HEARSPACE         # 앱 로그 (녹화 중 GL 스레드 구간별 소요 시간 'gl timing' 포함)
```

처리 시간을 재거나 데모할 때는 디버깅을 끈 측정용 빌드를 깐다(M61, 2026-11-17 결정). 디버그 빌드는 ART가 해석 실행을 많이 해서 새 코드가 느리다(조합 C의 느린 경로 처리 p50이 bench 빌드보다 2.1~2.6배). bench는 디버그 서명이라 디버그 빌드 위에 그대로 덮어 깔리고, 자동 시작·기기 설정 덮어쓰기 같은 개발 도구도 그대로 쓸 수 있다.

```powershell
.\gradlew.bat :app:installBench   # 측정·데모용(디버깅 끔, 개발 도구 켬)
```

### 1.4 녹화하기

개발 모드 앱 아이콘은 **HEARSPACE Dev**다(사용자 모드 아이콘은 **HEARSPACE**). 첫 실행 때 카메라 권한을 허용하고, ARCore가 없거나 오래됐으면 설치 화면을 거친다.

1. **개발 모드 홈** → `녹화`. (같은 홈의 `실시간`은 실시간 안내, `재생`은 녹화 세션의 `arcore.mp4`를 ARCore로 다시 돌리는 재생 모드다)
2. 화면 위쪽 상태 표시를 확인한다.
   - `추적: TRACKING` — 폰을 천천히 좌우로 움직여 주변을 비추면 `PAUSED`에서 `TRACKING`으로 바뀐다. 문제가 있으면 `(INSUFFICIENT_LIGHT)` 같은 사유가 붙는다
   - `깊이 지원(F1): AUTOMATIC=true RAW=true → AUTOMATIC`
3. 화면 아래쪽에서 설정한다.
   - **장면 ID**: `S01`~`S10`, `T01` ([MVP_SPEC 부록 A](MVP_SPEC.md#부록-a-촬영-프로토콜)의 장면 표)
   - **파지 오프셋 x, y, z (m)**: 카메라에서 머리까지의 거리(월드 수평 기준). 기준 파지에서 한 번 실측해 입력한다. 기본값은 설정 `head.offsetFromCameraM`
4. `녹화 시작`을 누르면 상태 표시가 `● REC 00:12 <세션ID>`로 바뀌고 실시간 통계가 나온다.
   - `프레임 · 깊이 (fps) · 원시 · RGB`: 지금까지 저장한 개수. 깊이 fps가 30 가까이면 정상
   - `건너뜀`: 저장 스레드가 밀려서 파일(깊이·이미지)을 건너뛴 프레임 수. 자세 행은 빠지지 않는다
   - `쓰기 오류`, `발열`, `배터리`
5. 촬영 절차(부록 A 공통 조건): 시작 표시에서 **2~3초 정지** → 가슴 앞 중앙, 높이 약 1 m로 들고 **초속 약 1 m로 보행선을 따라 직진** → 끝에서 정지.
6. `녹화 정지` → "저장 완료: `<세션ID>`" 알림이 뜨면 끝. 정지하기 전에 앱을 벗어나면(홈 버튼, 화면 꺼짐) 그 시점에 녹화가 자동으로 멈추고 저장된다.
7. 개발 모드 홈 → `세션 목록`에서 세션별 길이·프레임 수를 확인하거나 삭제할 수 있다. 화면 위에 `adb pull` 명령이 표시된다.

녹화 화면은 **세로 고정**이다(녹화마다 센서 방향과 화면 방향의 관계를 같게 두기 위해).

### 1.5 녹화 세션에 담기는 정보

세션 하나는 기기의 `/storage/emulated/0/Android/data/hearspace.app/files/sessions/<세션ID>/` 폴더 하나이고, 세션 ID는 `<yyyyMMdd_HHmmss>_<장면ID>`(녹화 시작 시각)다. 형식 정의 코드는 `core/session/`(`SessionFormat.kt`, `SessionMeta.kt`, `Png16.kt`)에 있어 앱과 PC가 같은 코드를 쓴다. 지금 형식은 **v1**(G1에서 확정)이고, 파일별 내용·`frames.csv` 열·기록 규칙과 스파이크 결과는 [`docs/FORMAT.md`](FORMAT.md)에 있다. 아래는 v0 때 찍은 세션의 예다.

```
20260926_050843_S01/                 실측 예: 21초 녹화, 합계 64 MB
├── meta.json          4 KB   기기·ARCore·깊이 지원·카메라 내부 파라미터·파지 오프셋·규약·통계
├── arcore.mp4        42 MB   ARCore Recording API 출력 (재생 모드 입력)
├── frames.csv       164 KB   ARCore 프레임마다 1행 (622행)
├── device.csv         1 KB   발열·배터리, 1초 간격
├── depth/           8.9 MB   일반 깊이 PNG 619개
├── raw_depth/       3.6 MB   원시 깊이 PNG 233개
├── depth_conf/      2.0 MB   원시 깊이 신뢰도 PNG 233개
└── rgb/             7.2 MB   카메라 이미지 JPEG 208개
```

용량은 대략 **3.3 MB/s**다. F7의 8.5분 녹화(T01)가 1.69 GB였고 그중 MP4가 1.0 GB였다([FORMAT.md](FORMAT.md) 스파이크 결과). 10분이면 약 2 GB다.

### 1.6 녹화 세션을 PC로 가져와 분석하기

`data/`는 git에 올리지 않는다([§3.4](#34-올리면-안-되는-것-gitignore)). 가져온 세션은 `data/sessions/<세션ID>/`에 둔다.

기기가 없는 팀원도 같은 입력으로 `core`를 돌릴 수 있도록 대표 세션 몇 개는 경량본(`arcore.mp4` 제외)으로 [`testdata/sessions/`](../testdata/README.md)에 올려 둔다. 클론하면 바로 `SessionReader`로 읽을 수 있다. 세션 추가 방법은 `testdata/README.md`에 있다.

```powershell
powershell -ExecutionPolicy Bypass -File tools\setup\pull-sessions.ps1                       # 기기의 세션 목록
powershell -ExecutionPolicy Bypass -File tools\setup\pull-sessions.ps1 -Latest 1 -Analyze    # 가장 최근 1개를 가져와 분석
powershell -ExecutionPolicy Bypass -File tools\setup\pull-sessions.ps1 -Id 20260926_050843_S01 -Analyze
powershell -ExecutionPolicy Bypass -File tools\setup\pull-sessions.ps1 -All                  # 아직 안 가져온 것 전부
```

`pull-sessions.ps1`의 동작:

1. 기기의 세션마다 **크기·파일 수·정상 종료 여부**(`meta.json`에 `stats`가 있는지)·**PC에 이미 있는지**를 표로 보여 준다.
2. 고른 세션을 `adb pull`로 임시 폴더 `data/.pull/`에 받는다. 이미 있는 세션은 건너뛴다(`-Force`면 다시 받기). 정상 종료되지 않은 세션은 경고하고 받는다. 이름이 `<yyyyMMdd_HHmmss>_<장면ID>` 형식(구분자 없음)이 아닌 기기 폴더는 건너뛴다.
3. 기기와 PC의 **파일 수를 비교해 검증**하고, 맞을 때만 `data/sessions/`로 옮긴다(실패·중단된 사본은 남기지 않는다. `-Force`도 새 사본을 확인한 뒤에 옛 사본을 지운다).
4. `-Analyze`면 `spike_check.py`를 실행해 결과를 화면과 `data/sessions/<세션ID>/spike_check.txt`에 남긴다.
5. 기기의 세션은 지우지 않는다. 공간이 필요하면 PC에 받은 것을 확인한 뒤 앱의 `세션 목록`에서 삭제한다.

직접 할 때:

```powershell
adb pull /storage/emulated/0/Android/data/hearspace.app/files/sessions/<세션ID> data/sessions/
.venv\Scripts\python.exe tools/analysis/spike_check.py data/sessions/<세션ID>
.venv\Scripts\python.exe tools/analysis/spike_check.py data/sessions/<세션ID> --roi 0.1   # 중앙 10% 영역 깊이 (F4 벽 거리 촬영용)
```

#### `spike_check.py`가 보여 주는 것 (M1 스파이크 F1~F7)

판정은 하지 않고 측정값만 출력한다. 사람이 결과를 보고 `docs/FORMAT.md`의 스파이크 결과 표에 옮긴다.

| 절 | 출력 |
|---|---|
| 머리말 | 세션 ID·장면·형식 버전, 기기·Android·SoC, ARCore SDK/APK 버전 |
| F1 깊이 지원 | AUTOMATIC / RAW_DEPTH_ONLY 지원 여부, 사용 모드 |
| F2 자세 규약 | 추적 프레임 비율과 실패 사유 분포, 두 자세(`getPose`, `displayOriented`)의 카메라 축이 월드에서 향하는 방향, 두 자세의 회전 차이, 이동 거리·높이 범위 |
| F3 이미지·내부 파라미터 | CPU 이미지·GPU 텍스처 K, 화면 회전, fps, 저장된 RGB 크기와 K의 일치 여부 |
| F4 깊이 해상도 | 깊이 크기·비율, 깊이 K 환산 후보 2가지(CPU K 기준 / 텍스처 K 기준), 중앙 영역 깊이 중앙값(`--roi`) |
| F5 타임스탬프 | `elapsedRealtime − monotonic`(시계 기준 판별), 프레임 간격 분포(Hz), `sysElapsedNs − tNs`, 일반·원시 깊이의 갱신 간격과 프레임 대비 지연 |
| F6 일반 vs 원시 | 유효 픽셀 비율, 둘 다 유효한 픽셀의 차이 분포, 신뢰도 분포 |
| F7 저장 처리량·발열 | 길이·fps, 종류별 저장 수와 초당 저장 수, 건너뜀·쓰기 오류, 폴더·MP4 크기, 발열 단계 변화, 배터리 변화 |

정렬·지표·보고서(`align.py`, `metrics.py`, `report.py`, `plots.py`)는 M8에서 더했다([`tools/analysis/README.md`](../tools/analysis/README.md)).

### 1.7 기기 없이 개발하기: 평가 GUI(viewer) 사용법

Android 기기와 Android SDK가 없어도, **git에 올라온 정답 세션**(`testdata/sessions/`, [목록](../testdata/README.md))으로 알고리즘을 고치고 그 결과를 **보면서 들을 수 있다**. 평가 GUI(`viewer/`, Kotlin + Swing)는 녹화 세션을 PC에서 앱과 같은 순서로 다시 돌리고(오프라인 재생), 앱과 같은 바이노럴 렌더러로 소리를 만들어 영상·위에서 본 그림·타임라인과 같은 시각에 맞춰 보여 준다.

#### 준비 (한 번): `tools\setup\setup-viewer.ps1`

저장소 루트의 PowerShell에서 실행한다. 여러 번 실행해도 안전하다(있는 것은 건너뜀).

```powershell
powershell -ExecutionPolicy Bypass -File tools\setup\setup-viewer.ps1               # 확인 + 설치 + 환경 변수 + 검증
powershell -ExecutionPolicy Bypass -File tools\setup\setup-viewer.ps1 -CheckOnly    # 확인만 (아무것도 바꾸지 않음)
powershell -ExecutionPolicy Bypass -File tools\setup\setup-viewer.ps1 -WithPython   # 정밀 지표·비교표용 Python(.venv)도
powershell -ExecutionPolicy Bypass -File tools\setup\setup-viewer.ps1 -SkipTest     # 마지막 검증 생략
```

| 항목 | 스크립트 동작 |
|---|---|
| Git | 없으면 `winget install Git.Git` |
| JDK 17 이상 | 사용자 `JAVA_HOME` → 시스템 `JAVA_HOME` → Android Studio 내장 JDK(JBR) → `Program Files`의 JDK 순으로 찾고, 없으면 `winget install EclipseAdoptium.Temurin.25.JDK`(이 프로젝트를 빌드해 온 JDK와 같은 25) |
| `JAVA_HOME` | 쓸 수 있는 값이 이미 있으면 그대로 둔다. 없거나 17 미만이면 찾은 JDK로 **사용자 범위**에 설정(바꾸기 전 `%LOCALAPPDATA%\HEARSPACE\env-backup-<시각>.json`에 백업, 새 터미널부터 적용) |
| 정답 세션·HRTF·기본 설정 | `testdata/sessions`, `app/src/main/assets/hrtf`, `config/default.json`이 있는지(모두 git에 있음) |
| 소리 장치 | 정상 소리 장치가 있는지(헤드폰을 기본 출력으로 두는 것은 직접) |
| Python (`-WithPython`) | uv, Python 3.11, `.venv`, `tools/analysis/requirements.txt` (§1.1과 같은 동작) |
| 검증 | `./gradlew :viewer:test` — core·viewer를 빌드하고 정답 세션을 재생·렌더해 본다. **처음에는 Gradle과 라이브러리를 내려받아 수 분 걸린다**(인터넷 필요) |

끝에 표가 나오고, 모두 OK면 `viewer 준비 완료`와 실행 명령이 나온다. 이 스크립트가 바꾼 `JAVA_HOME`은 백업 파일(`%LOCALAPPDATA%\HEARSPACE\env-backup-<시각>.json`)의 값을 보고 직접 되돌린다(`setup-windows.ps1 -RemoveEnv`는 Android Studio JBR을 가리키는 값만 되돌린다). 설치할 때 사용자를 대신해 winget 패키지·원본 약관(Git, Temurin JDK, uv)에 동의한다. 동의하지 않으려면 `-CheckOnly`로 확인만 하고 직접 설치한다.

Android SDK는 **필요 없다**(`:app`만 SDK가 필요하고 `:core`·`:viewer`는 SDK 없는 PC에서 테스트로 확인했다). Windows가 아닌 PC는 JDK 17 이상과 git을 직접 설치하고 `JAVA_HOME`을 설정한 뒤 아래 실행으로 넘어간다. 헤드폰은 공간 음향의 방향을 듣는 데 필요하다.

#### 실행

```powershell
git clone https://github.com/min64383/Capstone_Design-team3.git; cd Capstone_Design-team3
./gradlew :viewer:run -Psession=20261003_130815_S01     # 세션 ID로 바로 열기
./gradlew :viewer:run -Psession=130815                  # ID 일부도 된다(한 세션에만 맞으면)
./gradlew :viewer:run                                   # 창의 [세션 열기] 목록에서 고르기
```

`-Psession`에는 세션 ID, ID 일부, 저장소 기준 상대경로(`testdata/sessions/<ID>`, `data/sessions/<ID>`) 중 아무것이나 쓴다. 찾는 순서는 `testdata/sessions`(git의 정답 세션) → `data/sessions`(내 녹화)이고, 같은 ID가 둘 다 있으면 git 쪽을 연다. 못 찾거나 여럿에 맞으면 상태 줄에 이유가 나온다. [세션 열기]는 두 폴더의 세션을 **저장소 기준 상대경로·장면·정답(실측/추정/없음)**과 함께 목록으로 보여 주고(두 번 클릭으로 열기), 목록 밖 세션은 [다른 폴더…]로 연다. 창 제목·상태 줄·평가 파일(`sessionPath`)에도 저장소 기준 상대경로가 나온다.

창이 뜨면 바로 재실행이 시작되고, 끝나면 아래 **상태 줄**에 `재실행 3.02 s · testdata/sessions/<ID> · 장면 S02 · … · 정답 1개 · 설정 <해시>`가 나온다. 처음 한 번은 JVM이 데워지느라 조금 더 걸린다. 처음 보기 좋은 세션:

| 세션 | 장면 | 볼 것 |
|---|---|---|
| `20261003_130815_S01` | S02 캐리어 정면 | 기본: 정면 소리가 다가오며 빨라지고 1 m 안에서 STOP |
| `20261003_135718_S01` | S03 캐리어가 통로 가장자리에 걸침 | 대표점 방식에 따른 방향 차이 |
| `20261003_131039_S01` | S07 눕힌 낮은 캐리어 | 시야 아래로 사라진 뒤에도 STOP이 나는지 |
| `20260928_190833_S01` | S01 빈 복도 | 오경보(정답은 끝의 문 하나) |

폴더 이름은 모두 `_S01`이지만 실제 장면은 정답 파일의 `"scene"`이고 GUI 상태 줄에도 그 값이 나온다.

#### 화면 읽기

| 영역 | 보이는 것 | 색 |
|---|---|---|
| **영상**(왼쪽 위) | 그 시각까지 들어온 마지막 RGB 프레임(약 10 Hz 저장), 깊이 겹침, 추적 물체 상자, 정답 상자, 지금 소리 내는 물체의 대표점 | 상자: 바닥 물체 주황 · 몸 높이 하늘 · 머리 높이 보라 / **정답: 초록 점선** / 대표점: 노란 점 / 깊이: 빨강(가까움) → 파랑(4 m 이상) |
| **위에서 본 그림**(오른쪽 위) | 보행선 좌표(위 = 앞, 오른쪽 = +x, 격자 0.5 m): 걸은 궤적, 점유 복셀, 현재 통로, 추적 물체, 정답 상자, 머리 위치, 음원 방향 선 | 복셀: 회색(밝을수록 높음) / 통로: 흰 반투명 / 음원 선: WARN 주황 · STOP 빨강 굵게 / 정답: 초록 점선 |
| **타임라인**(아래) | 상태 띠, 첫 음원의 거리·방위(점)와 정답 통로 안 가장 가까운 정답의 거리·방위(초록 선), 평가 메모 위치(노란 삼각형), 현재 위치(흰 선) | 상태: 안내 중 초록 · 정보 지연(DEGRADED) 올리브 · 확인 불가(UNKNOWN) 빨강 · 일시정지 회색 |

- 점(추정)이 초록 선(정답)을 따라가면 맞게 안내한 것이다. 점이 없는 구간은 그 시각에 낸 음원이 없다는 뜻이지 장애물이 없다는 뜻이 아니다(상태 띠와 함께 본다).
- 화면은 **그 시각까지 나온 값만** 보여 준다(앱처럼 미래 프레임을 쓰지 않음).
- 정답 상자는 정답 파일(`annotations/obstacles.json`)이 있는 세션에만 나온다.
- 위에서 본 그림은 모든 높이의 복셀을 겹쳐 그려서 벽이 실제보다 두꺼워 보인다. 맵에서 벽 한 층의 두께는 5~10 cm지만, 높이마다 벽 위치가 10~20 cm 달라 겹치면 20~45 cm가 된다(M13 측정). 도구 막대의 **[복셀 높이]**로 통로 높이(설정 `corridor.heightM`까지)나 0.5 m 층만 골라 볼 수 있다.

#### 조작

| 동작 | 방법 |
|---|---|
| 재생 / 멈춤 | `스페이스` 또는 [▶ 재생] (1배속만. 느린 재생은 소리 단서가 바뀌어 지원하지 않음) |
| 시각 이동 | 타임라인을 클릭하거나 끌기, [⏮ 처음] |
| 깊이 겹침 끄기 | [깊이 겹침] 체크 해제 |
| 다른 세션 | [세션 열기] → 목록에서 두 번 클릭 |

#### 설정 바꿔 다시 돌리기 (설정 탭)

기준 설정(`app/src/main/assets/config/default.json`에 음향 덮어쓰기 `risk-continuous.override.json`을 얹은 것, PC 재생 기준선)에 **덮어쓸 부분만** JSON으로 적고 [재실행]을 누른다. 보던 시각은 유지되므로 같은 장면을 설정만 바꿔 바로 비교할 수 있다.

```json
{ "map": { "voxelSizeM": 0.075 } }
{ "repPoint": { "strategy": "NEAREST" } }
{ "cluster": { "epsM": 0.10 } }
{ "floor": { "tolerancePerM": 0.04 } }
{ "policy": { "maxSources": 3 } }
```

- 여러 항목을 함께 바꾸려면 한 객체에 같이 쓴다: `{ "map": { "voxelSizeM": 0.075 }, "policy": { "maxSources": 3 } }`
- [기본값({})]은 덮어쓰기를 지운다(위 기준 설정·소리로 돌아간다). 앱 기본은 이 기준에 하네스·상황 판단·조합 C 덮어쓰기를 더 얹은 5겹이라 viewer 기본과 다르다([`AppConfig.kt`](../app/src/main/java/hearspace/app/AppConfig.kt)). JSON이 틀리면 상태 줄에 오류가 나오고 재실행하지 않는다.
- [변형 이름] + [저장]으로 자주 쓰는 덮어쓰기를 `data/viewer/variants/<이름>.json`에 남기고 [불러오기]로 다시 쓴다.
- 설정 키와 기본값은 `default.json`과 [MVP_SPEC §12](MVP_SPEC.md#12-설정-assetsconfigdefaultjson-실험-패널에서-덮어쓰기) 표를 본다.

#### 평가 남기기 (평가 탭)

1. 듣고 나서 평점 5개(1~5)를 고른다: 방향 정확성, 거리감, 물체 구분, 위험 인지, 소음·피로(5 = 편함).
2. 이상한 순간에 멈추고 메모를 쓴 뒤 [메모 추가(현재 시각)] — 타임라인에 노란 삼각형으로 표시된다.
3. [평가 저장] → `data/feedback/<세션ID>/<시각>.json`. **실제로 들은 결과의 설정**(편집 중인 글이 아님)과 그 해시가 함께 저장돼, 나중에 어떤 설정을 평가했는지 알 수 있다.

`data/`는 git에 올라가지 않는다. 평가를 팀과 나누려면 파일을 따로 공유한다.

#### 실외 클릭 정답 만들기 (클릭 정답 탭, M47)

실외 세션은 줄자 상자 대신 영상을 눌러 정답을 만든다([IMPROVE_SPEC §9.5](IMPROVE_SPEC.md)). 누른 화소의 광선을 바닥면(발) 또는 바닥면 + 키(머리 끝)와 만나게 해 세계 좌표를 계산한다. 깊이는 쓰지 않는다.

1. 먼저 바닥면을 준비한다: `tools/analysis`에서 `mp4_rgb.py <세션>` → `floor_rgb.py <세션>`(영상·자세로 잰 바닥, `floor_rgb.json`). 없으면 탭의 [바닥면 y]에 값을 적거나, 마지막 수단으로 재생의 깊이 바닥을 쓴다(클릭에 `depth`로 표시됨).
2. [새 사람(움직임)](이름·어림 허리 높이·반지름을 먼저 적음) 또는 [새 고정물(점)]·[새 고정물(선)]을 누르고 목록에서 고른다.
3. [클릭 모드]를 켜고 `←`·`→`로 RGB 장을 넘기며 카메라 화면을 누른다. 사람은 발이 다 보이면(약 1.9~3.5 m) [발], 발이 화면 아래로 잘리면 [허리](허리띠·상의 아랫단 가운데처럼 매번 같은 점). 4 m 안에서는 0.3초(3장)마다, 그 밖은 1초마다. 발이 보이는 2~3 m에서 3장 이상은 같은 장에 발·허리를 둘 다 누르고 [허리 높이 맞추기]를 누른다(허리 높이를 몰라도 발 기준으로 맞춰지고 허리 클릭이 다시 계산됨). 발이 화면 가장자리에 걸리면 클릭을 받지 않는다.
4. 고정물은 땅에 닿은 앞쪽 점을 2~3.5 m에서 몇 번(여러 거리에서 누르면 흩어짐으로 검증), 선 물체는 꼭짓점을 차례로.
5. 상황 장면이면 [상황]·[정답 행동]을 골라 [고른 물체에 상황 적용]. 보도 걷기는 먼저 재생 결과를 보지 않고 [더한 단계] `blind`로 다 누르고, 그다음 기준선 경고를 보며 빠진 것을 `review`로 더한다.
6. 바꿀 때마다 `annotations/events.json`에 저장된다. 채점은 `python event_eval.py <세션> <재생 폴더>`([사용법](../tools/analysis/README.md)).

#### 녹화 재생에서 등장·소실 효과음 청취

`./gradlew :viewer:run -Psession=20261003_130815_S01 -PobjectCues=true`로 켠다. 화면의 **등장·소실 효과음** 체크로 A/B 청취할 수 있다. [설정·WAV/이벤트 CSV 저장 방법](guides/VIEWER_OBJECT_CUES.md).

#### 알고리즘을 고칠 때의 흐름

1. `core/`의 Kotlin 코드를 고친다(알고리즘은 core에만 둔다. viewer에는 화면 코드만).
2. `./gradlew :core:test` — 합성 장면 테스트가 합격 기준이다.
3. GUI를 **다시 실행**해 정답 세션에서 보고 듣는다(코드 변경은 GUI 안 [재실행]으로는 반영되지 않는다. 설정 값만 바꿀 때 [재실행]).
4. 숫자로 비교하려면 `tools/analysis`의 `sweep.py`·`report.py --group`([사용법](../tools/analysis/README.md)).

#### 문제가 생기면

| 증상 | 확인 |
|---|---|
| 소리가 안 난다 | Windows 기본 출력 장치가 헤드폰인지, 다른 앱이 오디오를 독점하고 있지 않은지 |
| 오른쪽 탭이 화면 밖에 있다 | 창을 최대화한다(창은 화면 작업 영역에 맞춰 열린다) |
| 위에서 본 그림에 "바닥을 잡지 못해 보행선 좌표가 없음" | 그 세션에서 바닥이 한 번도 잡히지 않았다(벽만 찍힌 세션 등) |
| 재실행이 오래 걸린다 | 15초 세션 약 5초가 정상(병목은 core 군집 단계). 처음 한 번은 더 걸린다 |
| core를 고쳤는데 그대로다 | GUI를 닫고 `./gradlew :viewer:run`을 다시 실행 |
| `SDK location not found` | `:app`을 빌드하려 할 때만 난다. `:core`·`:viewer` 작업만 실행한다 |

**알려진 한계:** 지금 앱의 결과와 한계는 [README](../README.md#4-한계)에 있다. M11에서 확인한 복셀 정확도 문제(S02에서 캐리어와 그 뒤 문·벽이 한 물체로 합쳐짐, 복셀이 흩어짐)는 M13부터 다뤘다([IMPROVE_SPEC §6](IMPROVE_SPEC.md#6-분할군집-비교-대상)).

---

## 2. 개발 안내

### 2.1 작업 전에 읽을 것

1. [`docs/IMPROVE_SPEC.md`](IMPROVE_SPEC.md)(M11~)의 해당 마일스톤(§13)과 관련 절, 거기 없는 규약은 [`docs/MVP_SPEC.md`](MVP_SPEC.md)
2. [`docs/DECISIONS.md`](DECISIONS.md) — 이미 내린 결정을 다시 뒤집지 않도록
3. 에이전트 지침과 모듈별 규칙: Claude는 [`CLAUDE.md`](../CLAUDE.md)·[`.claude/rules/`](../.claude/rules/), Codex는 [`AGENTS.md`](../AGENTS.md) (내용 동일, §2.7)

명세와 코드가 충돌하면 **명세를 따른다.** 명세가 틀렸다고 판단되면 구현을 멈추고 팀에 수정을 제안한 뒤, 합의되면 명세를 먼저 고친다.

### 2.2 저장소 구조

```
.
├── core/src/main/kotlin/hearspace/core/   types, geometry, frontend, mapping, tracking, guidance, audio, situation, pipeline, replay, truth, session, screen, relay, calibration
├── core/src/test/kotlin/hearspace/core/   합성 장면 테스트 (synth/), core 순수성 검사 CorePurityTest
├── app/src/main/java/hearspace/app/       ar, runtime, render, ui/dev, ui/user, AppConfig.kt
├── app/src/main/assets/config/            설정: default.json(기본, PC 재생 기준선)과 덮어쓰기 *.override.json. 앱 기본은 5겹(AppConfig.kt)
├── app/src/bench/                          측정·데모용 bench 빌드에만 들어가는 데모 중계 업로더와 설정(M67)
├── viewer/src/main/kotlin/hearspace/viewer/ 평가 GUI(§1.7), 데모 중계 서버, 사운드팩, 영상 데모 (Kotlin + Swing, core만 의존)
├── tools/analysis/                         Python 분석 스크립트 (tools/analysis/README.md)
├── tools/device/                           기기 측정 실행 스크립트와 기기 설정 덮어쓰기
├── tools/measurement/                      가슴 고정·회전 A/B 실측 설정과 실행 스크립트
├── tools/surface/                          노면 분할 모델 학습·변환(M50, 모델 파일은 git 밖)
├── tools/demo/, tools/relay/               영상 데모 장면(M73), 데모 중계 실행 스크립트(M66~M68, 운영 끝)
├── tools/tts-tests/                        TTS 시험
├── tools/logo/                             앱 로고 원본(편집기 logo-editor.html)과 내보내기 export.py(로고 PNG·앱 스플래시·아이콘 리소스)
├── tools/setup/                            PC 준비(setup-windows: 앱 개발 전체, setup-viewer: 기기 없는 viewer 개발)·기기 확인·세션 가져오기 PowerShell 스크립트 (§1), 공통 함수 common.ps1
├── tools/prototypes/<모듈>/                다른 언어 프로토타입 4개(foot_contact, label_cluster, motion_judge, situation), Kotlin core로 이식 전제 (§2.8)
├── docs/                                   명세·결정·형식·라이선스·데모, 안내서(guides/), 화면 시안(ui/), 지난 기록(records/: 보고서 milestones/·실험 experiments/·검토 문서 milepost/)
├── docs/references/                        과제 제출 문서(프로포절·조사 보고서·멘토링 보고서·기술보고서·발표자료, PDF). 묶음 폴더별, 번호 목록 README.md. 구현 기준 아님
├── testdata/sessions/                      PC 분석용 대표 녹화 경량본 65개 (arcore.mp4 제외, testdata/README.md)
└── data/                                   (git 제외) 녹화 세션, 노면 모델, 재생·실행 결과
```

### 2.3 코드 작성 규칙

| 규칙 | 내용 |
|---|---|
| core 순수성 | `core`에 Android·ARCore import 금지, 외부 라이브러리 금지(승인 시 예외). `CorePurityTest`가 검사 |
| 안내 로직 위치 | 안내 로직은 `core`에. `app`은 변환·스레드·UI만 |
| 테스트 | `core` 테스트는 합성 장면으로 작성 (MVP_SPEC 부록 B, SC-01~SC-13) |
| 단위 표기 | 이름에 단위 포함: `M`, `Ns`, `Deg`, `Mm` |
| 설정 | 임계값은 설정 파일(`default.json`, 앱 전용 값은 덮어쓰기)에 두고 명세의 설정 표도 함께 갱신(M10까지 MVP_SPEC §12, M11부터 IMPROVE_SPEC) |
| API 확인 | ARCore·Android API는 공식 문서·샘플로 확인. 확인하지 못한 사양은 `// VERIFY:` 주석 |
| 성능 | 로그로 병목을 확인한 뒤에만 최적화 |
| KDoc | 공개 함수에 한 줄 |

### 2.4 기록해야 하는 것

| 상황 | 기록 위치 |
|---|---|
| 설계·버전·방식을 정함 | `docs/DECISIONS.md`에 한 줄: `날짜 · 마일스톤 · 결정 — 이유` |
| 새 의존성·모델·데이터셋·HRTF 파일 | **팀 승인 후** 추가하고 `docs/LICENSES.md`에 코드·가중치·데이터 구분해 기록 |
| 세션 형식·스파이크 결과 | `docs/FORMAT.md` |
| 명세 수정 | `docs/IMPROVE_SPEC.md` 직접 수정(버전 줄 갱신) + `DECISIONS.md`에 이유. `docs/MVP_SPEC.md`는 v0.2.13으로 동결 |
| 다른 언어 프로토타입을 Kotlin으로 이식 | 골든 벡터를 `core/src/test/resources/golden/`에, 이식하며 달라진 점을 `DECISIONS.md`에 (§2.8) |
| 에이전트 지침 수정 | `CLAUDE.md`·`.claude/rules/`와 `AGENTS.md`를 같은 커밋에서 함께 수정 + `check-agent-docs.ps1` 통과 (§2.7) |

### 2.5 Claude Code 사용 시

- 저장소 루트의 [`CLAUDE.md`](../CLAUDE.md)가 항상 적용된다.
- `.claude/rules/`의 모듈 규칙은 **편집하는 파일의 경로**에 따라 자동으로 불러온다: `core/**` → `core.md`, `app/**` → `app.md` (각 파일 frontmatter의 `paths:`).
- 커밋 메시지 끝에 `Co-Authored-By: Claude ...` 줄이 붙을 수 있다. §3.2 형식은 그대로 지킨다.

### 2.6 Codex 사용 시

- Codex는 `CLAUDE.md`와 `.claude/`를 읽지 않는다. 대신 저장소 루트의 [`AGENTS.md`](../AGENTS.md)를 자동으로 읽는다.
- Codex는 Git 루트부터 **현재 작업 디렉터리까지** 경로에 있는 `AGENTS.md`만 이어 붙여 읽는다(가까운 파일이 뒤에 붙어 우선). Claude처럼 편집하는 파일의 경로에 따라 규칙을 불러오지 않는다. 그래서 `core/AGENTS.md`처럼 나누지 않고, 모듈 규칙을 루트 `AGENTS.md`에 절("core 모듈 규칙", "app 모듈 규칙")로 넣었다. 기본 크기 한도(`project_doc_max_bytes`, 32 KiB)보다 충분히 작다. ([Codex AGENTS.md 문서](https://learn.chatgpt.com/docs/agent-configuration/agents-md))
- **저장소 루트에서** 실행한다. 하위 폴더에서 실행해도 루트 `AGENTS.md`는 읽히지만, 명령(`./gradlew ...`)이 루트 기준이다.
- 샌드박스가 네트워크를 막으면 첫 Gradle 실행(의존성 다운로드)이 실패한다. 먼저 사람이 `.\gradlew.bat :core:test`를 한 번 돌려 캐시를 채우거나 네트워크를 허용한다.
- 개인 설정(모델, 승인 모드 등)은 저장소에 넣지 않고 각자 `~/.codex/config.toml`에 둔다.

### 2.7 에이전트 공통 규칙 (Claude Code · Codex)

두 에이전트는 **같은 지침**을 서로 다른 파일로 읽는다. 구현 기준은 둘 다 `docs/IMPROVE_SPEC.md`(M11~)와 `docs/MVP_SPEC.md`(그 밖의 규약)다.

| 지침 | Claude Code | Codex |
|---|---|---|
| 공통 (구조·명령·원칙·작업 방식) | `CLAUDE.md` (항상) | `AGENTS.md` 본문 |
| core 전용 | `.claude/rules/core.md` (`core/**`를 다룰 때) | `AGENTS.md` "core 모듈 규칙" 절 |
| app 전용 | `.claude/rules/app.md` (`app/**`를 다룰 때) | `AGENTS.md` "app 모듈 규칙" 절 |
| 새 모듈 전용 (예: `tools/`) | `.claude/rules/<모듈>.md` (frontmatter `paths:`) | `AGENTS.md`에 "<모듈> 규칙 (`<경로>/**`를 다룰 때)" 절 추가 |

**사용 방법**

- 첫 요청에 마일스톤을 밝히고 계획부터 받는다. 예: "M2를 시작한다. MVP_SPEC §7.1, §7.8, §13을 읽고 파일·클래스 목록과 테스트 계획부터 제시해." (한 번에 한 마일스톤, 계획 먼저)
- 기기 작업(`installDebug`, `adb`)은 폰이 연결된 PC에서만 된다. 연결 확인은 `tools\setup\check-device.ps1`(§1.3).
- 기록은 사람과 같다(§2.4). 에이전트가 만든 커밋·PR도 §3 규칙을 따른다.

**지침을 바꿀 때 (중요)**

위 표의 두 열은 **내용이 같아야 한다.** 규칙을 추가·수정하면 같은 커밋에서 양쪽을 함께 고치고, 확인 스크립트가 통과하는지 본다. 한쪽만 바뀌면 두 에이전트가 서로 다른 규칙으로 코드를 쓰게 된다.

```powershell
powershell -ExecutionPolicy Bypass -File tools\setup\check-agent-docs.ps1   # 같으면 "동기화됨", 다르면 한쪽에만 있는 줄 출력 + 종료 코드 1
```

스크립트는 목록 항목과 본문 문장을 줄 단위로 비교한다(제목, HTML 주석, `.claude/rules`의 frontmatter는 무시). 그래서 절 제목은 달라도 되지만 **규칙 문장은 글자까지 같게** 쓴다.

### 2.8 다른 언어로 개발할 때 (Kotlin `core`로 이식 전제)

`core` 알고리즘을 Python 등 다른 언어로 먼저 만들어 볼 수 있다. 단, **최종 구현은 항상 Kotlin `core`**다. 앱은 `core`만 쓰고, 마일스톤 완료 기준([IMPROVE_SPEC §13](IMPROVE_SPEC.md#13-마일스톤))도 Kotlin `core` 테스트로 판정한다. 다른 언어 코드는 이식할 때 옮기기 쉽도록 아래 규칙을 지킨다.

#### 범위

| 할 수 있음 | 하지 않음 |
|---|---|
| `core`의 알고리즘(기하, 바닥·복셀 맵, 군집·추적·대표점, 진행 방향·통로·상태 기계, HRTF 합성)을 먼저 만들어 보기 | `app`(ARCore, 스레드, 오디오 출력, UI)을 다른 언어로 만들기 |
| 녹화 세션과 합성 장면으로 결과를 확인하기 | 앱이 다른 언어 코드를 직접 호출하게 만들기 (JNI, 임베디드 인터프리터 등) |
| 파라미터를 바꿔 가며 실험하기 | `tools/analysis/`에 알고리즘 넣기 (분석 전용) |

기본 언어는 **Python 3.11**이다(§1.1의 `.venv`를 그대로 쓴다). 다른 언어도 규칙은 같다.

#### 위치

```
tools/prototypes/<모듈>/          모듈 이름은 core 패키지와 같게: geometry, mapping, tracking, guidance, audio, pipeline
├── README.md                      상태(실험 중 / 이식 중 / 이식 완료 <커밋>), 대응하는 명세 절, core 파일
├── *.py                           구현
└── golden.py                      골든 벡터 생성 스크립트 (아래)
```

실행 결과·그림은 `data/` 아래에 둔다(git 제외). 지금 `tools/prototypes/` 아래에 모듈 네 개(foot_contact, label_cluster, motion_judge, situation)가 있고, 모듈 이름은 core 패키지가 아니라 기능 이름을 썼다.

#### 이식을 쉽게 하는 규칙

| 항목 | 규칙 | 이유 |
|---|---|---|
| 함수 경계 | 명세 §7의 클래스·함수 단위와 이름을 그대로 따른다. 입력·출력은 명세 §6 데이터 계약(`PoseFrame`, `DepthFrame`, `Obstacle`, `ObstacleSnapshot`, `AudioCmd`, `GuidanceOutput`)과 같은 필드·이름으로 만든다(Python이면 `@dataclass(frozen=True)`) | 이식할 때 구조를 다시 설계하지 않도록 |
| 좌표·단위 | 월드(W, +Y 위)와 카메라(C_cv: +Y 아래, +Z 앞)만 쓴다(명세 §5). 이름에 단위 포함(`distance_m`, `t_capture_ns`, `azimuth_deg`) | Kotlin과 같은 규약 |
| 수치 타입 | 실수는 **32비트**(`numpy.float32`), 시각은 **64비트 정수 ns**(`int64`). 깊이는 `uint16` mm | `core`는 `Float`/`Long`/`ShortArray`를 쓴다. 64비트로 개발하면 이식 후 결과가 달라진다 |
| 설정 | 수치는 `app/src/main/assets/config/default.json`을 읽어 쓴다. 새 파라미터는 `tools/prototypes/config.override.json`에 두고 기본 설정 위에 덮어쓴다 | 설정의 원본은 하나. `default.json`에 키를 먼저 넣으면 Kotlin 설정 로더가 "모르는 키" 오류를 낸다. 새 키는 이식할 때 `default.json`·`Config.kt`·명세 §12에 함께 올린다 |
| 설계 원칙 | 명세 §2.2를 그대로 지킨다: 과거 값만 쓰기, 정보 나이 만료, 시야 밖 복셀 보존, 무음 ≠ 안전 | 원칙 위반은 이식해도 위반 |
| 라이브러리 | `numpy`까지만 기본으로 쓴다. `scipy`·`sklearn`·`opencv`처럼 알고리즘 자체를 라이브러리에 맡기는 것은 쓰지 않는다. 꼭 필요하면 Kotlin으로 직접 구현할 수 있는지 먼저 확인하고, 새 의존성은 승인 후 `docs/LICENSES.md`에 기록 | `core`는 외부 라이브러리를 쓰지 않는다. 라이브러리에 기댄 알고리즘은 이식 비용이 크다 |
| 벡터화 | `numpy` 벡터 연산은 써도 되지만, 이식할 때 옮길 반복문 구조를 주석으로 적는다 | Kotlin에서는 원시 배열 반복문으로 옮긴다 |
| 반올림·나눗셈 | `np.round`(짝수 쪽으로 반올림)·음수 정수 나눗셈(`//`)은 Kotlin(`roundToInt`는 0.5를 올림, `/`는 0 쪽으로 버림)과 다르다. 복셀 인덱스처럼 경계가 중요한 곳은 `floor`를 명시한다 | 경계값에서 결과가 달라지는 흔한 원인 |
| 난수 | 난수는 시드를 고정하고, 결과가 난수 순서에 의존하지 않게 만든다 | 언어마다 난수 생성기가 다르다 |
| 입력 데이터 | 세션은 `docs/FORMAT.md` 형식 그대로 읽는다. 자세는 ARCore 원본이므로 C_cv 변환(명세 §5)을 읽는 쪽에서 한다 | Kotlin `SessionReader`와 같은 처리 |

#### 골든 벡터: 다른 언어와 Kotlin을 잇는 테스트

프로토타입이 맞다고 확인되면, **입력과 기대 출력을 파일로 남겨** Kotlin 이식이 같은 결과를 내는지 테스트로 확인한다.

```
core/src/test/resources/golden/<모듈>/<케이스>.json
{
  "case": "voxel_map_sc02_box",            // 이름. 가능하면 부록 B 합성 장면 ID(SC-xx)를 포함
  "source": "tools/prototypes/mapping @ <커밋>",
  "configOverride": { ... },               // default.json 위에 덮어쓴 값 (없으면 {})
  "input": { ... },                        // 명세 §6 데이터 계약 필드 이름 그대로
  "expected": { ... },
  "tolerance": { "abs": 1e-4 }             // float32 기준 허용 오차
}
```

- 위 예시의 `//` 주석은 설명용이다. 실제 파일은 주석 없는 JSON이어야 `core`의 `MiniJson`이 읽는다.
- 큰 배열(깊이 이미지 등)은 JSON에 넣지 않고 같은 폴더에 **16비트 PNG**(세션 형식과 같음, `core/session/Png16`로 읽음) 또는 **리틀 엔디언 float32 `.f32`** 파일로 두고 JSON에서 상대 경로로 가리킨다.
- 입력은 가능하면 부록 B 합성 장면에서 만든다. 실제 녹화 데이터(`data/`, `testdata/`)는 골든 벡터에 넣지 않는다(§3.4).
- 골든 파일은 생성 스크립트(`golden.py`)로만 만들고 손으로 고치지 않는다.

#### 이식 절차 (Kotlin으로 통합할 때)

1. 프로토타입 `README.md`의 상태를 "이식 중"으로 바꾼다.
2. 골든 벡터를 `core/src/test/resources/golden/<모듈>/`에 넣는다.
3. §2.2 구조의 해당 `core` 패키지에 Kotlin으로 구현한다. 규칙은 §2.3과 같다(외부 라이브러리 없음, 공개 함수 KDoc 한 줄, 단위를 이름에 넣기).
4. 테스트 두 종류를 통과시킨다.
   - 골든 벡터 테스트: 프로토타입과 같은 결과인지
   - 합성 장면 테스트(부록 B SC-xx): 마일스톤 완료 기준
5. 프로토타입에서 쓴 새 파라미터를 `default.json`·`Config.kt`·명세 §12 표에 올리고 `config.override.json`에서 지운다.
6. 이식하며 달라진 점(수치 타입, 반올림, 알고리즘 단순화 등)은 `docs/DECISIONS.md`에 한 줄로 남긴다.
7. 프로토타입 `README.md`를 "이식 완료 `<커밋>`"으로 바꾼다. 프로토타입 코드는 참고용으로 남겨 두고, 이후 수정은 Kotlin `core`에서만 한다.

브랜치·커밋은 §3과 같다. 프로토타입과 이식은 같은 마일스톤 접두어를 쓴다(예: 프로토타입 `m3/voxel-map-proto`, 이식 `m3/voxel-map`).

---

## 3. 저장소 관리 규칙 (Git)

### 3.1 브랜치

| 브랜치 | 용도 |
|---|---|
| `main` | 항상 빌드되고 `./gradlew :core:test`가 통과하는 상태. 직접 push하지 않고 PR로만 합친다 |
| `m<번호>/<주제>` | 마일스톤 작업. 예: `m2/geometry`, `m3/voxel-map` |
| `fix/<주제>` | 버그 수정. 예: `fix/gradle-properties-bom` |
| `docs/<주제>` | 문서만 바꾸는 작업. 예: `docs/readme` |

한 브랜치에는 한 마일스톤(또는 그 일부)만 담는다.

```powershell
git switch main
git pull
git switch -c m2/geometry
# ... 작업, 커밋 ...
git push -u origin m2/geometry
# GitHub에서 main으로 PR 생성
```

### 3.2 커밋 메시지

```
<마일스톤>: <무엇을 했는지 한 줄>

<필요하면 왜 그렇게 했는지>
```

- 마일스톤 접두어: `M0`~`M74`, `G1` 같은 마일스톤 번호, 해당 없으면 `docs`, `fix`, `chore`(그 밖에 `viewer`·`feat`·`test`도 쓰였다)
- 예: `M1: ARCore 세션, 녹화 모드(형식 v0), 개발 모드 홈·녹화·세션 목록`
- 한 커밋에는 한 가지 변경만. 빌드가 깨지는 중간 상태를 커밋하지 않는다

### 3.3 Pull Request

- 제목은 커밋 메시지 형식과 같게
- 본문에 적을 것: 무엇을 바꿨는지, 관련 명세 절(§), 테스트 결과(`./gradlew :core:test`, 기기 확인 여부), `DECISIONS.md`에 추가한 줄
- 에이전트 지침(`CLAUDE.md`, `.claude/rules/`, `AGENTS.md`)을 바꿨다면 `tools\setup\check-agent-docs.ps1` 통과 확인 (§2.7)
- CI(GitHub Actions, `.github/workflows/ci.yml`)가 PR과 `main` push마다 `check-agent-docs.ps1`, `:core:test :viewer:test`, `tools/analysis/test_analysis.py`를 Windows에서 돌린다. 실패하면 병합하지 않는다
- 다른 팀원 **1명 이상 확인** 후 병합. 병합은 GitHub의 병합 커밋(Merge)으로 했다
- 병합한 브랜치는 삭제

### 3.4 올리면 안 되는 것 (`.gitignore`)

| 대상 | 이유 |
|---|---|
| `data/` (녹화 세션) | 용량이 크고 촬영 장소가 담김 (MVP_SPEC §14-6). 대표 세션 경량본만 `testdata/sessions/`에 올린다(`tools\setup\export-testdata.ps1`) |
| `*.jks`, `*.keystore`, `keystore.properties` | 서명 키 |
| `local.properties` | 개인 SDK 경로 |
| `build/`, `.gradle/`, `.kotlin/`, `.venv/`, `.idea/` | 빌드·환경 산출물 |

실수로 올렸다면 바로 팀에 알리고, 키는 폐기 후 새로 만든다(이력에서 지워도 이미 복제된 사본은 남는다).

### 3.5 태그

M1~M11과 M13은 완료 기준을 충족하고 팀 확인을 받은 뒤 `main`에 주석 태그(`m1`~`m11`, `m13`)를 달았다. M12.2 이후 마일스톤은 태그 없이 PR과 결정 기록으로 남겼고, 저장소 정리(M75~M78)를 병합한 평가본에는 `final`을 단다.

```powershell
git tag -a m1 -m "M1 완료: 녹화 모드, 스파이크 F1~F7"
git push origin m1
```

---

## 4. 산출물

### 4.1 저장소 안 (git으로 관리)

| 산출물 | 위치 | 생기는 시점 |
|---|---|---|
| 구현 명세 | `docs/MVP_SPEC.md`(M0~M10, 동결), `docs/IMPROVE_SPEC.md`(M11~) | M0 전, M11 |
| 결정 기록 | `docs/DECISIONS.md` | 계속 |
| 세션 형식·스파이크 결과 | `docs/FORMAT.md` | M1, G1 |
| 라이선스 기록 | `docs/LICENSES.md` | 의존성 추가 시 |
| 설정 기본값 | `app/src/main/assets/config/default.json` | M0~ |
| 앱용 HRIR 바이너리 | `app/src/main/assets/hrtf/` | M6 (데이터셋 승인 후) |
| 합성 장면 테스트 | `core/src/test/.../synth/` | M2~ |
| 비교 보고서 (Markdown) | `report.py` 출력 | M8, M10 |

### 4.2 저장소 밖 (git 제외)

| 산출물 | 만드는 법 | 보관 |
|---|---|---|
| 디버그 APK | `./gradlew :app:assembleDebug` → `app/build/outputs/apk/debug/` | 올리지 않았다(GitHub Release 없음) |
| 녹화 세션 | 앱 녹화 → `adb pull` → `data/sessions/<세션ID>/` | git 밖(저장소에 없음). 대표 세션 경량본 65개만 저장소 `testdata/sessions/` |
| 정답 주석 | `data/sessions/<세션ID>/annotations/obstacles.json` | 세션과 함께 |
| 실행 로그·지표 | `run_log/`, `metrics.json` | 세션과 함께 |
| 시연 영상 | scrcpy 화면 녹화 | git 밖 |
| 노면 분할 모델 | `tools/surface/`로 학습·변환 → `data/models/app/surface.tflite` | git 밖. 학습 데이터(AI Hub)의 배포 조항을 확인하지 못해 올리지 않았다([LICENSES.md](LICENSES.md)). 없으면 앱이 노면 말(점자블록·계단)을 내지 않는다 |

세션 폴더 이름(`<yyyyMMdd_HHmmss>_<장면ID>`)은 바꾸지 않는다. `docs/FORMAT.md`와 보고서가 이 이름으로 세션을 가리킨다.
