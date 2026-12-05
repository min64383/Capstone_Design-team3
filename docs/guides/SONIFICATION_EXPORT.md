# PC 음향 CSV·WAV·엑셀 비교

기준 main: 231732c426b14f38accc8932970c0eb43fa1eb11. 2026-10-07 거리/높이 분리 매핑 추가(아래 「거리·좌우·높이 매핑」). 이 기능은 PC 관측용이며 음향 정책은 바꾸지 않는다.

## 실행 (저장소 루트 PowerShell)

```powershell
.\gradlew.bat :viewer:exportSonification "-Psession=testdata/sessions/20261003_130815_S01"
```

default.json에 앱의 음향 덮어쓰기 risk-continuous.override.json만 항상 쌓고(앱의 하네스·상황·조합 덮어쓰기는 쌓지 않는다), `-PoverridesFile`은 그 위에 덮어쓴다. 결과는 콘솔에 출력되는
`data/sonification/<세션ID>/<시각-랜덤ID>/`에 저장된다.

지정 경로/설정으로 A/B 실험:

```powershell
.\gradlew.bat :viewer:exportSonification "-Psession=testdata/sessions/20261003_130815_S01" "-Pout=data/sonification/runA"
.\gradlew.bat :viewer:exportSonification "-Psession=testdata/sessions/20261003_130815_S01" "-PoverridesFile=my-continuous.json" "-Pout=data/sonification/runB"
```

기존 출력 폴더는 덮어쓰지 않으므로 새 이름을 사용한다.

## GUI에서 저장

```powershell
.\gradlew.bat :viewer:run "-Psession=testdata/sessions/20261003_130815_S01"
```

설정 탭에 다음을 입력한다(앱 후보 설정과 동일).

```json
{"sonify":{"mode":"RISK_CONTINUOUS","mapping":"DISTANCE_HEIGHT"},"policy":{"maxSources":2,"prioritizeStop":true}}
```

위쪽 `CSV + WAV 저장(재실행)`을 체크하고 재실행한다. 상태줄/터미널에 경로가 표시된다.
이때 저장한 WAV는 GUI가 재생하는 동일 렌더 결과를 동일한 16-bit 방식으로 변환한 것이다.
GUI는 앱 음향 설정으로 시작한다. 기본값 버튼의 `{}`도 같은 음향 덮어쓰기 위에 쌓이므로 RISK_CONTINUOUS다.
오디오 장치 볼륨/드라이버 처리와 PC 스피커의 실제 음압은 WAV에 포함되지 않는다.

## 파일

- sonification.csv: 블록마다, 물체마다 한 행. 물체가 없거나 UNKNOWN이면 NO_SOURCE 한 행.
- audio.wav: 48kHz 기본 설정, 16-bit stereo. 실제 표본률은 설정을 사용.
- default-config.json / overrides.json: 이번 실행의 설정.
- run.txt: 세션 경로, 샘플 수, 시작 시각, 완료 상태. 마지막 status=complete를 확인.
- 실패 시 .partial 파일만 남을 수 있으며 완료 결과로 사용하지 않는다.

## 엑셀 자동 그래프 (Windows 데스크톱 Excel 필요)

```powershell
powershell -NoProfile -File .\tools\analysis\sonification-excel.ps1 -RunDir .\data\sonification\runA
```

sonification.xlsx가 같은 폴더에 생긴다. 물체별 source_<ID> 시트의 P열 오른쪽에
거리/접근속도/TTC/risk/pitch/gain/active·duck·높이(heightDeltaM) 그래프가 있다. source_mix는 전체 출력 RMS/peak.
기존 xlsx는 덮어쓰지 않는다. Excel이 없어도 CSV는 다른 스프레드시트 앱에서 읽을 수 있다.
수동으로는 CSV를 불러와 ID 필터 후 elapsedS를 X축, 관심 열을 Y축으로 분산형 차트를 만든다.

## CSV 의미

| 열 | 의미 |
|---|---|
| elapsedS, frameStart | WAV의 초, 해당 블록 시작 표본 프레임(0부터) |
| tBlockNs | 원래 파이프라인 가상 시각. WAV 시간과 기준점이 다름 |
| state, phase | 안내 상태; COMMAND / RELEASE / NO_SOURCE |
| obstacleId, distanceM, azimuthDeg, band, inCorridor | 렌더링에 사용한 명령. release/무음 때 빈 값 |
| closingMps | 상대 거리 감소 속도. 음수는 멀어짐 |
| ttcS, ttcFinite | 유효 접근 없으면 TTC 빈 칸/false. 0으로 치환하지 말 것 |
| risk, active | 위험도 제어값과 활성 상태. risk는 충돌 확률이 아님 |
| targetPitchHz, pitchHz | 목표 기본주파수 / 블록 끝 평활값 |
| targetGain, gain | duck 포함 목표 진폭 / 블록 끝 평활값. 공간화/마스터/리미터 전 |
| duckGain, ducked | STOP 우선순위 감쇠. 1은 감쇠 없음. TTS duck 아님 |
| outputRms, outputPeak | 최종 양자화된 전체 믹스의 블록 RMS/peak. 물체별 값이 아니며 같은 블록 행에 반복 |
| heightDeltaM, mapping | 대표점 높이 − 머리 높이(m), 사용한 매핑. run.txt에도 mapping이 남는다 |

