# SAX-VSM — interpretable time series classification

[![build](https://github.com/jMotif/sax-vsm_classic/actions/workflows/maven.yml/badge.svg)](https://github.com/jMotif/sax-vsm_classic/actions/workflows/maven.yml)
[![Maven Central](https://img.shields.io/maven-central/v/net.seninp/sax-vsm)](https://central.sonatype.com/artifact/net.seninp/sax-vsm)
[![coverage](https://codecov.io/github/jMotif/sax-vsm_classic/graph/badge.svg?branch=master)](https://codecov.io/github/jMotif/sax-vsm_classic?branch=master)
[![License](https://img.shields.io/github/license/jMotif/sax-vsm_classic)](LICENSE.txt)

SAX-VSM is a Java implementation of the time series classifier from our ICDM 2013
paper: it discretizes series with sliding-window SAX, weights the resulting words
with tf·idf, and classifies by cosine similarity to one vector per class. The
library also includes a DiRect sampler for choosing the SAX parameters, a pattern
explorer that shows which subsequences drive a decision, and k-means and
hierarchical clustering on per-series tf·idf vectors. The
[project site](https://jmotif.github.io/sax-vsm_site/) has an algorithm primer. The
code is released under GPL-2.0.

**Also in:** Java ([SAX](https://github.com/jMotif/SAX)) · R ([jmotif](https://cran.r-project.org/package=jmotif)) · Python ([saxpy](https://pypi.org/project/saxpy/)) — related: [GI](https://github.com/jMotif/GI), [GrammarViz](https://github.com/GrammarViz2/grammarviz2_src), [conformance tests](https://github.com/jMotif/jmotif-conformance)

## Install

From Maven Central (also on [GitHub Packages](https://github.com/jMotif/sax-vsm_classic/packages)):

```xml
<dependency>
  <groupId>net.seninp</groupId>
  <artifactId>sax-vsm</artifactId>
  <version>2.1.2</version>
</dependency>
```

Gradle: `implementation("net.seninp:sax-vsm:2.1.2")`

Requires Java 21 or newer. sax-vsm 2.1.2 depends on jmotif-sax 2.0.3.

The library logs through SLF4J. Releases after 2.1.2 no longer bring Logback along: add the
SLF4J provider of your choice, such as `ch.qos.logback:logback-classic`, to see its log lines.
The fat jar carries Logback.

## In a nutshell

The algorithm has two steps, training and classification.

For training, each labeled time series is discretized with [SAX](https://jmotif.github.io/sax-vsm_site/algorithm/sax/) via a sliding window, and the words of all series in a class go into one "bag of words" per class. [tf·idf](https://en.wikipedia.org/wiki/Tf%E2%80%93idf) weighting turns the bags into one vector per class. Each element of a vector is a discretized fragment of the input series, weighted by how characteristic it is of that class.

For classification, an unlabeled series is discretized with the same sliding-window SAX transform and turned into a term frequency vector. The series is assigned to the class whose vector has the largest cosine similarity with it. In SMART notation this is the [ltc.nnn](https://nlp.stanford.edu/IR-book/html/htmledition/document-and-query-weighting-schemes-1.html) scheme.

Because one can see which patterns have the highest weights after training, and which contribute most to a cosine similarity value, the training and classification results can be interpreted directly.

The whole process is illustrated below:

![SAX-VSM in a nutshell](https://raw.githubusercontent.com/jMotif/sax-vsm_classic/master/src/resources/assets/inanutshell.png)

## Building

The code is written in Java and builds with Maven. The `single` profile also assembles a fat jar:

	$ mvn -P single -DskipTests package
	[INFO] Scanning for projects...
	[INFO]
	[INFO] -------------------------< net.seninp:sax-vsm >-------------------------
	[INFO] Building sax-vsm 2.1.2
	[INFO] --------------------------------[ jar ]---------------------------------
	...
	[INFO] Building jar: .../target/sax-vsm-2.1.2.jar
	...
	[INFO] Building jar: .../target/sax-vsm-2.1.2-jar-with-dependencies.jar
	[INFO] ------------------------------------------------------------------------
	[INFO] BUILD SUCCESS
	[INFO] ------------------------------------------------------------------------

Drop `-DskipTests` to run the test suite as part of the build. The build produces the
thin `target/sax-vsm-2.1.2.jar` and the self-contained
`target/sax-vsm-2.1.2-jar-with-dependencies.jar` used in the examples below. The
examples use the Gun_Point and CBF datasets bundled under `src/resources/data/`.

## Running the classifier

Class `net.seninp.jmotif.SAXVSMClassifier` runs from the command line; without parameters it prints usage help. The options are `-train`, `-test`, `-w`/`--window_size` (default 30), `-p`/`--word_size` (default 4), `-a`/`--alphabet_size` (default 3), `--strategy`, one of `NONE`, `EXACT`, `MINDIST` (default `EXACT`), and `--threshold` (default 0.01). A run on the Gun_Point dataset:

	$ java -cp "target/sax-vsm-2.1.2-jar-with-dependencies.jar" net.seninp.jmotif.SAXVSMClassifier \
	  -train src/resources/data/Gun_Point/Gun_Point_TRAIN -test src/resources/data/Gun_Point/Gun_Point_TEST \
	  -w 33 -p 17 -a 15
	15:03:44.144 [main] INFO net.seninp.jmotif.SAXVSMClassifier -- trainData classes: 2, series length: 150
	15:03:44.167 [main] INFO net.seninp.jmotif.SAXVSMClassifier --  training class: 1 series: 24
	15:03:44.167 [main] INFO net.seninp.jmotif.SAXVSMClassifier --  training class: 2 series: 26
	15:03:44.263 [main] INFO net.seninp.jmotif.SAXVSMClassifier -- testData classes: 2, series length: 150
	15:03:44.265 [main] INFO net.seninp.jmotif.SAXVSMClassifier --  test class: 1 series: 76
	15:03:44.265 [main] INFO net.seninp.jmotif.SAXVSMClassifier --  test class: 2 series: 74
	classification results: strategy EXACT, window 33, PAA 17, alphabet 15,  accuracy 0.98667,  error 0.01333

The log lines go through SLF4J (Logback); the final `classification results:` line is
plain stdout.

Releases before 2.0 reported `accuracy 1.00, error 0.00` at `-w 33 -p 17 -a 15`. With
the `jmotif-sax` 2.0.x SAX layer and the `log1p` tf·idf weighting (see
[Cross-implementation alignment](#cross-implementation-alignment)) the same point
misclassifies two of the 150 test series. The DiRect sampler's `NONE` strategy lands
on the same point and error (see [Running the parameter sampler](#running-the-parameter-sampler-optimizer)).
On CBF,
`-train src/resources/data/cbf/CBF_TRAIN -test src/resources/data/cbf/CBF_TEST -w 60 -p 8 -a 6`
reports `accuracy 1.00, error 0.00`.

## Running the parameter sampler (optimizer)

The first step of the algorithm, SAX discretization, needs three parameters: the sliding window size, the PAA size, and the alphabet size. Good values are hard to pick by hand, so we use the Dividing Rectangles (DiRect) optimization scheme to search for them.

The DiRect sampler, `net.seninp.jmotif.direct.SAXVSMDirectSampler`, is the main class of the fat jar, so `java -jar` runs it. The options are `-wmin`/`-wmax` (default 10/100), `-pmin`/`-pmax` (default 3/10), `-amin`/`-amax` (default 3/5), `--threshold` (default 0.01), `--hold_out` (default 1), `--seed` (default: drawn at random), `-i`/`--iter` (default 1), `-b`/`--break` (default 0.001), and `--ensemble K` (default off). With `--ensemble K` the sampler also classifies the test data by a vote of every sampled point whose CV error is within K/n of the minimum (n training series) and prints that result on a `##ensemble` line; see [Why the single CV pick misses on small training sets](#why-the-single-cv-pick-misses-on-small-training-sets). With `--hold_out` above 1 the folds depend on a random order of the training series: the sampler prints the seed of that order as `CV seed`, and `--seed <seed>` repeats the folds. Window sizes must lie between 2 and the series length, PAA sizes must be at least 1 (and, for the classifier, at most the window size), alphabet sizes must lie between 2 and 20, the threshold must be finite and above 0 (0, negative values, NaN and infinities are rejected), and `--hold_out` must be at least 1; the sampler, the classifier, the clustering tool and the pattern explorer reject other values with one `Error:` line on stderr. The series in Gun_Point have length 150, so the run below searches window sizes 10–150, PAA sizes 5–75, and alphabet sizes 2–18:

	$ java -jar target/sax-vsm-2.1.2-jar-with-dependencies.jar \
	  -train src/resources/data/Gun_Point/Gun_Point_TRAIN -test src/resources/data/Gun_Point/Gun_Point_TEST \
	  -wmin 10 -wmax 150 -pmin 5 -pmax 75 -amin 2 -amax 18 --hold_out 1 -i 3

The run takes a few seconds. The fat jar logs at INFO; to see the cross-validation's
`DEBUG` lines, run it with `-Dlogback.configurationFile=<your logback.xml>`. In this excerpt
the log prefix (`HH:MM:SS.mmm [main] INFO net.seninp.jmotif.direct.SAXVSMDirectSampler -- `)
is trimmed:

	SAX-VSM DiRect Sampler
	parameters:
	  train data: src/resources/data/Gun_Point/Gun_Point_TRAIN
	  test data: src/resources/data/Gun_Point/Gun_Point_TEST
	  SAX sliding window sizes: [10 - 150]
	  SAX PAA sizes: [5 - 75]
	  SAX alphabet sizes: [2 - 18]
	  SAX normalization threshold: 0.01
	  CV hold out: 1
	  CV seed: 3193367349020119372
	  max Iterations: 3
	  Iteration halt threshold: 0.001
	trainData classes: 2, series length: 150
	 training class: 1 series: 24
	 training class: 2 series: 26
	testData classes: 2, series length: 150
	 test class: 1 series: 76
	 test class: 2 series: 74
	running sampling for MINDIST strategy...
	iteration: 0, minimal value 0.16 at 80, 40, 10
	@0.86	126.66666666666666	40.0	10.0
	@1.0	33.333333333333336	40.0	10.0
	...
	iteration: 3, minimal value 0.02 at 33, 17, 15
	MAX allowed iterations num reached
	min CV error 0.02 reached at [33, 17, 15], will use Params [windowSize=33, paaSize=17, alphabetSize=15, nThreshold=0.01, nrStrategy=MINDIST, cvError=0.02]
	running sampling for EXACT strategy...
	...
	min CV error 0.00 reached at [80, 40, 10], [33, 17, 10], will use Params [windowSize=33, paaSize=17, alphabetSize=10, nThreshold=0.01, nrStrategy=EXACT, cvError=0.0]
	running sampling for NONE strategy...
	...
	min CV error 0.00 reached at [80, 40, 10], [33, 17, 15], will use Params [windowSize=33, paaSize=17, alphabetSize=15, nThreshold=0.01, nrStrategy=NONE, cvError=0.0]
	classification results: error 0.06, params: strategy MINDIST, window 33, PAA 17, alphabet 15, ( CV error 0.02)
	#src/resources/data/Gun_Point/Gun_Point_TRAIN, 0.06, MINDIST, 33, 17, 15, 0.02
	classification results: error 0.02667, params: strategy EXACT, window 33, PAA 17, alphabet 10, ( CV error 0.00)
	#src/resources/data/Gun_Point/Gun_Point_TRAIN, 0.02667, EXACT, 33, 17, 10, 0.00
	classification results: error 0.01333, params: strategy NONE, window 33, PAA 17, alphabet 15, ( CV error 0.00)
	#src/resources/data/Gun_Point/Gun_Point_TRAIN, 0.01333, NONE, 33, 17, 15, 0.00
	all done in # 6839 ms; that is 0d0h0m6s839ms

The sampler runs once per numerosity reduction strategy (`MINDIST`, `EXACT`, `NONE`).
Each evaluated point is logged as `@<CV error>\t<window>\t<PAA>\t<alphabet>`, and each
iteration prints an `iteration: N, minimal value ... at w, p, a` summary. After the
three searches, the sampler classifies the test data with each strategy's best
parameters; the `#`-prefixed lines repeat those results as comma-separated values.
When several parameter sets tie at the minimal CV error (here `[80, 40, 10]` and
`[33, 17, 15]` for `NONE`), the sampler picks the one with the smallest sliding window.
The `NONE` optimum `[33, 17, 15]` gives `error 0.01333`, the same as the classifier run
above.

As shown in our paper, DiRect is much faster than a grid search. The illustration below shows DiRect-driven parameter optimization for the SyntheticControl dataset. The left panel shows all points DiRect sampled in the `PAA ∗ Window ∗ Alphabet` space: red points have high cross-validation error and green points low. The green points concentrate at W=42, where the optimum is. The middle panel shows the classification error heat map from a complete scan of all **432** points of the hypercube slice at W=42. The right panel shows the same slice when DiRect drives the search: it found the optimum (P=8, A=4) after sampling **43** points, a 10x speed-up for this densely sampled slice.

![An example of the DiRect sampler run](https://raw.githubusercontent.com/jMotif/sax-vsm_classic/master/src/resources/assets/direct_sampling.png)

## Interpretable classification

Class `net.seninp.jmotif.direct.SAXVSMPatternExplorer` prints the five highest-weighted patterns of each class, the training series that contain them with a per-point weight "heat" vector, and the test series misclassified at the given parameters. It takes positional arguments: training file, test file, window size, PAA size, alphabet size, and strategy:

	$ java -cp "target/sax-vsm-2.1.2-jar-with-dependencies.jar" net.seninp.jmotif.direct.SAXVSMPatternExplorer \
	  src/resources/data/Gun_Point/Gun_Point_TRAIN src/resources/data/Gun_Point/Gun_Point_TEST 33 17 15 EXACT
	...
	Class key: 1
	"mmmmmmlkigedcbbbb", 0.07139109545383755
	"nnnnmljhfedcccccc", 0.06855348272682622
	"mmmmmmmlkigecbbaa", 0.06541664738805206
	"aaabdfiklllllllll", 0.06190996382402191
	"oonnmkigeddcccccc", 0.06190996382402191
	Class key: 2
	"aaabcfiklllllllll", 0.07584953814054989
	"cccccccdgjlmnnnnn", 0.06809101915593377
	"cccccccdfilmnnnnn", 0.06809101915593377
	"cccccccdehkmnnnnn", 0.06497534498963936
	"dddddddddegjmnooo", 0.06497534498963936
	...

The R script `src/resources/RCode/best_words_heat.R` plots such patterns. Here is an example for the Gun_Point data:

![An example of class-characteristic patterns localization in Gun/Point data](https://raw.githubusercontent.com/jMotif/sax-vsm_classic/master/src/resources/assets/gun_point_heat.png)

The highlighted ranges match distinctive class features: class Gun is characterized most by the articulated movements for prop retrieval and aiming, and class Point by the "overshoot" phenomenon and a simpler movement before aiming.

## Unsupervised clustering

Classification merges all training series of a class into **one bag per class**. Clustering uses the same tf·idf geometry but builds **one vector per series** (labeled `class:index`) and groups the vectors with k-means or hierarchical clustering. The entry point is [`SAXVSMClustering`](src/main/java/net/seninp/jmotif/cluster/SAXVSMClustering.java) in package `net.seninp.jmotif.cluster`.

![CBF clustering overview](src/resources/assets/cbf_clustering_overview.png)

*Figure: CBF train sample (30 series) — single-linkage dendrogram on per-series tf·idf vectors (top) and the three canonical shapes (bottom). Generated with [`cbf_clustering_plots.R`](src/resources/RCode/cbf_clustering_plots.R).*

**Clustering purity** (the fraction of series whose true class matches the plurality label of their cluster) on the bundled UCR train sets, at the SAX parameters used in [Running the classifier](#running-the-classifier):

| Dataset | Train series | *k* | Classifier test error | k-means purity | HC single purity (*k*-cut) |
|---------|:------------:|:---:|----------------------:|---------------:|---------------------------:|
| CBF | 30 | 3 | **0.00** (900 test) | **0.90** (furthest-first, seed 2) | **1.00** |
| Gun_Point | 50 | 2 | **0.0133** (150 test) | **0.86** (furthest-first, seed 21) | 0.52–0.56 (root cut)* |

\*Gun_Point does not split cleanly at the dendrogram root; use k-means or a [`Dendrogram.partition(k)`](src/main/java/net/seninp/jmotif/cluster/Dendrogram.java) cut rather than the top merge alone. CBF makes the better clustering demo: its three shapes separate almost perfectly in tf·idf space, as the 100% classifier accuracy on the full test set suggests.

**Java example** (data under `src/resources/data/cbf/`):

```java
import java.util.List;
import java.util.Map;
import net.seninp.jmotif.cluster.*;
import net.seninp.jmotif.sax.NumerosityReductionStrategy;
import net.seninp.jmotif.text.Params;
import net.seninp.util.UCRUtils;

Map<String, List<double[]>> train =
    UCRUtils.readUCRData("src/resources/data/cbf/CBF_TRAIN");
Params params = new Params(60, 8, 6, 0.01, NumerosityReductionStrategy.EXACT);

Map<String, Map<String, Double>> tfidf = SAXVSMClustering.seriesTfidf(train, params);
Map<String, String> labels = SAXVSMClustering.seriesLabels(train);

// k-means (golden test: purity 0.90)
ClusterAssignments km =
    SAXVSMClustering.kMeans(tfidf, 3, KMeansInit.FURTHEST_FIRST, 2L);
double kmPurity = km.labelPurity(labels);

// hierarchical clustering + greedy 3-way cut (golden test: purity 1.00)
Dendrogram tree = SAXVSMClustering.hierarchical(tfidf, Linkage.SINGLE);
ClusterAssignments hc = tree.partition(3);
double hcPurity = hc.labelPurity(labels);
```

The golden tests are in [`TestSAXVSMClustering`](src/test/java/net/seninp/jmotif/cluster/TestSAXVSMClustering.java). To redraw the figure, run the R script from its own directory (it reads `../data/cbf/CBF_TRAIN` and writes the PNGs to `src/resources/assets/`); it needs the R packages `jmotif`, `ggplot2`, `scales`, `gridExtra`, `ggdendro`, and `Cairo`:

	$ cd src/resources/RCode && Rscript cbf_clustering_plots.R

**Command-line clustering.** Class [`SAXVSMClusteringCLI`](src/main/java/net/seninp/jmotif/cluster/SAXVSMClusteringCLI.java) prints usage when run without parameters. Its options are the classifier's SAX options plus `-train`, `-k` (default 3), `-m`/`--method` (`kmeans` or `hierarchical`), `--linkage` (`single` or `complete`), `--init` (`random` or `furthest_first`), `--seed`, and an optional `--newick_out` file. k-means on the CBF train set:

	$ java -cp "target/sax-vsm-2.1.2-jar-with-dependencies.jar" net.seninp.jmotif.cluster.SAXVSMClusteringCLI \
	  -train src/resources/data/cbf/CBF_TRAIN -k 3 -w 60 -p 8 -a 6 --init furthest_first --seed 2
	...
	clustering results: method kmeans, strategy EXACT, window 60, PAA 8, alphabet 6, k 3, init furthest_first, seed 2, purity 0.90
	  cluster 0 (n=7): {2=1, 3=6}
	  cluster 1 (n=12): {1=10, 3=2}
	  cluster 2 (n=11): {2=11}

Single-linkage hierarchical clustering with a 3-way partition:

	$ java -cp "target/sax-vsm-2.1.2-jar-with-dependencies.jar" net.seninp.jmotif.cluster.SAXVSMClusteringCLI \
	  -train src/resources/data/cbf/CBF_TRAIN -k 3 -m hierarchical --linkage single -w 60 -p 8 -a 6
	...
	clustering results: method hierarchical, strategy EXACT, window 60, PAA 8, alphabet 6, k 3, linkage single, purity 1.00
	  cluster 0 (n=8): {3=8}
	  cluster 1 (n=12): {2=12}
	  cluster 2 (n=10): {1=10}
	newick: (((((3:5:0.4611168962,3:1:0.4611168962):0.4648640026, ...

The lines elided with `...` are SLF4J log lines; the `clustering results:` line, the per-cluster class counts, and the `newick:` line are plain stdout.

## Notes

To validate the best parameters on the test data, the sampler picks the parameter set with the shortest sliding window. You may prefer another tie-break, for example the point whose neighborhood has the highest density of sampled points.

The code implements five ways to compute TF (term frequency). The `log1p` variant (first line) is the default and the one aligned with saxpy and jmotif-R:

	double tfValue = Math.log(1.0D + Integer.valueOf(wordInBagFrequency).doubleValue());
	// double tfValue = 1.0D + Math.log(Integer.valueOf(wordInBagFrequency).doubleValue());
	// double tfValue = normalizedTF(bag, word.getKey());
	// double tfValue = augmentedTF(bag, word.getKey());
	// double tfValue = logAveTF(bag, word.getKey());

On many datasets these give quite different accuracy.

The normalization threshold used in SAX discretization is another important hidden parameter. Changing it from 0.001 to 0.01 may change the classification accuracy considerably on datasets whose signal standard deviation is small, such as Beef.

The cosine similarity of a series may come out the same for all classes. The current implementation counts that as a misclassification; you may prefer to assign the series to one of the classes at random.

## The classification accuracy table

`scripts/ucr_accuracy.py` generated the table below from 50 data sets of the
[UCR 2018 archive](https://www.cs.ucr.edu/~eamonn/time_series_data_2018/). For each data
set and each numerosity reduction strategy, it runs the DiRect sampler
(`SAXVSMDirectSampler`) on the training split with leave-one-out cross-validation
(`--hold_out 1`) and at most ten DiRect iterations (`-i 10`). It keeps the strategy and
parameters with the lowest CV error (ties go to EXACT, then NONE, then MINDIST) and reports
their error on the test split. The search covers windows from 10 to the series length, PAA
sizes from 5 to min(L/2, 75) and alphabets from 2 to 18. The Euclidean and DTW 1NN errors
come from the archive's `DataSummary.csv` (DTW with the learned warping window). The run took
under 40 minutes on a Ryzen 9 5950X, six data sets at a time (32 minutes without
`--ensemble`); HandOutlines (series of 2,709 points) ran for most of it. Bold marks the lowest
of the Euclidean, DTW and SAX-VSM errors; the *SAX-VSM vote* column, explained
[below](#why-the-single-cv-pick-misses-on-small-training-sets), is bold when it is at or below
both 1NN errors.

The *CV error* column is the training-set error the search ended at. A low CV error next to
a high test error, as on Lightning2, SonyAIBORobotSurface1 and Symbols, means the parameters
fit a small training set (20–60 series) better than they generalize. A high CV error, as on
Beef, can also mean the search stopped early. With `-i 3`, as in the Gun_Point example above,
the search on CBF stopped at CV error 0.33 and test error 0.55; with `-i 10` it reaches
0.00 and 0.0089.

Against the archival table below, the SAX-VSM error is lower on 15 data sets, within 0.005
on 12 and higher on 22. It is higher by more than 0.05 on Haptics, Lightning2,
SonyAIBORobotSurface1 and Symbols, and on Beef. The archival Beef error (0.2333) was never
reproduced: its parameters were picked once, and later development lost them. The two tables
differ in archive version, code (the archival one predates the 2.0.0 TF-IDF and SAX changes)
and search settings, so they do not compare row for row. ArrowHead in the archival table is
an older version with series of 495–625 points. Five archival data sets are not in the 2018
archive: ARSim, Cricket, Mallet, Passgraph and Shield. Others appear under their 2018 names,
for example 50words as FiftyWords and Lighting2 as Lightning2.

<!-- ucr-accuracy:start -->
_Generated 2026-12-04 17:44 UTC by `python3 scripts/ucr_accuracy.py --ucr-dir <UCRArchive_2018> --ensemble 3 --from-csv ucr_accuracy_vote.csv --update-readme` (sax-vsm 2.1.3-SNAPSHOT (sax-vsm-2.1.0-21-g3791108), openjdk version "21.0.13.1" 2026-11-17, AMD Ryzen 9 5950X 16-Core Processor; UCR 2018, --hold_out 1, -i 10, --ensemble 3)._

| Dataset | Classes | Length | Train / test | Euclidean 1NN | DTW 1NN | SAX-VSM | SAX-VSM vote | SAX-VSM CV error | SAX-VSM parameters (strategy, window, PAA, alphabet) |
|---|:---:|---:|---:|---:|---:|---:|---:|---:|---|
| Adiac | 37 | 176 | 390 / 391 | **0.3887** | 0.3913 | 0.4169 | 0.4092 | 0.4205 | EXACT, 93, 30, 10 |
| ArrowHead | 3 | 251 | 36 / 175 | **0.2000** | **0.2000** | 0.2514 | 0.2114 | 0.1111 | EXACT, 41, 9, 4 |
| Beef | 5 | 470 | 30 / 30 | **0.3333** | **0.3333** | **0.3333** | **0.3000** | 0.4333 | NONE, 36, 17, 11 |
| CBF | 3 | 128 | 30 / 900 | 0.1478 | **0.0044** | 0.0089 | **0.0000** | 0.0000 | EXACT, 30, 8, 5 |
| ChlorineConcentration | 3 | 166 | 467 / 3840 | 0.3500 | 0.3500 | **0.3404** | **0.3331** | 0.3084 | MINDIST, 19, 17, 5 |
| CinCECGTorso | 4 | 1639 | 40 / 1380 | 0.1029 | **0.0696** | 0.2928 | 0.2449 | 0.1000 | NONE, 402, 32, 3 |
| Coffee | 2 | 286 | 28 / 28 | **0.0000** | **0.0000** | **0.0000** | 0.0357 | 0.0000 | EXACT, 25, 17, 10 |
| CricketX | 12 | 300 | 390 / 390 | 0.4231 | **0.2282** | 0.3180 | 0.3180 | 0.2487 | EXACT, 112, 9, 4 |
| CricketY | 12 | 300 | 390 / 390 | 0.4333 | **0.2410** | 0.3410 | 0.3282 | 0.2667 | NONE, 126, 8, 4 |
| CricketZ | 12 | 300 | 390 / 390 | 0.4128 | **0.2538** | 0.3154 | 0.2667 | 0.2513 | NONE, 123, 6, 5 |
| DiatomSizeReduction | 4 | 345 | 16 / 306 | **0.0654** | **0.0654** | 0.0719 | 0.0817 | 0.0625 | EXACT, 140, 17, 15 |
| Earthquakes | 2 | 512 | 322 / 139 | 0.2878 | 0.2734 | **0.2518** | **0.2518** | 0.1801 | EXACT, 94, 17, 3 |
| ECG200 | 2 | 96 | 100 / 100 | **0.1200** | **0.1200** | 0.1600 | 0.1500 | 0.1100 | NONE, 53, 7, 5 |
| ECGFiveDays | 2 | 136 | 23 / 861 | 0.2033 | 0.2033 | **0.0046** | **0.0012** | 0.0000 | EXACT, 73, 16, 5 |
| ElectricDevices | 7 | 96 | 8926 / 7711 | 0.4492 | 0.3806 | **0.3476** | **0.3476** | 0.2849 | EXACT, 24, 9, 15 |
| FaceAll | 14 | 131 | 560 / 1690 | 0.2864 | **0.1917** | 0.2308 | 0.2172 | 0.0375 | EXACT, 44, 8, 5 |
| FaceFour | 4 | 350 | 24 / 88 | 0.2159 | 0.1136 | **0.0000** | **0.0000** | 0.0000 | EXACT, 92, 9, 6 |
| FacesUCR | 14 | 131 | 200 / 2050 | 0.2307 | 0.0878 | **0.0863** | **0.0615** | 0.0850 | EXACT, 44, 8, 3 |
| FiftyWords | 50 | 270 | 450 / 455 | 0.3692 | **0.2418** | 0.3758 | 0.3758 | 0.3778 | EXACT, 179, 11, 3 |
| Fish | 7 | 463 | 175 / 175 | 0.2171 | 0.1543 | **0.0114** | **0.0286** | 0.0629 | EXACT, 86, 17, 12 |
| FordA | 2 | 500 | 3601 / 1320 | 0.3348 | 0.3091 | **0.1689** | **0.1689** | 0.1886 | EXACT, 146, 17, 3 |
| FordB | 2 | 500 | 3636 / 810 | 0.3938 | 0.3926 | **0.3222** | **0.3222** | 0.1130 | NONE, 37, 19, 3 |
| GunPoint | 2 | 150 | 50 / 150 | 0.0867 | 0.0867 | **0.0267** | **0.0067** | 0.0000 | EXACT, 33, 17, 10 |
| HandOutlines | 2 | 2709 | 1000 / 370 | 0.1378 | 0.1378 | **0.0892** | **0.0838** | 0.0950 | EXACT, 460, 35, 5 |
| Haptics | 5 | 1092 | 155 / 308 | 0.6299 | **0.5877** | 0.6558 | 0.6364 | 0.4774 | EXACT, 431, 24, 3 |
| InlineSkate | 7 | 1882 | 100 / 550 | 0.6582 | 0.6127 | **0.6109** | **0.5582** | 0.4600 | NONE, 946, 9, 14 |
| ItalyPowerDemand | 2 | 24 | 67 / 1029 | **0.0447** | **0.0447** | 0.1088 | 0.0700 | 0.0448 | EXACT, 19, 6, 5 |
| Lightning2 | 2 | 637 | 60 / 61 | 0.2459 | **0.1311** | 0.3607 | 0.3115 | 0.1500 | EXACT, 254, 17, 5 |
| Lightning7 | 7 | 319 | 70 / 73 | 0.4247 | **0.2877** | 0.3562 | 0.3973 | 0.2714 | EXACT, 96, 17, 3 |
| Mallat | 8 | 1024 | 55 / 2345 | 0.0857 | 0.0857 | **0.0392** | **0.0439** | 0.0364 | EXACT, 817, 9, 8 |
| MedicalImages | 10 | 99 | 381 / 760 | 0.3158 | **0.2526** | 0.5158 | 0.5158 | 0.4514 | NONE, 31, 12, 3 |
| MoteStrain | 2 | 84 | 20 / 1252 | 0.1214 | 0.1342 | **0.1022** | **0.0679** | 0.0000 | EXACT, 14, 11, 3 |
| NonInvasiveFetalECGThorax1 | 42 | 750 | 1800 / 1965 | **0.1710** | 0.1893 | 0.2341 | 0.2326 | 0.2367 | EXACT, 353, 16, 8 |
| OliveOil | 4 | 570 | 30 / 30 | **0.1333** | **0.1333** | **0.1333** | **0.1333** | 0.1000 | EXACT, 103, 40, 10 |
| OSULeaf | 6 | 427 | 200 / 242 | 0.4793 | 0.3884 | **0.0868** | **0.0868** | 0.0950 | NONE, 33, 17, 6 |
| SonyAIBORobotSurface1 | 2 | 70 | 20 / 601 | **0.3045** | **0.3045** | 0.4243 | 0.3744 | 0.1000 | EXACT, 13, 7, 5 |
| SonyAIBORobotSurface2 | 2 | 65 | 27 / 953 | 0.1406 | 0.1406 | **0.1039** | **0.0693** | 0.0000 | EXACT, 19, 7, 5 |
| StarLightCurves | 3 | 1024 | 1000 / 8236 | 0.1512 | 0.0947 | **0.0854** | **0.0783** | 0.0810 | EXACT, 179, 56, 5 |
| SwedishLeaf | 15 | 128 | 500 / 625 | 0.2112 | **0.1536** | 0.2976 | 0.2976 | 0.2880 | NONE, 47, 8, 10 |
| Symbols | 6 | 398 | 25 / 995 | 0.1005 | **0.0623** | 0.1678 | 0.0864 | 0.0400 | EXACT, 118, 17, 5 |
| SyntheticControl | 6 | 60 | 300 / 300 | 0.1200 | **0.0167** | 0.0233 | **0.0100** | 0.0067 | NONE, 37, 7, 5 |
| Trace | 4 | 275 | 100 / 100 | 0.2400 | 0.0100 | **0.0000** | **0.0000** | 0.0000 | EXACT, 143, 17, 10 |
| TwoLeadECG | 2 | 82 | 23 / 1139 | 0.2529 | 0.1317 | **0.0035** | **0.0018** | 0.0000 | EXACT, 14, 11, 5 |
| TwoPatterns | 4 | 128 | 1000 / 4000 | 0.0932 | **0.0015** | 0.0063 | 0.0037 | 0.0020 | EXACT, 113, 13, 3 |
| UWaveGestureLibraryX | 8 | 315 | 896 / 3582 | 0.2607 | **0.2267** | 0.2951 | 0.2951 | 0.2980 | EXACT, 230, 9, 5 |
| UWaveGestureLibraryY | 8 | 315 | 896 / 3582 | 0.3384 | **0.3009** | 0.3772 | 0.3607 | 0.3371 | EXACT, 275, 9, 3 |
| UWaveGestureLibraryZ | 8 | 315 | 896 / 3582 | 0.3504 | **0.3222** | 0.3406 | 0.3375 | 0.3404 | EXACT, 275, 6, 5 |
| Wafer | 2 | 152 | 1000 / 6164 | **0.0045** | **0.0045** | 0.0073 | **0.0023** | 0.0010 | EXACT, 81, 63, 5 |
| WordSynonyms | 25 | 270 | 267 / 638 | 0.3824 | **0.2618** | 0.4639 | 0.4639 | 0.3858 | EXACT, 179, 9, 3 |
| Yoga | 2 | 426 | 300 / 3000 | 0.1697 | **0.1560** | 0.1637 | **0.1540** | 0.1633 | EXACT, 79, 24, 8 |

SAX-VSM has the lowest (or tied lowest) error on 22 of 50 datasets. With the vote it is lowest or tied lowest on 25; the vote is lower than the single pick on 31 datasets and higher on 5.
<!-- ucr-accuracy:end -->

### Why the single CV pick misses on small training sets

On 20–60 training series, leave-one-out CV error moves in steps of 1/n, and many parameter
points tie at or near the minimum. On SonyAIBORobotSurface1, Symbols and Beef, the points with
the lowest CV error test worse than the points just above them: DiRect finds the minimum, and
the minimum is a lucky draw. sax-vsm 1.1.0 misses the archival errors on these data sets too,
so the 2.0.0 changes do not explain the gap.

The *SAX-VSM vote* column (`--ensemble 3`) classifies by the summed class cosines of every
sampled point within 3/n of the minimum CV error. It is lower than the single pick on 31 of the
50 data sets and higher on 5, and with it SAX-VSM is lowest or tied lowest on 25 instead of 22.
K = 3 was chosen on six of the 50 data sets; on the other 44 the vote is lower on 25 and higher
on 5. A vote cannot recover a pattern the training set lacks. In SonyAIBORobotSurface1 the word
`bcdab` occurs in 21% of class-1 test series but in none of the 6 class-1 training series, so
every voter reads it as evidence for class 2.

[analysis/](analysis/README.md) holds the programs and the full write-up: a test-scored
parameter grid, the patterns behind wrong calls, redrawn splits and the vote.

### Archival table (pre-2.0.0)

<details>
<summary>The table published with the original SAX-VSM paper (UCR archive before 2018)</summary>

The table below was produced in automated mode with DiRect-driven parameter optimization. When several parameter combinations reach the same minimal CV error, the sampler picks the set with the smallest sliding window.

**Archival only (pre-2.0.0):** the SAX-VSM column was produced with the earlier SMART
tf·idf scheme (`1 + ln(tf)` / `log10`) and the pre-alignment SAX layer; do not treat it
as current regression data. Spot checks with 2.1.1 on the bundled UCR sets: Gun_Point at
`-w 33 -p 17 -a 15` gives error **0.01333** and CBF at `-w 60 -p 8 -a 6` gives error
**0.00** (see [Running the classifier](#running-the-classifier)). Cross-language checks
for those operating points live in
[jmotif-conformance](https://github.com/jMotif/jmotif-conformance).

| Dataset                 | Classes |  Length | Euclidean 1NN | DTW 1NN | SAX-VSM |
|-------------------------|:-------:|:-------:|--------------:|--------:|--------:|
| 50words                     | 50      | 270     | 0.3692        | **0.3099**   | 0.3736  |
| Adiac                       | 37      | 176     | **0.3887**        | 0.396    | 0.4169  |
| Arrowhead                   | 3       | 495-625 | 0.5029        | 0.5314   | **0.3429**  |
| ARSim                       | 2       | 500     | 0.4890        | **0.4035**   | 0.4405  |
| Beef                        | 5       | 470     | 0.4667        | 0.5000   | **0.2333**  |
| CBF                         | 3       | 128     | 0.1478        | **0.0033**   | 0.0044  |
| ChlorineConcentration       | 3       | 166     | 0.3500        | 0.3516   | **0.3354**  |
| CinC_ECG_torso              | 4       | 1,639   | **0.1029**        | 0.3493   | 0.2913  |
| Coffee                      | 2       | 286     | 0.2500        | 0.1786   | **0.0000**  |
| Cricket                     | 2       | 308     | 0.0510        | **0.0102**   | 0.0910  |
| Cricket_X                   | 12      | 300     | 0.4256        | **0.2231**   | 0.3077  |
| Cricket_Y                   | 12      | 300     | 0.3564        | **0.2077**   | 0.3180  |
| Cricket_Z                   | 12      | 300     | 0.3795        | **0.2077**   | 0.2974  |
| DiatomSizeReduction         | 4       | 345     | 0.0654        | **0.0327**   | 0.1209  |
| Earthquakes                 | 2       | 512     | 0.3022        | 0.295    | **0.2518**  |
| ECG200                      | 2       | 96      | **0.1200**        | 0.2300   | 0.1400  |
| ECGFiveDays                 | 2       | 136     | 0.2033        | 0.2323   | **0.0012**  |
| ElectricDevices             | 7       | 96      | 0.4559        | **0.3298**   | 0.3739  |
| FaceAll                     | 14      | 131     | 0.2864        | **0.1923**   | 0.2450  |
| FaceFour                    | 4       | 350     | 0.2159        | 0.1705   | **0.11364** |
| FacesUCR                    | 14      | 131     | 0.2307        | **0.0951**   | 0.1088  |
| Fish                        | 7       | 463     | 0.2171        | 0.1657   | **0.0171**  |
| FordA                       | 2       | 500     | 0.3136        | 0.2758   | **0.18561** |
| FordB                       | 2       | 500     | 0.4037        | 0.3407   | 0.3309  |
| GunPoint                    | 2       | 150     | 0.0867        | 0.0933   | **0.0133**  |
| HandOutlines                | 2       | 2,709   | 0.1378        | 0.1189   | **0.0703**  |
| Haptics                     | 5       | 1,092   | 0.6299        | 0.6234   | **0.5844**  |
| InlineSkate                 | 7       | 1,882   | 0.6582        | 0.6164   | **0.5927**  |
| ItalyPowerDemand            | 2       | 24      | **0.0447**        | 0.0496   | 0.0894  |
| Lighting2                   | 2       | 637     | 0.2459        | **0.1311**   | 0.2131  |
| Lighting7                   | 7       | 319     | 0.4247        | **0.2740**   | 0.3973  |
| MALLAT                      | 8       | 1,024   | 0.0857        | **0.0661**   | 0.1992  |
| Mallet                      | 8       | 256     | 0.0346        | **0.0236**   | 0.0351  |
| MedicalImages               | 10      | 99      | 0.3158        | **0.2632**   | 0.5158  |
| MoteStrain                  | 2       | 84      | **0.1214**        | 0.1653   | 0.1246  |
| NonInvasiveFetalECG_Thorax1 | 42      | 750     | **0.1710**        | 0.2097   | 0.2921  |
| OliveOil                    | 4       | 570     | **0.1333**        | **0.1333**   | **0.1333**  |
| OSULeaf                     | 6       | 427     | 0.4835        | 0.4091   | **0.0744**  |
| Passgraph                   | 2       | 364     | 0.3740        | **0.2901**   | 0.3053  |
| Shield                      | 3       | 1,179   | 0.1395        | 0.1395   | **0.1085**  |
| SonyAIBORobotSurface        | 2       | 70      | 0.3045        | **0.2745**   | 0.3062  |
| SonyAIBORobotSurfaceII      | 2       | 65      | 0.1406        | 0.1689   | **0.08919**  |
| StarLightCurves             | 3       | 1,024   | 0.1512        | 0.2080   | **0.0772** |
| SwedishLeaf                 | 15      | 129     | 0.2112        | **0.0503**   | 0.2784  |
| Symbols                     | 6       | 398     | 0.1005        | **0.0067**   | 0.1085  |
| SyntheticControl            | 6       | 60      | 0.1200        | **0.0000**   | 0.0167  |
| Trace                       | 4       | 275     | 0.2400        | **0.0000**   | **0.0000**  |
| Two_Patterns                | 4       | 128     | 0.0933        | 0.0957   | **0.0040**  |
| TwoLeadECG                  | 2       | 82      | 0.2529        | 0.0957   | **0.0141**  |
| uWaveGestureLibrary_X       | 8       | 315     | **0.260748**      | 0.272473 | 0.3230  |
| uWaveGestureLibrary_Y       | 8       | 315     | **0.338358**      | 0.365997 | 0.3638  |
| uWaveGestureLibrary_Z       | 8       | 315     | 0.350363      | **0.3417**   | 0.3565  |
| Wafer                       | 2       | 152     | 0.0045        | 0.0201   | **0.0010**  |
| WordsSynonyms               | 25      | 270     | 0.3824        | **0.3511**   | 0.4404  |
| Yoga                        | 2       | 426     | 0.1697        | 0.1637   | **0.1510**  |

</details>

## Cross-implementation alignment

This Java code, jmotif-R (R/C++), and saxpy (Python) are kept aligned. Since 2.1.0 the
build depends on the aligned `jmotif-sax` from Maven Central, so the SAX layer
(population-std z-normalization, fractional PAA, Gaussian breakpoints, a value on a
breakpoint maps to the symbol above) matches the other two to floating-point precision.
The tf·idf weight uses log1p term frequency, `ln(1 + tf)`, and a natural-log IDF,
`ln(N / df)`, as saxpy and jmotif-R do. Earlier versions used the SMART `1 + ln(tf)` /
`log10` scheme; a cross-implementation study on CBF, Gun_Point, Coffee, Beef, OSULeaf,
and Adiac found that `log1p` ties or beats it at the tuned operating point on every
dataset. The IDF base is a per-word constant factor that cancels in the cosine
similarity, so it changes only the printed weights, never a classification. The other
TF variants remain in the source (see [Notes](#notes)).

Cross-language checks for the shared SAX layer (discord search, sliding-window SAX,
RePair) and for SAX-VSM accuracy on CBF and Gun_Point live in
[jmotif-conformance](https://github.com/jMotif/jmotif-conformance).

## What's new

**2.1.2** (2026-12-04):

- Depends on jmotif-sax 2.0.3: HOT-SAX and brute-force discord search consider the last window, and HOT-SAX runs about 3× faster with the same results.
- Log messages spell "cross validation" and "parameters" correctly.
- Updated dependencies (SLF4J 2.0.20, Logback 1.6.8, JCommander 1.82) and build plugins.

**2.1.1** (2026-12-02), a bug-fix release:

- `KMeans` no longer crashes when a cluster empties; the cluster keeps its previous centroid.
- `KMeans` stops after 500 iterations; all-zero tf·idf vectors could previously loop forever.
- `TextProcessor.tfidfToTable` formats numbers with `Locale.US`, so decimal-comma locales no longer break its comma-separated output.

[CHANGELOG.md](CHANGELOG.md) lists every release, with dates, and the unreleased changes on master.

## References

[1] Lin, J., Keogh, E., Wei, L. and Lonardi, S., [*Experiencing SAX: a Novel Symbolic Representation of Time Series*](https://web.archive.org/web/2021/http://cs.gmu.edu/~jessica/SAX_DAMI_preprint.pdf). [DMKD Journal](https://doi.org/10.1007/s10618-007-0064-z), 2007.

[2] Salton, G., Wong, A., Yang., C., [*A vector space model for automatic indexing*](https://doi.org/10.1145/361219.361220). Commun. ACM 18, 11, 613–620, 1975.

[3] Jones, D. R., Perttunen, C. D., and Stuckman, B. E., [*Lipschitzian optimization without the Lipschitz constant*](https://doi.org/10.1007/BF00941892), Journal of Optimization Theory and Applications, vol. 79, no. 1, pp. 157–181, 1993.

[4] The DiRect implementation is partially based on [JCOOL](https://github.com/cvut/JCOOL).

## Citing this work

If you use SAX-VSM, please cite our paper:

Senin, Pavel and Malinchik, Sergey, [*SAX-VSM: Interpretable Time Series Classification Using SAX and Vector Space Model*](https://doi.org/10.1109/ICDM.2013.52), Data Mining (ICDM), 2013 IEEE 13th International Conference on, pp. 1175–1180, 7–10 Dec. 2013. [Preprint (PDF)](https://github.com/csdl/techreports/raw/master/techreports/2011/11-09/11-09.pdf). BibTeX: [`citation.bib`](citation.bib).

![Cite please!](https://raw.githubusercontent.com/jMotif/sax-vsm_classic/master/src/resources/assets/citation.jpg)

## Made with Aloha!
![Made with Aloha!](https://raw.githubusercontent.com/GrammarViz2/grammarviz2_src/master/src/resources/assets/aloha.jpg)
