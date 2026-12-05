# tools/analysis

로그 분석 전용 Python 도구 (MVP_SPEC 부록 C). 앱·core 로직은 여기에 두지 않는다.

| 스크립트 | 마일스톤 | 용도 |
|---|---|---|
| `spike_check.py` | M1 | 녹화 세션 1개로 스파이크 F1~F7 수치 출력 (docs/FORMAT.md) |
| `align.py` | M8 | 보행선 정렬(§10.3) → `align.json` |
| `metrics.py` | M8, M10, M11 | 지표(§10.2) → `metrics.json`. `--run <실행 로그>`면 세션 없이(사용자 모드 T01: 1분마다 UNKNOWN·주기·발열). 정답 v2(`distanceFrom`, `kind`), 단계별 처리 시간(`stage_timing.csv` → `stageMs`), 경고 놓침 사유(`missedWarnReasons`, M12.3), 진단 `headingErrorDeg`·`floorErrorM`(M18) |
| `report.py` | M8, M10 | 여러 `metrics.json` → Markdown 비교표. `--group`이면 장면 × 변형마다 회차 묶음 |
| `sweep.py` | M10, M12.3 | 변형 목록(`sweeps/*.json`) × 세션마다 오프라인 재생 → `metrics.json`. 변형의 `replay`는 재생 인자(정답 대입 `substitute`·`alignFrom`, `{session}` 자리표시) |
| `plots.py` | M8 | 시계열·지연·위에서 본 그림, `--at 초`로 그 시각 RGB와 나란히 |
| `scorecard.py` | M12.2, M12.3 | 안내 성적표: 여러 `metrics.json` → 세션별 항목 판정(합격·경계·불합격·해당 없음)과 조정용·확인용 요약. 항목·목표·세션 구분은 `scorecard.json`. `--compare <항목>`이면 세션 × 변형 표(정답 대입)와 경고 놓침 사유 |
| `worldpts.py` | M12.0 | 프레임별 월드 점(깊이 PNG + 깊이 K + 그 프레임 자세, core 역투영과 같은 규약) |
| `mp4_rgb.py` | M19 | `arcore.mp4`의 매 프레임 밝기(Y 평면) → `<세션>/rgb_mp4/`(JPEG·`index.csv`·`extract.json`). 재생 `-PrgbFrom=mp4`가 읽는다. PyAV 필요 |
| `spill.py` | M19 | 평활 깊이 옆 번짐 거리 실측(원시–평활 같은 시각 장). M19 번짐 띠(채택 안 함)의 근거였다 |
| `error_decomp.py` | M12.0, M20 | 오차 분해(IMPROVE_SPEC §11.1): 면 위치 오차·헛 점·바닥 흔들림·수렴·자세 점프·구간별 옆 벽·회전·루프 닫힘 → `<세션>/error_decomp.json`·`error_decomp_frames.csv`. `--source RAW`면 `_raw`가 붙은 이름(신뢰도 ≥ 30), 앞면은 가장 앞 점 `<대상>_p05`도 |
| `front_diag.py` | M20 | 앞면 오차 진단: `causes <재생 로그>...`는 6° 초과 블록의 대표점 칸 원인 몫(추적 평활·시야 밖·확인 못 함·감쇠 중·지금 앞면 당김), `front <세션>...`은 앞면 오차의 거리·높이·접근 속도별 표 |
| `view_corr.py` | M39 | 시점 간 재현·상관: 원시 깊이에서 헛 칸·표면 칸이 시선각 차·거리비·시간차에 따라 다시 맞는 확률과 표면 화소 오차의 쌍 상관 → json. RV 상수 ρ·β의 근거 |
| `event_eval.py` | M47 | 실외 클릭 정답 채점(IMPROVE_SPEC §9.5): 세계 좌표에서 ① 움직이는 물체 STOP 때 정답 TTC, ② 정지 물체 STOP 누락, ③ 정답 경고 구간 밖 경고 시작(분당, 시각 목록은 주석 `review` 단계용), ④ 진행 방향 5° 넘는 블록(전환·정상), 클릭 검증(정지 물체 여러 거리 흩어짐, 발·머리 끝 차) → `<재생>/event_eval.json`. 세션만 주면 클릭 검증만 |
| `diagnose.py` | C1, M41 | 사용자 수준 실패 진단: 변형(정답 대입 깊이 × 진행 방향 등)마다 걸은 10 m당 오경보 시작(옆 벽·바닥 높이·그 밖, `metrics.distance_guidance`의 `falseAlarmOnsetsBy`), 깜빡임(분당), 거리 오차, STOP 누락과 세션마다 STOP 구간에 들어갔는지(STOP 시험 범위) → `<접두어>_sessions.csv`·`<접두어>_variants.csv` |
| `test_analysis.py` | M8, M12.0 | 합성 오프라인 재생·합성 세션으로 분석 도구 자체 점검(CI가 `:core:test` 뒤에 돌린다, M41) |
| `extract_hrir.py` | M6 | SOFA HRTF → 앱용 수평면 HRIR 바이너리(`assets/hrtf/`) |
| `depth_error.py` | M13.5 | 깊이 오차 모델: 평평한 복도 바닥의 높이 오차를 거리별로 잰다. `--tof`는 O06 ToF 확인 |
| `sonification-excel.ps1` | M13.5 | 재생 폴더의 `sonification.csv` → `sonification.xlsx`(Excel 필요, docs/guides/SONIFICATION_EXPORT.md) |
| `shape_judge.py` | M23 | 군집 모양 판정표: 변형별 실행 로그 → 세션 × 변형 군집 모양(`clusterEval`)과 완료 기준 요약(Markdown) |
| `floor_rgb.py` | M26 | RGB·자세로 잰 바닥: 깊이와 독립된 바닥 높이를 평면 스윕으로 재서 깊이 바닥과의 어긋남을 본다 |
| `scene_eval.py` | M30 | 장면 지표 집계: core `SceneEval`이 재생마다 쓴 `scene_eval.json`을 묶음별로 모은다 |
| `floor_ref.py` | M32 | 정답 정렬용 바닥 기준: 파이프라인의 바닥 추정과 독립된 바닥 높이로 `align.json`을 쓴다 |
| `pixel_error.py` | M33 | 화소 깊이 오차: 측정 − 정답 깊이를 카메라 깊이·입사각·정답 경계까지 거리로 나눠 편향(중앙값)과 σ(1.4826 × MAD) |
| `unmodeled.py` | M33 | 정답 밖 물체 후보: 두 변형 모두에서 1 s 넘게 남는 헛 칸 덩어리 → 후보 시각(RGB로 확인해 정답에 `unmodeled` 상자로 넣는다) |
| `learned_depth.py` | M37 | 학습형 깊이: 카메라 영상 → 상대 역깊이 → 원시 깊이 점에 척도 맞춤. `.venv-learned`(`requirements-learned.txt`) 필요 |
| `extract_sml_state.py` | M37 | VI-Depth SML 체크포인트에서 가중치만 `weights_only`로 꺼내 state_dict로 저장 |
| `motion_stats.py` | M48 | 움직이는 장애물의 값 재기(가속 p95, 측정 흔들림 σ)와 늦음 분해 |
| `m51/eval_circ.py`, `m51/judge_h.py` | M51 | 순환 확인과 H 판정(`m51/run.sh`가 돌린 재생 결과로, 변형 설정은 `m51/ov_*.json`) |
| `label_band.py` | M54 | 평활 깊이·원시 깊이·라벨 영상을 core와 같은 짝짓기로 맞춰 잰다(재생 없음) |
| `occupancy.py` | M55 | 칸 관측 기록(`cell_obs.bin.gz`, core `CellTrace`)으로 점유 규칙을 재생 없이 다시 돌린다 |
| `relay_impact.py` | M67 | 데모 중계(운영 종료) 업로더가 S10 안내에 주는 영향 |
| `relay_hold.py` | M68 | 데모 중계(운영 종료) 묵힘(`holdMs`) 정하기 |
| `m69/m69_judge.py`, `m69/m69_repeat.py` | M69 | 점자블록 말 판정(정답 `m69/m69_truth.json` vs 재생 `speech.csv`)과 같은 녹화 반복 실행의 말 일치 |
| `m71/m71_signals.py` | M71 | 신호등 말 판정(재생 `speech.csv` vs 세션 정답 `annotations/signals.json`) |
| `heat_bands.py` | M74 | S10 실행 기록을 배터리 온도 구간으로 묶어 설정 A/B 비교 |

