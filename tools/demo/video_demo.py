"""M73 동영상 데모: 원본 영상 그림 그대로 + 앱 소리(WAV) → 발표용 MP4(H.264 + AAC), 확인용으로 상자·거리·말을 겹친 영상.

    python tools/demo/video_demo.py [--scene <id>] [--check]

먼저 `./gradlew :viewer:videoDemo`가 videodemo.json outDir(data/videodemo/out)에 <장면>.wav·.json을 쓴다.
- 재현 장면(차): 원본 영상은 장면 파일 source.file에서 data/videodemo/src/<id>.mp4로 한 번 받는다(Pexels License, git 밖).
- 녹화 세션 장면(신호, `session` 키): 세션의 arcore.mp4를 세로로 세워(폰이 본 방향). 시각 T에는 앱이 T까지 받은 마지막 카메라 장
  (frames.csv sysElapsedNs)을 보인다(짝짓기는 mp4_rgb, render_demo.py와 같은 규칙). 미래 장을 쓰지 않았는지 장마다 센다.
구간(`segments`, 없으면 `clip`)마다 MP4 하나: 하나면 <id>.mp4, 여럿이면 <id>-1.mp4 …(M73 설계 3.3절).
장면 파일 `speech`의 말마다 어느 구간에서 처음부터 끝까지 들리는지, 구간 경계에 잘린 말이 있는지 세고, 못 채우면 끝 코드 1.
--check면 <id>_check.mp4에 손으로 적은 상자(열쇠 사이 직선), core가 낸 거리·구간, 말을 겹친다(소리 같음).
"""
from __future__ import annotations

import argparse
import bisect
import csv
import hashlib
import json
import sys
import urllib.request
import wave
from fractions import Fraction
from pathlib import Path

import av  # 분석 도구 의존성(docs/LICENSES.md, M19)
import numpy as np
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[2]
DEMO = ROOT / "tools" / "demo"
FONT = "C:/Windows/Fonts/malgunbd.ttf"
sys.path.insert(0, str(ROOT / "tools" / "analysis"))
import mp4_rgb  # noqa: E402  MP4 장 ↔ frames.csv 짝짓기(M19)


def settings() -> tuple[dict, Path]:
    s = json.loads((DEMO / "videodemo.json").read_text(encoding="utf-8"))
    out = Path(s["outDir"])
    return s["encode"], out if out.is_absolute() else ROOT / out


def source(scene: dict) -> Path:
    src = ROOT / "data" / "videodemo" / "src" / f"{scene['id']}.mp4"
    if not src.is_file():
        src.parent.mkdir(parents=True, exist_ok=True)
        req = urllib.request.Request(scene["source"]["file"], headers={"User-Agent": "Mozilla/5.0"})
        with urllib.request.urlopen(req, timeout=60) as r:
            src.write_bytes(r.read())
    return src


def box_at(keys: list, t: float):
    """열쇠 장 사이 직선(core VideoSceneRunner.truthAt과 같은 이음). 범위 밖이면 None."""
    if not keys or t < keys[0][0] or t > keys[-1][0]:
        return None
    j = max(i for i, k in enumerate(keys) if k[0] <= t)
    a, b = keys[j], keys[min(j + 1, len(keys) - 1)]
    w = (t - a[0]) / (b[0] - a[0]) if b[0] > a[0] else 0.0
    return [a[i] + (b[i] - a[i]) * w for i in range(1, 5)], (a[5] if len(a) > 5 else "H")


def clip_seconds() -> dict[str, float]:
    """말 소리 모음(S10 TTS, relay.json clipDir)의 문장별 길이(s). 파일 이름 = 문장 UTF-8의 SHA-1."""
    rel = json.loads((ROOT / "app" / "src" / "bench" / "assets" / "relay.json").read_text(encoding="utf-8"))["clipDir"]
    d = Path(rel) if Path(rel).is_absolute() else ROOT / rel
    out = {}
    for f in d.glob("*.wav"):
        with wave.open(str(f)) as w:
            out[f.stem] = w.getnframes() / w.getframerate()
    return out


