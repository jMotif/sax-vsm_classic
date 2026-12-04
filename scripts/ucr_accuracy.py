#!/usr/bin/env python3
"""SAX-VSM test error on UCR 2018 datasets (the README accuracy table).

For each dataset the DiRect sampler (``SAXVSMDirectSampler``, the fat jar's main class) searches
the SAX parameters by leave-one-out cross-validation on the training set (``--hold_out 1``), for
each numerosity-reduction strategy, and classifies the test set with the best point. The table
reports the strategy with the lowest CV error; ties go to EXACT, then NONE, then MINDIST. The
test set is never used to choose. Search ranges, from the series length L: window [10, L],
PAA [5, min(L/2, 75)], alphabet [2, 18]; at most ``-i 10`` DiRect iterations (the sampler
stops earlier once the CV error stops improving). Three iterations were too few: on CBF the
search then ended at CV error 0.33 and test error 0.55, against 0.00 at the README's parameters.

Euclidean and DTW 1NN errors come from the archive's ``DataSummary.csv`` ("ED (w=0)" and
"DTW (learned_w)").

``--ensemble K`` passes the sampler's option of the same name: the test set is also classified by
a vote of every sampled point whose CV error is within K/n of the minimum (n training series),
for the strategy the table reports. The table then gets a "SAX-VSM vote" column.

Usage, from the repo root after ``mvn -Psingle -DskipTests package``::

    python3 scripts/ucr_accuracy.py --ucr-dir ~/data/ucr/UCRArchive_2018 --jobs 24
    python3 scripts/ucr_accuracy.py --ucr-dir ... --update-readme   # rewrite the README block

Raw results go to ``ucr_accuracy.csv`` (``--out``), and the code version, Java and CPU of the run to
``ucr_accuracy.env`` beside it, which ``--from-csv`` reads back. ``--update-readme`` replaces the block
between ``<!-- ucr-accuracy:start -->`` and ``<!-- ucr-accuracy:end -->`` in README.md.
"""

from __future__ import annotations

import argparse
import concurrent.futures
import csv
import datetime
import glob
import platform
import re
import subprocess
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
README = ROOT / "README.md"
START, END = "<!-- ucr-accuracy:start -->", "<!-- ucr-accuracy:end -->"
SAMPLER = "net.seninp.jmotif.direct.SAXVSMDirectSampler"
TIE_ORDER = ["EXACT", "NONE", "MINDIST"]

# The datasets of the pre-2.0.0 table that UCR 2018 still has, under their 2018 names.
DATASETS = [
    "Adiac", "ArrowHead", "Beef", "CBF", "ChlorineConcentration", "CinCECGTorso", "Coffee",
    "CricketX", "CricketY", "CricketZ", "DiatomSizeReduction", "Earthquakes", "ECG200",
    "ECGFiveDays", "ElectricDevices", "FaceAll", "FaceFour", "FacesUCR", "FiftyWords", "Fish",
    "FordA", "FordB", "GunPoint", "HandOutlines", "Haptics", "InlineSkate", "ItalyPowerDemand",
    "Lightning2", "Lightning7", "Mallat", "MedicalImages", "MoteStrain",
    "NonInvasiveFetalECGThorax1", "OliveOil", "OSULeaf", "SonyAIBORobotSurface1",
    "SonyAIBORobotSurface2", "StarLightCurves", "SwedishLeaf", "Symbols", "SyntheticControl",
    "Trace", "TwoLeadECG", "TwoPatterns", "UWaveGestureLibraryX", "UWaveGestureLibraryY",
    "UWaveGestureLibraryZ", "Wafer", "WordSynonyms", "Yoga",
]  # fmt: skip

RESULT = re.compile(r"^#.*?, ([0-9.]+), (EXACT|NONE|MINDIST), (\d+), (\d+), (\d+), ([0-9.]+)$")
VOTE = re.compile(
    r"^##ensemble .*?, ([0-9.]+), (EXACT|NONE|MINDIST), \d+, \d+, \d+, [0-9.]+, (\d+)$"
)