`spaces.json`(M31, M47)은 스크립트가 아니라 녹화 공간과 역할(조정용 T·확인용 H) 규칙이다. 확인용 세션은 판정 마일스톤 전에 재생·viewer·지표를 돌리지 않는다.

환경 (PowerShell, 저장소 루트, Python 3.11):

```powershell
uv venv --python 3.11 .venv
uv pip install --python .venv\Scripts\python.exe -r tools/analysis/requirements.txt
.venv\Scripts\python.exe tools/analysis/spike_check.py data/sessions/<세션ID>
```

아래 흐름은 M8~M21과 M41(C1 진단)까지만 적었다. 그 뒤 분석은 위 표의 스크립트 설명과 `docs/DECISIONS.md`의 해당 마일스톤 줄에 있다.

M8 흐름 (정답 `annotations/obstacles.json` 형식은 docs/FORMAT.md):

```powershell
./gradlew :core:replay -Psession=data/sessions/<세션ID>      # → core/build/replay/<세션ID>/default/
cd tools/analysis
..\..\.venv\Scripts\python.exe metrics.py ../../data/sessions/<세션ID> ../../core/build/replay/<세션ID>/default
..\..\.venv\Scripts\python.exe plots.py   ../../data/sessions/<세션ID> ../../core/build/replay/<세션ID>/default --at 4 7.5
..\..\.venv\Scripts\python.exe report.py  ../../core/build/replay/*/default
..\..\gradlew.bat -p ..\.. :core:test; ..\..\.venv\Scripts\python.exe test_analysis.py   # 자체 점검
```