def segments(scene: dict) -> list[tuple[str, float, float]]:
    """(파일 이름, 시작 s, 끝 s). 시각은 장면 시각: 재현 장면은 원본 영상, 세션 장면은 첫 블록(WAV 0 s)부터."""
    seg = scene.get("segments") or [[scene["clip"]["startS"], scene["clip"]["endS"]]]
    if len(seg) == 1:
        return [(scene["id"], *seg[0])]
    return [(f"{scene['id']}-{i + 1}", a, b) for i, (a, b) in enumerate(seg)]


def speech_check(scene: dict, timeline: dict, wav0: float, clips: dict[str, float]) -> bool:
    """설계 3.3절: speech의 말마다 끝까지 들리는 구간이 있는가, 구간 경계에 잘린 말이 없는가. 결과를 찍고 통과 여부를 돌려준다."""
    segs = [(name, a - wav0, b - wav0) for name, a, b in segments(scene)]
    said = timeline["speech"]  # [시작 s, 끝 s, 문장, 우선순위], WAV 시각

    def full(u) -> bool:  # 다음 말에 끊기지 않음(끝 = 시작 + 말 소리 길이, 시간표는 ms 반올림)
        n = clips.get(hashlib.sha1(u[2].encode("utf-8")).hexdigest())
        return n is not None and abs((u[1] - u[0]) - n) < 0.002

    ok = True
    for text in scene.get("speech", []):
        hits = [(name, u) for name, a, b in segs for u in said if u[2] == text and full(u) and a <= u[0] and u[1] <= b]
        if hits:
            name, u = hits[0]
            print(f"  말 전부: '{text}' {name} {u[0]:.2f}–{u[1]:.2f} s 끝까지")
        else:
            ok = False
            near = [f"{u[0]:.2f}–{u[1]:.2f}{'' if full(u) else '(끊김)'}" for u in said if u[2] == text]
            print(f"  말 전부: '{text}' 끝까지 들리는 구간 없음 (이 말의 시각: {', '.join(near) or '없음'})")
    for name, a, b in segs:
        inside = [u for u in said if u[0] < b and u[1] > a]
        cut = [u for u in inside if u[0] < a or u[1] > b]
        ok = ok and not cut
        print(f"  {name}: {a + wav0:.2f}–{b + wav0:.2f} s, 말 {len(inside)}개"
              + "".join(f"\n    {u[0] + wav0:6.2f}–{u[1] + wav0:6.2f} s  {u[2]}{'' if full(u) else ' (다음 말에 끊김)'}" for u in inside)
              + (f"\n    구간 경계에 잘린 말 {len(cut)}개" if cut else ""))
    return ok


def session_frames(session: Path, size: tuple[int, int]):
    """세션 arcore.mp4의 [size] 영상 트랙을 디코딩 순서대로: (앱이 받은 시각 sysElapsedNs, PyAV 장). 짝 없는 장은 건너뜀."""
    data = (session / "arcore.mp4").read_bytes()
    tr = mp4_rgb.tracks(data)
    vi = next(i for i, t in enumerate(tr) if t["handler"] == "vide" and (t["width"], t["height"]) == size)
    mp4_ns = [mp4_rgb.frame_time_ns(x) for x in tr[vi + 1]["samples"]]
    del data
    with open(session / "frames.csv", encoding="utf-8") as f:
        rows = sorted(csv.DictReader(f), key=lambda r: int(r["tNs"]))
    by_sample = {k: int(rows[j]["sysElapsedNs"]) for j, (k, _) in mp4_rgb.match(mp4_ns, [int(r["tNs"]) for r in rows]).items()}
    with av.open(str(session / "arcore.mp4")) as c:
        for k, fr in enumerate(c.decode(c.streams[vi])):
            if k in by_sample:
                yield by_sample[k], fr


