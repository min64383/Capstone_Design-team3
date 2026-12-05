# HEARSPACE 개발 안내

> 앱 빌드와 녹화, 기기 없이 평가 GUI로 녹화를 다시 돌려 보는 절차, 개발 규칙이다. 개발은 2026-12-04 최종 데모로 끝났고, 만든 것과 결과는 [README](../README.md)에 있다.
> 지난 기록의 옛 README §3·§4·§5·§7은 이 문서의 §1·§2·§3·§4다(예: 옛 §4.8 → §2.8).

## 1. 실행해 보기 (재현)

명령은 Windows PowerShell에서 저장소 루트 기준이다. 준비 스크립트는 모두 `tools/setup/`에 있고 `powershell -ExecutionPolicy Bypass -File <스크립트>`로 실행한다(이 실행에만 적용되고 시스템 설정은 그대로다).

| 하려는 것 | 준비 | 순서 |
|---|---|---|
| 기기 없이 녹화를 다시 돌려 보고 듣기 | `setup-viewer.ps1` | [§1.7](#17-기기-없이-개발하기-평가-guiviewer-사용법) |
| 앱 설치, 녹화, PC로 가져와 분석 | `setup-windows.ps1` | [§1.1](#11-pc-준비-windows-11) PC → [§1.2](#12-android-기기-준비) 기기 → [§1.3](#13-기기-연결과-앱-설치) 설치 → [§1.4](#14-녹화하기) 녹화 → [§1.6](#16-녹화-세션을-pc로-가져와-분석하기) 가져오기 |

### 1.1 PC 준비 (Windows 11)

Android Studio와 SDK까지 갖추는 준비다. 기기 없이 평가 GUI만 쓴다면 [§1.7](#17-기기-없이-개발하기-평가-guiviewer-사용법)로 간다.

```powershell
git clone https://github.com/min64383/Capstone_Design-team3.git   # Git이 없으면 ZIP으로 받아도 된다
cd Capstone_Design-team3
powershell -ExecutionPolicy Bypass -File tools\setup\setup-windows.ps1 -CheckOnly   # 무엇이 없는지 확인만
powershell -ExecutionPolicy Bypass -File tools\setup\setup-windows.ps1              # 없는 것 설치 + 설정
.\gradlew.bat :core:test                                                            # 확인(기기 없이)
```

- 여러 번 실행해도 된다. 있는 것은 건너뛰고 끝에 항목별 상태 표를 보여 준다(준비 안 된 항목이 남으면 종료 코드 1).
- 설치 중 관리자 권한 확인 창이 뜨면 허용한다. 스크립트는 winget 패키지 약관과 Android SDK 라이선스에 사용자를 대신해 동의한다. 원하지 않으면 `-CheckOnly`로 확인만 하고 직접 설치한다.
- 끝나면 새 PowerShell 창을 연다(바뀐 환경 변수는 새 창부터 적용).

<details>
<summary>설치하는 것, 바꾸는 환경 변수, 되돌리기</summary>

| 항목 | 버전 | 용도 | 없을 때 |
|---|---|---|---|
| Git | 최신 | 저장소 받기 | `winget install Git.Git` |
| Android Studio | 최신 안정판 | 내장 JDK(JBR)로 Gradle 실행, 디버깅 | `winget install Google.AndroidStudio` |
| JDK | 17 이상(Android Studio 내장 JBR) | AGP 9.4 빌드 | 버전만 확인 |
| Android SDK cmdline-tools | 최신 | SDK 패키지 설치 | Google SDK 저장소에서 받아 체크섬(저장소 목록에 적힌 형식, 지금 SHA-1)을 확인한 뒤 설치. 목록에 체크섬이 없으면 설치하지 않고 멈춘다 |
| Android SDK platform-tools | 최신 | `adb` | 설치 |
| Android SDK Platform | `compileSdk`(지금 37) | 앱 컴파일 | `app/build.gradle.kts`에서 읽어 설치 |
| uv + Python | Python 3.11 | 분석 도구 `.venv` | `winget install astral-sh.uv` → Python 3.11 → `.venv` → `requirements.txt` |
| scrcpy(선택) | 최신 | 시연용 화면 미러링 | `-WithScrcpy`일 때만 설치 |

빌드 도구 버전(AGP 9.4.0, Kotlin 2.4.20, Gradle 래퍼 9.8.0, ARCore 1.56.0)은 [`gradle/libs.versions.toml`](../gradle/libs.versions.toml)에 고정돼 있다. Gradle과 SDK build-tools는 첫 빌드 때 저절로 받는다.

환경 변수는 사용자 범위(`HKCU\Environment`)에만 쓰고, 바꾸기 전 값을 `%LOCALAPPDATA%\HEARSPACE\env-backup-<시각>.json`에 백업한다.

| 변수 | 값 | 이유 |
|---|---|---|
| `JAVA_HOME` | `C:\Program Files\Android\Android Studio\jbr`(이미 17 이상 JDK를 가리키면 그대로) | `gradlew`가 이 JDK로 실행됨 |
| `ANDROID_HOME` | `%LOCALAPPDATA%\Android\Sdk` | Gradle·도구가 SDK를 찾음 |
| `Path`에 추가 | `<SDK>\platform-tools`, `<SDK>\cmdline-tools\latest\bin` | `adb`, `sdkmanager`를 어디서나 실행 |

- `Path`는 원문(`%VAR%` 포함)과 형식(`REG_EXPAND_SZ`)을 그대로 두고 중복·빈 항목만 정리한다. 예전 변수 `ANDROID_SDK_ROOT`가 `ANDROID_HOME`과 다르면 경고한다(두 값이 다르면 Gradle이 오류를 낸다). 저장소의 `local.properties`(git 제외)의 `sdk.dir`도 같은 경로로 맞춘다.
- Android Studio나 SDK를 다른 곳에 두었다면 `-StudioDir "D:\Android Studio"`, `-SdkRoot <경로>`를 붙인다.
- 되돌리기는 `setup-windows.ps1 -RemoveEnv`다. `JAVA_HOME`·`ANDROID_HOME`이 이 스크립트가 쓴 값이면 백업의 설정 전 값으로 되돌리고(없었으면 지운다), 다른 값이면 그대로 둔다. `Path`의 SDK 항목은 백업한 뒤 지운다. 설치 때 `-StudioDir`·`-SdkRoot`를 줬다면 같이 준다. 설치한 프로그램은 지우지 않는다(필요하면 `winget uninstall <ID>`).

</details>

### 1.2 Android 기기 준비

기준 기기는 Galaxy S10 5G(SM-G977N, Android 12)이고, 메뉴 이름은 Samsung One UI 기준이다. 기기마다 처음 한 번만 한다.

1. **개발자 옵션:** `설정` → `휴대전화 정보` → `소프트웨어 정보` → `빌드번호`를 7번 연속 누르고 PIN을 넣는다. `설정` 맨 아래에 `개발자 옵션`이 생긴다.
2. **USB 디버깅:** `개발자 옵션` → `USB 디버깅`을 켠다. 같은 화면의 `화면 켜짐 상태 유지`도 켜 두면 연결 작업이 편하다.
3. **ARCore:** Play 스토어에서 [Google Play 서비스(AR)](https://play.google.com/store/apps/details?id=com.google.ar.core)(`com.google.ar.core`)를 설치하거나 업데이트한다. S10 5G는 [ARCore 지원 기기 목록](https://developers.google.com/ar/devices)에 Depth API 지원으로 올라 있다.
4. **녹화 전:** 여유 공간 5 GB 이상, 배터리 충분히(10분 녹화는 발열과 배터리 소모가 크다), 렌즈 청소, 케이스가 카메라를 가리지 않는지 본다.

### 1.3 기기 연결과 앱 설치

데이터 전송이 되는 USB 케이블로 연결한다(충전 전용 케이블은 `adb`에 보이지 않는다). 폰에 "USB 디버깅을 허용하시겠습니까?"가 뜨면 `이 컴퓨터에서 항상 허용`을 체크하고 허용한다.

```powershell
powershell -ExecutionPolicy Bypass -File tools\setup\check-device.ps1            # 연결 상태 확인
powershell -ExecutionPolicy Bypass -File tools\setup\check-device.ps1 -Install   # + 앱 빌드·설치, 카메라 권한
powershell -ExecutionPolicy Bypass -File tools\setup\check-device.ps1 -Launch    # + 앱 실행(개발 모드 홈)
.\gradlew.bat :app:installBench                                                  # 처리 시간 측정·데모용 빌드
adb logcat -s HEARSPACE                                                          # 앱 로그(GL 스레드 구간별 'gl timing' 포함)
```

처리 시간을 재거나 데모할 때는 디버깅을 끈 bench 빌드를 쓴다. 디버그 빌드는 느린 경로 처리 시간의 중앙값이 bench의 2.1~2.6배다. bench는 디버그 서명이라 디버그 빌드 위에 덮어 깔리고 개발 도구도 그대로 쓴다. 노면 분할 모델은 저장소에 없어서, 직접 빌드한 앱은 점자블록·계단 말을 내지 않는다([§4.2](#42-저장소-밖-git-제외)).

<details>
<summary>check-device.ps1이 확인하는 것, 직접 설치</summary>

문제가 있으면 원인별 해결 방법을 출력하고 종료 코드 1로 끝난다.

| 단계 | 확인 | 문제일 때 안내 |
|---|---|---|
| adb | PATH, `ANDROID_HOME`, 기본 SDK 위치에서 `adb.exe`를 찾고 서버 시작 | `setup-windows.ps1` 실행 |
| 연결 | `adb devices -l`에 기기가 나타날 때까지 최대 20초(`-WaitSeconds`) 대기 | 기기 없음: 케이블·USB 디버깅·USB 모드 확인, Windows가 폰 자체를 못 보면 [Samsung USB 드라이버](https://developer.samsung.com/android-usb-driver) · `unauthorized`: 폰의 허용 창 · `offline`: 다시 연결 · 여러 대: `-Serial <시리얼>` |
| 기기 | 모델, Android 버전, SoC | 기준 기기(SM-G977N)가 아니면 경고 |
| ARCore | `com.google.ar.core` 설치 여부와 버전 | 없으면 폰에서 Play 스토어 페이지를 연다 |
| 저장 공간·배터리 | 내부 저장소 여유 공간 5 GB 이상 | 오래된 세션을 PC로 옮긴 뒤 삭제 |
| 앱 | `hearspace.app` 설치 여부·버전, 기기에 쌓인 세션 수 | `-Install` |

`-Install`은 선택된 기기(`ANDROID_SERIAL`)에 `.\gradlew.bat :app:installDebug`를 실행하고 `pm grant`로 카메라 권한을 미리 준다. 직접 할 때는 `adb devices`에 `<시리얼>  device`가 보이는지 확인하고 `.\gradlew.bat :app:installDebug`를 실행한다.

</details>

### 1.4 녹화하기

개발 모드 앱은 **HEARSPACE Dev**다(사용자 모드는 **HEARSPACE**). 첫 실행 때 카메라 권한을 허용하고, 필요하면 ARCore 설치 화면을 거친다. 녹화 화면은 세로 고정이다(녹화마다 센서와 화면 방향의 관계를 같게).

1. 개발 모드 홈 → `녹화`. 같은 홈의 `실시간`은 실시간 안내, `재생`은 녹화의 `arcore.mp4`를 ARCore로 다시 돌리는 재생 모드다.
2. 위쪽 상태가 `추적: TRACKING`이 될 때까지 폰을 천천히 좌우로 움직여 주변을 비춘다. 문제가 있으면 `(INSUFFICIENT_LIGHT)` 같은 사유가 붙는다. 깊이 줄은 `깊이 지원(F1): AUTOMATIC=true RAW=true → AUTOMATIC`이어야 한다.
3. 아래쪽에 장면 ID(`S01`~`S10`, `T01`, [MVP_SPEC 부록 A](MVP_SPEC.md#부록-a-촬영-프로토콜)의 장면 표)와 파지 오프셋 x, y, z(카메라에서 머리까지, 월드 수평 기준 m)를 넣는다. 오프셋은 기준 파지에서 한 번 실측하고, 기본값은 설정 `head.offsetFromCameraM`이다.
4. `녹화 시작`을 누르면 `● REC 00:12 <세션ID>`와 통계가 뜬다. 깊이 fps가 30 가까이면 정상이다. `건너뜀`은 저장이 밀려 파일을 건너뛴 프레임 수다(자세 행은 빠지지 않는다).
5. 촬영(부록 A 공통 조건): 시작 표시에서 2~3초 정지 → 가슴 앞 중앙, 높이 약 1 m로 들고 초속 약 1 m로 보행선을 따라 직진 → 끝에서 정지.
6. `녹화 정지` → "저장 완료: `<세션ID>`"가 뜨면 끝이다. 정지하기 전에 앱을 벗어나면(홈 버튼, 화면 꺼짐) 그때 녹화가 저절로 멈추고 저장된다.
7. `세션 목록`에서 세션별 길이·프레임 수를 보거나 지운다(화면 위에 `adb pull` 명령).

### 1.5 녹화 세션에 담기는 정보

세션 하나는 기기의 `/storage/emulated/0/Android/data/hearspace.app/files/sessions/<세션ID>/` 폴더 하나다. 세션 ID는 녹화 시작 시각과 장면 `<yyyyMMdd_HHmmss>_<장면ID>`다. 형식(v1)의 파일별 내용과 `frames.csv` 열, 기록 규칙은 [`FORMAT.md`](FORMAT.md)에, 형식 코드는 앱과 PC가 같이 쓰는 `core/session/`에 있다. 용량은 약 3.3 MB/s, 10분이면 약 2 GB다(8.5분 녹화가 1.69 GB, 그중 MP4가 1.0 GB).

<details>
<summary>세션 폴더의 예</summary>

```
20260926_050843_S01/        21초 녹화, 합계 64 MB(초기 형식 v0의 예)
├── meta.json        4 KB   기기·ARCore·깊이 지원·카메라 내부 파라미터·파지 오프셋·규약·통계
├── arcore.mp4      42 MB   ARCore Recording API 출력(재생 모드 입력)
├── frames.csv     164 KB   ARCore 프레임마다 1행(622행)
├── device.csv       1 KB   발열·배터리, 1초 간격
├── depth/         8.9 MB   일반 깊이 PNG 619개
├── raw_depth/     3.6 MB   원시 깊이 PNG 233개
├── depth_conf/    2.0 MB   원시 깊이 신뢰도 PNG 233개
└── rgb/           7.2 MB   카메라 이미지 JPEG 208개
```

</details>

### 1.6 녹화 세션을 PC로 가져와 분석하기

가져온 세션은 `data/sessions/<세션ID>/`에 둔다(`data/`는 git 밖, [§3.4](#34-올리면-안-되는-것-gitignore)). 대표 세션 경량본(`arcore.mp4` 제외)은 [`testdata/sessions/`](../testdata/README.md)에 있고, 더하는 법도 거기 있다.

```powershell
powershell -ExecutionPolicy Bypass -File tools\setup\pull-sessions.ps1                       # 기기의 세션 목록
powershell -ExecutionPolicy Bypass -File tools\setup\pull-sessions.ps1 -Latest 1 -Analyze    # 가장 최근 1개를 가져와 기기 사양 확인
powershell -ExecutionPolicy Bypass -File tools\setup\pull-sessions.ps1 -Id 20260926_050843_S01 -Analyze
powershell -ExecutionPolicy Bypass -File tools\setup\pull-sessions.ps1 -All                  # 아직 안 가져온 것 전부
```

분석 스크립트는 [`tools/analysis`](../tools/analysis/README.md)에 있다.

<details>
<summary>pull-sessions.ps1의 동작, 직접 가져오기</summary>

1. 기기의 세션마다 크기·파일 수·정상 종료 여부(`meta.json`에 `stats`가 있는지)·PC에 이미 있는지를 표로 보여 준다.
2. 고른 세션을 임시 폴더 `data/.pull/`에 받는다. 이미 있는 세션은 건너뛴다(`-Force`면 다시 받기). 정상 종료되지 않은 세션은 경고하고 받는다. 이름이 `<yyyyMMdd_HHmmss>_<장면ID>` 형식이 아닌 폴더는 건너뛴다.
3. 기기와 PC의 파일 수가 맞을 때만 `data/sessions/`로 옮긴다. 실패·중단된 사본은 남기지 않고, `-Force`도 새 사본을 확인한 뒤에 옛 사본을 지운다.
4. `-Analyze`면 `spike_check.py`를 실행해 결과를 화면과 `data/sessions/<세션ID>/spike_check.txt`에 남긴다.
5. 기기의 세션은 지우지 않는다. 공간이 필요하면 PC에 받은 것을 확인한 뒤 앱의 `세션 목록`에서 지운다.

직접 할 때:

```powershell
adb pull /storage/emulated/0/Android/data/hearspace.app/files/sessions/<세션ID> data/sessions/
.venv\Scripts\python.exe tools/analysis/spike_check.py data/sessions/<세션ID>
.venv\Scripts\python.exe tools/analysis/spike_check.py data/sessions/<세션ID> --roi 0.1   # 중앙 10% 영역 깊이(벽 거리 촬영용)
```

`spike_check.py`는 첫 녹화 때 기기 사양(F1~F7: 깊이 지원, 자세 규약, 이미지·내부 파라미터, 깊이 해상도, 타임스탬프, 일반·원시 깊이, 저장 처리량·발열)을 확인하려고 만들었다. 판정 없이 측정값만 내고, 결과와 판정은 [`FORMAT.md`](FORMAT.md#스파이크-결과-m1)에 있다.

</details>

### 1.7 기기 없이 개발하기: 평가 GUI(viewer) 사용법

평가 GUI(`viewer/`, Kotlin + Swing)는 git에 있는 정답 세션([`testdata/sessions/`](../testdata/README.md))을 앱과 같은 코드로 다시 돌려, 소리와 영상·위에서 본 그림·타임라인을 같은 시각에 맞춰 보여 준다. 기기와 Android SDK는 필요 없고, 방향을 들으려면 헤드폰을 쓴다.

```powershell
powershell -ExecutionPolicy Bypass -File tools\setup\setup-viewer.ps1   # 확인 + 설치 + 환경 변수 + 검증(한 번)
.\gradlew.bat :viewer:run -Psession=20261003_130815_S01                       # 세션 ID로 바로 열기
.\gradlew.bat :viewer:run -Psession=130815                                    # ID 일부(한 세션에만 맞으면)
.\gradlew.bat :viewer:run                                                     # 창의 [세션 열기] 목록에서 고르기
```

- `setup-viewer.ps1`의 옵션은 `-CheckOnly`(확인만), `-WithPython`(분석용 `.venv`도), `-SkipTest`(마지막 검증 생략)다. 처음 검증은 내려받기로 몇 분 걸린다. 스크립트가 JDK를 설치했거나 `JAVA_HOME`을 새로 정했다면 새 창에서 실행한다(스크립트는 따로 뜬 프로세스라 이 창의 환경 변수를 바꾸지 못한다).
- `-Psession`은 ID, ID 일부, 저장소 기준 상대경로를 받고 `testdata/sessions` → `data/sessions` 순으로 찾는다(같은 ID면 git 쪽). 처음 볼 세션은 README [직접 해 보기](../README.md#직접-해-보기)에 있다.
- 창이 뜨면 바로 재실행하고, 아래 상태 줄에 걸린 시간·세션·장면·정답 수·설정 해시가 나온다.

<img src="images/viewer.png" alt="평가 GUI" width="640">

#### 화면 읽기

| 영역 | 보이는 것 | 색 |
|---|---|---|
| **영상**(왼쪽 위) | 그 시각까지 들어온 마지막 RGB 프레임(약 10 Hz 저장), 깊이 겹침, 추적 물체 상자, 정답 상자, 지금 소리 내는 물체의 대표점 | 상자: 바닥 물체 주황 · 몸 높이 하늘 · 머리 높이 보라 / **정답: 초록 점선** / 대표점: 노란 점 / 깊이: 빨강(가까움) → 파랑(4 m 이상) |
| **위에서 본 그림**(오른쪽 위) | 보행선 좌표(위 = 앞, 오른쪽 = +x, 격자 0.5 m): 걸은 궤적, 점유 복셀, 현재 통로, 추적 물체, 정답 상자, 머리 위치, 음원 방향 선 | 복셀: 회색(밝을수록 높음) / 통로: 흰 반투명 / 음원 선: WARN 주황 · STOP 빨강 굵게 |
| **타임라인**(아래) | 상태 띠, 첫 음원의 거리·방위(점)와 정답 통로 안 가장 가까운 정답의 거리·방위(초록 선), 평가 메모 위치(노란 삼각형), 현재 위치(흰 선) | 상태: 안내 중 초록 · 정보 지연(DEGRADED) 올리브 · 확인 불가(UNKNOWN) 빨강 · 일시정지 회색 |

- 점(추정)이 초록 선(정답)을 따라가면 맞게 안내한 것이다. 점이 없는 구간은 낸 음원이 없다는 뜻이지 장애물이 없다는 뜻이 아니다(상태 띠와 같이 본다).
- 화면은 그 시각까지 나온 값만 보여 준다(앱처럼 미래 프레임을 쓰지 않는다). 정답 상자는 정답 파일(`annotations/obstacles.json`)이 있는 세션에만 나온다.

#### 조작

| 동작 | 방법 |
|---|---|
| 재생 / 멈춤 | `스페이스` 또는 [▶ 재생]. 1배속만 된다(느린 재생은 소리 단서가 바뀐다) |
| 시각 이동 | 타임라인을 클릭하거나 끌기, [⏮ 처음] |
| 깊이 겹침 끄기 | [깊이 겹침] 체크 해제 |
| 다른 세션 | [세션 열기] → 두 번 클릭(목록 밖 세션은 [다른 폴더…]) |

#### 알고리즘을 고칠 때의 흐름

1. `core/`의 Kotlin을 고친다(알고리즘은 core에만, viewer는 화면만).
2. `.\gradlew.bat :core:test`(합성 장면 시험이 합격 기준).
3. GUI를 닫고 다시 실행해 듣는다. [재실행]은 설정만 다시 읽는다.
4. 숫자로 비교하려면 `tools/analysis`의 `sweep.py`·`report.py --group`([사용법](../tools/analysis/README.md)).

<details>
<summary>설정 바꿔 다시 돌리기, 평가 남기기</summary>

**설정 바꿔 다시 돌리기(설정 탭).** 기준 설정(`default.json` + 음향 덮어쓰기 `risk-continuous.override.json`)에 덮어쓸 부분만 JSON으로 적고 [재실행]을 누른다. 보던 시각이 유지돼 같은 장면을 바로 비교한다. 아래는 한 줄씩 따로 쓰는 예이고, 여러 항목은 한 객체에 같이 쓴다.

```json
{ "map": { "voxelSizeM": 0.075 } }
{ "repPoint": { "strategy": "NEAREST" } }
{ "cluster": { "epsM": 0.10 } }
{ "floor": { "tolerancePerM": 0.04 } }
{ "policy": { "maxSources": 3 } }
```

- [기본값({})]은 덮어쓰기를 지운다. 앱 기본은 덮어쓰기를 더 얹은 5겹이라 viewer 기본과 다르다([`AppConfig.kt`](../app/src/main/java/hearspace/app/AppConfig.kt)).
- [변형 이름] + [저장]은 덮어쓰기를 `data/viewer/variants/<이름>.json`에 남기고, [불러오기]로 다시 쓴다.
- 설정 키와 기본값은 `default.json`과 [MVP_SPEC §12](MVP_SPEC.md#12-설정-assetsconfigdefaultjson-실험-패널에서-덮어쓰기) 표에 있다.

**평가 남기기(평가 탭).** 평점 5개(방향 정확성, 거리감, 물체 구분, 위험 인지, 소음·피로. 5 = 편함)와 [메모 추가(현재 시각)] → [평가 저장]. `data/feedback/<세션ID>/<시각>.json`(git 밖)에 실제로 들은 결과의 설정·해시와 함께 남는다

</details>

<details>
<summary>준비 스크립트가 하는 일, 실외 클릭 정답, 등장·소실 효과음, 문제가 생기면</summary>

**준비 스크립트(`setup-viewer.ps1`).** 여러 번 실행해도 된다(있는 것은 건너뜀). 끝에 표가 나오고, 모두 OK면 `viewer 준비 완료`와 실행 명령이 나온다.

| 항목 | 스크립트 동작 |
|---|---|
| Git | 없으면 `winget install Git.Git` |
| JDK 17 이상 | 사용자 `JAVA_HOME` → 시스템 `JAVA_HOME` → Android Studio 내장 JDK(JBR) → `Program Files`의 JDK 순으로 찾고, 없으면 `winget install EclipseAdoptium.Temurin.25.JDK`(이 프로젝트를 빌드해 온 JDK와 같은 25) |
| `JAVA_HOME` | 쓸 수 있는 값이 있으면 그대로 둔다. 없거나 17 미만이면 찾은 JDK로 사용자 범위에 설정(바꾸기 전 `%LOCALAPPDATA%\HEARSPACE\env-backup-<시각>.json`에 백업, 새 터미널부터 적용) |
| 정답 세션·HRTF·기본 설정 | `testdata/sessions`, `app/src/main/assets/hrtf`, `config/default.json`이 있는지(모두 git에 있음) |
| 소리 장치 | 정상 소리 장치가 있는지(헤드폰을 기본 출력으로 두는 것은 직접) |
| Python(`-WithPython`) | uv, Python 3.11, `.venv`, `tools/analysis/requirements.txt`(§1.1과 같은 동작) |
| 검증 | `.\gradlew.bat :viewer:test`: core·viewer를 빌드하고 정답 세션을 재생·렌더해 본다(인터넷 필요) |

- 이 스크립트가 바꾼 `JAVA_HOME`은 백업 파일의 값을 보고 직접 되돌린다(`setup-windows.ps1 -RemoveEnv`는 Android Studio JBR을 가리키는 값만 되돌린다). 설치할 때 winget 패키지·원본 약관(Git, Temurin JDK, uv)에 사용자를 대신해 동의한다. 원하지 않으면 `-CheckOnly`로 확인만 하고 직접 설치한다.
- Android SDK는 필요 없다(`:app`만 SDK가 필요하고, `:core`·`:viewer`는 SDK 없는 PC에서 시험으로 확인했다). Windows가 아니면 JDK 17 이상과 git을 직접 설치하고 `JAVA_HOME`을 정한 뒤 실행 명령으로 넘어간다.

**실외 클릭 정답 만들기(클릭 정답 탭).** 실외 세션은 줄자 상자 대신 영상을 눌러 정답을 만든다([IMPROVE_SPEC §9.5](IMPROVE_SPEC.md)). 누른 화소의 광선을 바닥면(발) 또는 바닥면 + 키(머리 끝)와 만나게 해 세계 좌표를 구한다. 깊이는 쓰지 않는다.

1. 바닥면을 준비한다: `tools/analysis`에서 `mp4_rgb.py <세션>` → `floor_rgb.py <세션>`(영상·자세로 잰 바닥, `floor_rgb.json`). 없으면 탭의 [바닥면 y]에 값을 적거나, 마지막 수단으로 재생의 깊이 바닥을 쓴다(클릭에 `depth`로 표시됨).
2. [새 사람(움직임)](이름·어림 허리 높이·반지름을 먼저 적음) 또는 [새 고정물(점)]·[새 고정물(선)]을 누르고 목록에서 고른다.
3. [클릭 모드]를 켜고 `←`·`→`로 RGB 장을 넘기며 카메라 화면을 누른다. 사람은 발이 다 보이면(약 1.9~3.5 m) [발], 발이 화면 아래로 잘리면 [허리](허리띠·상의 아랫단 가운데처럼 매번 같은 점). 4 m 안에서는 0.3초(3장)마다, 그 밖은 1초마다 누른다. 발이 보이는 2~3 m에서 3장 이상은 같은 장에 발·허리를 둘 다 누르고 [허리 높이 맞추기]를 누른다(허리 높이를 몰라도 발 기준으로 맞춰지고 허리 클릭이 다시 계산된다). 발이 화면 가장자리에 걸리면 클릭을 받지 않는다.
4. 고정물은 땅에 닿은 앞쪽 점을 2~3.5 m에서 몇 번 누른다(여러 거리에서 누르면 흩어짐으로 검증된다). 선 물체는 꼭짓점을 차례로 누른다.
5. 상황 장면이면 [상황]·[정답 행동]을 골라 [고른 물체에 상황 적용]. 보도 걷기는 먼저 재생 결과를 보지 않고 [더한 단계] `blind`로 다 누른 뒤, 기준선 경고를 보며 빠진 것을 `review`로 더한다.
6. 바꿀 때마다 `annotations/events.json`에 저장된다. 채점은 `python event_eval.py <세션> <재생 폴더>`([사용법](../tools/analysis/README.md)).

**등장·소실 효과음.** `.\gradlew.bat :viewer:run -Psession=20261003_130815_S01 -PobjectCues=true`로 켜고, 화면의 **등장·소실 효과음** 체크로 비교해 듣는다. 설정과 WAV·이벤트 CSV 저장은 [안내서](guides/VIEWER_OBJECT_CUES.md)에 있다.

**문제가 생기면**

| 증상 | 확인 |
|---|---|
| 소리가 안 난다 | Windows 기본 출력 장치가 헤드폰인지, 다른 앱이 오디오를 독점하고 있지 않은지 |
| 오른쪽 탭이 화면 밖에 있다 | 창을 최대화한다(창은 화면 작업 영역에 맞춰 열린다) |
| 위에서 본 그림에 "바닥을 잡지 못해 보행선 좌표가 없음" | 그 세션에서 바닥이 한 번도 잡히지 않았다(벽만 찍힌 세션 등) |
| 재실행이 오래 걸린다 | 15초 세션에 약 5초가 정상이다(병목은 core 군집 단계). 처음 한 번은 JVM이 데워지느라 더 걸린다 |
| 위에서 본 그림의 벽이 두껍다 | 모든 높이의 복셀을 겹쳐 그려서다(벽 한 층 5~10 cm가 높이마다 10~20 cm 어긋나 겹치면 20~45 cm). 도구 막대 [복셀 높이]로 통로 높이(설정 `corridor.heightM`까지)나 0.5 m 층만 본다 |
| `SDK location not found` | `:app`을 빌드하려 할 때만 난다. `:core`·`:viewer` 작업만 실행한다 |

</details>

## 2. 개발 안내

### 2.1 작업 전에 읽을 것

1. [`IMPROVE_SPEC.md`](IMPROVE_SPEC.md)의 해당 마일스톤(§13)과 관련 절. 거기 없는 규약은 [`MVP_SPEC.md`](MVP_SPEC.md)
2. [`DECISIONS.md`](DECISIONS.md): 이미 내린 결정을 다시 뒤집지 않도록
3. 에이전트 지침과 모듈별 규칙: Claude는 [`CLAUDE.md`](../CLAUDE.md)·[`.claude/rules/`](../.claude/rules/), Codex는 [`AGENTS.md`](../AGENTS.md)(내용 같음, §2.7)

명세와 코드가 충돌하면 명세를 따른다. 명세가 틀렸다고 보면 구현을 멈추고 팀에 수정을 제안해, 합의되면 명세부터 고친다.

### 2.2 저장소 구조

폴더마다 하는 일과 코드 줄 수는 README [저장소](../README.md#저장소)에 있다.

<details>
<summary>하위 폴더까지</summary>

```
.
├── core/src/main/kotlin/hearspace/core/   types, geometry, frontend, mapping, tracking, guidance, audio, situation, pipeline, replay, truth, session, screen, relay, calibration
├── core/src/test/kotlin/hearspace/core/   합성 장면 시험(synth/), core 순수성 검사 CorePurityTest
├── app/src/main/java/hearspace/app/       ar, runtime, render, ui/dev, ui/user, AppConfig.kt
├── app/src/main/assets/config/            설정: default.json(기본, PC 재생 기준선)과 덮어쓰기 *.override.json. 앱 기본은 5겹(AppConfig.kt)
├── app/src/bench/                          측정·데모용 bench 빌드에만 들어가는 데모 중계 업로더와 설정
├── viewer/src/main/kotlin/hearspace/viewer/ 평가 GUI(§1.7), 데모 중계 서버, 사운드팩, 영상 데모(Kotlin + Swing, core만 의존)
├── tools/analysis/                         Python 분석 스크립트(tools/analysis/README.md)
├── tools/device/                           기기 측정 실행 스크립트와 기기 설정 덮어쓰기
├── tools/measurement/                      가슴 고정·회전 A/B 실측 설정과 실행 스크립트
├── tools/surface/                          노면 분할 모델 학습·변환(모델 파일은 git 밖)
├── tools/demo/, tools/relay/               영상 데모 장면, 데모 중계 실행 스크립트(운영 끝)
├── tools/tts-tests/                        TTS 시험
├── tools/logo/                             앱 로고 원본(편집기 logo-editor.html)과 내보내기 export.py(로고 PNG·앱 스플래시·아이콘 리소스)
├── tools/poster/                           README 포스터·안내 범위·흐름 그림 원본(HTML, 재료 사진 img/)
├── tools/interview/                        사용자 인터뷰 설문 폼 생성 스크립트
├── tools/setup/                            PC 준비(setup-windows: 앱 개발 전체, setup-viewer: 기기 없는 viewer 개발)·기기 확인·세션 가져오기 PowerShell 스크립트(§1), 공통 함수 common.ps1
├── tools/prototypes/<모듈>/                다른 언어 프로토타입 4개(foot_contact, label_cluster, motion_judge, situation), Kotlin core로 이식 전제(§2.8)
├── docs/                                   명세·결정·형식·라이선스·데모, README 그림(images/), 안내서(guides/), 화면 시안(ui/), 지난 기록(records/: 보고서 milestones/·실험 experiments/·검토 문서 milepost/)
├── docs/references/                        과제 제출 문서(PDF). 묶음 폴더별, 번호 목록 README.md. 구현 기준 아님
├── testdata/sessions/                      PC 분석용 대표 녹화 경량본 65개(arcore.mp4 제외, testdata/README.md)
└── data/                                   (git 제외) 녹화 세션, 노면 모델, 재생·실행 결과
```

</details>

### 2.3 코드 작성 규칙

| 규칙 | 내용 |
|---|---|
| core 순수성 | `core`에 Android·ARCore import 금지, 외부 라이브러리 금지(승인 시 예외). `CorePurityTest`가 검사 |
| 안내 로직 위치 | 안내 로직은 `core`에. `app`은 변환·스레드·UI만 |
| 시험 | `core` 시험은 합성 장면으로 작성(MVP_SPEC 부록 B, SC-01~SC-13) |
| 단위 표기 | 이름에 단위 포함: `M`, `Ns`, `Deg`, `Mm` |
| 설정 | 임계값은 설정 파일(`default.json`, 앱 전용 값은 덮어쓰기)에 두고 명세의 설정 표도 같이 고친다(M10까지 MVP_SPEC §12, M11부터 IMPROVE_SPEC) |
| API 확인 | ARCore·Android API는 공식 문서·샘플로 확인. 확인하지 못한 사양은 `// VERIFY:` 주석 |
| 성능 | 로그로 병목을 확인한 뒤에만 최적화 |
| KDoc | 공개 함수에 한 줄 |

### 2.4 기록해야 하는 것

| 상황 | 기록 위치 |
|---|---|
| 설계·버전·방식을 정함 | `docs/DECISIONS.md`에 한 줄: `날짜 · 마일스톤 · 결정 — 이유` |
| 새 의존성·모델·데이터셋·HRTF 파일 | 팀 승인 뒤 추가하고 `docs/LICENSES.md`에 코드·가중치·데이터를 나눠 기록 |
| 세션 형식·스파이크 결과 | `docs/FORMAT.md` |
| 명세 수정 | `docs/IMPROVE_SPEC.md`를 직접 고치고(버전 줄 갱신) `DECISIONS.md`에 이유. `docs/MVP_SPEC.md`는 v0.2.13으로 동결 |
| 다른 언어 프로토타입을 Kotlin으로 이식 | 골든 벡터를 `core/src/test/resources/golden/`에, 이식하며 달라진 점을 `DECISIONS.md`에(§2.8) |
| 에이전트 지침 수정 | `CLAUDE.md`·`.claude/rules/`와 `AGENTS.md`를 같은 커밋에서 고치고 `check-agent-docs.ps1` 통과(§2.7) |

### 2.5 Claude Code 사용 시

[`CLAUDE.md`](../CLAUDE.md)가 항상 적용되고, `.claude/rules/`의 모듈 규칙은 편집하는 파일 경로로 불러온다(`core/**` → `core.md`, `app/**` → `app.md`, frontmatter `paths:`). 커밋 끝에 `Co-Authored-By: Claude ...` 줄이 붙어도 §3.2 형식은 지킨다.

### 2.6 Codex 사용 시

Codex는 `CLAUDE.md`와 `.claude/`를 읽지 않고 루트의 [`AGENTS.md`](../AGENTS.md)를 읽는다. 경로별로 규칙을 불러오지 않아 모듈 규칙은 `AGENTS.md`의 절("core 모듈 규칙", "app 모듈 규칙")로 넣었다. 저장소 루트에서 실행한다. 샌드박스가 네트워크를 막으면 첫 Gradle 실행이 실패하니, 먼저 사람이 `.\gradlew.bat :core:test`로 캐시를 채우거나 네트워크를 허용한다.

### 2.7 에이전트 공통 규칙 (Claude Code · Codex)

두 에이전트는 같은 지침을 서로 다른 파일로 읽는다.

| 지침 | Claude Code | Codex |
|---|---|---|
| 공통(구조·명령·원칙·작업 방식) | `CLAUDE.md`(항상) | `AGENTS.md` 본문 |
| core 전용 | `.claude/rules/core.md`(`core/**`를 다룰 때) | `AGENTS.md` "core 모듈 규칙" 절 |
| app 전용 | `.claude/rules/app.md`(`app/**`를 다룰 때) | `AGENTS.md` "app 모듈 규칙" 절 |
| 새 모듈 전용(예: `tools/`) | `.claude/rules/<모듈>.md`(frontmatter `paths:`) | `AGENTS.md`에 "<모듈> 규칙 (`<경로>/**`를 다룰 때)" 절 추가 |

- 첫 요청에 마일스톤을 밝히고 계획(파일·클래스 목록과 시험 계획)부터 받는다. 한 번에 한 마일스톤이다. 기록과 커밋·PR은 사람과 같다(§2.4, §3).
- **지침을 바꿀 때:** 두 열은 내용이 같아야 한다(한쪽만 바뀌면 두 에이전트가 다른 규칙으로 코드를 쓴다). 같은 커밋에서 양쪽을 고치고 아래 스크립트를 돌린다. 스크립트는 제목·HTML 주석·frontmatter를 빼고 줄 단위로 비교하므로 규칙 문장은 글자까지 같게 쓴다.

```powershell
powershell -ExecutionPolicy Bypass -File tools\setup\check-agent-docs.ps1   # 같으면 "동기화됨", 다르면 한쪽에만 있는 줄 + 종료 코드 1
```

### 2.8 다른 언어로 개발할 때 (Kotlin `core`로 이식 전제)

`core` 알고리즘은 Python 등으로 먼저 만들어 볼 수 있지만 최종 구현은 항상 Kotlin `core`다. 앱은 `core`만 쓰고, 마일스톤 완료([IMPROVE_SPEC §13](IMPROVE_SPEC.md#13-마일스톤))도 Kotlin `core` 시험으로 판정한다.

위치는 `tools/prototypes/<모듈>/`이고 네 모듈(foot_contact, label_cluster, motion_judge, situation)이 있다. 기본 언어는 Python 3.11(§1.1의 `.venv`)이고, 다른 언어도 규칙은 같다. `README.md`에 상태(실험 중 / 이식 중 / 이식 완료 <커밋>)·명세 절·core 파일을 적고, 골든 벡터는 `golden.py`로 만든다. 실행 결과는 `data/`에 둔다.

**이식 절차**

1. 프로토타입 `README.md`의 상태를 "이식 중"으로.
2. 골든 벡터를 `core/src/test/resources/golden/<모듈>/`에.
3. 해당 `core` 패키지에 Kotlin으로 구현(§2.3 규칙).
4. 골든 벡터 시험(프로토타입과 같은 결과)과 합성 장면 시험(부록 B SC-xx, 완료 기준) 통과.
5. 새 파라미터를 `default.json`·`Config.kt`·명세 §12 표에 올리고 `config.override.json`에서 지움.
6. 달라진 점(수치 타입, 반올림, 단순화)을 `docs/DECISIONS.md`에 한 줄.
7. `README.md`를 "이식 완료 `<커밋>`"으로. 코드는 참고용으로 남기고 이후 수정은 Kotlin `core`에서만.

브랜치·커밋은 §3과 같고, 프로토타입과 이식은 같은 마일스톤 접두어를 쓴다(예: `m3/voxel-map-proto`, `m3/voxel-map`).

<details>
<summary>범위, 이식을 쉽게 하는 규칙, 골든 벡터 형식</summary>

| 할 수 있음 | 하지 않음 |
|---|---|
| `core`의 알고리즘(기하, 바닥·복셀 맵, 군집·추적·대표점, 진행 방향·통로·상태 기계, HRTF 합성)을 먼저 만들어 보기 | `app`(ARCore, 스레드, 오디오 출력, UI)을 다른 언어로 만들기 |
| 녹화 세션과 합성 장면으로 결과 확인 | 앱이 다른 언어 코드를 직접 호출하게 만들기(JNI, 임베디드 인터프리터 등) |
| 파라미터를 바꿔 가며 실험 | `tools/analysis/`에 알고리즘 넣기(분석 전용) |

| 항목 | 규칙 | 이유 |
|---|---|---|
| 함수 경계 | 명세 §7의 클래스·함수 단위와 이름을 그대로 따른다. 입력·출력은 명세 §6 데이터 계약(`PoseFrame`, `DepthFrame`, `Obstacle`, `ObstacleSnapshot`, `AudioCmd`, `GuidanceOutput`)과 같은 필드·이름으로 만든다(Python이면 `@dataclass(frozen=True)`) | 이식할 때 구조를 다시 설계하지 않도록 |
| 좌표·단위 | 월드(W, +Y 위)와 카메라(C_cv: +Y 아래, +Z 앞)만 쓴다(명세 §5). 이름에 단위 포함(`distance_m`, `t_capture_ns`, `azimuth_deg`) | Kotlin과 같은 규약 |
| 수치 타입 | 실수는 32비트(`numpy.float32`), 시각은 64비트 정수 ns(`int64`). 깊이는 `uint16` mm | `core`는 `Float`/`Long`/`ShortArray`를 쓴다. 64비트로 개발하면 이식 뒤 결과가 달라진다 |
| 설정 | 수치는 `app/src/main/assets/config/default.json`을 읽어 쓴다. 새 파라미터는 `tools/prototypes/config.override.json`에 두고 기본 설정 위에 덮어쓴다 | 설정의 원본은 하나. `default.json`에 키를 먼저 넣으면 Kotlin 설정 로더가 "모르는 키" 오류를 낸다. 새 키는 이식할 때 `default.json`·`Config.kt`·명세 §12에 함께 올린다 |
| 설계 원칙 | 명세 §2.2를 그대로 지킨다: 과거 값만 쓰기, 정보 나이 만료, 시야 밖 복셀 보존, 무음 ≠ 안전 | 원칙 위반은 이식해도 위반 |
| 라이브러리 | `numpy`까지만 쓴다. `scipy`·`sklearn`·`opencv`처럼 알고리즘 자체를 라이브러리에 맡기는 것은 쓰지 않는다. 꼭 필요하면 Kotlin으로 직접 구현할 수 있는지 먼저 확인하고, 새 의존성은 승인 뒤 `docs/LICENSES.md`에 기록 | `core`는 외부 라이브러리를 쓰지 않는다. 라이브러리에 기댄 알고리즘은 이식 비용이 크다 |
| 벡터화 | `numpy` 벡터 연산은 써도 되지만, 이식할 때 옮길 반복문 구조를 주석으로 적는다 | Kotlin에서는 원시 배열 반복문으로 옮긴다 |
| 반올림·나눗셈 | `np.round`(짝수 쪽으로 반올림)·음수 정수 나눗셈(`//`)은 Kotlin(`roundToInt`는 0.5를 올림, `/`는 0 쪽으로 버림)과 다르다. 복셀 인덱스처럼 경계가 중요한 곳은 `floor`를 명시한다 | 경계값에서 결과가 달라지는 흔한 원인 |
| 난수 | 시드를 고정하고, 결과가 난수 순서에 의존하지 않게 만든다 | 언어마다 난수 생성기가 다르다 |
| 입력 데이터 | 세션은 `docs/FORMAT.md` 형식 그대로 읽는다. 자세는 ARCore 원본이므로 C_cv 변환(명세 §5)은 읽는 쪽에서 한다 | Kotlin `SessionReader`와 같은 처리 |

**골든 벡터.** 프로토타입이 맞다고 확인되면 입력과 기대 출력을 파일로 남겨, Kotlin 이식이 같은 결과를 내는지 시험으로 확인한다.

```
core/src/test/resources/golden/<모듈>/<케이스>.json
{
  "case": "voxel_map_sc02_box",            // 이름. 가능하면 부록 B 합성 장면 ID(SC-xx)를 포함
  "source": "tools/prototypes/mapping @ <커밋>",
  "configOverride": { ... },               // default.json 위에 덮어쓴 값(없으면 {})
  "input": { ... },                        // 명세 §6 데이터 계약 필드 이름 그대로
  "expected": { ... },
  "tolerance": { "abs": 1e-4 }             // float32 기준 허용 오차
}
```

- 위 예시의 `//` 주석은 설명용이다. 실제 파일은 주석 없는 JSON이어야 `core`의 `MiniJson`이 읽는다.
- 큰 배열(깊이 영상 등)은 JSON에 넣지 않고 같은 폴더에 16비트 PNG(세션 형식과 같음, `core/session/Png16`로 읽음)나 리틀 엔디언 float32 `.f32` 파일로 두고 JSON에서 상대 경로로 가리킨다.
- 입력은 가능하면 부록 B 합성 장면에서 만든다. 실제 녹화(`data/`, `testdata/`)는 골든 벡터에 넣지 않는다(§3.4).
- 골든 파일은 생성 스크립트(`golden.py`)로만 만들고 손으로 고치지 않는다.

</details>

## 3. 저장소 관리 규칙 (Git)

### 3.1 브랜치

| 브랜치 | 용도 |
|---|---|
| `main` | 항상 빌드되고 `:core:test`가 통과하는 상태. PR로만 합친다 |
| `m<번호>/<주제>` | 마일스톤 작업. 예: `m2/geometry`, `m3/voxel-map` |
| `fix/<주제>`, `docs/<주제>` | 버그 수정, 문서만 바꾸는 작업 |

한 브랜치에는 한 마일스톤(또는 그 일부)만 담고, push한 뒤 GitHub에서 `main`으로 PR을 연다.

### 3.2 커밋 메시지

```
<마일스톤>: <무엇을 했는지 한 줄>

<필요하면 왜 그렇게 했는지>
```

- 접두어는 마일스톤 번호(`M1`, `G1` 등), 해당 없으면 `docs`·`fix`·`chore`다. 예: `M1: ARCore 세션, 녹화 모드(형식 v0), 개발 모드 홈·녹화·세션 목록`
- 한 커밋에는 한 가지 변경만 담는다. 빌드가 깨지는 중간 상태는 커밋하지 않는다.

### 3.3 Pull Request

- 제목은 커밋 메시지 형식. 본문에는 바꾼 것, 관련 명세 절, 시험 결과(`:core:test`, 기기 확인 여부), DECISIONS에 더한 줄. 지침을 바꿨다면 `check-agent-docs.ps1` 통과(§2.7).
- CI(`.github/workflows/ci.yml`)가 PR과 `main` push마다 Windows에서 지침 짝 검사, `:core:test :viewer:test`, `tools/analysis/test_analysis.py`를 돌린다. 실패하면 병합하지 않는다.
- 다른 팀원 1명 이상이 확인한 뒤 병합 커밋(Merge)으로 합치고, 브랜치는 지운다.

### 3.4 올리면 안 되는 것 (`.gitignore`)

| 대상 | 이유 |
|---|---|
| `data/`(녹화 세션) | 용량이 크고 촬영 장소가 담김(MVP_SPEC §14-6). 대표 세션 경량본만 `testdata/sessions/`에 올린다(`tools\setup\export-testdata.ps1`) |
| `*.jks`, `*.keystore`, `keystore.properties` | 서명 키 |
| `local.properties` | 개인 SDK 경로 |
| `build/`, `.gradle/`, `.kotlin/`, `.venv/`, `.idea/` | 빌드·환경 산출물 |

실수로 올렸다면 바로 팀에 알리고, 키는 폐기한 뒤 새로 만든다(이력에서 지워도 복제본에 남는다).

### 3.5 태그

M1~M11과 M13은 완료 기준 충족과 팀 확인 뒤 `main`에 주석 태그(`m1`~`m11`, `m13`. 예: `git tag -a m1 -m "M1 완료: 녹화 모드, 스파이크 F1~F7"`)를 달았다. 그 뒤로는 PR과 결정 기록으로 남겼고, 저장소 정리까지 병합한 평가본에 `final`을 단다.

## 4. 산출물

### 4.1 저장소 안 (git으로 관리)

명세·결정 기록·세션 형식·라이선스 문서는 README [저장소](../README.md#저장소)의 문서 표에 있다. 그 밖에 설정 기본값(`app/src/main/assets/config/default.json`), 앱용 HRIR 바이너리(`app/src/main/assets/hrtf/`), 합성 장면 시험(`core/src/test/.../synth/`), 비교 보고서(`report.py`의 Markdown 출력)가 있다.

### 4.2 저장소 밖 (git 제외)

| 산출물 | 만드는 법 | 보관 |
|---|---|---|
| 디버그 APK | `.\gradlew.bat :app:assembleDebug` → `app/build/outputs/apk/debug/` | 올리지 않았다(GitHub Release 없음) |
| 녹화 세션 | 앱 녹화 → `adb pull` → `data/sessions/<세션ID>/` | git 밖. 대표 세션 경량본 65개만 `testdata/sessions/` |
| 정답 주석 | `data/sessions/<세션ID>/annotations/obstacles.json` | 세션과 함께 |
| 실행 로그·지표 | `run_log/`, `metrics.json` | 세션과 함께 |
| 시연 영상 | scrcpy 화면 녹화 | git 밖 |
| 노면 분할 모델 | `tools/surface/`로 학습·변환 → `data/models/app/surface.tflite` | git 밖. 학습 데이터(AI Hub)의 배포 조항을 확인하지 못해 올리지 않았다([LICENSES.md](LICENSES.md)). 없으면 앱이 노면 말(점자블록·계단)을 내지 않는다 |

세션 폴더 이름(`<yyyyMMdd_HHmmss>_<장면ID>`)은 바꾸지 않는다. `docs/FORMAT.md`와 보고서가 이 이름으로 세션을 가리킨다.
