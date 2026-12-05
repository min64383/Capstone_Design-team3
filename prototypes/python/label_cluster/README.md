# label_cluster — M56 칸 라벨·라벨 가중 군집 측정

M56 구현 전 점검(A-2~A-4, docs/IMPROVE_SPEC.md §13 M56 행, docs/DECISIONS.md 2026-11-08 M56)을 재생 출력과 정답으로 잰다. 알고리즘(칸 과반 라벨, 같은 라벨 이웃 반경)은 Kotlin `core`
(`VoxelMap`, `Cluster.dbscanXZ`)로 옮기고, 여기서는 그 값을 정하는 측정만 한다(docs/DEVELOPMENT.md §2.8). `motion_judge`의 읽기 함수를 쓴다.

- 상태: **이식 완료** → core `VoxelMap`(`vision.voxelLabels`), `Cluster.dbscanXZ`(`cluster.sameLabelEpsM`). 앱 설정은 `voxelLabels` true, `sameLabelEpsM` 0.3(semantic-combo).
- `label_quality.py`: A-2 칸 라벨 품질과 A-4 ε같은 유도(재생 `-PlabelDump=true`의 `voxel_labels.csv.gz` 필요).
- `split_cause.py`: A-3 — 한 사람이 둘 이상으로 나온 장을 출력 종류(정지·움직이는 track)로 나눈다.