M10 흐름 (비교 실험, 지속 동작):

```powershell
cd tools/analysis
# 변형 × 세션 → ../../data/sweeps/m10/<변형>/<세션ID>/metrics.json (있는 조합은 건너뜀)
..\..\.venv\Scripts\python.exe sweep.py sweeps/m10.json ../../data/sweeps/m10 ../../data/sessions/<세션ID> ...
..\..\.venv\Scripts\python.exe report.py --group ../../data/sweeps/m10/*/*     # 장면 × 변형 비교표
# 사용자 모드 실행 로그(세션 없음): 1분마다 UNKNOWN 비율·느린 경로 주기·스냅샷 나이·발열
..\..\.venv\Scripts\python.exe metrics.py --run ../../data/runs/<시각>
```

장면 ID는 정답 파일의 `"scene"`이 우선이다(폴더 이름의 장면 ID가 틀린 녹화).

M12.2 흐름 (안내 성적표, IMPROVE_SPEC §9.2):

```powershell
cd tools/analysis
..\..\.venv\Scripts\python.exe sweep.py sweeps/m13_defaults.json ../../data/sweeps/m13_defaults ../../data/sessions/<세션ID> ...   # 재생·지표
..\..\.venv\Scripts\python.exe scorecard.py ../../data/sweeps/m13_defaults/default/*   # 판정표(Markdown)
```

M12.3 흐름 (원인 분해: 정답 대입 재생, IMPROVE_SPEC §9.2). 대입 변형은 기준 재생(`m13_defaults/default`)의 `align.json`을 쓴다:

```powershell
cd tools/analysis
..\..\.venv\Scripts\python.exe sweep.py sweeps/m12_3_substitution.json ../../data/sweeps/m12_3 ../../data/sessions/<세션ID> ...
..\..\.venv\Scripts\python.exe scorecard.py --compare direction,missedWarn,outsideCorridor ../../data/sweeps/m12_3/B/* ../../data/sweeps/m12_3/D/* ...
```