pitch/gain은 블록 끝 값이므로 elapsedS 이후 한 블록(기본 256/48000=약5.33ms)의 변화가 반영된다.
active=false라도 release/합성곱 꼬리가 남을 수 있다. NO_SOURCE에서도 시스템 알림은 들릴 수 있다.
무음은 장애물 없음/안전을 뜻하지 않는다. PCM RMS는 실제 음압/사용자 체감 음량이 아니다.
객체별 파일은 모든 후보 장애물이 아니라 렌더러가 처리한 음원만 기록한다.
Excel은 TTC 빈 칸과 소스 없는 구간을 빈 값으로 둔다. long ns 열의 정밀도는 Excel에서
손실될 수 있으므로 그래프에는 elapsedS 사용(원본 CSV tBlockNs는 정확).

## 거리·좌우·높이 매핑 (DISTANCE_HEIGHT, 2026-10-07)

앱 음향 덮어쓰기(`risk-continuous.override.json`)가 `sonify.mapping` DISTANCE_HEIGHT를 쓰므로 내보내기와 GUI는 이 매핑으로 돈다. 비교용 예전 연속음은 mapping=LEGACY_RISK로 덮어쓴다.

- 거리: 기존 수평 거리 distanceM을 사용한다. 기본 0.5m 이내 최대 진폭, 3.0m 이상 최소 진폭, 사이 선형 보간. 실제 재생 대상은 기존 WARN/STOP/SILENT 정책으로 먼저 정한다.
- 좌우: 기존 방위각/HRTF. 왼쪽은 왼쪽 귀 쪽, 오른쪽은 오른쪽 귀 쪽. 헤드폰에서 확인.
- 높이: 대표점의 월드 Y - 추정 머리 월드 Y. -1m → 250Hz, 0m → 500Hz, +1m → 1000Hz. 범위 밖은 끝값으로 제한한다.
- 높이는 고도각이 아니므로, 같은 높이의 물체에 수평으로 가까워져도 목표 pitch는 유지된다.
- 물체 전체 키나 상단 높이가 아니라 선택된 대표점의 높이다. 현재 repPoint 전략의 흔들림/물체 ID 변경은 음향에도 반영될 수 있다.
- gain은 생성기 진폭이며 실제 체감 크기나 음압과 같지 않다. HRTF/리미터/주파수 민감도/이어폰이 청취 크기에 영향을 준다.
- 접근속도/TTC/risk는 CSV에 계속 남긴다. 새 매핑에서는 risk로 pitch·gain·배음을 바꾸지 않는다. 기존 활성/해제, 정적 STOP 유지, STOP 우선순위 duck은 유지한다. 따라서 정지 WARN은 onceS 후 꺼질 수 있고, duck 중인 소스는 거리값 외 추가 감쇠가 있다.

CSV에서는 heightDeltaM과 targetPitchHz/pitchHz를 함께 비교한다. 단순 AudioTestActivity/SimpleBeepRenderer 비프 테스트는 별도 경로라 이 매핑 대상이 아니다. Android는 assets를 바꾸면 APK를 다시 빌드/설치해야 반영된다.

### 합성 청취 파일

```powershell
.\gradlew.bat :core:test --tests "hearspace.core.synth.DistanceHeightAudioTest"
```

청취 파일 위치: core/build/test-output/distance-height/

| 파일 | 순서 | 고정 조건 |
|---|---|---|
| 01-distance-far-mid-near.wav | 2.4m → 1.5m → 0.6m | 정면, 머리 높이(500Hz) |
| 02-direction-left-center-right.wav | -60° → 0° → +60° | 거리1.5m, 머리 높이 |
| 03-height-low-mid-high.wav | 머리보다 -1m → 0m → +1m | 거리1.5m, 정면 |

각 구간 약2초 + release 약0.5초. 이 합성 청취 예시에 한해서 onceS=3초로 늘린다.
실제 앱·녹화 재생의 활성 규칙은 바꾸지 않는다. 음원은 위험 경고 없이 단서를 구별하는 개발 비교용이다.

## 검증

```powershell
.\gradlew.bat :viewer:test --tests "hearspace.viewer.SonificationExportTest"
.\gradlew.bat :core:test --tests "hearspace.core.synth.DistanceHeightAudioTest"
```

작성 당시 저장소 Gradle을 쓸 수 없는 환경에서 core/viewer를 직접 컴파일해 위 테스트(내보내기: 기록 ON/OFF PCM 동일, 저장 WAV PCM 동일, 시간 정렬, duck, release, UNKNOWN, 무한 TTC 빈 칸, 덮어쓰기 방지 / 매핑 7개: 거리-진폭 분리, 높이-주파수 분리·범위 제한, 접근속도 분리, 무효/만료 제거, 설정 범위 검증, 좌우 에너지, 합성 WAV 생성)를 돌렸고, 실제 S02 녹화 20261003_130815_S01 실행(1768블록, 452608프레임, 9.429333초, CSV 6864행)을 확인했다. 지금은 두 테스트가 CI(`.github/workflows/ci.yml`의 `:core:test :viewer:test`)에서 돈다. Windows Excel COM 스크립트는 그때 실행하지 않았다.