def shape(path: Path) -> tuple[int, int]:
    """(number of series, series length) of a UCR .tsv file."""
    rows = [line.split("\t") for line in path.read_text().splitlines() if line.strip()]
    return len(rows), len(rows[0]) - 1


def summary(path: Path) -> dict[str, dict[str, str]]:
    with path.open(encoding="utf-8-sig") as f:
        rows = list(csv.DictReader(f))
    return {r["Name"].strip(): {k.strip(): v.strip() for k, v in r.items()} for r in rows}


def run_one(name: str, args) -> dict:
    d = args.ucr_dir / name
    train, test = d / f"{name}_TRAIN.tsv", d / f"{name}_TEST.tsv"
    n_train, length = shape(train)
    n_test, _ = shape(test)
    pmax = max(5, min(length // 2, 75))
    cmd = [
        "java", f"-Xmx{args.heap}", "-cp", str(args.jar), SAMPLER,
        "-train", str(train), "-test", str(test),
        "-wmin", "10", "-wmax", str(length), "-pmin", "5", "-pmax", str(pmax),
        "-amin", "2", "-amax", "18", "--hold_out", "1", "-i", str(args.iterations),
    ]  # fmt: skip
    if args.ensemble is not None:
        cmd += ["--ensemble", str(args.ensemble)]
    row = {"dataset": name, "train": n_train, "test": n_test, "length": length}
    t0 = time.time()
    try:
        out = subprocess.run(
            cmd, capture_output=True, text=True, timeout=args.timeout, check=True
        ).stdout
    except subprocess.TimeoutExpired:
        return {**row, "status": "timeout", "seconds": round(time.time() - t0)}
    except subprocess.CalledProcessError as e:
        return {**row, "status": f"exit {e.returncode}", "seconds": round(time.time() - t0)}
    row["seconds"] = round(time.time() - t0)
    found, votes = {}, {}
    for line in out.splitlines():
        v = VOTE.match(line.strip())
        if v:
            votes[v.group(2)] = (float(v.group(1)), int(v.group(3)))
            continue
        m = RESULT.match(line.strip())
        if m:
            err, strat, w, p, a, cv = m.groups()
            found[strat] = (float(cv), float(err), int(w), int(p), int(a))
    if not found:
        return {**row, "status": "no result"}
    for s, (cv, err, w, p, a) in found.items():
        row[f"{s}_cv"], row[f"{s}_error"], row[f"{s}_params"] = cv, err, f"{w} {p} {a}"
    best = min(found, key=lambda s: (found[s][0], TIE_ORDER.index(s)))
    cv, err, w, p, a = found[best]
    if best in votes:
        row["vote_error"], row["vote_members"] = votes[best]
    return {**row, "status": "ok", "strategy": best, "cv": cv, "error": err,
            "window": w, "paa": p, "alphabet": a}  # fmt: skip


def parse_row(r: dict) -> dict:
    """A CSV row back into run_one's types."""
    out: dict = dict(r)
    for k in ("train", "test", "length", "seconds", "window", "paa", "alphabet", "vote_members"):
        if r.get(k):
            out[k] = int(float(r[k]))
    for k in ("cv", "error", "vote_error"):
        if r.get(k):
            out[k] = float(r[k])
    return out


def table(rows: list[dict], info: dict[str, dict[str, str]], command: str, env: str) -> str:
    stamp = datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%d %H:%M UTC")
    vote = any("vote_error" in r for r in rows)
    out = [
        f"_Generated {stamp} by `{command}` ({env})._",
        "",
        (
            "| Dataset | Classes | Length | Train / test | Euclidean 1NN | DTW 1NN | SAX-VSM |"
            + (" SAX-VSM vote |" if vote else "")
            + " SAX-VSM CV error | SAX-VSM parameters (strategy, window, PAA, alphabet) |"
        ),
        "|---|:---:|---:|---:|---:|---:|---:|" + ("---:|" if vote else "") + "---:|---|",
    ]
    for r in sorted(rows, key=lambda r: r["dataset"].lower()):
        s = info.get(r["dataset"], {})
        ed, dtw = float(s["ED (w=0)"]), float(s["DTW (learned_w)"].split()[0])
        if r["status"] != "ok":
            cells = [f"{ed:.4f}", f"{dtw:.4f}", r["status"]] + (["—"] if vote else []) + ["—"]
            params = "—"
        else:
            # DataSummary gives 4 decimals, so compare at 4 decimals: 0.33333 ties 0.3333
            vals = [round(ed, 4), round(dtw, 4), round(r["error"], 4)]
            best = min(vals)
            cells = [f"**{v:.4f}**" if v == best else f"{v:.4f}" for v in vals]
            if vote:
                # the vote is bold when it is at or below both 1NN errors, as the summary counts it
                if "vote_error" in r:
                    v = round(r["vote_error"], 4)
                    cells.append(f"**{v:.4f}**" if v <= min(vals[:2]) else f"{v:.4f}")
                else:
                    cells.append("—")
            cells.append(f"{r['cv']:.4f}")
            params = f"{r['strategy']}, {r['window']}, {r['paa']}, {r['alphabet']}"
        out.append(
            f"| {r['dataset']} | {s.get('Class', '?')} | {r['length']} | "
            f"{r['train']} / {r['test']} | " + " | ".join(cells) + f" | {params} |"
        )
    ok = [r for r in rows if r["status"] == "ok"]

    def nn(r: dict) -> float:
        s = info[r["dataset"]]
        return min(float(s["ED (w=0)"]), float(s["DTW (learned_w)"].split()[0]))

    wins = sum(round(r["error"], 4) <= nn(r) for r in ok)
    out += ["", f"SAX-VSM has the lowest (or tied lowest) error on {wins} of {len(ok)} datasets."]
    if vote:
        voted = [r for r in ok if "vote_error" in r]
        vwins = sum(round(r["vote_error"], 4) <= nn(r) for r in voted)
        better = sum(round(r["vote_error"], 4) < round(r["error"], 4) for r in voted)
        worse = sum(round(r["vote_error"], 4) > round(r["error"], 4) for r in voted)
        out[-1] += (
            f" With the vote it is lowest or tied lowest on {vwins}; the vote is lower than the"
            f" single pick on {better} datasets and higher on {worse}."
        )
    return "\n".join(out)


def update_readme(block: str) -> None:
    text = README.read_text()
    pattern = re.compile(re.escape(START) + r".*?" + re.escape(END), re.S)
    if len(pattern.findall(text)) != 1:
        raise SystemExit(f"README.md must contain exactly one {START} ... {END} block")
    README.write_text(pattern.sub(lambda _: f"{START}\n{block}\n{END}", text))


def environment(args: argparse.Namespace) -> str:
    version = re.search(r"<artifactId>sax-vsm</artifactId>\s*<version>([^<]+)", (ROOT / "pom.xml").read_text())
    try:
        sha = subprocess.run(["git", "-C", str(ROOT), "describe", "--always", "--dirty"],
                             capture_output=True, text=True, check=True).stdout.strip()
    except (OSError, subprocess.CalledProcessError):
        sha = "unknown"
    java = subprocess.run(["java", "-version"], capture_output=True, text=True, check=False).stderr.splitlines()[0]
    cpu = platform.processor() or platform.machine()
    for line in Path("/proc/cpuinfo").read_text().splitlines() if Path("/proc/cpuinfo").exists() else []:
        if line.startswith("model name"):
            cpu = line.split(":", 1)[1].strip()
            break
    return (f"sax-vsm {version.group(1) if version else '?'} ({sha}), {java}, {cpu}; "
            f"UCR 2018, --hold_out 1, -i {args.iterations}"
            + (f", --ensemble {args.ensemble}" if args.ensemble is not None else ""))  # fmt: skip


def main() -> None:
    ap = argparse.ArgumentParser(description=__doc__.split("\n", 1)[0])
    ap.add_argument("--ucr-dir", type=Path, required=True, help="UCRArchive_2018 directory")
    ap.add_argument("--summary", type=Path, help="DataSummary.csv (default: next to --ucr-dir)")
    ap.add_argument("--jar", type=Path, help="fat jar (default: target/*-jar-with-dependencies.jar)")
    ap.add_argument("--datasets", nargs="*", default=DATASETS)
    ap.add_argument("--jobs", type=int, default=8)
    ap.add_argument("--iterations", type=int, default=10)
    ap.add_argument("--heap", default="4g")
    ap.add_argument("--timeout", type=int, default=6 * 3600, help="seconds per dataset")
    ap.add_argument("--out", type=Path, default=Path("ucr_accuracy.csv"))
    ap.add_argument("--update-readme", action="store_true")
    ap.add_argument("--ensemble", type=int, help="also report the sampler's vote (--ensemble K)")
    ap.add_argument("--from-csv", type=Path, help="rebuild the table from an earlier run's CSV")
    args = ap.parse_args()
    args.ucr_dir = args.ucr_dir.expanduser()
    if args.jar is None and not args.from_csv:
        jars = glob.glob(str(ROOT / "target" / "*-jar-with-dependencies.jar"))
        if len(jars) != 1:
            raise SystemExit("build the fat jar first (mvn -Psingle -DskipTests package) or pass --jar")
        args.jar = Path(jars[0])
    summary_path = args.summary or next(args.ucr_dir.parent.glob("**/DataSummary.csv"), None)
    if summary_path is None:
        raise SystemExit("DataSummary.csv not found; pass --summary")
    info = summary(summary_path)

    rows = []
    if args.from_csv:
        rows = [parse_row(r) for r in csv.DictReader(args.from_csv.open())]
    with concurrent.futures.ThreadPoolExecutor(args.jobs) as pool:
        # Largest first (train size x length), so the run does not end on one long job.
        def size(n: str) -> int:
            rows, length = shape(args.ucr_dir / n / f"{n}_TRAIN.tsv")
            return rows * length

        order = [] if args.from_csv else sorted(args.datasets, key=size, reverse=True)
        futures = {pool.submit(run_one, n, args): n for n in order}
        for fut in concurrent.futures.as_completed(futures):
            r = fut.result()
            rows.append(r)
            print(f"{r['dataset']}: {r['status']} {r.get('error', '')} in {r.get('seconds')} s",
                  flush=True)  # fmt: skip

    if not args.from_csv:
        fields = sorted({k for r in rows for k in r}, key=lambda k: (k != "dataset", k))
        with args.out.open("w", newline="") as f:
            w = csv.DictWriter(f, fieldnames=fields)
            w.writeheader()
            w.writerows(sorted(rows, key=lambda r: r["dataset"].lower()))

    # The environment of the run goes next to its CSV, so a table rebuilt later with --from-csv
    # cites the code and machine that produced the numbers, not the ones that rebuilt the table.
    if args.from_csv:
        sidecar = args.from_csv.with_suffix(".env")
        env = (sidecar.read_text().strip() if sidecar.exists()
               else f"run environment not recorded; table rebuilt with {environment(args)}")  # fmt: skip
    else:
        env = environment(args)
        args.out.with_suffix(".env").write_text(env + "\n")
    command = "python3 scripts/ucr_accuracy.py --ucr-dir <UCRArchive_2018>"
    if args.ensemble is not None:
        command += f" --ensemble {args.ensemble}"
    if args.from_csv:
        command += f" --from-csv {args.from_csv.name}"
    if args.update_readme:
        command += " --update-readme"
    block = table(rows, info, command, env)
    print()
    print(block)
    if args.update_readme:
        update_readme(block)
        print(f"\nupdated {README}")


if __name__ == "__main__":
    main()
