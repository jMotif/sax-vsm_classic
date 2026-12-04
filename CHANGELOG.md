# Changelog

All notable changes to sax-vsm are documented here.
This project adheres to [Semantic Versioning](https://semver.org/).
Dates are those of the release tags.

## [Unreleased]

Master builds as `2.1.3-SNAPSHOT` until the next release, so a local `mvn install` of
master cannot be mistaken for the released jar.

### Performance
- **Cross-validation in the DiRect sampler is 4–280× faster, with identical CV errors** (#20).
  For each fold, `SAXVSMCVErrorFunction` used to copy every class bag and rebuild the TF-IDF
  vectors over the whole vocabulary. It now builds the class counts once per parameter point and
  updates only the words of the held-out series. The dot products are the same sums in the same
  order; the class norms are updated from the full-set norms. A fold whose top two classes are
  within 1e-8 is classified again with the full computation, so the CV error equals the old one
  bit for bit. One CV evaluation on FordA (3,601 training series) went from 281 s to 1.2 s, and a
  full `-i 10` sampler run on OSULeaf from 595 s to 15 s with the same output.

### Added
- `SAXVSMCVErrorFunction(data, holdOut, threshold, strategy, Random)`: the random source that
  orders the series into folds, for reproducible `--hold_out` > 1 runs.

### Fixed
- **DiRect sampler usage text:** `--break`/`-b` was described as "max allowed iterations", a copy
  of `--iter`. It now describes the halt threshold.
- **Fat jar logs INFO.** `sax-vsm-*-jar-with-dependencies.jar` had no Logback configuration,
  so Logback fell back to DEBUG: the DiRect sampler printed about 4,800 debug lines per run.
  The jar now carries an INFO configuration in the same console format
  (`src/assembly/logback.xml`, added by a custom assembly descriptor). The library jar on
  Maven Central still carries none. `-Dlogback.configurationFile=<file>` overrides it.

## [2.1.2] — 2026-12-04

### Changed
- **Dependencies:** jmotif-sax 2.0.1 → 2.0.3 (2.0.3: HOT-SAX and brute-force discord search
  consider the last window; HOT-SAX about 3× faster with the same results), SLF4J 2.0.9 →
  2.0.20, Logback 1.3.14 → 1.6.8 (runtime scope), JCommander 1.78 → 1.82.
- **Build:** Maven plugins updated (compiler 3.16.0, surefire 3.6.1, javadoc 3.12.0,
  JaCoCo 0.8.16, PMD plugin 3.28.0, SpotBugs plugin 4.10.5.0, Central publishing 0.12.0).
- **Code:** PMD 7.17 findings cleared with no change in behaviour (index increments moved
  out of expressions in `KMeans`, `SAXVSMClustering`, `SAXVSMClusteringCLI` and
  `TextProcessor`; `SAXVSMDirectSampler` times with `System.currentTimeMillis()`).
- **CI and publishing:** updated GitHub Actions and fewer macOS jobs; the publish workflow
  also deploys to GitHub Packages and can re-publish an existing tag.

### Fixed
- **Log text:** "cross valiadtion" and "paramleters" in log messages are spelled correctly.

## [2.1.1] — 2026-12-02

### Fixed
- **`KMeans`:** an emptied cluster no longer crashes the run (`IllegalArgumentException`
  from `meanVector`); it keeps its previous centroid and may re-capture points. Reachable
  via duplicate tf·idf vectors picked as distinct centroids.
- **`KMeans`:** added a 500-iteration cap — all-zero tf·idf vectors (zero centroid is
  "maximally dissimilar" to itself under the cosine guard) could previously loop forever.
- **`TextProcessor.tfidfToTable`:** the zero-fill `DecimalFormat` now pins `Locale.US`;
  on decimal-comma locales it emitted `0,00000` inside comma-separated output.

## [2.1.0] — 2026-07-26

Feature and hardening release on top of **2.0.1**. Minor — not patch — because the
clustering package was rewritten in place: the 2.0.1 `net.seninp.jmotif.cluster`
classes are **removed**, not deprecated. (Briefly tagged `2.0.2`; never published
under that version.)

### Removed (breaking)
- The 2.0.1 clustering API: `Cluster`, `ClusterUtils`, `FurthestFirstStrategy`, `HC`,
  `LinkageCriterion`, `RandomStartStrategy`, `StartStrategy`, `TextKMeans`. Both 2.0.1
  algorithms were defective — `HC` merged non-mutual nearest neighbors, and
  furthest-first seeding used an unseeded RNG with an inverted distance comparison —
  so the package was replaced rather than patched.

### Added
- **Clustering API rewrite**: `SAXVSMClustering`, `KMeans` (seeded `RANDOM` /
  `FURTHEST_FIRST` init), `HierarchicalClustering` (mutual-nearest-neighbor chain;
  `SINGLE`/`COMPLETE` linkage), `Dendrogram`/`ClusterNode`/`ClusterAssignments`;
  (Correction, 2026-12-03: this entry also listed `AVERAGE` linkage, which no release has.)
  CBF / Gun_Point benchmark documentation and golden tests.
- **`SAXVSMClusteringCLI`** for command-line unsupervised clustering.
- `TextProcessor.perSeriesWordBags(...)`.

### Changed
- **Build:** added a **PMD + SpotBugs** quality gate (`-Pquality`); fixed a resource leak
  and comparison bugs surfaced by the gate.
- **Logging:** route `TextProcessor` cosine-distance warnings to SLF4J; remove dead debug
  prints.

### Fixed
- **Cosine distance/similarity:** guard zero-magnitude vectors (0/0 no longer produces
  NaN); regression tests for distance, similarity, and instrumented paths.
- **Zero-norm normalization** and **empty tf-idf classification** guarded against
  degenerate inputs.
- **`CosineDistanceMatrix`:** removed JVM-global `Locale.setDefault` side effect.

### Docs
- README badge URLs updated (Maven Central, GitHub Actions CI, Codecov).

## [2.0.1] — 2026-07-09

Stack alignment release: TF·IDF weighting standardized to `log1p` across saxpy, jmotif-R,
and Java; verified 3-way identical on CBF via
[jmotif-conformance](https://github.com/jMotif/jmotif-conformance). Published to Maven
Central.

## [2.0.0] — 2026-06-29

First release of the aligned 2.x SAX-VSM classifier line. See git tag `sax-vsm-2.0.0`.

(This entry was dated 2026-06-30, the day the GitHub release page was created; the tag
and the Maven Central upload are dated 2026-06-29.)

## [1.1.0] — 2021-12-28

- First release on Maven Central. Depends on jmotif-sax 1.2.0; deprecated API calls
  replaced; CI on GitHub Actions.

## [0.0.1 – 1.0.0] — 2015-11-09 to 2017-10-04

- Source-only tags: the POM carried `-SNAPSHOT` versions and none was published to Maven
  Central. Built on jmotif-sax 1.0.1 (0.0.1) and 1.1.2 (0.0.3 to 1.0.0).
- Tags: 0.0.1 (2015-11-09), 0.0.3 (2017-09-30), 0.0.4 (2017-10-04), 1.0.0 (2017-10-04).
