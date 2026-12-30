#!/usr/bin/env python3
"""Measure the testbed GL thread and the SurfaceView layer independently.

Install both debug APKs on a dedicated Android test emulator before running.
SurfaceFlinger presentation timestamps are available only on some versions.
When unavailable the display columns stay empty. No application data is read.
"""
import argparse
import csv
import re
import shlex
import statistics
import subprocess
import time
from pathlib import Path

PACKAGE = "cn.rixu.daily.testbed"
CASES = "cn.rixu.daily.WalkTest#busyWalkAndPan"


def sample(adb, layer):
    cmd = "dumpsys SurfaceFlinger --latency " + shlex.quote(layer)
    out = subprocess.run(adb + ["shell", cmd], text=True, capture_output=True, timeout=5)
    for line in out.stdout.splitlines():
        if re.fullmatch(r"\s*\d+\s+\d+\s+\d+\s*", line):
            desired, presented, ready = map(int, line.split())
            if 0 < presented < 9_000_000_000_000_000_000:
                yield (desired, presented, ready)


def find_layer(adb):
    out = subprocess.check_output(adb + ["shell", "dumpsys SurfaceFlinger --list"], text=True)
    candidates = []
    for row in out.splitlines():
        # Android 16 wraps the surface name with extra parent/z metadata.
        # --latency needs the original layer, including its numeric suffix.
        name = row.strip()
        if name.startswith("RequestedLayerState{"):
            name = re.split(r"(?<=\d) (?:parentId|relativeParentId|z|layerStack)=",
                            name.split("{",1)[1].rstrip("}"), maxsplit=1)[0]
        if PACKAGE in name and "SurfaceView" in name and not name.startswith(("Background", "Bounds")):
            candidates.append(name)
    return next((v for v in candidates if "(BLAST)" in v), candidates[0] if candidates else "")


def summarize(log, samples, output):
    rows = []
    presented = sorted({p for _, p, _ in samples})
    for line in log:
        if " pan area=" not in line:
            continue
        fields = dict(re.findall(r"([a-zA-Z0-9]+)=(\S+)", line))
        a, b = int(fields["firstNs"]), int(fields["lastNs"])
        track = [ts for ts in presented if a <= ts <= b]
        intervals = sorted((y-x)/1e6 for x, y in zip(track, track[1:]))
        if not rows:
            fields_order = list(fields) + ["presentations", "shownFps", "shownP50",
                                           "shownP95", "shownMax", "shownOver100"]
        if intervals:
            fields["presentations"] = len(track)
            fields["shownFps"] = round(len(intervals)*1e9/(track[-1]-track[0]), 2)
            fields["shownP50"] = round(statistics.median(intervals), 2)
            fields["shownP95"] = round(intervals[round(.95*(len(intervals)-1))], 2)
            fields["shownMax"] = round(intervals[-1], 2)
            fields["shownOver100"] = sum(dt > 100 for dt in intervals)
        rows.append(fields)
    if not rows:
        raise RuntimeError("No frame measurements from testbed")
    with output.open("w", encoding="utf-8", newline="") as f:
        writer = csv.DictWriter(f, fieldnames=fields_order)
        writer.writeheader()
        writer.writerows(rows)
    for key in ("fps", "shownFps", "shownP95", "shownMax", "shownOver100"):
        data = [float(r[key]) for r in rows if key in r]
        if data:
            print(key, len(data), min(data), statistics.median(data), max(data),
                  ("total=%d" % sum(data)) if key == "shownOver100" else "")


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--serial", required=True, help="adb serial of a dedicated emulator")
    p.add_argument("--quality", type=int, choices=[0, 1, 2], default=0)
    p.add_argument("--ms", type=int, default=5000)
    p.add_argument("--areas", default="0,1,2,3,4,5,6,7,8,9,10,11")
    p.add_argument("--out", type=Path, default=Path("frames"))
    args = p.parse_args()
    seq = [int(k) for k in args.areas.split(",")]
    if not seq or not all(0 <= k <= 11 for k in seq) or not 1000 <= args.ms <= 16000:
        p.error("Invalid area or duration")
    adb = ["adb", "-s", args.serial]
    out = args.out
    out.parent.mkdir(parents=True, exist_ok=True)
    start = subprocess.check_output(adb+["shell", "cat /proc/uptime"], text=True)
    start_ns = int(float(start.split()[0]) * 1e9)
    cmd = ["shell", "am", "instrument", "-w", "-e", "class", CASES,
           "-e", "quality", str(args.quality), "-e", "runMs", str(args.ms),
           "-e", "sequence", ",".join(map(str, seq)),
           PACKAGE + ".test/androidx.test.runner.AndroidJUnitRunner"]
    samples = set()
    layer = ""
    gaps = []
    t0 = last = time.monotonic()
    with subprocess.Popen(adb+cmd, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True) as run:
        while True:
            try:
                result, _ = run.communicate(timeout=1.05)
                break
            except subprocess.TimeoutExpired:
                if time.monotonic()-t0 > 60 + len(seq)*(args.ms/1000+8):
                    run.terminate()
                    raise RuntimeError("Instrumentation timeout")
                if not layer:
                    layer = find_layer(adb)
                if layer:
                    samples.update(sample(adb, layer))
                    gaps.append(time.monotonic()-last)
                    last = time.monotonic()
    out.with_suffix(".result").write_text(result, encoding="utf-8")
    if "OK (1 test)" not in result:
        raise RuntimeError(result[-1400:])
    print("layer", layer or "unavailable", "samples", len(samples),
          "max sampling gap", round(max(gaps[1:], default=0), 3))
    with out.with_suffix(".raw").open("w", encoding="utf-8") as f:
        for a, b, c in sorted(samples, key=lambda r:r[1]):
            f.write(f"{a}\t{b}\t{c}\n")
    raw = subprocess.check_output(adb+["logcat", "-d", "-s", "RixuQA:I"], text=True)
    log = [l for l in raw.splitlines() if " pan area=" in l and "firstNs=" in l and
           int(l.split("firstNs=")[1].split()[0]) >= start_ns]
    out.with_suffix(".log").write_text("\n".join(log)+"\n", encoding="utf-8")
    if len(log) != len(seq):
        raise RuntimeError(f"{len(log)} / {len(seq)} areas sampled")
    summarize(log, samples, out.with_suffix(".csv"))


if __name__ == "__main__":
    main()
