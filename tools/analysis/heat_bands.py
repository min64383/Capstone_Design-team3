"""S10 실행 기록을 배터리 온도 구간으로 묶어 설정 A/B를 견준다(M74).

python tools/analysis/heat_bands.py A=<실행 폴더> B=<실행 폴더> A=... B=... [--plot 그림.png]
python tools/analysis/heat_bands.py --selftest

실행 폴더는 기기의 runs/<시각>을 가져온 것(guidance.csv, slow_path.csv, input_timing.csv, device.csv).
같은 이름표의 실행은 합쳐서 센다. 구간은 배터리 온도의 정수 °C(예: 32 = 32.0~32.9 °C).

값의 정의(모두 안내가 처음 NORMAL이 된 뒤부터):
  정보 나이  = 오디오 블록 시각 − 그때까지 끝난 마지막 느린 경로 결과의 촬영 시각(앱 상태 규칙이 보는 값과 같은 정의)
  ARCore 전달 = 깊이 영상을 앱이 받은 시각 − 깊이 영상 시각(input_timing, DEPTH·PUBLISHED)
  앱 처리    = 느린 경로 끝 − 시작(slow_path)
  확인 불가  = 오디오 블록 중 상태 UNKNOWN의 몫(짧은 끊김의 대기음 구간 포함)
온도는 그 시각 직전의 device.csv 줄 값이다.
"""
import bisect
import csv
import os
import sys
from collections import defaultdict
from statistics import median


def _rows(run, name):
    with open(os.path.join(run, name), newline='') as f:
        return list(csv.DictReader(f))


def load(run):
    """실행 하나 → (시작 ns, 블록 [(t, 나이 ms, unknown)], 전달 [(t, ms)], 처리 [(t, ms)], 온도 [(t, °C)])."""
    dev = sorted((int(r['tNs']), float(r['batteryTempC'])) for r in _rows(run, 'device.csv') if r['batteryTempC'])
    sp = sorted((int(r['tDoneNs']), int(r['tCaptureNs']), int(r['tStartNs'])) for r in _rows(run, 'slow_path.csv'))
    done = [d for d, _, _ in sp]
    blocks = {}
    for r in _rows(run, 'guidance.csv'):
        blocks.setdefault(int(r['tBlockNs']), r['state'])  # 한 블록에 음원 여러 줄
    ts = sorted(blocks)
    start = next((t for t in ts if blocks[t] == 'NORMAL'), None)
    if start is None:
        raise ValueError(f'{run}: guidance never NORMAL')
    out_blocks = []
    for t in ts:
        if t < start:
            continue
        i = bisect.bisect_right(done, t) - 1
        if i < 0:
            continue
        out_blocks.append((t, (t - sp[i][1]) / 1e6, blocks[t] == 'UNKNOWN'))
    arcore = [(int(r['appNs']), (int(r['appNs']) - int(r['imageTNs'])) / 1e6) for r in _rows(run, 'input_timing.csv')
              if r['kind'] == 'DEPTH' and r['result'] == 'PUBLISHED' and r['imageTNs'] and int(r['appNs']) >= start]
    proc = [(c, (d - s) / 1e6) for d, c, s in sp if c >= start]
    return start, out_blocks, arcore, proc, dev


def temp_at(dev, t):
    i = bisect.bisect_right(dev, (t, float('inf'))) - 1
    return dev[max(i, 0)][1]


