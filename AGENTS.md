<!--
  Codex 등 AGENTS.md를 읽는 에이전트용 지침.
  내용은 CLAUDE.md + .claude/rules/core.md + .claude/rules/app.md 와 같다. 한쪽을 바꾸면 다른 쪽도 같이 바꾼다 (docs/DEVELOPMENT.md §2.7).
  Codex는 Git 루트부터 작업 디렉터리까지의 AGENTS.md만 읽으므로, 모듈 규칙도 하위 폴더가 아니라 이 파일에 둔다.
-->
# HEARSPACE — 시각장애인 보행 보조 앱 MVP

구현 기준은 M11부터 `docs/IMPROVE_SPEC.md`(v0.4)이고, 거기 없는 것은 `docs/MVP_SPEC.md`(v0.2.13, M0~M10 기록으로 동결)를 따른다. 작업 전 해당 마일스톤(IMPROVE_SPEC §13)과 관련 절을 읽는다.
명세와 코드가 충돌하면 명세를 따르고, 명세가 틀렸다고 판단되면 멈추고 사용자에게 제안한다.

## 구조
- `core/`: 순수 Kotlin(JVM). 알고리즘 전부. PC에서 테스트
- `app/`: Android 앱. ARCore·오디오·UI
- `viewer/`: 평가 GUI(Kotlin + Swing, JDK 내장만). core만 의존, 알고리즘 두지 않음. 기기·SDK 없이 testdata 정답 세션으로 개발
- `tools/analysis/`: Python. 로그 분석 전용
- `tools/prototypes/<모듈>/`: core 알고리즘 프로토타입(Python). 최종 구현은 Kotlin core로 이식하고 docs/DEVELOPMENT.md §2.8 규칙을 따른다
- `docs/references/`: 과제 제출 문서(PDF, 묶음 폴더별, 번호 목록 `docs/references/README.md`). 구현 참고용이며 명세와 다르면 `docs/MVP_SPEC.md`를 따른다

## 명령 (PowerShell)
- core 테스트: `./gradlew :core:test`
- 앱 설치: `./gradlew :app:installDebug` (처리 시간 측정·데모는 디버깅을 끈 `./gradlew :app:installBench`, M61)
- 평가 GUI: `./gradlew :viewer:run -Psession=<세션ID 또는 그 일부>` (testdata/sessions → data/sessions 순으로 찾음)
- 데모 중계·S10 데모 설정 줄(`:viewer:relay`·`:viewer:relayReplay`, `tools/relay/*.ps1`)은 2026-12-04 최종 데모 때의 기록이다. 중계 서버는 데모 뒤 운영을 끝냈고, 다시 켜려면 열쇠(`data/relay/server.json`)를 새로 만든다(보기 열쇠가 docs/references/final/39 발표자료 QR에 들어 있음)
- 데모 중계 서버: `./gradlew :viewer:relay` (설정 `app/src/bench/assets/relay.json`, 열쇠는 git 밖 `data/relay/server.json`), PC 녹화 재생기: `./gradlew :viewer:relayReplay -Psession=<세션>` (M66)
- 사운드팩(앱이 낼 수 있는 소리를 앱 설정으로 WAV + index.html): `./gradlew :viewer:soundPack` (결과 git 밖 `data/soundpack/<시각>`, M70)
- 영상 데모(M73): 장면 `tools/demo/scenes/`(차 = 공개 영상 재현, 신호 = 녹화 세션) → `./gradlew :viewer:videoDemo [-Pscene=<id>]`(WAV·시간표, 신호는 세션 PC 재생 약 70 s) → `python tools/demo/video_demo.py [--scene <id>] [--check]`(구간마다 MP4, 장면의 말이 끝까지 들리는지·미래 장 검사, 결과 git 밖 `data/videodemo/out`)
- 데모 중계 S10(bench 빌드): 켜기 `powershell -File tools/relay/s10.ps1 -Url http://<PC IP>:8080`, 끄기 `-Off`, 말 소리 만들기·가져오기 `-Clips`, S10을 바꾸면 `-Install`(같은 작업 트리로 bench 설치 + 말 소리 모음 + 중계 서버 다시 띄우기, 모두가 S10과 같은 소리). 업로더 시험 `./gradlew :app:testBenchUnitTest` (M67)
- S10 데모 설정 묶음(애니메이션 0·백그라운드 앱 정리, 4x MSAA·절전·블루투스·위치 끔 확인): 앱 켜기 전 `powershell -File tools/relay/s10.ps1 -Tune`, 되돌리기 `-Untune`, 보기 `-Show`. 온도 구간 비교 `python tools/analysis/heat_bands.py A=<실행> B=<실행> [--plot 그림.png]` (M74)
- 데모 중계 집 앞단(HTTPS): `powershell -File tools/relay/home.ps1` (DuckDNS 갱신 + Caddy, 이름·토큰은 git 밖 `data/relay/ddns.json`, `-Local`은 PC 확인용 http://localhost:8081). S10은 `s10.ps1 -Url https://<이름>.duckdns.org`. 묵힘 분석 `python tools/analysis/relay_hold.py data/relay/runs/<시각> --s10-run <S10 실행 폴더>` (M68)
- 로그: `adb logcat -s HEARSPACE`

## 반드시 지킬 원칙
- 현재 시각 이후의 프레임·자세를 절대 사용하지 않는다 (보간 금지, 과거 값만)
- 스레드 간 전달은 큐가 아니라 최신 값 교체
- 정보 나이가 허용치를 넘으면 음원을 재생하지 않는다
- 무음을 "장애물 없음"으로 안내하거나 기록하지 않는다
- 시야 밖 복셀은 감쇠하지 않는다
- 수치는 하드코딩하지 않고 설정에서 읽는다

## 작업 방식
- 한 번에 한 마일스톤. 시작 전 파일·클래스 목록과 테스트 계획을 먼저 제시
- 새 의존성·모델·데이터셋·HRTF 파일은 사용자 승인 후 추가, `docs/LICENSES.md`에 기록
- 결정 사항은 `docs/DECISIONS.md`에 한 줄씩 기록
- 확인하지 못한 API 사양은 `// VERIFY:` 주석으로 표시하고 보고
- 개발은 M74(2026-12-04 최종 데모)로 끝났다. 남은 일은 문서·저장소 정리다

## core 모듈 규칙 (`core/**`를 다룰 때)
- Android·ARCore import 금지. 외부 라이브러리 추가 금지(승인 시 예외)
- 모든 테스트는 합성 장면(`core/src/test/.../synth/`)으로 작성
- 단위는 이름에 포함: M, Ns, Deg, Mm
- 좌표는 월드(W, +Y 위)와 카메라(C_cv: +Y 아래, +Z 앞)만 다룬다

## app 모듈 규칙 (`app/**`를 다룰 때)
- ARCore API는 공식 문서·샘플로 확인 후 사용. 폐기된 Sceneform 사용 금지
- ARCore 이미지 객체는 획득한 스레드에서 즉시 복사 후 닫는다
- 안내 로직은 core에 두고 app은 변환·스레드·UI만 담당
- GL 스레드에서 무거운 처리를 하지 않는다
