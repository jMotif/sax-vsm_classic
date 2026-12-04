#!/usr/bin/env python3
"""Summaries of GridDump's <dataset>_grid.csv files in the current directory.

For each data set: the rank correlation of CV error and test error over the grid; the test error
at the minimum-CV points (mean and range) and within 0.05 of the minimum; the best test point; the
number of points at or below the archival SAX-VSM error; and the mean
out-of-vocabulary rates, alphabet, PAA and window of the minimum-CV points, the best 5% of points
by test error, and all points.

    python3 ../analysis/analyze.py <dataset>...
"""
import csv, sys, statistics as st
# archival SAX-VSM test errors (README, pre-2.0.0 table)
ARCH = {"CBF": 0.0044, "GunPoint": 0.0133, "SonyAIBORobotSurface1": 0.3062, "Symbols": 0.1085,
        "Lightning2": 0.2131, "Beef": 0.2333, "Haptics": 0.5844}
def rank(v):
    o = sorted(range(len(v)), key=lambda i: v[i]); r = [0.0]*len(v); i = 0
    while i < len(o):
        j = i
        while j + 1 < len(o) and v[o[j+1]] == v[o[i]]: j += 1
        for k in range(i, j+1): r[o[k]] = (i + j) / 2
        i = j + 1
    return r
def spearman(x, y):
    rx, ry = rank(x), rank(y); mx, my = st.mean(rx), st.mean(ry)
    num = sum((a-mx)*(b-my) for a, b in zip(rx, ry)); den = (sum((a-mx)**2 for a in rx) * sum((b-my)**2 for b in ry)) ** .5
    return num / den if den else float("nan")
for name in sys.argv[1:]:
    R = list(csv.DictReader(open(f"{name}_grid.csv")))
    for r in R:
        for k in ("cv", "test", "loo_oov", "test_oov"): r[k] = float(r[k])
        for k in ("w", "p", "a"): r[k] = int(r[k])
    cv = [r["cv"] for r in R]; te = [r["test"] for r in R]
    mincv = min(cv); tied = [r for r in R if r["cv"] == mincv]
    near = [r for r in R if r["cv"] <= mincv + 0.05]
    best = min(R, key=lambda r: r["test"])
    top = sorted(R, key=lambda r: r["test"])[:max(1, len(R)//20)]
    print(f"== {name}: {len(R)} points, {len(set(cv))} distinct CV values")
    print(f"  spearman(cv, test) = {spearman(cv, te):.2f}; spearman(test_oov, test) = {spearman([r['test_oov'] for r in R], te):.2f}")
    print(f"  min CV {mincv:.3f} at {len(tied)} pts: test mean {st.mean(r['test'] for r in tied):.3f} | CV within +0.05: {len(near)} pts, test mean {st.mean(r['test'] for r in near):.3f}, min {min(r['test'] for r in near):.3f}")
    print(f"  test at min CV ranges {min(r['test'] for r in tied):.3f}-{max(r['test'] for r in tied):.3f}")
    if name in ARCH:
        print(f"  points at or below the archival error {ARCH[name]}: {sum(r['test'] <= ARCH[name] + 1e-9 for r in R)}")
    print(f"  best test {best['test']:.3f} at {best['strategy']} w{best['w']} p{best['p']} a{best['a']} (cv {best['cv']:.3f})")
    for lab, S in (("min-CV pts  ", tied), ("best-test 5%", top), ("all points  ", R)):
        print(f"  {lab}: loo_oov {st.mean(r['loo_oov'] for r in S):.3f}  test_oov {st.mean(r['test_oov'] for r in S):.3f}  a {st.mean(r['a'] for r in S):4.1f}  p {st.mean(r['p'] for r in S):4.1f}  w {st.mean(r['w'] for r in S):4.0f}")