def summarize(runs):
    """runs: [(이름표, 폴더)] → (구간 표 {이름표: {구간: 값}}, 실행별 요약 [dict])."""
    bands = defaultdict(lambda: defaultdict(lambda: {'age': [], 'unk': [], 'arcore': [], 'proc': []}))
    per_run = []
    for label, run in runs:
        start, blocks, arcore, proc, dev = load(run)
        b = bands[label]
        for t, age, unk in blocks:
            k = int(temp_at(dev, t) // 1)
            b[k]['age'].append(age)
            b[k]['unk'].append(unk)
        for t, ms in arcore:
            b[int(temp_at(dev, t) // 1)]['arcore'].append(ms)
        for t, ms in proc:
            b[int(temp_at(dev, t) // 1)]['proc'].append(ms)
        after = [(t, c) for t, c in dev if t >= start]
        t0c = temp_at(dev, start)

        def reach(c):
            return next(((t - start) / 1e9 for t, x in after if x >= c), None)

        end_t = blocks[-1][0] if blocks else start
        per_run.append({'label': label, 'run': os.path.basename(os.path.normpath(run)), 'durS': (end_t - start) / 1e9,
                        'startC': t0c, 'endC': temp_at(dev, end_t), 'to33S': reach(33.0), 'to35S': reach(35.0),
                        'unknownPct': 100 * sum(u for _, _, u in blocks) / max(len(blocks), 1),
                        'curve': [((t - start) / 1e9, c) for t, c in after if t <= end_t]})
    return bands, per_run


def table(bands):
    labels = sorted(bands)
    keys = sorted({k for b in bands.values() for k in b})
    lines = ['온도 °C | ' + ' | '.join(f'{lb} 나이 p50·p90 / 전달 / 처리 / 확인불가 / 블록 수' for lb in labels)]
    for k in keys:
        cells = []
        for lb in labels:
            v = bands[lb].get(k)
            if not v or not v['age']:
                cells.append('-')
                continue
            a = sorted(v['age'])
            p90 = a[min(len(a) - 1, int(0.9 * len(a)))]
            arc = f"{median(v['arcore']):.0f}" if v['arcore'] else '-'
            pr = f"{median(v['proc']):.0f}" if v['proc'] else '-'
            cells.append(f"{median(a):.0f}·{p90:.0f} / {arc} / {pr} / {100 * sum(v['unk']) / len(v['unk']):.1f}% / {len(a)}")
        lines.append(f'{k} | ' + ' | '.join(cells))
    return '\n'.join(lines)


def plot(per_run, path):
    import matplotlib
    matplotlib.use('Agg')
    import matplotlib.pyplot as plt
    fig, ax = plt.subplots(figsize=(7, 3.2))
    for r in per_run:
        xs = [x / 60 for x, _ in r['curve']]
        ys = [y for _, y in r['curve']]
        ax.plot(xs, ys, '-' if r['label'] == 'A' else '--', color='k' if r['label'] == 'A' else '0.45', lw=1.3, label=f"{r['label']} {r['run']}")
    ax.set_xlabel('min')
    ax.set_ylabel('battery °C')
    ax.grid(color='0.88', lw=0.5)
    ax.legend(fontsize=7)
    fig.tight_layout()
    fig.savefig(path, dpi=150)


def selftest():
    import tempfile
    d = tempfile.mkdtemp()
    s = 1_000_000_000
    with open(os.path.join(d, 'device.csv'), 'w') as f:
        f.write('tNs,thermalStatus,batteryPct,audioOutputLatencyMs,batteryTempC,thermalHeadroom,heapMb\n')
        f.write(f'{0},0,90,,30.5,0.5,1\n{10 * s},0,90,,33.2,0.6,1\n{20 * s},1,90,,35.0,0.7,1\n')
    with open(os.path.join(d, 'slow_path.csv'), 'w') as f:
        f.write('tCaptureNs,tStartNs,tDoneNs,nPoints,nVoxels,nObstacles,floorY,mapHealth\n')
        for k in range(30):  # 1 s마다, 촬영 → 0.2 s 뒤 시작 → 0.05 s 뒤 끝
            c = k * s
            f.write(f'{c},{c + s // 5},{c + s // 4},1,1,0,0,OK\n')
    with open(os.path.join(d, 'guidance.csv'), 'w') as f:
        f.write('tBlockNs,poseTNs,snapshotTNs,state,obstacleId,azimuthDeg,distanceM,band,sound,infoAgeMs,headingDeg\n')
        for k in range(1, 30):  # 블록은 촬영 0.5 s 뒤 → 나이 = 0.5 s
            f.write(f'{k * s + s // 2},0,,{"UNKNOWN" if k >= 25 else "NORMAL"},,,,,,,\n')
    with open(os.path.join(d, 'input_timing.csv'), 'w') as f:
        f.write('frameTNs,appNs,kind,imageTNs,copyNs,result,tracking\n')
        for k in range(1, 30):
            f.write(f'{k * s},{k * s + s // 10},DEPTH,{k * s},0,PUBLISHED,TRACKING\n')
    bands, runs = summarize([('A', d)])
    b = bands['A']
    assert sorted(b) == [30, 33, 35], sorted(b)
    assert all(abs(x - 500) < 1e-6 for v in b.values() for x in v['age'])
    assert median(b[33]['arcore']) == 100 and median(b[33]['proc']) == 50
    assert sum(b[35]['unk']) == 5 and not any(b[30]['unk'])  # 25~29 s가 UNKNOWN, 모두 35 °C 구간
    r = runs[0]
    assert r['to33S'] == 10 - 1.5 and r['to35S'] == 20 - 1.5, r  # 시작 = 첫 NORMAL 블록 1.5 s
    print('selftest ok')


if __name__ == '__main__':
    args = sys.argv[1:]
    if args == ['--selftest']:
        selftest()
        sys.exit(0)
    plot_path = None
    if '--plot' in args:
        i = args.index('--plot')
        plot_path = args[i + 1]
        del args[i:i + 2]
    runs = [tuple(a.split('=', 1)) for a in args]
    if not runs or any(len(r) != 2 for r in runs):
        sys.exit(__doc__)
    bands, per_run = summarize(runs)
    for r in per_run:
        t33 = f"{r['to33S']:.0f}" if r['to33S'] is not None else '-'
        t35 = f"{r['to35S']:.0f}" if r['to35S'] is not None else '-'
        print(f"{r['label']} {r['run']}: {r['durS']:.0f} s, {r['startC']:.1f} → {r['endC']:.1f} °C, 33 °C {t33} s, 35 °C {t35} s, 확인 불가 {r['unknownPct']:.1f}%")
    print()
    print(table(bands))
    if plot_path:
        plot(per_run, plot_path)