def render(scene: dict, enc: dict, out_dir: Path, check: bool) -> bool:
    sid = scene["id"]
    timeline = json.loads((out_dir / f"{sid}.json").read_text(encoding="utf-8"))
    with wave.open(str(out_dir / f"{sid}.wav")) as w:
        rate = w.getframerate()
        pcm = np.frombuffer(w.readframes(w.getnframes()), dtype="<i2").reshape(-1, 2)
    wav0 = scene["clip"]["startS"] if "clip" in scene else 0.0  # WAV 0 s의 장면 시각
    ok = speech_check(scene, timeline, wav0, clip_seconds())
    font = ImageFont.truetype(FONT, 30)
    small = ImageFont.truetype(FONT, 24)
    truth = timeline.get("truth", [])
    tt = [r[0] for r in truth]
    session = None
    if "session" in scene:
        session = next(p for base in ("testdata/sessions", "data/sessions") for p in [ROOT / base / scene["session"]] if p.is_dir())
        cam = json.loads((session / "meta.json").read_text(encoding="utf-8"))["camera"]
        # 폰 기본 방향(displayRotationDeg 0 = 세로)에서 카메라 장은 가로로 저장된다: 시계 방향 90°로 세워 폰이 본 그대로(render_demo.py와 같음)
        if cam.get("displayRotationDeg", 0) != 0:
            raise SystemExit(f"{sid}: displayRotationDeg {cam['displayRotationDeg']} not handled")
        size = (cam["imageIntrinsics"]["width"], cam["imageIntrinsics"]["height"])
    for name, t0, t1 in segments(scene):
        dst = out_dir / (f"{name}_check.mp4" if check else f"{name}.mp4")
        late = 0
        with av.open(str(dst), "w", options={"movflags": "+faststart"}) as oc:
            if session is None:
                inp = av.open(str(source(scene)))
                vin = inp.streams.video[0]
                W, H, fps = vin.codec_context.width, vin.codec_context.height, vin.average_rate
                # 원본 장의 시각이 곧 T(장면 시각)
                frames = ((float(f.pts * vin.time_base), f) for f in inp.decode(vin))
            else:
                inp = None
                W, H, fps = size[1], size[0], Fraction(enc["sessionFps"])  # 세운 크기
                frames = None
            k = min(1.0, enc["maxLongSide"] / max(W, H))
            ow, oh = int(W * k) // 2 * 2, int(H * k) // 2 * 2
            vs = oc.add_stream("libx264", rate=fps, options={"crf": str(enc["crf"]), "preset": "medium"})
            vs.width, vs.height, vs.pix_fmt = ow, oh, "yuv420p"
            vs.time_base = 1 / Fraction(fps)
            aus = oc.add_stream("aac", rate=rate, layout="stereo")
            aus.bit_rate = enc["audioKbps"] * 1000

            def put(img, n, t):
                if (ow, oh) != img.size:
                    img = img.resize((ow, oh), Image.LANCZOS)
                if check:
                    overlay(img, scene, t + wav0, t, k, timeline, truth, tt, font, small)
                frame = av.VideoFrame.from_image(img)
                frame.pts = n
                for p in vs.encode(frame):
                    oc.mux(p)

            n = 0
            if session is None:
                for t, f in frames:
                    if t < t0 - 1e-6:
                        continue
                    if t >= t1:
                        break
                    put(f.to_image(), n, t - wav0)
                    n += 1
                inp.close()
            else:
                # 출력 장 n의 시각 T = t0 + n / fps. 보이는 장 = 앱이 T까지 받은 마지막 카메라 장(과거 값만)
                origin = int(timeline["originNs"])
                cams = session_frames(session, size)
                cur, nxt = None, next(cams, None)
                for n in range(round((t1 - t0) * fps)):
                    t_ns = origin + round((t0 + n / fps) * 1e9)
                    while nxt is not None and nxt[0] <= t_ns:
                        cur, nxt = nxt, next(cams, None)
                    if cur is None:
                        raise SystemExit(f"{name}: no camera frame before {t0 + n / fps:.2f} s")
                    late += cur[0] > t_ns
                    put(cur[1].to_image().rotate(-90, expand=True), n, t0 + n / fps)
                cams.close()
            for p in vs.encode():
                oc.mux(p)
            # 소리: 구간의 WAV 부분
            seg = pcm[max(0, round((t0 - wav0) * rate)):round((t1 - wav0) * rate)]
            step = 1024
            for i in range(0, len(seg), step):
                chunk = seg[i:i + step]
                af = av.AudioFrame.from_ndarray(np.ascontiguousarray(chunk.reshape(1, -1)), format="s16", layout="stereo")
                af.sample_rate = rate
                af.pts = i
                for p in aus.encode(af):
                    oc.mux(p)
            for p in aus.encode():
                oc.mux(p)
        ok = ok and late == 0
        print(f"  {dst.relative_to(ROOT)}: {ow}×{oh}, {n if session is None else round((t1 - t0) * fps)} 장, "
              f"소리 {len(seg) / rate:.2f} s, 미래 장 {late}, {dst.stat().st_size / 1e6:.1f} MB")
    return ok


