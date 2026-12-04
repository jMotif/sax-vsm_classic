# Why SAX-VSM loses accuracy on small UCR training sets

The [accuracy table](../README.md#the-classification-accuracy-table) on the UCR 2018 archive is
worse than the archival SAX-VSM table on several data sets with few training series. This
folder holds the programs behind the analysis of that gap, and this page reports what they found.
All runs used sax-vsm master (2.1.3-SNAPSHOT), Java 21 and a Ryzen 9 5950X.

Data sets: the four with the largest losses, Lightning2 (60 training series),
SonyAIBORobotSurface1 (20), Symbols (25) and Beef (30), and CBF and GunPoint as controls.

## Findings

1. **The code change does not explain the gap.** sax-vsm 1.1.0, from before the 2.0.0 TF-IDF
   and SAX changes, is closer to the archival errors on four of five data sets, by 0.01–0.07,
   but it misses them by 0.05–0.17 as well.
2. **CV error predicts test error, but on three data sets its exact minimum does not.** Across
   about 4,000 parameter points per data set, CV error and test error rank-correlate at
   0.72–0.95. On SonyAIBORobotSurface1, Symbols and Beef, the few points with the lowest CV
   error test worse than the points within 0.05 of it: on 20–30 training series CV error moves
   in steps of 1/n, and the lowest scores are often luck. DiRect finds that minimum, which is
   the wrong target there. On CBF, GunPoint and Lightning2 the minimum-CV points test as well
   as their neighbours.
3. **The split changes what CV picks more than what the method can reach.** Over ten redrawn
   splits, the test error at the CV minimum varies 1.7–4.7 times as widely as the best error on
   the grid.
4. **SonyAIBORobotSurface1's training set misses a class-1 pattern.** Class 1 has 6 training
   series. The word `bcdab` is in none of them but in 21% of class-1 test series, so the model
   reads it as evidence for class 2.
5. **A vote over the near-minimum points recovers part of the gap.** Summing the class cosines
   of every point within 3/n of the minimum CV error lowers the error on all six data sets.
   Over the full grid the vote matches or beats the archival error on four of them; over the
   points DiRect samples (the sampler's `--ensemble K` option), on three: CBF, GunPoint and
   Symbols. On the 50 data sets of the accuracy table, the sampler's vote is lower than the
   single pick on 31 and higher on 5. It cannot help SonyAIBORobotSurface1 much: every voter
   learns from the same 6 class-1 series.

## 1. Old code against new code

The `sax-vsm-1.1.0` tag builds on Java 21 unchanged. Both versions ran `SAXVSMDirectSampler`
with the README settings (window 10–L, PAA 5–min(L/2, 75), alphabet 2–18, `--hold_out 1`,
`-i 10`) on the UCR 2018 files.

| data set | archival | 1.1.0 | 2.x |
|---|---:|---:|---:|
| Lightning2 | 0.213 | 0.295 | 0.361 |
| SonyAIBORobotSurface1 | 0.306 | 0.406 | 0.424 |
| Symbols | 0.109 | 0.160 | 0.168 |
| Beef | 0.233 | 0.400 | 0.333 |
| Haptics | 0.584 | 0.646 | 0.656 |

1.1.0 is closer on all but Beef, and both versions miss every archival error by 0.05 or more.
The archival Beef error was never reproduced, even at the time: its parameters were picked
once and later lost.

## 2. CV error over a grid

`GridDump.java` computes the leave-one-out CV error and the test error at 3,483–4,671 points
per data set. The test error is an oracle: the classifier never sees the test split when it
chooses, so the best grid point bounds what any selection could reach.

| data set | rank correlation (CV, test) | test at minimum CV: mean (range) | test within CV + 0.05: mean | best test on the grid |
|---|---:|---:|---:|---:|
| CBF | 0.95 | 0.012 (0.000–0.136) | 0.022 | 0.000 |
| GunPoint | 0.93 | 0.019 (0.000–0.127) | 0.027 | 0.000 |
| SonyAIBORobotSurface1 | 0.94 | 0.433 (0.433–0.434) | 0.395 | 0.170 |
| Symbols | 0.91 | 0.228 (0.096–0.354) | 0.159 | 0.067 |
| Lightning2 | 0.85 | 0.270 (0.262–0.279) | 0.273 | 0.115 |
| Beef | 0.72 | 0.433 (0.333–0.533) | 0.367 | 0.067 |

On SonyAIBORobotSurface1, Symbols and Beef the minimum-CV points test worse on average than
the points near them. On CBF, GunPoint and Lightning2 they do not.

Each of the four data sets has grid points at or below its archival error: 13 on Lightning2,
56 on SonyAIBORobotSurface1, 99 on Symbols and 162 on Beef (`analyze.py` prints these counts).
The method can still reach those errors; the selection does not find them.

### What the minimum-CV points look like

The held-out OOV rate is the share of word occurrences in a held-out training series that no
other training series has. A classifier at a high OOV rate decides from few shared words.

| data set | held-out OOV, minimum-CV points | held-out OOV, best 5% by test | alphabet, minimum-CV points | alphabet, best 5% |
|---|---:|---:|---:|---:|
| CBF | 0.49 | 0.37 | 7.1 | 6.7 |
| GunPoint | 0.48 | 0.41 | 11.6 | 11.1 |
| SonyAIBORobotSurface1 | 0.84 | 0.35 | 12.0 | 4.9 |
| Symbols | 0.44 | 0.21 | 9.8 | 7.5 |
| Lightning2 | 0.37 | 0.59 | 3.0 | 6.7 |
| Beef | 0.03 | 0.43 | 3.0 | 9.4 |

On SonyAIBORobotSurface1 and Symbols the minimum-CV points are too fine: small windows and
large alphabets, where most words occur once. On Lightning2 and Beef they are too coarse:
alphabet 3, where almost every word is shared. The lucky minimum has no single signature.

Selection rules built on the OOV rate (`rules.py`) help on some data sets and hurt on others.
Capping the held-out OOV rate at 0.5 takes SonyAIBORobotSurface1 from 0.433 to 0.372 and
Symbols from 0.228 to 0.155, but does not change Lightning2 or Beef. Picking the
lowest-OOV point among the CV ties takes GunPoint from 0.019 to 0.067.

## 3. The patterns behind SonyAIBORobotSurface1

`Patterns.java` lists the heaviest SAX words per class and the words behind each wrong call.
`WordFreq.java` counts how many series of each class contain a word.

- **At the minimum-CV point** (NONE, window 11, PAA 6, alphabet 12), 244 of the 343 class-1
  test series are called class 2. Class 2 has 732 weighted words, class 1
  has 336. When most test words are unseen, the few shared ones fall mostly into the larger
  vocabulary.
- **At the best grid point** (EXACT, window 54, PAA 5, alphabet 4), 84 class-1 test series
  are still called class 2. In 48 of them the word contributing most to the class-2 score is
  `bcdab`:

  | split, class | series | with `bcdab` | with `acdac` | with `bccbb` |
  |---|---:|---:|---:|---:|
  | train, class 1 | 6 | 0% | 0% | 50% |
  | train, class 2 | 14 | 43% | 57% | 0% |
  | test, class 1 | 343 | 21% | 1% | 36% |
  | test, class 2 | 258 | 44% | 43% | 2% |

  `bcdab` marks class 2 in training only because the 6 class-1 training series happen to lack
  it. A pattern in 21% of a class is absent from 6 random draws with probability
  0.79⁶ ≈ 24%. The class balance is also inverted: 6:14 in training, 343:258 in test.

Symbols has 3 training series in four of its six classes, so it may have gaps of the same
kind; they were not checked word by word.

## 4. Is the official split unusual?

`Resplit.java` pools train and test and draws ten stratified splits with the official
per-class training counts. It uses a coarser grid (about 1,200 points) than section 2.

| data set | test at minimum CV, official | ten redraws (median) | best test, official | ten redraws |
|---|---:|---:|---:|---:|
| SonyAIBORobotSurface1 | 0.370 | 0.088–0.429 (0.30) | 0.150 | 0.085–0.185 |
| Symbols | 0.139 | 0.058–0.264 (0.10) | 0.075 | 0.040–0.084 |
| Lightning2 | 0.257 | 0.213–0.377 (0.28) | 0.197 | 0.131–0.197 |
| Beef | 0.467 | 0.283–0.633 (0.50) | 0.133 | 0.167–0.367 |

Over the redraws, the test error at the CV minimum spans 0.34, 0.21, 0.16 and 0.35; the best
grid error spans 0.10, 0.04, 0.07 and 0.20. The official splits fall inside the range of the
CV pick on all four. For the best achievable error, the official Lightning2 and Symbols
training sets sit at the weak end of the redraws, and Beef's official split beats all ten.

## 5. Voting over the near-minimum points

`Ensemble.java` takes every grid point with CV error within k/n of the minimum and votes over
their test predictions: by majority, or by summing each class's cosine similarities. The
sampler's `--ensemble K` option sums the cosines of the distinct points DiRect sampled within
K/n of the minimum, for each strategy. At k = K = 3:

| data set | single pick (accuracy table) | archival | grid, majority vote | grid, cosine sum | sampler vote (voters) | best on the grid |
|---|---:|---:|---:|---:|---:|---:|
| CBF | 0.0089 | 0.0044 | 0.000 | 0.000 | 0.000 (19) | 0.000 |
| GunPoint | 0.0267 | 0.0133 | 0.000 | 0.000 | 0.007 (9) | 0.000 |
| Symbols | 0.168 | 0.109 | 0.066 | 0.068 | 0.086 (27) | 0.067 |
| Lightning2 | 0.361 | 0.213 | 0.262 | 0.213 | 0.311 (8) | 0.115 |
| Beef | 0.333 | 0.233 | 0.267 | 0.300 | 0.300 (16) | 0.067 |
| SonyAIBORobotSurface1 | 0.424 | 0.306 | 0.431 | 0.379 | 0.374 (22) | 0.170 |

The sampler's vote is lower than the single pick on all six data sets and reaches the archival
error on CBF, GunPoint and Symbols. On Lightning2 it stays well above the grid vote.

Over the 50 data sets of the accuracy table, with K = 3, the sampler's vote is lower than the
single pick on 31, higher on 5 and equal on 14. The six data sets above are among the 31. On
the other 44, which played no part in choosing K = 3 and the cosine sum, the vote is lower on
25, higher on 5 and equal on 14. On 10 of the 14 equal ones only one point fell within 3/n, so
the vote is the single pick; the other 34 split 25 lower, 5 higher, 4 equal. The five losses
are Coffee (0 → 0.036, 63 voters), DiatomSizeReduction (0.072 → 0.082), Fish
(0.011 → 0.029), Lightning7 (0.356 → 0.397) and Mallat (0.039 → 0.044). Among Euclidean 1NN,
DTW 1NN and SAX-VSM, SAX-VSM has the lowest or tied lowest error on 22 data sets with the
single pick and on 25 with the vote: the vote adds CBF, SyntheticControl, Wafer and Yoga and
loses Coffee.

Ties: the vote gives a tie between non-zero sums to the first tied label in sorted order and
counts a series whose sums are all zero as misclassified. The single classifier counts a series
as misclassified when all its cosines are equal. A one-voter vote can therefore differ from the
single pick on ties; on the 10 one-voter data sets it did not.

## Limits

- Four of the six data sets were chosen because they did badly, and k = 3 and the cosine-sum
  rule were chosen by their test errors. Section 5 reports the other 44 data sets separately.
  Only K = 3 was run on all 50.
- Haptics did not finish the grid within 25 minutes and is left out of sections 2–5.
- The pre-2018 versions of these data sets were not available, so section 1 compares code
  versions on the 2018 data only.

## Reproducing

Build the fat jar (`mvn -Psingle -DskipTests package`), then run from a scratch directory next
to the repository root, for example `mkdir out && cd out`:

```text
J=../target/sax-vsm-<version>-jar-with-dependencies.jar
U=<UCRArchive_2018>
java -cp $J ../analysis/GridDump.java $U Symbols          # writes Symbols_grid.csv
python3 ../analysis/analyze.py Symbols
python3 ../analysis/rules.py $U Symbols
java -cp $J ../analysis/Ensemble.java $U Symbols
java -cp $J ../analysis/Resplit.java $U Symbols 10
java -cp $J ../analysis/Patterns.java $U SonyAIBORobotSurface1 EXACT 54 5 4
java -cp $J ../analysis/WordFreq.java $U SonyAIBORobotSurface1 EXACT 54 5 4 bcdab acdac bccbb
python3 ../scripts/ucr_accuracy.py --ucr-dir $U --jar $J --jobs 6 --ensemble 3 --out ucr_accuracy_vote.csv
```

GridDump and Resplit take 2–15 minutes per data set on 16 cores; the 50-data-set vote run took
under 40 minutes. Its output is in this folder: `ucr_accuracy_vote.csv`, and
`ucr_accuracy_vote.env` with the code version, Java and CPU of the run.
