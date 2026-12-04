#!/usr/bin/env python3
"""Training-only selection rules scored on GridDump's <dataset>_grid.csv files.

Rules: the minimum CV error (mean test error over ties); the lowest held-out OOV rate among the
minimum-CV points; the same within one CV step (1/n); and the minimum CV error among points
whose held-out OOV rate is at most 0.6 or 0.5. The count of points behind each value is in
parentheses.

    python3 ../analysis/rules.py <UCRArchive_2018> <dataset>...
"""
import csv, sys, statistics as st
from pathlib import Path
# archival SAX-VSM test errors, from the README's archival table
ARCH = {"CBF": 0.0044, "GunPoint": 0.0133, "SonyAIBORobotSurface1": 0.3062, "Symbols": 0.1085, "Lightning2": 0.2131, "Beef": 0.2333}
def load(name):
    R = list(csv.DictReader(open(f"{name}_grid.csv")))
    for r in R:
        for k in ("cv", "test", "loo_oov", "test_oov"): r[k] = float(r[k])
    return R
def pick_min(S, key):
    m = min(key(r) for r in S); T = [r for r in S if key(r) == m]
    return st.mean(r["test"] for r in T), len(T)
print(f"{'dataset':24} {'archival':>8} {'minCV':>12} {'minCV,minOOV':>13} {'CV+1,minOOV':>12} {'OOV<=.6,minCV':>14} {'OOV<=.5,minCV':>14}")
ucr = Path(sys.argv[1]).expanduser()
for name in sys.argv[2:]:
    n_train = sum(1 for line in open(ucr / name / f"{name}_TRAIN.tsv") if line.strip())
    R = load(name); step = 1 / n_train; m = min(r["cv"] for r in R)
    r0 = pick_min(R, lambda r: r["cv"])
    T = [r for r in R if r["cv"] == m]; r1 = pick_min(T, lambda r: r["loo_oov"])
    T = [r for r in R if r["cv"] <= m + step + 1e-9]; r2 = pick_min(T, lambda r: r["loo_oov"])
    out = []
    for cap in (0.6, 0.5):
        T = [r for r in R if r["loo_oov"] <= cap]; out.append(pick_min(T, lambda r: r["cv"]) if T else (float("nan"), 0))
    f = lambda x: f"{x[0]:.3f} ({x[1]})"
    print(f"{name:24} {ARCH.get(name, float('nan')):8.4f} {f(r0):>12} {f(r1):>13} {f(r2):>12} {f(out[0]):>14} {f(out[1]):>14}")