def overlay(img, scene, t_src, t, k, timeline, truth, tt, font, small):
    d = ImageDraw.Draw(img)
    for o in scene.get("objects", []):
        b = box_at(o["keys"], t_src)
        if b is None:
            continue
        (u0, v0, u1, v1), cue = b
        d.rectangle([u0 * k, v0 * k, u1 * k, v1 * k], outline=(255, 220, 0), width=3)
        i = bisect.bisect_right(tt, t) - 1
        rows = [r for r in truth[max(0, i - 3):i + 1] if r[1] == o["id"]]
        if rows:
            r = rows[-1]
            band = r[6] or "명령 없음"
            txt = f"{r[2]:.1f} m · 좌우 {r[3]:+.1f} m · {r[4] if r[4] is not None else '-'} m/s · {'통로 안' if r[5] else '통로 밖'} · {band} ({cue})"
            d.text((u0 * k, max(0, v0 * k - 34)), txt, fill=(255, 220, 0), font=small, stroke_width=2, stroke_fill=(0, 0, 0))
    said = [s for s in timeline["speech"] if s[0] <= t < s[1]]
    if said:
        d.text((20, img.height - 50), "말: " + said[-1][2], fill=(255, 255, 255), font=font, stroke_width=3, stroke_fill=(0, 0, 0))
    scr = [s for s in timeline.get("screens", []) if s[0] <= t]
    if scr:
        s = scr[-1][1]
        label = f"화면: {s['title'] or ''} {s['label'] or ''}" + (f" 화살표 {s['az']:.0f}°" if s.get("az") is not None else "")
        d.text((20, 16), label, fill=(255, 255, 255), font=small, stroke_width=2, stroke_fill=(0, 0, 0))
    d.text((img.width - 130, 16), f"{t:5.2f} s", fill=(255, 255, 255), font=small, stroke_width=2, stroke_fill=(0, 0, 0))


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--scene")
    ap.add_argument("--check", action="store_true")
    a = ap.parse_args()
    enc, out_dir = settings()
    ok = True
    for f in sorted((DEMO / "scenes").glob("*.json")):
        scene = json.loads(f.read_text(encoding="utf-8"))
        if a.scene and scene["id"] != a.scene:
            continue
        print(f"{scene['id']}:")
        ok = render(scene, enc, out_dir, a.check) and ok
    if not ok:
        print("FAIL: 말 전부·잘린 말·미래 장 중 못 채운 것이 있다(위 줄)")
        sys.exit(1)


if __name__ == "__main__":
    main()