M18 흐름 (바닥 규칙·진행 방향 창 비교, 변형 8개). B 밖의 변형은 `alignFrom`만 주어 기준 정렬을 같이 쓴다(대입 없음):

```powershell
cd tools/analysis
..\..\.venv\Scripts\python.exe sweep.py sweeps/m18_floor_heading.json ../../data/sweeps/m18 ../../data/sessions/<세션ID> ...
..\..\.venv\Scripts\python.exe scorecard.py --compare missedWarn,outsideCorridor,direction,missedStop ../../data/sweeps/m18/B/* ../../data/sweeps/m18/F/* ...
```

M19 흐름 (MP4 매 프레임 RGB로 RGB 안내 보정 비교, 변형 5개). RGB를 먼저 꺼낸다:

```powershell
cd tools/analysis
..\..\.venv\Scripts\python.exe mp4_rgb.py ../../data/sessions/<세션ID> ...
..\..\.venv\Scripts\python.exe spill.py ../../data/sessions/<조정용 세션ID> ...     # 번짐 거리 p50·p90
..\..\.venv\Scripts\python.exe sweep.py sweeps/m19_depth.json ../../data/sweeps/m19 ../../data/sessions/<세션ID> ...
```

M20 흐름 (앞면 오차 진단: 대표점 칸 원인 몫, 평활·원시 앞면 오차):

```powershell
cd tools/analysis
..\..\.venv\Scripts\python.exe sweep.py sweeps/m20_front.json ../../data/sweeps/m20 ../../data/sessions/<세션ID> ...
..\..\.venv\Scripts\python.exe front_diag.py causes ../../data/sweeps/m20/F1W/*
..\..\.venv\Scripts\python.exe error_decomp.py ../../data/sessions/<세션ID> ...; ..\..\.venv\Scripts\python.exe error_decomp.py --source RAW ../../data/sessions/<세션ID> ...
..\..\.venv\Scripts\python.exe front_diag.py front ../../data/sessions/<세션ID> ...
```

M21 강건한 대표점 방향(F1W·BN = `CORRIDOR_BAND`):

```
cd tools/analysis
..\..\.venv\Scripts\python.exe sweep.py sweeps/m21_rep.json ../../data/sweeps/m21 ../../data/sessions/<세션ID> ...
..\..\.venv\Scripts\python.exe scorecard.py --compare direction,firstWarn,firstStop,falseAlarm ../../data/sweeps/m21/F1W/* ../../data/sweeps/m21/BN/*
..\..\.venv\Scripts\python.exe front_diag.py causes ../../data/sweeps/m21/BN/*
```

C1 진단 흐름 (M41, 정답 대입 변형을 나란히 놓고 어느 단계가 사용자에게 보이는 실패를 만드는지). 변형마다 `<폴더>/<세션ID>/`로 재생한다
(대입 재생은 기준 정렬을 같이 쓴다). 재생이 없는 (변형, 세션)은 알리고 빼고, 끝나지 않은 재생(`replay_done` 없음)은 멈춘다:

```powershell
./gradlew -q :core:replay -Psession=data/sessions/<세션ID> -Pout=data/sweeps/c1/DH/<세션ID> -PslowMs=10 -Psubstitute=depth,heading -PalignFrom=data/sweeps/m32/align_ref/<세션ID>/align.json
cd tools/analysis
..\..\.venv\Scripts\python.exe diagnose.py ../../data/sweeps/c1/diag B=<기준 재생 폴더> BH=../../data/sweeps/c1/BH DH=../../data/sweeps/c1/DH --sessions ../../data/sessions/<세션ID> ...
```

M12.0 흐름 (오차 분해, 지도 없이 세션만 읽음. `--runs`는 선택: core 바닥 추정 흔들림도 적는다):

```powershell
./gradlew :core:replay -Psession=data/sessions/<세션ID>      # 선택(core 바닥 비교용)
cd tools/analysis
..\..\.venv\Scripts\python.exe error_decomp.py --runs ../../core/build/replay ../../data/sessions/<세션ID> ...   # 요약 표 출력
```
